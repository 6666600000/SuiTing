// 批4 资料库/账号接口。规格出处（请求逐行对原版 Rust services，解析对 Dart 域方法）：
// - rust/src/services/user.rs user_detail/user_vip_detail/user_playlist/user_cloud/
//   user_cloud_url/user_follow（require_login 未登录直接失败，不发请求）
// - rust/src/services/playlist.rs collect_playlist/collect_album/create_playlist/
//   delete_playlist/add_tracks/remove_tracks
// - lib/services/music_api_playlist.dart userPlaylistsAll 分页判停、
//   _ensurePlaylistOpSuccess 写操作校验、_songAddPayload
// - lib/services/music_api_song.dart cloudDrive/cloudSongUrl
// 错误码露出不吞：失败信封走 KgApiResult.Failure（status/errorCode 原样）。
package com.suiting.car.kugou.api

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suiting.car.kugou.CloudDriveInfo
import com.suiting.car.kugou.CloudDriveResult
import com.suiting.car.kugou.CloudDriveSongMeta
import com.suiting.car.kugou.FollowArtist
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.KgConfig
import com.suiting.car.kugou.KgCrypto
import com.suiting.car.kugou.KgMethod
import com.suiting.car.kugou.KgRequest
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.KgSigner
import com.suiting.car.kugou.PlayUrlData
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SignatureType
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.UserProfileInfo
import com.suiting.car.kugou.UserVipInfo
import com.suiting.car.kugou.orderUserPlaylistsForDisplay
import java.util.Base64

object LibraryApi {

    // ---------------------------------------------------------------- 工具

    private fun jsonObj(vararg pairs: Pair<String, Any?>): JsonObject {
        val obj = JsonObject()
        for ((key, value) in pairs) {
            when (value) {
                null -> Unit
                is String -> obj.addProperty(key, value)
                is Long -> obj.addProperty(key, value)
                is Int -> obj.addProperty(key, value)
                is Boolean -> obj.addProperty(key, value)
                is JsonElement -> obj.add(key, value)
                else -> obj.addProperty(key, value.toString())
            }
        }
        return obj
    }

    private fun JsonElement?.f(name: String): JsonElement? =
        if (this != null && isJsonObject) asJsonObject.get(name) else null

    private fun JsonElement?.objOrNull(): JsonElement? =
        if (this != null && isJsonObject) this else null

    private fun JsonElement?.arrOrEmpty(): List<JsonElement> =
        if (this != null && isJsonArray) asJsonArray.toList() else emptyList()

