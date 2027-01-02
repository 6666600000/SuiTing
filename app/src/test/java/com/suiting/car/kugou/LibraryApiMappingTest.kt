// 批4 协议映射单测：模拟原版响应喂解析器 + 请求构造对拍。
// 规格：user.rs / playlist.rs / login.rs、user_vip.dart / cloud_drive.dart /
// playlist.dart 分类判定、music_api_playlist.dart 分组与展示排序、
// audio_effect_presets.dart EQ 预设重采样。
package com.suiting.car.kugou

import com.google.gson.JsonParser
import com.suiting.car.kugou.api.AuthApi
import com.suiting.car.kugou.api.LibraryApi
import com.suiting.car.player.EqPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryApiMappingTest {

    private fun json(s: String) = JsonParser.parseString(s)

    private fun bodyOf(prepared: KgTransport.Prepared) =
        JsonParser.parseString(String(prepared.bodyBytes!!, Charsets.UTF_8)).asJsonObject

    private fun session(): KgSession {
        val s = KgSession(userid = "1001", token = "TOK", dfid = "DFID123")
        s.normalize()
        return s
    }

    // ===== 账号 / VIP =====

    @Test
    fun userDetailRequestAndParse() {
        val req = LibraryApi.buildUserDetailRequest(session(), clientTime = 1700000000L)
        val prepared = KgTransport.prepare(session(), req, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/v3/get_my_info?"))
        assertEquals("usercenter.kugou.com", prepared.headers["x-router"])
        assertEquals("1", prepared.mergedParams["plat"])
        val body = bodyOf(prepared)
        assertEquals(1700000000L, body.get("visit_time").asLong)
        assertEquals(1, body.get("usertype").asInt)
        assertEquals(1001L, body.get("userid").asLong)
        assertTrue(body.get("p").asString.isNotEmpty())

        val profile = LibraryApi.parseUserDetail(
            json("""{"status":1,"data":{"nickname":"小明","pic":"https://x/{size}.jpg"}}"""),
        )
        assertEquals("小明", profile.nickname)
        assertNotNull(profile.avatarUrl)
        assertEquals(
            "随听用户",
            LibraryApi.parseUserDetail(json("""{"status":1,"data":{}}""")).nickname,
        )
        // 头像别名/嵌套容错（实机 pic 不在 data 顶层时）
        assertEquals(
            "https://x/a.jpg",
            LibraryApi.parseUserDetail(
                json("""{"status":1,"data":{"nickname":"n","headpic":"https://x/a.jpg"}}"""),
            ).avatarUrl,
        )
        assertEquals(
            "https://x/b.jpg",
            LibraryApi.parseUserDetail(
                json("""{"status":1,"data":{"info":{"nickname":"n","pic":"https://x/b.jpg"}}}"""),
            ).avatarUrl,
        )
        assertEquals(
            null,
            LibraryApi.parseUserDetail(
                json("""{"status":1,"data":{"nickname":"n"}}"""),
            ).avatarUrl,
        )
    }

    @Test
    fun userVipParseLabels() {
        val prepared = KgTransport.prepare(
            session(), LibraryApi.buildUserVipRequest(), nowSecs = 1700000000L,
        )
        assertTrue(prepared.url.startsWith("https://kugouvip.kugou.com/v1/get_union_vip?"))
        assertEquals("concept", prepared.mergedParams["busi_type"])

        val svip = LibraryApi.parseUserVip(
            json(
                """{"status":1,"data":{"is_vip":1,"busi_vip":[
                   {"is_vip":1,"product_type":"svip","vip_end_time":"2027-01-31 00:00:00"}]}}""",
            ),
        )
        assertTrue(svip.hasVip)
        assertEquals("概念版VIP · 至 2027-01-31", svip.displayLabel)
        assertEquals("概念版VIP", svip.badgeLabel)
        assertEquals("2027-01-31", svip.expiryDate)

        val tvip = LibraryApi.parseUserVip(
            json(
                """{"data":{"busi_vip":[{"is_vip":1,"product_type":"tvip"}]}}""",
            ),
        )
        assertEquals("畅听VIP", tvip.displayLabel)
        assertEquals(
            "普通账号",
            LibraryApi.parseUserVip(json("""{"data":{"is_vip":0}}""")).displayLabel,
        )
    }

    // ===== 我的歌单 =====

    @Test
    fun userPlaylistRequestParseGroupingAndOrder() {
        val prepared = KgTransport.prepare(
            session(),
            LibraryApi.buildUserPlaylistRequest(session(), page = 2, pageSize = 100),
            nowSecs = 1700000000L,
        )
        assertTrue(prepared.url.contains("/v7/get_all_list?"))
        assertEquals("cloudlist.service.kugou.com", prepared.headers["x-router"])
        val body = bodyOf(prepared)
        assertEquals(979, body.get("total_ver").asInt)
        assertEquals(2, body.get("type").asInt)
        assertEquals(2, body.get("page").asInt)
        assertEquals(100, body.get("pagesize").asInt)
        assertEquals("1001", body.get("userid").asString)

        val (items, total) = LibraryApi.parseUserPlaylistPage(
            json(
                """{"status":1,"data":{"userid":"1001","list_count":6,"info":[
                  {"listid":11,"name":"我喜欢","is_def":2,"count":3,
                   "list_create_gid":"gid-liked","list_create_userid":"1001"},
                  {"listid":12,"name":"默认收藏","is_def":1,"count":0,
                   "list_create_gid":"gid-def","list_create_userid":"1001"},
                  {"listid":13,"name":"自建A","is_def":0,"count":5,"type":0,
                   "list_create_gid":"gid-a","list_create_userid":"1001"},
                  {"listid":14,"name":"收藏歌单B","is_def":0,"count":8,"type":1,
                   "list_create_gid":"gid-b","list_create_userid":"2002"},
                  {"listid":15,"name":"收藏专辑C","is_def":0,"count":9,"type":1,
                   "musiclib_id":777,"list_create_gid":"",
                   "list_create_userid":"3003"},
                  {"listid":16,"name":"音乐库歌单D","is_def":0,"count":4,"type":1,
                   "musiclib_id":888,"list_create_gid":"gid-d",
                   "list_create_userid":"2002"}
                ]}}""",
            ),
        )
        assertEquals(6L, total)
        assertEquals(6, items.size)
        assertTrue(items[0].isLikedPlaylist)
        assertTrue(items[1].isSystemDefaultCollect)
        assertTrue(items[4].isCollectedAlbum)
        assertEquals("777", items[4].albumId)
        // 音乐库歌单同时带 gid 不是专辑
        assertFalse(items[5].isCollectedAlbum)

        val groups = LibraryGroups.from(items)
        assertEquals("我喜欢", groups.liked?.title)
        assertEquals(listOf("自建A"), groups.created.map { it.title })
        assertEquals(
            listOf("收藏歌单B", "音乐库歌单D"),
            groups.collectedPlaylists.map { it.title },
        )
        assertEquals(listOf("收藏专辑C"), groups.collectedAlbums.map { it.title })

        // 展示排序：前两条不动，第 3 条起反转
        val ordered = orderUserPlaylistsForDisplay(items)
        assertEquals(
            listOf("我喜欢", "默认收藏", "音乐库歌单D", "收藏专辑C", "收藏歌单B", "自建A"),
            ordered.map { it.title },
        )
    }

    // ===== 云盘 =====

    @Test
    fun cloudRequestParseAndDecode() {
        val built = LibraryApi.buildUserCloudRequest(
            session(), page = 1, pageSize = 100,
            clientTime = 1700000000L, aesKey = "0123456789abcdef",
        )
        val prepared = KgTransport.prepare(session(), built.request, nowSecs = 1700000000L)
        assertTrue(prepared.url.startsWith("https://mcloudservice.kugou.com/v1/get_list?"))
        assertNotNull(prepared.mergedParams["p"])
        assertEquals(
            KgSigner.calcLoginKey(1700000000L),
            prepared.mergedParams["key"],
        )
        assertNotNull(prepared.bodyBytes)

        val result = LibraryApi.parseCloudDrive(
            json(
                """{"status":1,"data":{"list_count":2,"used_size":1048576,
                  "availble_size":2097152,"max_size":1073741824,"list":[
                  {"hash":"ABC123","name":"歌手甲 - 夜航.flac","ext":"flac",
                   "author_name":"歌手甲","timelen":200000,"size":12345,
                   "album_audio_id":555,
                   "album_info":{"album_id":66,"album_name":"专辑甲"}},
                  {"hash":"","name":"无hash.mp3"}
                ]}}""",
            ),
        )
        assertEquals(2L, result.info.totalCount)
        assertEquals(1048576L, result.info.usedBytes)
        assertEquals(2097152L, result.info.availableBytes)
        assertEquals(1, result.songs.size)
        val song = result.songs[0].song
        assertTrue(song.isCloudDrive)
        assertEquals("夜航", song.name)
        assertEquals("歌手甲", song.singer)
        assertEquals(200L, song.duration)

        assertEquals("a", stripCloudFileExtension("a.mp3", null))
        assertEquals("a.b", stripCloudFileExtension("a.b.flac", "flac"))
        assertEquals("a.txt", stripCloudFileExtension("a.txt", null))

        // __raw_base64__ 响应 AES 解密
        val plain = """{"status":1,"data":{"list_count":0,"list":[]}}"""
        val enc = KgCrypto.playlistAesEncrypt(plain, "0123456789abcdef")
        val decoded = LibraryApi.decodeCloudResponse(
            json("""{"__raw_base64__":"${enc.cipherText}"}"""),
            "0123456789abcdef",
        )
        assertEquals(0, LibraryApi.parseCloudDrive(decoded).songs.size)
    }

    @Test
    fun cloudUrlRequest() {
        val song = SongInfo(
            hash = "ABCDEF", name = "夜航", albumAudioId = "555",
            isCloudDrive = true,
        )
        val prepared = KgTransport.prepare(
            session(), LibraryApi.buildCloudUrlRequest(song), nowSecs = 1700000000L,
        )
        assertTrue(prepared.url.contains("/bsstrackercdngz/v2/query_musicclound_url?"))
        assertEquals("abcdef", prepared.mergedParams["hash"])
        assertEquals("20026", prepared.mergedParams["pid"])
        assertEquals("musicclound", prepared.mergedParams["bucket"])
        assertEquals(
            KgSigner.calcCloudKey("abcdef", 20026L),
            prepared.mergedParams["key"],
        )
        val data = LibraryApi.parseCloudUrl(
            json("""{"status":1,"data":{"url":"https://cdn/x.mp3","hash":"abcdef"}}"""),
            "abcdef",
        )
        assertEquals(listOf("https://cdn/x.mp3"), data.urls)
    }

    // ===== 关注歌手 =====

    @Test
    fun userFollowRequestAndParse() {
        val prepared = KgTransport.prepare(
            session(),
            LibraryApi.buildUserFollowRequest(session(), clientTime = 1700000000L),
            nowSecs = 1700000000L,
        )
        assertTrue(prepared.url.contains("/v4/follow_list?"))
        assertEquals("relationuser.kugou.com", prepared.headers["x-router"])
        val body = bodyOf(prepared)
        assertEquals(2, body.get("merge").asInt)
        assertEquals("k_pic,jumptype,singerid,score", body.get("ext_params").asString)

        val follows = LibraryApi.parseUserFollow(
            json(
                """{"status":1,"data":{"list":[
                  {"singerid":101,"singername":"歌手甲","k_pic":"https://x/a.jpg"},
                  {"singerid":102,"singername":"歌手乙"}
                ]}}""",
            ),
        )
        assertEquals(2, follows.size)
        assertEquals("101", follows[0].id)
        assertEquals("歌手甲", follows[0].name)
    }

    // ===== 歌单写操作 =====

    @Test
    fun collectCreateAddRemoveRequests() {
        val collect = bodyOf(
            KgTransport.prepare(
                session(),
                LibraryApi.buildCollectPlaylistRequest(
                    session(), "目标歌单", "gid-target", clientTime = 1700000000L,
                ),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals(1, collect.get("type").asInt)
        assertEquals(1, collect.get("source").asInt)
        assertEquals("gid-target", collect.get("list_create_gid").asString)
        assertEquals("1001", collect.get("list_create_userid").asString)

        val album = bodyOf(
            KgTransport.prepare(
                session(),
                LibraryApi.buildCollectAlbumRequest(
                    session(), "目标专辑", "777", singerId = "3003",
                    clientTime = 1700000000L,
                ),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals(1, album.get("type").asInt)
        assertEquals(2, album.get("source").asInt)
        assertEquals("777", album.get("list_create_listid").asString)
        // 收藏专辑 list_create_userid 必须是歌手 id（传自己上游 30252）
        assertEquals("3003", album.get("list_create_userid").asString)

        val create = bodyOf(
            KgTransport.prepare(
                session(),
                LibraryApi.buildCreatePlaylistRequest(
                    session(), "新歌单", isPrivate = true, clientTime = 1700000000L,
                ),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals(0, create.get("type").asInt)
        assertEquals(1, create.get("is_pri").asInt)

        val add = bodyOf(
            KgTransport.prepare(
                session(),
                LibraryApi.buildAddTracksRequest(
                    session(), "11",
                    listOf(
                        SongInfo(hash = "h1", name = "歌一", albumId = "66",
                            albumAudioId = "555"),
                    ),
                    clientTime = 1700000000L,
                ),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals("11", add.get("listid").asString)
        assertEquals("false;null", add.get("scene").asString)
        val first = add.getAsJsonArray("data")[0].asJsonObject
        assertEquals("h1", first.get("hash").asString)
        assertEquals(66L, first.get("album_id").asLong)
        assertEquals(555L, first.get("mixsongid").asLong)

        val remove = bodyOf(
            KgTransport.prepare(
                session(),
                LibraryApi.buildRemoveTracksRequest(session(), "11", listOf(9001L)),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals(
            9001L,
            remove.getAsJsonArray("data")[0].asJsonObject.get("fileid").asLong,
        )
    }

    @Test
    fun deletePlaylistRequestAndOpFailure() {
        val built = LibraryApi.buildDeletePlaylistRequest(
            session(), "13", clientTime = 1700000000L, aesKey = "0123456789abcdef",
        )
        val prepared = KgTransport.prepare(session(), built.request, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/v2/delete_list?"))
        assertEquals("cloudlist.service.kugou.com", prepared.headers["x-router"])
        assertNotNull(prepared.mergedParams["p"])

        val enc = KgCrypto.playlistAesEncrypt(
            """{"status":1,"error_code":0}""", "0123456789abcdef",
        )
        val decoded = LibraryApi.decodeDeleteResponse(
            json("""{"data":"${enc.cipherText}"}"""), "0123456789abcdef",
        )
        assertNull(LibraryApi.opFailureOf(decoded))
        assertNotNull(
            LibraryApi.opFailureOf(json("""{"status":0,"error_code":30252}""")),
        )
        assertNull(LibraryApi.opFailureOf(json("""{"status":200}""")))
    }

    // ===== 短信登录 =====

    @Test
    fun smsLoginRequestsAndProcess() {
        val sms = bodyOf(
            KgTransport.prepare(
                session(), AuthApi.buildSendSmsRequest("13800000001"),
                nowSecs = 1700000000L,
            ),
        )
        assertEquals(5, sms.get("businessid").asInt)
        assertEquals(3, sms.get("plat").asInt)
        assertEquals("13800000001", sms.get("mobile").asString)

        val built = AuthApi.buildMobileLoginRequest(
            session(), "13800000001", "123456",
            userid = "2002", dateMs = 1700000000000L,
        )
        val login = bodyOf(
            KgTransport.prepare(session(), built.request, nowSecs = 1700000000L),
        )
        // 手机号脱敏：前2 + ***** + 第11位
        assertEquals("13*****1", login.get("mobile").asString)
        assertEquals("5f0b7c4", login.get("gitversion").asString)
        assertEquals("2002", login.get("userid").asString)
        assertTrue(login.get("pk").asString.isNotEmpty())
        assertTrue(login.get("params").asString.isNotEmpty())

        // secu_params 解密成功
        val key = "0123456789abcdef"
        val secu = KgCrypto.aesEncrypt(
            """{"token":"TOK2","userid":2002,"nickname":"小明"}""", key,
        ).cipherText
        val success = AuthApi.processMobileLoginResponse(
            json("""{"status":1,"error_code":0,"secu_params":"$secu"}"""), key,
        )
        assertTrue(success is AuthApi.MobileLoginResult.Success)
        success as AuthApi.MobileLoginResult.Success
        assertEquals("2002", success.userId)
        assertEquals("小明", success.nickname)

        // 多账号 34175
        val multi = AuthApi.processMobileLoginResponse(
            json(
                """{"status":0,"error_code":34175,"data":{"info_list":[
                  {"userid":2002,"nickname":"账号甲"},
                  {"userid":2003,"nickname":"账号乙"}]}}""",
            ),
            key,
        )
        assertTrue(multi is AuthApi.MobileLoginResult.AccountSelection)
        assertEquals(
            2,
            (multi as AuthApi.MobileLoginResult.AccountSelection).accounts.size,
        )

        // 成功信封缺凭证降级失败
        val missing = AuthApi.processMobileLoginResponse(
            json("""{"status":1,"error_code":0,"data":{}}"""), key,
        )
        assertTrue(missing is AuthApi.MobileLoginResult.Failure)
    }

    // ===== EQ 预设 =====

    @Test
    fun eqPresetsResample() {
        assertEquals(16, EqPresets.PRESETS.size)
        assertTrue(EqPresets.PRESETS.all { it.levels.size == 10 })
        assertTrue(
            EqPresets.PRESETS.all { preset ->
                preset.levels.all { it in -1200..1200 }
            },
        )
        // 锚点频点原值
        val flat = EqPresets.byName("平直")!!.levels
        assertEquals(List(5) { 0 }, EqPresets.uiLevels(flat))
        val bass = EqPresets.byName("低音")!!.levels
        val ui = EqPresets.uiLevels(bass)
        assertEquals(5, ui.size)
        assertTrue(ui.first() > ui.last())
        // 五段写回十段且钳制
        val back = EqPresets.fromUiLevels(listOf(1200, 0, 0, 0, -1200))
        assertEquals(10, back.size)
        assertEquals(1200, back.first())
        assertEquals(-1200, back.last())
        assertTrue(back.all { it in -1200..1200 })
    }
}
