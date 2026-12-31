// 批3 内容接口。规格出处（请求逐行对原版 Rust services，解析对 Dart 域方法）：
// - discover.rs recommend_playlists/new_songs/recommend_songs/top_card/personal_fm/top_album
// - artist.rs singer_list（歌手发现；原版 dead_code，解析防御式，实机待验）
// - playlist.rs playlist_info/playlist_tracks；music_api_playlist.dart
//   recommendedPlaylists/playlistTagGroups/playlistsByTag（getSpecial 免登录直连）
// - rank.rs rank_list/rank_audio；music_api_rank.dart dailyRecommend/topSongs/
//   recommendedSongCards/personalFm/rankAudioAll/fm*
// - fm.rs fm_recommend/fm_songs/fm_class/fm_image（OfficialAndroid 签名）
// - artist.rs artist_detail/artist_audios/artist_albums
// - album.rs album_detail/album_songs
// - search.rs search_raw/search_hot/search_suggest；engine.rs 路由参数缺省值
// 错误码露出不吞：失败信封走 KgApiResult.Failure（status/errorCode 原样）。
package com.suiting.car.kugou.api

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.ArtistDetail
import com.suiting.car.kugou.DailyRecommend
import com.suiting.car.kugou.FmClassGroup
import com.suiting.car.kugou.FmImage
import com.suiting.car.kugou.FmStation
import com.suiting.car.kugou.KgClient
import com.suiting.car.kugou.KgConfig
import com.suiting.car.kugou.KgCrypto
import com.suiting.car.kugou.KgRequest
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.KgSigner
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.PlaylistTagGroup
import com.suiting.car.kugou.RankCategory
import com.suiting.car.kugou.RecommendedSongCard
import com.suiting.car.kugou.SearchAlbumResult
import com.suiting.car.kugou.SearchArtistResult
import com.suiting.car.kugou.SearchHotCategory
import com.suiting.car.kugou.SignatureType
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.extractSearchArtists
import com.suiting.car.kugou.parseKugouPlaylistTagGroups
import com.suiting.car.kugou.parseKugouSpecialPlaylists
import com.suiting.car.kugou.songFromAlbum
import com.suiting.car.kugou.songFromArtistAudio
import com.suiting.car.kugou.songFromFm
import com.suiting.car.kugou.songFromPersonalFm
import com.suiting.car.kugou.songFromPlaylist
import com.suiting.car.kugou.songFromRank
import com.suiting.car.kugou.songFromSearch
import com.suiting.car.kugou.songFromTopSong
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** playlist.dart SongPage：可播放 + 原始顺序全量（含无 hash）+ 原始条数。 */
data class ContentSongPage(
    val songs: List<SongInfo>,
    val rawItemCount: Int,
    val allSongs: List<SongInfo> = songs,
)

/** search_rank.dart RankSongPage。 */
data class RankSongPage(val songs: List<SongInfo>, val total: Long = 0)

object ContentApi {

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

    private fun jsonArr(items: List<JsonElement>): JsonArray =
        JsonArray().apply { items.forEach { add(it) } }

    /** 失败信封判定（music_api_rank.dart personalFm 的 ok 口径）。 */
    fun failureOf(root: JsonElement): KgApiResult.Failure? {
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject
        fun longOf(name: String): Long? {
            val el = obj.get(name) ?: return null
            if (!el.isJsonPrimitive) return null
            val p = el.asJsonPrimitive
            return when {
                p.isNumber -> p.asNumber.toString().toLongOrNull()
                p.isString -> p.asString.trim().toLongOrNull()
                else -> null
            }
        }
        val status = longOf("status")
        val errorCode = longOf("error_code") ?: longOf("errcode") ?: longOf("err_code")
        val ok = (status == null || status == 1L || status == 200L) &&
            (errorCode == null || errorCode == 0L)
        return if (ok) null else KgApiResult.Failure(status, errorCode, root)
    }

    private inline fun <T> resultOf(
        root: JsonElement,
        parse: (JsonElement) -> T,
    ): KgApiResult<T> = failureOf(root) ?: KgApiResult.Success(parse(root))

    private fun JsonElement?.f(name: String): JsonElement? =
        if (this != null && isJsonObject) asJsonObject.get(name) else null

    private fun JsonElement?.objList(): List<JsonElement> =
        if (this != null && isJsonArray) asJsonArray.filter { it.isJsonObject } else emptyList()

    private fun pickList(
        root: JsonElement,
        keys: List<String>,
        firstListFallback: Boolean = false,
    ): List<JsonElement> {
        if (root.isJsonArray) return root.asJsonArray.toList()
        for (key in keys) {
            val v = root.f(key)
            if (v != null && v.isJsonArray) return v.asJsonArray.toList()
        }
        val data = root.f("data")
        if (data != null && data.isJsonArray) return data.asJsonArray.toList()
        if (data != null && data.isJsonObject) {
            for (key in keys) {
                val v = data.f(key)
                if (v != null && v.isJsonArray) return v.asJsonArray.toList()
            }
        }
        if (firstListFallback) {
            fun first(el: JsonElement?): List<JsonElement>? {
                if (el == null || el.isJsonNull) return null
                if (el.isJsonArray) return el.asJsonArray.toList()
                if (el.isJsonObject) {
                    for ((_, value) in el.asJsonObject.entrySet()) {
                        if (value.isJsonArray) return value.asJsonArray.toList()
                        if (value.isJsonObject) first(value)?.let { return it }
                    }
                }
                return null
            }
            first(root)?.let { return it }
        }
        return emptyList()
    }

    // ---------------------------------------------------------------- 首页/发现