    private fun JsonElement?.longOrNull(): Long? {
        if (this == null || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        return when {
            p.isNumber -> p.asNumber.toString().toLongOrNull()
                ?: p.asNumber.toString().toDoubleOrNull()?.toLong()
            p.isString -> p.asString.trim().toLongOrNull()
            else -> null
        }
    }

    private fun JsonElement?.strOrNull(): String? {
        if (this == null || isJsonNull || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        val text = when {
            p.isString -> p.asString
            p.isNumber -> p.asNumber.toString()
            else -> return null
        }
        return text.trim().ifEmpty { null }
    }

    /** 成功 payload：data 对象提升则取 data，否则 root（transport 已提升时兼容）。 */
    private fun payloadOf(root: JsonElement): JsonElement =
        root.f("data").objOrNull() ?: root

    /** music_api_playlist.dart _ensurePlaylistOpSuccess：status 1/200 且 error_code 0/缺省。 */
    fun opFailureOf(root: JsonElement): KgApiResult.Failure? {
        if (!root.isJsonObject) return null
        val status = root.f("status").longOrNull()
        val errorCode = root.f("error_code").longOrNull() ?: root.f("errcode").longOrNull()
        val ok = (status == null || status == 1L || status == 200L) &&
            (errorCode == null || errorCode == 0L)
        return if (ok) null else KgApiResult.Failure(status, errorCode, root)
    }

    private fun <T> resultOf(root: JsonElement, parse: (JsonElement) -> T): KgApiResult<T> =
        opFailureOf(root) ?: KgApiResult.Success(parse(root))

    private fun loginFailure(): KgApiResult.Failure =
        KgApiResult.Failure(null, null, JsonObject().apply {
            addProperty("error", "此接口需要登录")
        })

    private fun nowSecs(): Long = System.currentTimeMillis() / 1000

    // ---------------------------------------------------------------- 账号/VIP

    /**
     * user.rs user_detail：POST /v3/get_my_info，router usercenter.kugou.com，
     * plat=1；body visit_time/usertype=1/p=RSA无填充({token,clienttime})大写/
     * userid 数字。Default 签名。
     */
    fun buildUserDetailRequest(session: KgSession, clientTime: Long = nowSecs()): KgRequest {
        val pkData = jsonObj("token" to session.token, "clienttime" to clientTime)
        val pk = KgCrypto.rsaEncryptNoPadding(pkData.toString(), true).uppercase()
        val body = jsonObj(
            "visit_time" to clientTime,
            "usertype" to 1,
            "p" to pk,
            "userid" to (session.userid.toLongOrNull() ?: 0L),
        )
        return KgRequest.get("/v3/get_my_info")
            .method(KgMethod.POST)
            .baseUrl(KgConfig.DEFAULT_GATEWAY)
            .router("usercenter.kugou.com")
            .param("plat", "1")
            .param("clienttime", clientTime.toString())
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    fun parseUserDetail(root: JsonElement): UserProfileInfo =
        UserProfileInfo.fromJson(root)

    suspend fun userDetail(client: KgClient): KgApiResult<UserProfileInfo> {
        if (!client.session.isLoggedIn) return loginFailure()
        val root = client.send { buildUserDetailRequest(client.session) }
        return resultOf(root) { parseUserDetail(it) }
    }

    /** user.rs user_vip_detail：GET https://kugouvip.kugou.com/v1/get_union_vip?busi_type=concept。 */
    fun buildUserVipRequest(): KgRequest = KgRequest.get("/v1/get_union_vip")
        .baseUrl("https://kugouvip.kugou.com")
        .param("busi_type", "concept")
        .signatureType(SignatureType.Default)

    fun parseUserVip(root: JsonElement): UserVipInfo = UserVipInfo.fromJson(root)

    suspend fun userVipDetail(client: KgClient): KgApiResult<UserVipInfo> {
        val root = client.send { buildUserVipRequest() }
        return resultOf(root) { parseUserVip(it) }
    }

    // ---------------------------------------------------------------- 我的歌单

    /**
     * user.rs user_playlist：POST /v7/get_all_list，router cloudlist.service.kugou.com，
     * plat=1 + userid/token 参数；body userid/token/total_ver=979/type=2/page/pagesize。
     */
    fun buildUserPlaylistRequest(
        session: KgSession,
        page: Int,
        pageSize: Int,
    ): KgRequest {
        val body = jsonObj(
            "userid" to session.userid,
            "token" to session.token,
            "total_ver" to 979,
            "type" to 2,
            "page" to page,
            "pagesize" to pageSize,
        )
        return KgRequest.get("/v7/get_all_list")
            .method(KgMethod.POST)
            .router("cloudlist.service.kugou.com")
            .param("plat", "1")
            .param("userid", session.userid)
            .param("token", session.token)
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    /** music_api_playlist.dart _fetchUserPlaylistsPage：info 数组 + list_count + userid。 */
    fun parseUserPlaylistPage(root: JsonElement): Pair<List<PlaylistSummary>, Long?> {
        val payload = payloadOf(root)
        val currentUserId = payload.f("userid").strOrNull()
        val items = payload.f("info").arrOrEmpty()
            .filter { it.isJsonObject }
            .map { PlaylistSummary.fromUser(it, currentUserId = currentUserId) }
            .filter { it.id.isNotEmpty() }
        return items to payload.f("list_count").longOrNull()
    }

    /**
     * music_api_playlist.dart userPlaylistsAll：自动翻页判停（空页/无新 id/
     * list_count 收齐/无总数时当页不足 pageSize），合并去重后统一展示排序。
     */
    suspend fun userPlaylistsAll(
        client: KgClient,
        pageSize: Int = 100,
        maxPages: Int = 20,
    ): KgApiResult<List<PlaylistSummary>> {
        if (!client.session.isLoggedIn) return loginFailure()
        val all = mutableListOf<PlaylistSummary>()
        val seenIds = mutableSetOf<String>()
        var totalCount: Long? = null
        for (page in 1..maxPages) {
            val root = client.send {
                buildUserPlaylistRequest(client.session, page, pageSize)
            }
            opFailureOf(root)?.let { return it }
            val (items, total) = parseUserPlaylistPage(root)
            if (totalCount == null) totalCount = total
            if (items.isEmpty()) break
            var added = 0
            for (item in items) {
                if (seenIds.add(item.id)) {
                    all += item
                    added++
                }
            }
            if (added == 0) break
            val totalNow = totalCount
            if (totalNow != null && totalNow > 0 && all.size >= totalNow) break
            if ((totalNow == null || totalNow <= 0) && items.size < pageSize) break
        }
        return KgApiResult.Success(orderUserPlaylistsForDisplay(all))
    }

    // ---------------------------------------------------------------- 云盘

    /** user.rs user_cloud 的请求 + AES 临时 key（响应解密用）。 */
    class CloudRequest(val request: KgRequest, val tempKey: String)

    /**
     * user.rs user_cloud：POST https://mcloudservice.kugou.com/v1/get_list，
     * body {page,pagesize,getkmr=1} 经 playlist AES 加密作 binary body；
     * p=RSA-PKCS1({aes:tempKey,uid,token})大写；参数 clienttime/mid/
     * key=calcLoginKey/clientver/appid/p，clearDefaultParams + notSignature。
     */
    fun buildUserCloudRequest(
        session: KgSession,
        page: Int,
        pageSize: Int,
        clientTime: Long = nowSecs(),
        aesKey: String? = null,
    ): CloudRequest {
        val body = jsonObj("page" to page, "pagesize" to pageSize, "getkmr" to 1)
        val aes = KgCrypto.playlistAesEncrypt(body.toString(), aesKey)
        val pData = jsonObj(
            "aes" to aes.tempKey,
            "uid" to session.userid,
            "token" to session.token,
        )
        val p = KgCrypto.rsaEncryptPkcs1(pData.toString(), true).uppercase()
        val req = KgRequest.get("/v1/get_list")
            .method(KgMethod.POST)
            .baseUrl("https://mcloudservice.kugou.com")
            .param("clienttime", clientTime.toString())
            .param("mid", session.mid)
            .param("key", KgSigner.calcLoginKey(clientTime))
            .param("clientver", KgConfig.CLIENT_VER)
            .param("appid", KgConfig.APP_ID)
            .param("p", p)
            .clearDefaultParams()
            .notSignature()
            .signatureType(SignatureType.Default)
            .binaryBody(Base64.getDecoder().decode(aes.cipherText))
        return CloudRequest(req, aes.tempKey)
    }

    /** user.rs user_cloud 响应：__raw_base64__ 时 playlist AES 解密再解析。 */
    fun decodeCloudResponse(root: JsonElement, tempKey: String): JsonElement {
        val raw = root.f("__raw_base64__").strOrNull()
        if (!raw.isNullOrEmpty()) {
            val decoded = runCatching {
                JsonParser.parseString(KgCrypto.playlistAesDecrypt(raw, tempKey))
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return root
    }

    /** music_api_song.dart cloudDrive：info + list（hash 非空才保留）。 */
    fun parseCloudDrive(root: JsonElement): CloudDriveResult {
        val payload = payloadOf(root)
        val songs = payload.f("list").arrOrEmpty()
            .filter { it.isJsonObject }
            .map { CloudDriveSongMeta.fromJson(it) }
            .filter { it.song.hash.isNotEmpty() }
        return CloudDriveResult(info = CloudDriveInfo.fromJson(payload), songs = songs)
    }

    suspend fun userCloud(
        client: KgClient,
        page: Int = 1,
        pageSize: Int = 30,
    ): KgApiResult<CloudDriveResult> {
        if (!client.session.isLoggedIn) return loginFailure()
        var tempKey = ""
        val root = client.send {
            val built = buildUserCloudRequest(client.session, page, pageSize)
            tempKey = built.tempKey
            built.request
        }
        val decoded = decodeCloudResponse(root, tempKey)
        return resultOf(decoded) { parseCloudDrive(it) }
    }

    /** 云盘全量（分页拉完，判停：空页/收齐 list_count/当页不足）。 */
    suspend fun userCloudAll(
        client: KgClient,
        pageSize: Int = 100,
        maxPages: Int = 20,
    ): KgApiResult<CloudDriveResult> {
        if (!client.session.isLoggedIn) return loginFailure()
        var info = CloudDriveInfo()
        val songs = mutableListOf<CloudDriveSongMeta>()
        val seen = mutableSetOf<String>()
        for (page in 1..maxPages) {
            when (val r = userCloud(client, page, pageSize)) {
                is KgApiResult.Failure -> return r
                is KgApiResult.Success -> {
                    if (page == 1) info = r.value.info
                    if (r.value.songs.isEmpty()) break
                    var added = 0
                    for (meta in r.value.songs) {
                        if (seen.add(meta.song.hash)) {
                            songs += meta
                            added++
                        }
                    }
                    if (added == 0) break
                    val total = info.totalCount
                    if (total != null && total > 0 && songs.size >= total) break
                    if ((total == null || total <= 0) && r.value.songs.size < pageSize) break
                }
            }
        }
        return KgApiResult.Success(CloudDriveResult(info, songs))
    }

    /**
     * user.rs user_cloud_url：GET /bsstrackercdngz/v2/query_musicclound_url，
     * hash 小写、ssa_flag=is_fromtrack、version=20102、ssl=0、pid=20026、
     * kv_id=2、key=calcCloudKey(hash,pid)、bucket=musicclound、with_res_tag=0。
     * Dart cloudSongUrl 传 album_audio_id/audio_id 同值、name=歌名。
     */
    fun buildCloudUrlRequest(song: SongInfo): KgRequest {
        val hash = song.hash.lowercase()
        val pid = 20026L
        return KgRequest.get("/bsstrackercdngz/v2/query_musicclound_url")
            .param("hash", hash)
            .param("ssa_flag", "is_fromtrack")
            .param("version", "20102")
            .param("ssl", "0")
            .param("album_audio_id", song.albumAudioId.ifEmpty { "0" })
            .param("pid", pid.toString())
            .param("audio_id", song.albumAudioId.ifEmpty { "0" })
            .param("kv_id", "2")
            .param("key", KgSigner.calcCloudKey(hash, pid))
            .param("bucket", "musicclound")
            .param("name", song.name)
            .param("with_res_tag", "0")
            .signatureType(SignatureType.Default)
    }

    /** music_api_song.dart cloudSongUrl：url/hash 两字段。 */
    fun parseCloudUrl(root: JsonElement, fallbackHash: String): PlayUrlData {
        val payload = payloadOf(root)
        val url = payload.f("url").strOrNull()
        return PlayUrlData(
            urls = listOfNotNull(url),
            hash = payload.f("hash").strOrNull() ?: fallbackHash,
        )
    }

    suspend fun cloudSongUrl(client: KgClient, song: SongInfo): KgApiResult<PlayUrlData> {
        val root = client.send { buildCloudUrlRequest(song) }
        return resultOf(root) { parseCloudUrl(it, song.hash) }
    }

    // ---------------------------------------------------------------- 关注歌手

    /**
     * user.rs user_follow：POST /v4/follow_list，router relationuser.kugou.com，
     * plat=1；body merge=2/need_iden_type=1/
     * ext_params=k_pic,jumptype,singerid,score/userid/type=0/id_type=0/
     * p=RSA无填充({clienttime,token})大写。
     */
    fun buildUserFollowRequest(
        session: KgSession,
        clientTime: Long = nowSecs(),
    ): KgRequest {
        val pkData = jsonObj("clienttime" to clientTime, "token" to session.token)
        val p = KgCrypto.rsaEncryptNoPadding(pkData.toString(), true).uppercase()
        val body = jsonObj(
            "merge" to 2,
            "need_iden_type" to 1,
            "ext_params" to "k_pic,jumptype,singerid,score",
            "userid" to session.userid,
            "type" to 0,
            "id_type" to 0,
            "p" to p,
        )
        return KgRequest.get("/v4/follow_list")
            .method(KgMethod.POST)
            .router("relationuser.kugou.com")
            .param("plat", "1")
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    /**
     * 关注列表解析（原版无 Dart 解析层）：list/info/data 数组容错，
     * 条目字段对 ext_params（singerid/k_pic）+ 通用别名，待实机对拍。
     */
    fun parseUserFollow(root: JsonElement): List<FollowArtist> {
        val payload = payloadOf(root)
        val lists = listOf(
            payload.f("list"), payload.f("info"), payload.f("data"),
            root.f("list"), root.f("info"),
        )
        val items = lists.firstOrNull { it != null && it.isJsonArray }?.arrOrEmpty()
            ?: if (root.isJsonArray) root.arrOrEmpty() else emptyList()
        return items.filter { it.isJsonObject }
            .mapNotNull { FollowArtist.fromJson(it) }
            .distinctBy { it.id.ifEmpty { it.name } }
    }

    suspend fun userFollow(client: KgClient): KgApiResult<List<FollowArtist>> {
        if (!client.session.isLoggedIn) return loginFailure()
        val root = client.send { buildUserFollowRequest(client.session) }
        return resultOf(root) { parseUserFollow(it) }
    }

    // ---------------------------------------------------------------- 歌单写操作

    /** playlist.rs add_list 共用请求骨架（collect/create/collectAlbum 字段区分）。 */
    private fun addListRequest(
        session: KgSession,
        body: JsonObject,
        clientTime: Long,
    ): KgRequest = KgRequest.get("/cloudlist.service/v5/add_list")
        .method(KgMethod.POST)
        .param("last_time", clientTime.toString())
        .param("last_area", "gztx")
        .param("userid", session.userid)
        .param("token", session.token)
        .jsonBody(body)
        .signatureType(SignatureType.Default)

    /**
     * playlist.rs collect_playlist：type=1/source=1/list_create_listid=1/
     * list_create_gid=目标 gid/list_create_userid=自己。
     */
    fun buildCollectPlaylistRequest(
        session: KgSession,
        name: String,
        listCreateGid: String,
        clientTime: Long = nowSecs(),
    ): KgRequest {
        val body = jsonObj(
            "userid" to session.userid,
            "token" to session.token,
            "total_ver" to 0,
            "name" to name,
            "type" to 1,
            "source" to 1,
            "is_pri" to 0,
            "list_create_userid" to session.userid,
            "list_create_listid" to "1",
            "list_create_gid" to listCreateGid,
            "from_shupinmv" to 0,
        )
        return addListRequest(session, body, clientTime)
    }

    /**
     * playlist.rs collect_album：type=1/source=2/list_create_listid=album_id/
     * gid 留空；list_create_userid 传歌手 id（传自己上游 30252），取不到不带。
     */
    fun buildCollectAlbumRequest(
        session: KgSession,
        name: String,
        albumId: String,
        singerId: String,
        clientTime: Long = nowSecs(),
    ): KgRequest {
        val body = jsonObj(
            "userid" to session.userid,
            "token" to session.token,
            "total_ver" to 0,
            "name" to name,
            "type" to 1,
            "source" to 2,
            "is_pri" to 0,
            "list_create_listid" to albumId.trim(),
            "list_create_gid" to "",
            "from_shupinmv" to 0,
        )
        if (singerId.trim().isNotEmpty()) {
            body.addProperty("list_create_userid", singerId.trim())
        }
        return addListRequest(session, body, clientTime)
    }

    /** playlist.rs create_playlist：type=0/source=1/is_pri 按私密。 */
    fun buildCreatePlaylistRequest(
        session: KgSession,
        name: String,
        isPrivate: Boolean = false,
        clientTime: Long = nowSecs(),
    ): KgRequest {
        val body = jsonObj(
            "userid" to session.userid,
            "token" to session.token,
            "total_ver" to 0,
            "name" to name,
            "type" to 0,
            "source" to 1,
            "is_pri" to if (isPrivate) 1 else 0,
            "list_create_userid" to session.userid,
            "list_create_listid" to "1",
            "list_create_gid" to "",
            "from_shupinmv" to 0,
        )
        return addListRequest(session, body, clientTime)
    }

    suspend fun collectPlaylist(
        client: KgClient,
        name: String,
        listCreateGid: String,
    ): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        val root = client.send {
            buildCollectPlaylistRequest(client.session, name, listCreateGid)
        }
        return resultOf(root) { }
    }

    suspend fun collectAlbum(
        client: KgClient,
        name: String,
        albumId: String,
        singerId: String,
    ): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        if (albumId.trim().isEmpty()) {
            return KgApiResult.Failure(null, null, JsonObject().apply {
                addProperty("error", "专辑 id 不能为空")
            })
        }
        val root = client.send {
            buildCollectAlbumRequest(client.session, name, albumId, singerId)
        }
        return resultOf(root) { }
    }

    suspend fun createPlaylist(
        client: KgClient,
        name: String,
        isPrivate: Boolean = false,
    ): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        val root = client.send {
            buildCreatePlaylistRequest(client.session, name, isPrivate)
        }
        return resultOf(root) { }
    }

    /**
     * playlist.rs delete_playlist：POST /v2/delete_list，router cloudlist，
     * body {listid 数字,total_ver=0,type=1} playlist AES 密文 raw body；
     * p=RSA-PKCS1({aes,uid,token})大写，key=calcLoginKey。
     */
    class DeletePlaylistRequest(val request: KgRequest, val tempKey: String)

    fun buildDeletePlaylistRequest(
        session: KgSession,
        listId: String,
        clientTime: Long = nowSecs(),
        aesKey: String? = null,
    ): DeletePlaylistRequest {
        val dataMap = jsonObj(
            "listid" to (listId.toLongOrNull() ?: 0L),
            "total_ver" to 0,
            "type" to 1,
        )
        val aes = KgCrypto.playlistAesEncrypt(dataMap.toString(), aesKey)
        val keyData = jsonObj(
            "aes" to aes.tempKey,
            "uid" to session.userid,
            "token" to session.token,
        )
        val p = KgCrypto.rsaEncryptPkcs1(keyData.toString(), true).uppercase()
        val req = KgRequest.get("/v2/delete_list")
            .method(KgMethod.POST)
            .param("clienttime", clientTime.toString())
            .param("key", KgSigner.calcLoginKey(clientTime))
            .param("last_area", "gztx")
            .param("clientver", KgConfig.CLIENT_VER)
            .param("appid", KgConfig.APP_ID)
            .param("last_time", clientTime.toString())
            .param("p", p)
            .rawBody(aes.cipherText)
            .router("cloudlist.service.kugou.com")
            .signatureType(SignatureType.Default)
        return DeletePlaylistRequest(req, aes.tempKey)
    }

    /** playlist.rs delete_playlist 响应：加密串（__raw_base64__/data/根字符串）解密。 */
    fun decodeDeleteResponse(root: JsonElement, tempKey: String): JsonElement {
        val encrypted = root.f("__raw_base64__").strOrNull()
            ?: root.f("data").strOrNull()
            ?: root.strOrNull()
        if (!encrypted.isNullOrEmpty()) {
            val decoded = runCatching {
                JsonParser.parseString(KgCrypto.playlistAesDecrypt(encrypted, tempKey))
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return root
    }

    suspend fun deletePlaylist(client: KgClient, listId: String): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        var tempKey = ""
        val root = client.send {
            val built = buildDeletePlaylistRequest(client.session, listId)
            tempKey = built.tempKey
            built.request
        }
        return resultOf(decodeDeleteResponse(root, tempKey)) { }
    }

    /**
     * playlist.rs add_tracks：POST /cloudlist.service/v6/add_song；
     * data 条目 number=1/name/hash/size=0/sort=0/timelen=0/bitrate=0/
     * album_id 数字/mixsongid 数字（Dart _songAddPayload：mixSongId=
     * albumAudioId 回退 id）；body list_ver=0/type=0/slow_upload=1/scene=false;null。
     */
    fun buildAddTracksRequest(
        session: KgSession,
        listId: String,
        songs: List<SongInfo>,
        clientTime: Long = nowSecs(),
    ): KgRequest {
        val data = JsonArray()
        for (song in songs) {
            data.add(
                jsonObj(
                    "number" to 1,
                    "name" to song.name,
                    "hash" to song.hash,
                    "size" to 0,
                    "sort" to 0,
                    "timelen" to 0,
                    "bitrate" to 0,
                    "album_id" to (song.albumId.toLongOrNull() ?: 0L),
                    "mixsongid" to (
                        song.albumAudioId.ifEmpty { song.id }.toLongOrNull() ?: 0L
                        ),
                ),
            )
        }
        val body = jsonObj(
            "userid" to session.userid,
            "token" to session.token,
            "listid" to listId,
            "list_ver" to 0,
            "type" to 0,
            "slow_upload" to 1,
            "scene" to "false;null",
            "data" to data,
        )
        return KgRequest.get("/cloudlist.service/v6/add_song")
            .method(KgMethod.POST)
            .param("last_time", clientTime.toString())
            .param("last_area", "gztx")
            .param("userid", session.userid)
            .param("token", session.token)
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    suspend fun addTracks(
        client: KgClient,
        listId: String,
        songs: List<SongInfo>,
    ): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        if (songs.isEmpty()) {
            return KgApiResult.Failure(null, null, JsonObject().apply {
                addProperty("error", "歌曲列表不能为空")
            })
        }
        val root = client.send { buildAddTracksRequest(client.session, listId, songs) }
        return resultOf(root) { }
    }

    /**
     * playlist.rs remove_tracks：POST /v4/delete_songs，router cloudlist；
     * body listid/userid/data=[{fileid}]/type=0/token/list_ver=0。
     * Dart removeSongsFromPlaylist：fileid 取 song.id 数字、0 过滤。
     */
    fun buildRemoveTracksRequest(
        session: KgSession,
        listId: String,
        fileIds: List<Long>,
    ): KgRequest {
        val data = JsonArray()
        for (fid in fileIds) data.add(jsonObj("fileid" to fid))
        val body = jsonObj(
            "listid" to listId,
            "userid" to session.userid,
            "data" to data,
            "type" to 0,
            "token" to session.token,
            "list_ver" to 0,
        )
        return KgRequest.get("/v4/delete_songs")
            .method(KgMethod.POST)
            .router("cloudlist.service.kugou.com")
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    suspend fun removeTracks(
        client: KgClient,
        listId: String,
        songs: List<SongInfo>,
    ): KgApiResult<Unit> {
        if (!client.session.isLoggedIn) return loginFailure()
        val fileIds = songs.mapNotNull { it.id.toLongOrNull() }.filter { it != 0L }
        if (fileIds.isEmpty()) {
            return KgApiResult.Failure(null, null, JsonObject().apply {
                addProperty("error", "没有可移除的曲目（缺 fileid）")
            })
        }
        val root = client.send {
            buildRemoveTracksRequest(client.session, listId, fileIds)
        }
        return resultOf(root) { }
    }
}