    /** discover.rs recommend_playlists 请求构造（参数逐字，含原版拼写 retrun/falg）。 */
    fun buildRecommendPlaylistsRequest(
        session: KgSession,
        categoryId: Long = 0,
        page: Long = 1,
        clientTimeSec: Long = System.currentTimeMillis() / 1000,
    ): KgRequest {
        val body = jsonObj(
            "appid" to KgConfig.APP_ID,
            "mid" to KgCrypto.md5Str(session.dfid.ifEmpty { "-" }),
            "clientver" to KgConfig.CLIENT_VER,
            "platform" to "android",
            "clienttime" to clientTimeSec,
            "userid" to session.userid,
            "module_id" to 1L,
            "page" to page,
            "pagesize" to 30L,
            "key" to KgSigner.calcLoginKey(clientTimeSec),
            "special_recommend" to jsonObj(
                "withtag" to 1L, "withsong" to 0L, "sort" to 1L, "ugc" to 1L,
                "is_selected" to 0L, "withrecommend" to 1L, "area_code" to 1L,
                "categoryid" to categoryId,
            ),
            "req_multi" to 1L,
            "retrun_min" to 5L,
            "return_special_falg" to 1L,
        )
        return KgRequest.get("/v2/special_recommend")
            .router("specialrec.service.kugou.com")
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    fun parseRecommendedPlaylists(root: JsonElement): List<PlaylistSummary> =
        pickList(root, listOf("special_list")).filter { it.isJsonObject }
            .map { PlaylistSummary.fromRecommend(it) }
            .filter { it.id.isNotEmpty() }

    suspend fun recommendedPlaylists(
        client: KgClient,
        categoryId: Long = 0,
        page: Long = 1,
    ): KgApiResult<List<PlaylistSummary>> {
        val root = client.send {
            buildRecommendPlaylistsRequest(client.session, categoryId, page)
        }
        return resultOf(root) { parseRecommendedPlaylists(it) }
    }

    /**
     * discover.rs top_album（新碟上架，专辑发现，自查 B 段）。
     * 请求逐字对原版：POST /musicadservice/v1/mobile_newalbum_sp，
     * body apiver=20/token/page/pagesize/withpriv=1，Default 签名。
     * 原版 Dart 未接此端点解析，响应按 ArtistAlbum 通行字段
     * 防御式解析（pickList 首列表兜底），实机响应待验。
     */
    fun buildNewAlbumsRequest(
        session: KgSession,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgRequest = KgRequest.get("/musicadservice/v1/mobile_newalbum_sp")
        .jsonBody(
            jsonObj(
                "apiver" to 20L,
                "token" to session.token,
                "page" to page,
                "pagesize" to pageSize,
                "withpriv" to 1L,
            ),
        )
        .signatureType(SignatureType.Default)

    fun parseNewAlbums(root: JsonElement): List<ArtistAlbum> =
        pickList(
            root,
            listOf("data", "albums", "list", "album_list"),
            firstListFallback = true,
        ).filter { it.isJsonObject }
            .map { ArtistAlbum.fromJson(it) }
            .filter { it.id.isNotEmpty() }
            .distinctBy { it.id }

    suspend fun newAlbums(
        client: KgClient,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<List<ArtistAlbum>> {
        val root = client.send {
            buildNewAlbumsRequest(client.session, page, pageSize)
        }
        return resultOf(root) { parseNewAlbums(it) }
    }

    /**
     * artist.rs singer_list（歌手发现，自查 B 段）。
     * 请求逐字对原版：GET /ocean/v6/singer/list，
     * sextype/type/hotsize 参数，Default 签名；缺省值对
     * api.json 路由目录（sextype=0/type=0/hotsize=200）。
     * 原版核心此函数 dead_code 未接解析，响应防御式解析，
     * 实机响应待验。
     */
    fun buildSingerListRequest(
        sexType: Long = 0,
        type: Long = 0,
        hotSize: Long = 200,
    ): KgRequest = KgRequest.get("/ocean/v6/singer/list")
        .param("sextype", sexType.toString())
        .param("type", type.toString())
        .param("hotsize", hotSize.toString())
        .signatureType(SignatureType.Default)

    fun parseSingerList(root: JsonElement): List<SearchArtistResult> =
        pickList(
            root,
            listOf("data", "singers", "singer_list", "list", "info"),
            firstListFallback = true,
        ).filter { it.isJsonObject }
            .map { SearchArtistResult.fromSingerList(it) }
            .filter { it.id.isNotEmpty() }
            .distinctBy { it.id }

    suspend fun singerList(
        client: KgClient,
        sexType: Long = 0,
        type: Long = 0,
        hotSize: Long = 200,
    ): KgApiResult<List<SearchArtistResult>> {
        val root = client.send {
            buildSingerListRequest(sexType, type, hotSize)
        }
        return resultOf(root) { parseSingerList(it) }
    }

    /** discover.rs recommend_songs（每日推荐）。 */
    fun buildDailyRecommendRequest(session: KgSession): KgRequest =
        KgRequest.get("/everyday_song_recommend")
            .router("everydayrec.service.kugou.com")
            .jsonBody(jsonObj("platform" to "android", "userid" to session.userid))
            .signatureType(SignatureType.Default)

    fun parseDailyRecommend(root: JsonElement): DailyRecommend {
        val payload = root.f("data")?.takeIf { it.isJsonObject } ?: root
        return DailyRecommend.fromJson(payload)
    }

    suspend fun dailyRecommend(client: KgClient): KgApiResult<DailyRecommend> {
        val root = client.send { buildDailyRecommendRequest(client.session) }
        return resultOf(root) { parseDailyRecommend(it) }
    }

    /** discover.rs new_songs（新歌速递，engine 默认 rank_id=21608）。 */
    fun buildNewSongsRequest(
        session: KgSession,
        rankId: Long = 21608,
        page: Long = 1,
    ): KgRequest = KgRequest.get("/musicadservice/container/v1/newsong_publish")
        .jsonBody(
            jsonObj(
                "rank_id" to rankId,
                "userid" to session.userid,
                "page" to page,
                "pagesize" to 30L,
                "tags" to JsonArray(),
            ),
        )
        .signatureType(SignatureType.Default)

    /** music_api_rank.dart topSongs 解析：data/song_list/首个列表。 */
    fun parseTopSongs(root: JsonElement): List<SongInfo> {
        val items = when {
            root.isJsonArray -> root.asJsonArray.toList()
            root.f("data")?.isJsonArray == true -> root.f("data")!!.asJsonArray.toList()
            else -> pickList(root, listOf("song_list"), firstListFallback = true)
        }
        return items.filter { it.isJsonObject }
            .map { songFromTopSong(it) }
            .filter { it.hash.isNotEmpty() }
    }

    suspend fun topSongs(
        client: KgClient,
        type: Long = 21608,
        page: Long = 1,
    ): KgApiResult<List<SongInfo>> {
        val root = client.send { buildNewSongsRequest(client.session, type, page) }
        return resultOf(root) { parseTopSongs(it) }
    }

    /** discover.rs top_card（首页推荐歌曲卡，fakem/u_info 为原版协议常量）。 */
    fun buildTopCardRequest(
        session: KgSession,
        cardId: Long,
        clientTimeMs: Long = System.currentTimeMillis(),
    ): KgRequest {
        val fakeM = "60f7ebf1f812edbac3c63a7310001701760f"
        val body = jsonObj(
            "appid" to KgConfig.APP_ID,
            "clientver" to KgConfig.CLIENT_VER,
            "platform" to "android",
            "clienttime" to clientTimeMs,
            "userid" to session.userid,
            "key" to KgSigner.calcLoginKey(clientTimeMs),
            "fakem" to fakeM,
            "area_code" to 1L,
            "mid" to session.mid.ifEmpty { "-" },
            "uuid" to "-",
            "client_playlist" to JsonArray(),
            "u_info" to "a0c35cd40af564444b5584c2754dedec",
        )
        return KgRequest.get("/singlecardrec.service/v1/single_card_recommend")
            .param("card_id", cardId.toString())
            .param("fakem", fakeM)
            .param("area_code", "1")
            .param("platform", "ios")
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    fun parseTopCard(root: JsonElement, cardId: Long, title: String): RecommendedSongCard {
        val payload = root.f("data")?.takeIf { it.isJsonObject } ?: root
        return RecommendedSongCard.fromJson(cardId, title, payload)
    }

    /** music_api_rank.dart recommendedSongCards：8 组并发，单组失败只丢该组。 */
    val RECOMMENDED_CARD_DEFINITIONS: List<Pair<Long, String>> = listOf(
        1L to "私人专属好歌",
        2L to "经典怀旧金曲",
        3L to "热门好歌精选",
        4L to "小众宝藏佳作",
        5L to "潮流尝鲜",
        6L to "VIP 专属推荐",
        3014L to "喜欢这首歌的 TA 也喜欢",
        3101L to "概念 er 新推",
    )

    suspend fun recommendedSongCards(client: KgClient): List<RecommendedSongCard> =
        coroutineScope {
            RECOMMENDED_CARD_DEFINITIONS.map { (cardId, title) ->
                async {
                    runCatching {
                        val root = client.send { buildTopCardRequest(client.session, cardId) }
                        if (failureOf(root) != null) {
                            null
                        } else {
                            parseTopCard(root, cardId, title)
                                .takeIf { it.songs.isNotEmpty() }
                        }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

    suspend fun recommendedSongCard(
        client: KgClient,
        cardId: Long,
        title: String,
    ): KgApiResult<RecommendedSongCard> {
        val root = client.send { buildTopCardRequest(client.session, cardId) }
        return resultOf(root) { parseTopCard(it, cardId, title) }
    }

    /** discover.rs personal_fm（私人 FM；Dart 口径 mode=normal/action=play）。 */
    fun buildPersonalFmRequest(
        session: KgSession,
        hash: String? = null,
        songId: String? = null,
        playtime: Long? = null,
        action: String = "play",
        mode: String = "normal",
        songPoolId: Long = 0,
        isOverplay: Boolean = false,
        remainSongCnt: Long = 0,
        clientTimeMs: Long = System.currentTimeMillis(),
    ): KgRequest {
        val body = jsonObj(
            "appid" to KgConfig.APP_ID,
            "clienttime" to clientTimeMs,
            "mid" to session.mid.ifEmpty { "-" },
            "action" to action,
            "recommend_source_locked" to 0L,
            "song_pool_id" to songPoolId,
            "callerid" to 0L,
            "m_type" to 1L,
            "platform" to "android",
            "area_code" to 1L,
            "remain_songcnt" to remainSongCnt,
            "clientver" to KgConfig.CLIENT_VER,
            "is_overplay" to if (isOverplay) 1L else 0L,
            "mode" to mode,
            "fakem" to "ca981cfc583a4c37f28d2d49000013c16a0a",
            "key" to KgSigner.calcLoginKey(clientTimeMs),
        )
        if (session.userid != "0") {
            val uid = session.userid.toLongOrNull() ?: 0L
            body.addProperty("userid", uid)
            body.addProperty("kguid", uid)
        }
        if (session.token.isNotEmpty()) body.addProperty("token", session.token)
        if (session.vipType.isNotEmpty()) {
            body.addProperty("vip_type", session.vipType.toLongOrNull() ?: 0L)
        }
        if (!hash.isNullOrEmpty()) body.addProperty("hash", hash)
        if (!songId.isNullOrEmpty()) body.addProperty("songid", songId)
        if (playtime != null) body.addProperty("playtime", playtime)
        return KgRequest.get("/v2/personal_recommend")
            .router("persnfm.service.kugou.com")
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    /** music_api_rank.dart personalFm 解析：去重、至多 5 首、失败信封不伪装空。 */
    fun parsePersonalFm(root: JsonElement): KgApiResult<List<SongInfo>> {
        val songList = pickList(root, listOf("song_list"))
        val songs = mutableListOf<SongInfo>()
        val identities = mutableSetOf<String>()
        for (item in songList.filter { it.isJsonObject }) {
            val song = songFromPersonalFm(item)
            val identity = song.hash.ifEmpty { song.id }
            if (identity.isEmpty() || !identities.add(identity)) continue
            songs += song
            if (songs.size == 5) break
        }
        if (songs.isEmpty()) {
            failureOf(root)?.let { return it }
        }
        return KgApiResult.Success(songs)
    }

    suspend fun personalFm(
        client: KgClient,
        hash: String? = null,
        songId: String? = null,
        playtime: Long? = null,
        isOverplay: Boolean = false,
    ): KgApiResult<List<SongInfo>> {
        val root = client.send {
            buildPersonalFmRequest(
                client.session,
                hash = hash,
                songId = songId,
                playtime = playtime,
                isOverplay = isOverplay,
            )
        }
        return parsePersonalFm(root)
    }

    // ---------------------------------------------------------------- getSpecial（免登录）

    /** music_api_playlist.dart _kugouSpecialUserAgent（按 UA 分流页面形态）。 */
    const val KUGOU_SPECIAL_USER_AGENT: String =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 9_1 like Mac OS X) " +
            "AppleWebKit/601.1.46 (KHTML, like Gecko) Version/9.0 " +
            "Mobile/13B143 Safari/601.1"

    /** playlistTagGroups 的 URL（逐字，含尾部 &）。 */
    fun playlistTagGroupsUrl(): String =
        "http://www2.kugou.kugou.com/yueku/v9/special/getSpecial?is_smarty=1&"

    /** playlistsByTag 的 URL（排序固定 t=5 推荐）。 */
    fun playlistsByTagUrl(tagId: String, page: Long = 1): String =
        "http://www2.kugou.kugou.com/yueku/v9/special/getSpecial" +
            "?is_ajax=1&cdn=cdn&t=5&c=${URLEncoder.encode(tagId, "UTF-8")}&p=$page"

    /** _getKugouSpecialJson：直连公开接口、不带登录态、15 秒超时、非 200 抛错。 */
    private suspend fun getKugouSpecialJson(
        http: OkHttpClient,
        url: String,
    ): KgApiResult<JsonElement> = withContext(Dispatchers.IO) {
        val result: KgApiResult<JsonElement> = runCatching {
            val client = http.newBuilder()
                .callTimeout(15, TimeUnit.SECONDS)
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", KUGOU_SPECIAL_USER_AGENT)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code != 200) {
                    KgApiResult.Failure(
                        status = response.code.toLong(),
                        errorCode = null,
                        root = JsonObject(),
                    )
                } else {
                    KgApiResult.Success(JsonParser.parseString(body))
                }
            }
        }.getOrElse { e ->
            KgApiResult.Failure(
                status = null,
                errorCode = null,
                root = JsonObject().apply { addProperty("error", e.message ?: "网络错误") },
            )
        }
        result
    }

    suspend fun playlistTagGroups(
        http: OkHttpClient,
    ): KgApiResult<List<PlaylistTagGroup>> =
        when (val r = getKugouSpecialJson(http, playlistTagGroupsUrl())) {
            is KgApiResult.Success -> {
                val groups = parseKugouPlaylistTagGroups(r.value)
                if (groups.isEmpty()) {
                    KgApiResult.Failure(null, null, r.value)
                } else {
                    KgApiResult.Success(groups)
                }
            }
            is KgApiResult.Failure -> r
        }

    suspend fun playlistsByTag(
        http: OkHttpClient,
        tagId: String,
        page: Long = 1,
    ): KgApiResult<List<PlaylistSummary>> =
        when (val r = getKugouSpecialJson(http, playlistsByTagUrl(tagId, page))) {
            is KgApiResult.Success -> KgApiResult.Success(parseKugouSpecialPlaylists(r.value))
            is KgApiResult.Failure -> r
        }

    // ---------------------------------------------------------------- 歌单详情

    /** playlist.rs playlist_info。 */
    fun buildPlaylistInfoRequest(session: KgSession, playlistId: String): KgRequest =
        KgRequest.get("/v3/get_list_info")
            .router("pubsongs.kugou.com")
            .jsonBody(
                jsonObj(
                    "data" to jsonArr(
                        listOf(jsonObj("global_collection_id" to playlistId)),
                    ),
                    "userid" to session.userid,
                    "token" to session.token,
                ),
            )
            .signatureType(SignatureType.Default)

    /** playlist_info 响应：数组取首条（playlist.rs），或 data 数组/对象。 */
    fun parsePlaylistInfo(root: JsonElement): PlaylistSummary {
        val item = when {
            root.isJsonArray -> root.asJsonArray.firstOrNull { it.isJsonObject }
            root.f("data")?.isJsonArray == true ->
                root.f("data")!!.asJsonArray.firstOrNull { it.isJsonObject }
            root.f("data")?.isJsonObject == true -> root.f("data")
            else -> root
        }
        return PlaylistSummary.fromDetail(item ?: JsonObject())
    }

    suspend fun playlistInfo(
        client: KgClient,
        playlistId: String,
    ): KgApiResult<PlaylistSummary> {
        val root = client.send { buildPlaylistInfoRequest(client.session, playlistId) }
        return resultOf(root) { parsePlaylistInfo(it) }
    }

    /** playlist.rs playlist_tracks（begin_idx 起始下标）。 */
    fun buildPlaylistTracksRequest(
        playlistId: String,
        beginIdx: Long,
        pageSize: Long,
    ): KgRequest = KgRequest.get("/pubsongs/v2/get_other_list_file_nofilt")
        .param("area_code", "1")
        .param("begin_idx", beginIdx.toString())
        .param("plat", "1")
        .param("type", "1")
        .param("mode", "1")
        .param("personal_switch", "1")
        .param("extend_fields", "abtags,hot_cmt,popularization")
        .param("pagesize", pageSize.toString())
        .param("global_collection_id", playlistId)
        .signatureType(SignatureType.Default)

    /** music_api_playlist.dart playlistSongPage 解析（保留无 hash 原始顺序）。 */
    fun parsePlaylistTrackPage(root: JsonElement): ContentSongPage {
        val items = pickList(root, listOf("songs", "info", "list"))
        val ordered = items.filter { it.isJsonObject }.map { songFromPlaylist(it) }
        return ContentSongPage(
            songs = ordered.filter { it.hash.isNotEmpty() },
            rawItemCount = items.size,
            allSongs = ordered,
        )
    }

    suspend fun playlistTrackPage(
        client: KgClient,
        playlistId: String,
        page: Long = 1,
        pageSize: Long = 80,
    ): KgApiResult<ContentSongPage> {
        val beginIdx = (maxOf(page, 1) - 1) * pageSize
        val root = client.send {
            buildPlaylistTracksRequest(playlistId, beginIdx, pageSize)
        }
        return resultOf(root) { parsePlaylistTrackPage(it) }
    }

    /** music_api_playlist.dart playlistSongsPageAll：200/页、至多 30 页。 */
    suspend fun playlistTracksAll(
        client: KgClient,
        playlistId: String,
    ): KgApiResult<ContentSongPage> {
        val allSongs = mutableListOf<SongInfo>()
        val playable = mutableListOf<SongInfo>()
        var rawItemCount = 0
        val perPage = 200L
        var page = 1L
        while (page <= 30) {
            when (val r = playlistTrackPage(client, playlistId, page, perPage)) {
                is KgApiResult.Success -> {
                    allSongs += r.value.allSongs
                    playable += r.value.songs
                    rawItemCount += r.value.rawItemCount
                    if (r.value.rawItemCount < perPage) break
                    page++
                }
                is KgApiResult.Failure -> return r
            }
        }
        return KgApiResult.Success(
            ContentSongPage(songs = playable, rawItemCount = rawItemCount, allSongs = allSongs),
        )
    }

    // ---------------------------------------------------------------- 排行榜

    /** rank.rs rank_list（KuPlay 榜单页 withsong=1 带前三预览）。 */
    fun buildRankListRequest(withSong: Long = 1): KgRequest =
        KgRequest.get("/ocean/v6/rank/list")
            .param("plat", "2")
            .param("withsong", withSong.toString())
            .param("parentid", "0")
            .signatureType(SignatureType.Default)

    fun parseRankList(root: JsonElement): List<RankCategory> =
        pickList(root, listOf("info", "list", "ranks")).filter { it.isJsonObject }
            .map { RankCategory.fromJson(it) }
            .filter { it.rankId > 0 }

    suspend fun rankList(
        client: KgClient,
        withSong: Long = 1,
    ): KgApiResult<List<RankCategory>> {
        val root = client.send { buildRankListRequest(withSong) }
        return resultOf(root) { parseRankList(it) }
    }

    /** rank.rs rank_audio（kg-tid 369）。 */
    fun buildRankAudioRequest(
        rankId: Long,
        rankCid: Long = 0,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgRequest = KgRequest.get("/openapi/kmr/v2/rank/audio")
        .jsonBody(
            jsonObj(
                "show_portrait_mv" to 1L,
                "show_type_total" to 1L,
                "filter_original_remarks" to 1L,
                "area_code" to 1L,
                "pagesize" to pageSize,
                "rank_cid" to rankCid,
                "type" to 1L,
                "page" to page,
                "rank_id" to rankId,
            ),
        )
        .customHeader("kg-tid", "369")
        .signatureType(SignatureType.Default)

    /** music_api_rank.dart rankAudio 解析（total 未知保持 0）。 */
    fun parseRankAudio(root: JsonElement): RankSongPage {
        val items = pickList(
            root,
            listOf("songlist", "info", "songs", "list", "items"),
        )
        val songs = items.filter { it.isJsonObject }
            .map { songFromRank(it) }
            .filter { it.hash.isNotEmpty() }
        fun totalOf(el: JsonElement?): Long? {
            val v = el.f("total") ?: return null
            if (!v.isJsonPrimitive) return null
            val p = v.asJsonPrimitive
            return when {
                p.isNumber -> p.asNumber.toString().toLongOrNull()
                p.isString -> p.asString.trim().toLongOrNull()
                else -> null
            }
        }
        val total = if (root.isJsonArray) {
            0L
        } else {
            totalOf(root) ?: totalOf(root.f("data")) ?: 0L
        }
        return RankSongPage(songs = songs, total = total)
    }

    suspend fun rankAudio(
        client: KgClient,
        rankId: Long,
        rankCid: Long = 0,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<RankSongPage> {
        val root = client.send { buildRankAudioRequest(rankId, rankCid, page, pageSize) }
        return resultOf(root) { parseRankAudio(it) }
    }

    /** music_api_rank.dart rankAudioAll：total 优先判停，50/页、至多 30 页。 */
    suspend fun rankAudioAll(
        client: KgClient,
        rankId: Long,
        rankCid: Long = 0,
        pageSize: Long = 50,
    ): KgApiResult<List<SongInfo>> {
        val all = mutableListOf<SongInfo>()
        var page = 1L
        while (page <= 30) {
            when (val r = rankAudio(client, rankId, rankCid, page, pageSize)) {
                is KgApiResult.Success -> {
                    all += r.value.songs
                    if (r.value.songs.isEmpty()) break
                    if (r.value.total > 0) {
                        if (all.size >= r.value.total) break
                    } else if (r.value.songs.size < pageSize) {
                        break
                    }
                    page++
                }
                is KgApiResult.Failure -> return r
            }
        }
        return KgApiResult.Success(all)
    }

    // ---------------------------------------------------------------- 电台 FM

    /** fm.rs fm_signed_body：标准客户端身份（appid 1005 + OfficialAndroid）。 */
    private fun fmSignedBody(
        session: KgSession,
        nowMs: Long,
        body: JsonObject,
    ): JsonObject = body.apply {
        addProperty("appid", KgConfig.OFFICIAL_APP_ID)
        addProperty("clienttime", nowMs)
        addProperty("clientver", KgConfig.OFFICIAL_CLIENT_VER)
        addProperty("key", KgSigner.calcOfficialKey(nowMs))
        addProperty("mid", KgCrypto.calcNewMid(session.dfid))
    }

    /** fm.rs fm_recommend。 */
    fun buildFmRecommendRequest(
        session: KgSession,
        nowMs: Long = System.currentTimeMillis(),
    ): KgRequest = KgRequest.get("/v1/rcmd_list")
        .router("fm.service.kugou.com")
        .jsonBody(
            fmSignedBody(
                session, nowMs,
                jsonObj(
                    "rcmdsongcount" to 1L, "level" to 0L, "area_code" to 1L,
                    "get_tracker" to 1L, "uid" to 0L,
                ),
            ),
        )
        .signatureType(SignatureType.OfficialAndroid)

    fun parseFmStations(root: JsonElement): List<FmStation> =
        pickList(root, listOf("data")).filter { it.isJsonObject }
            .map { FmStation.fromJson(it) }
            .filter { it.id.isNotEmpty() }

    suspend fun fmRecommendedStations(
        client: KgClient,
    ): KgApiResult<List<FmStation>> {
        val root = client.send { buildFmRecommendRequest(client.session) }
        return resultOf(root) { parseFmStations(it) }
    }

    /** fm.rs fm_class。 */
    fun buildFmClassRequest(
        session: KgSession,
        nowMs: Long = System.currentTimeMillis(),
    ): KgRequest = KgRequest.get("/v1/class_fm_song")
        .router("fm.service.kugou.com")
        .jsonBody(
            fmSignedBody(
                session, nowMs,
                jsonObj(
                    "kguid" to session.userid,
                    "platform" to "android",
                    "uid" to session.userid,
                    "get_tracker" to 1L,
                ),
            ),
        )
        .signatureType(SignatureType.OfficialAndroid)

    fun parseFmClassGroups(root: JsonElement): List<FmClassGroup> =
        pickList(root, listOf("class_list", "data")).filter { it.isJsonObject }
            .map { FmClassGroup.fromJson(it) }
            .filter { it.stations.isNotEmpty() }

    suspend fun fmClassGroups(
        client: KgClient,
    ): KgApiResult<List<FmClassGroup>> {
        val root = client.send { buildFmClassRequest(client.session) }
        return resultOf(root) { parseFmClassGroups(it) }
    }

    /** fm.rs fm_songs（Dart 口径 offset=-1、size=20）。 */
    fun buildFmSongsRequest(
        session: KgSession,
        fmIds: String,
        fmType: Long,
        offset: Long = -1,
        size: Long = 20,
        nowMs: Long = System.currentTimeMillis(),
    ): KgRequest {
        val data = fmIds.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { id ->
                jsonObj(
                    "fmid" to id, "fmtype" to fmType, "offset" to offset,
                    "size" to size, "singername" to "",
                )
            }
        return KgRequest.get("/v1/app_song_list_offset")
            .router("fm.service.kugou.com")
            .jsonBody(
                fmSignedBody(
                    session, nowMs,
                    jsonObj(
                        "area_code" to 1L,
                        "data" to jsonArr(data),
                        "get_tracker" to 1L,
                        "uid" to session.userid,
                    ),
                ),
            )
            .signatureType(SignatureType.OfficialAndroid)
    }

    /** music_api_rank.dart fmSongs 解析：页数组展开 songs。 */
    fun parseFmSongs(root: JsonElement): List<SongInfo> =
        pickList(root, listOf("data")).filter { it.isJsonObject }
            .flatMap { page ->
                page.f("songs").objList()
                    .map { songFromFm(it) }
                    .filter { it.hash.isNotEmpty() }
            }

    suspend fun fmSongs(
        client: KgClient,
        station: FmStation,
        offset: Long = -1,
        size: Long = 20,
    ): KgApiResult<List<SongInfo>> {
        val root = client.send {
            buildFmSongsRequest(client.session, station.id, station.type, offset, size)
        }
        return resultOf(root) { parseFmSongs(it) }
    }

    /** fm.rs fm_image。 */
    fun buildFmImageRequest(
        session: KgSession,
        fmIds: String,
        nowMs: Long = System.currentTimeMillis(),
    ): KgRequest {
        val data = fmIds.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            .map { id ->
                jsonObj("fields" to "imgUrl100,imgUrl50", "fmid" to id, "fmtype" to 2L)
            }
        return KgRequest.get("/v1/fm_info")
            .router("fm.service.kugou.com")
            .jsonBody(
                fmSignedBody(
                    session, nowMs,
                    jsonObj("data" to jsonArr(data), "dfid" to session.dfid),
                ),
            )
            .signatureType(SignatureType.OfficialAndroid)
    }

    fun parseFmImages(root: JsonElement): Map<String, FmImage> =
        pickList(root, listOf("data")).filter { it.isJsonObject }
            .map { FmImage.fromJson(it) }
            .filter { it.fmid.isNotEmpty() }
            .associateBy { it.fmid }

    suspend fun fmImages(
        client: KgClient,
        fmIds: List<String>,
    ): KgApiResult<Map<String, FmImage>> {
        val ids = fmIds.filter { it.isNotEmpty() }.toSet().joinToString(",")
        if (ids.isEmpty()) return KgApiResult.Success(emptyMap())
        val root = client.send { buildFmImageRequest(client.session, ids) }
        return resultOf(root) { parseFmImages(it) }
    }

    // ---------------------------------------------------------------- 艺人/专辑

    /** artist.rs artist_detail（kg-tid 36）。 */
    fun buildArtistDetailRequest(id: String): KgRequest =
        KgRequest.get("/kmr/v3/author")
            .router("openapi.kugou.com")
            .jsonBody(jsonObj("author_id" to id))
            .customHeader("kg-tid", "36")
            .signatureType(SignatureType.Default)

    fun parseArtistDetail(root: JsonElement, id: String): ArtistDetail {
        val payload = root.f("data")?.takeIf { it.isJsonObject } ?: root
        return ArtistDetail.fromJson(payload, id)
    }

    suspend fun artistDetail(
        client: KgClient,
        id: String,
    ): KgApiResult<ArtistDetail> {
        val root = client.send { buildArtistDetailRequest(id) }
        return resultOf(root) { parseArtistDetail(it, id) }
    }

    /** artist.rs artist_audios（key 用毫秒、clienttime 用秒，原版口径逐字）。 */
    fun buildArtistAudiosRequest(
        session: KgSession,
        id: String,
        page: Long = 1,
        pageSize: Long = 30,
        sort: String = "hot",
        clientTimeSec: Long = System.currentTimeMillis() / 1000,
        clientTimeMs: Long = System.currentTimeMillis(),
    ): KgRequest = KgRequest.get("/kmr/v1/audio_group/author")
        .baseUrl("https://openapi.kugou.com")
        .router("openapi.kugou.com")
        .jsonBody(
            jsonObj(
                "appid" to KgConfig.APP_ID,
                "clientver" to KgConfig.CLIENT_VER,
                "mid" to KgCrypto.calcNewMid(session.dfid),
                "clienttime" to clientTimeSec,
                "key" to KgSigner.calcLoginKey(clientTimeMs),
                "author_id" to id,
                "pagesize" to pageSize,
                "page" to page,
                "sort" to if (sort == "hot") 1L else 2L,
                "area_code" to "all",
            ),
        )
        .customHeader("kg-tid", "220")
        .signatureType(SignatureType.Default)

    fun parseArtistAudios(root: JsonElement, artistId: String): List<SongInfo> =
        pickList(
            root,
            listOf("data", "songs", "song", "list", "info"),
            firstListFallback = true,
        ).filter { it.isJsonObject }
            .map { songFromArtistAudio(it, artistId) }
            .filter { it.hash.isNotEmpty() }

    suspend fun artistAudios(
        client: KgClient,
        id: String,
        page: Long = 1,
        pageSize: Long = 30,
        sort: String = "hot",
    ): KgApiResult<List<SongInfo>> {
        val root = client.send {
            buildArtistAudiosRequest(client.session, id, page, pageSize, sort)
        }
        return resultOf(root) { parseArtistAudios(it, id) }
    }

    /** artist.rs artist_albums（Dart 口径 sort=new→1，kg-tid 36）。 */
    fun buildArtistAlbumsRequest(
        id: String,
        page: Long = 1,
        pageSize: Long = 20,
        sort: String = "new",
    ): KgRequest = KgRequest.get("/kmr/v1/author/albums")
        .router("openapi.kugou.com")
        .jsonBody(
            jsonObj(
                "author_id" to id,
                "pagesize" to pageSize,
                "page" to page,
                "sort" to if (sort == "hot") 3L else 1L,
                "category" to 1L,
                "area_code" to "all",
            ),
        )
        .customHeader("kg-tid", "36")
        .signatureType(SignatureType.Default)

    fun parseArtistAlbums(root: JsonElement): List<ArtistAlbum> =
        pickList(
            root,
            listOf("data", "albums", "list"),
            firstListFallback = true,
        ).filter { it.isJsonObject }
            .map { ArtistAlbum.fromJson(it) }
            .filter { it.id.isNotEmpty() }

    suspend fun artistAlbums(
        client: KgClient,
        id: String,
        page: Long = 1,
        pageSize: Long = 20,
        sort: String = "new",
    ): KgApiResult<List<ArtistAlbum>> {
        val root = client.send { buildArtistAlbumsRequest(id, page, pageSize, sort) }
        return resultOf(root) { parseArtistAlbums(it) }
    }

    /** album.rs album_detail（kg-tid 255，fields 逐字）。 */
    fun buildAlbumDetailRequest(albumId: String): KgRequest =
        KgRequest.get("/kmr/v2/albums")
            .router("openapi.kugou.com")
            .jsonBody(
                jsonObj(
                    "data" to jsonArr(listOf(jsonObj("album_id" to albumId))),
                    "is_buy" to 0L,
                    "fields" to "album_id,album_name,publish_date,sizable_cover,intro," +
                        "language,is_publish,heat,type,quality,authors,exclusive," +
                        "author_name,trans_param",
                ),
            )
            .customHeader("kg-tid", "255")
            .signatureType(SignatureType.Default)

    /** music_api_artist.dart albumDetail 解析：首个有效条目，无数据 null。 */
    fun parseAlbumDetail(root: JsonElement): ArtistAlbum? =
        pickList(
            root,
            listOf("data", "albums", "list"),
            firstListFallback = true,
        ).filter { it.isJsonObject }
            .map { ArtistAlbum.fromJson(it) }
            .firstOrNull { it.id.isNotEmpty() }

    suspend fun albumDetail(
        client: KgClient,
        albumId: String,
    ): KgApiResult<ArtistAlbum?> {
        if (albumId.isBlank()) return KgApiResult.Success(null)
        val root = client.send { buildAlbumDetailRequest(albumId) }
        return resultOf(root) { parseAlbumDetail(it) }
    }

    /** album.rs album_songs（kg-tid 255）。 */
    fun buildAlbumSongsRequest(
        albumId: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgRequest = KgRequest.get("/v1/album_audio/lite")
        .router("openapi.kugou.com")
        .jsonBody(
            jsonObj(
                "album_id" to albumId,
                "is_buy" to 0L,
                "page" to page,
                "pagesize" to pageSize,
            ),
        )
        .customHeader("kg-tid", "255")
        .signatureType(SignatureType.Default)

    /** music_api_artist.dart albumSongPage 解析（保留原始顺序全量）。 */
    fun parseAlbumSongPage(root: JsonElement): ContentSongPage {
        val items = pickList(
            root,
            listOf("songs", "data", "info"),
            firstListFallback = true,
        )
        val ordered = items.filter { it.isJsonObject }.map { songFromAlbum(it) }
        return ContentSongPage(
            songs = ordered.filter { it.hash.isNotEmpty() },
            rawItemCount = items.size,
            allSongs = ordered,
        )
    }

    suspend fun albumSongPage(
        client: KgClient,
        albumId: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<ContentSongPage> {
        val root = client.send { buildAlbumSongsRequest(albumId, page, pageSize) }
        return resultOf(root) { parseAlbumSongPage(it) }
    }

    /** music_api_artist.dart albumSongsPageAll：单页上限 50、至多 30 页。 */
    suspend fun albumSongsAll(
        client: KgClient,
        albumId: String,
        pageSize: Long = 50,
    ): KgApiResult<ContentSongPage> {
        val limit = pageSize.coerceIn(1, 50)
        val allSongs = mutableListOf<SongInfo>()
        val playable = mutableListOf<SongInfo>()
        var rawItemCount = 0
        var page = 1L
        while (page <= 30) {
            when (val r = albumSongPage(client, albumId, page, limit)) {
                is KgApiResult.Success -> {
                    allSongs += r.value.allSongs
                    playable += r.value.songs
                    rawItemCount += r.value.rawItemCount
                    if (r.value.rawItemCount < limit) break
                    page++
                }
                is KgApiResult.Failure -> return r
            }
        }
        return KgApiResult.Success(
            ContentSongPage(songs = playable, rawItemCount = rawItemCount, allSongs = allSongs),
        )
    }

    // ---------------------------------------------------------------- 搜索

    /** search.rs search_raw：song 走 v3，其余类型走 v1。 */
    fun buildSearchRawRequest(
        keyword: String,
        page: Long = 1,
        pageSize: Long = 30,
        searchType: String = "song",
    ): KgRequest {
        val prefix = if (searchType == "song") "v3" else "v1"
        return KgRequest.get("/$prefix/search/$searchType")
            .param("keyword", keyword)
            .param("page", page.toString())
            .param("pagesize", pageSize.toString())
            .param("platform", "AndroidFilter")
            .param("iscorrection", "1")
            .router("complexsearch.kugou.com")
            .signatureType(SignatureType.Default)
    }

    /** music_api_search.dart searchSongs 解析（只过滤无 hash，不预过滤死链）。 */
    fun parseSearchSongs(root: JsonElement): List<SongInfo> =
        pickList(root, listOf("songs", "song", "lists")).filter { it.isJsonObject }
            .map { songFromSearch(it) }
            .filter { it.hash.isNotEmpty() }

    suspend fun searchSongs(
        client: KgClient,
        keyword: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<List<SongInfo>> {
        val root = client.send { buildSearchRawRequest(keyword, page, pageSize, "song") }
        return resultOf(root) { parseSearchSongs(it) }
    }

    /** music_api_search.dart searchArtists：歌曲提取去重 + 头像并行补全（上限 10）。 */
    suspend fun searchArtists(
        client: KgClient,
        keyword: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<List<SearchArtistResult>> {
        val songs = when (val r = searchSongs(client, keyword, page, pageSize)) {
            is KgApiResult.Success -> r.value
            is KgApiResult.Failure -> return r
        }
        val artists = extractSearchArtists(songs).toMutableList()
        val needAvatar = artists
            .filter { it.id.isNotEmpty() && it.avatarUrl.isNullOrEmpty() }
            .take(10)
        if (needAvatar.isNotEmpty()) {
            val details = coroutineScope {
                needAvatar.map { artist ->
                    async {
                        runCatching {
                            (artistDetail(client, artist.id) as? KgApiResult.Success)?.value
                        }.getOrNull()
                    }
                }.awaitAll()
            }
            needAvatar.forEachIndexed { i, artist ->
                val avatar = details[i]?.avatarUrl
                if (!avatar.isNullOrEmpty()) {
                    val idx = artists.indexOf(artist)
                    if (idx >= 0) artists[idx] = artist.copy(avatarUrl = avatar)
                }
            }
        }
        return KgApiResult.Success(artists)
    }

    /** music_api_search.dart searchAlbums 解析。 */
    fun parseSearchAlbums(root: JsonElement): List<SearchAlbumResult> {
        val albumNested = root.f("album")?.f("info")
        val items = if (albumNested != null && albumNested.isJsonArray) {
            albumNested.asJsonArray.toList()
        } else {
            pickList(root, listOf("info", "album", "albums", "list", "lists", "items"))
        }
        return items.filter { it.isJsonObject }
            .map { SearchAlbumResult.fromJson(it) }
            .filter { it.albumId.isNotEmpty() }
    }

    suspend fun searchAlbums(
        client: KgClient,
        keyword: String,
        page: Long = 1,
        pageSize: Long = 30,
    ): KgApiResult<List<SearchAlbumResult>> {
        val root = client.send { buildSearchRawRequest(keyword, page, pageSize, "album") }
        return resultOf(root) { parseSearchAlbums(it) }
    }

    /** music_api_search.dart searchPlaylists 解析（type=special，pagesize 30）。 */
    fun parseSearchPlaylists(root: JsonElement): List<PlaylistSummary> =
        pickList(root, listOf("info", "list", "lists", "items"))
            .filter { it.isJsonObject }
            .map { PlaylistSummary.fromSearch(it) }
            .filter { it.id.isNotEmpty() }

    suspend fun searchPlaylists(
        client: KgClient,
        keyword: String,
        page: Long = 1,
    ): KgApiResult<List<PlaylistSummary>> {
        val root = client.send { buildSearchRawRequest(keyword, page, 30, "special") }
        return resultOf(root) { parseSearchPlaylists(it) }
    }

    /** search.rs search_hot。 */
    fun buildSearchHotRequest(): KgRequest =
        KgRequest.get("/api/v3/search/hot_tab")
            .param("navid", "1")
            .param("plat", "2")
            .router("msearch.kugou.com")
            .signatureType(SignatureType.Default)

    fun parseSearchHot(root: JsonElement): List<SearchHotCategory> =
        pickList(root, listOf("list")).filter { it.isJsonObject }
            .map { SearchHotCategory.fromJson(it) }

    suspend fun searchHotKeywords(
        client: KgClient,
    ): KgApiResult<List<SearchHotCategory>> {
        val root = client.send { buildSearchHotRequest() }
        return resultOf(root) { parseSearchHot(it) }
    }

    /** search.rs search_suggest（engine 口径 Album/Correct/MV=0、Music=10）。 */
    fun buildSearchSuggestRequest(keyword: String): KgRequest =
        KgRequest.get("/v2/getSearchTip")
            .param("keyword", keyword)
            .param("AlbumTipCount", "0")
            .param("CorrectTipCount", "0")
            .param("MVTipCount", "0")
            .param("MusicTipCount", "10")
            .param("radiotip", "1")
            .router("searchtip.kugou.com")
            .signatureType(SignatureType.Default)

    /** music_api_search.dart searchSuggest 解析：分组数组/data 数组/平铺 music 三形态。 */
    fun parseSearchSuggest(root: JsonElement): List<String> {
        val groups: List<JsonElement> = when {
            root.isJsonArray -> root.asJsonArray.toList()
            root.f("data")?.isJsonArray == true -> root.f("data")!!.asJsonArray.toList()
            else -> {
                return root.f("music").objList()
                    .mapNotNull { item ->
                        item.f("keyword")?.takeIf { it.isJsonPrimitive }
                            ?.asJsonPrimitive?.takeIf { it.isString }?.asString
                            ?.trim()?.ifEmpty { null }
                    }
            }
        }
        if (groups.isEmpty()) return emptyList()
        fun readGroup(group: JsonElement): List<String> =
            group.f("RecordDatas").objList().mapNotNull { item ->
                item.f("HintInfo")?.takeIf { it.isJsonPrimitive }
                    ?.asJsonPrimitive?.takeIf { it.isString }?.asString
                    ?.trim()?.ifEmpty { null }
            }
        val primary = readGroup(groups.first())
        val source = primary.ifEmpty { groups.drop(1).flatMap { readGroup(it) } }
        return source.distinct()
    }

    suspend fun searchSuggest(
        client: KgClient,
        keyword: String,
    ): KgApiResult<List<String>> {
        val root = client.send { buildSearchSuggestRequest(keyword) }
        return resultOf(root) { parseSearchSuggest(it) }
    }
}
