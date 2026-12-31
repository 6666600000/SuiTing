// 批2 协议映射单测：模拟原版响应喂解析器 + 请求参数对拍 prepare 注入。
// 规格：song.rs get_play_url/normalize_quality、search.rs search_raw、
// lyric.rs search_lyric/get_lyric、login.rs refresh_token、engine.rs
// LoginAuthUpdate/is_session_invalid_response、song.dart AudioQuality。
package com.suiting.car.kugou

import com.google.gson.JsonParser
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.SongApi
import com.suiting.car.kugou.api.TokenRefresh
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongApiMappingTest {

    private fun json(s: String) = JsonParser.parseString(s)

    private val song = SongInfo(
        hash = "ABCDEF0123",
        name = "测试歌",
        singer = "测试歌手",
        albumId = "123",
        albumName = "测试专辑",
        duration = 240,
        image = "https://img/{size}/a.jpg",
        albumAudioId = "456",
    )

    // ===== 音质档位 =====

    @Test
    fun qualityTiersAndFallback() {
        assertEquals("128", AudioQuality.Standard.apiValue)
        assertEquals("320", AudioQuality.High.apiValue)
        assertEquals("flac", AudioQuality.Lossless.apiValue)
        assertEquals(AudioQuality.High, AudioQuality.Lossless.nextLower())
        assertEquals(AudioQuality.Standard, AudioQuality.High.nextLower())
        assertNull(AudioQuality.Standard.nextLower())
        assertEquals(AudioQuality.Standard, AudioQuality.fromApiValue("unknown"))
        // song.rs normalize_quality
        assertEquals("magic_piano", SongApi.normalizeQuality("piano"))
        assertEquals("128", SongApi.normalizeQuality(null))
        assertEquals("128", SongApi.normalizeQuality(""))
        assertEquals("flac", SongApi.normalizeQuality("flac"))
    }

    // ===== /v5/url 请求参数对拍（song.rs 逐字）=====

    @Test
    fun playUrlRequestParamsMatchOriginal() {
        val session = KgSession(userid = "1001", token = "TOK", dfid = "DFID123")
        session.normalize()
        val req = SongApi.buildPlayUrlRequest(song, AudioQuality.High, session.dfid)
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        val p = prepared.mergedParams
        assertEquals("123", p["album_id"])
        assertEquals("1", p["area_code"])
        assertEquals("abcdef0123", p["hash"]) // 小写
        assertEquals("is_fromtrack", p["ssa_flag"])
        assertEquals("11430", p["version"])
        assertEquals("967177915", p["page_id"])
        assertEquals("320", p["quality"])
        assertEquals("456", p["album_audio_id"])
        assertEquals("play", p["behavior"])
        assertEquals("411", p["pid"])
        assertEquals("26", p["cmd"])
        assertEquals("3001", p["pidversion"])
        assertEquals("0", p["IsFreePart"])
        assertEquals("356753938,823673182,967485191", p["ppage_id"])
        assertEquals("1", p["cdnBackup"])
        assertEquals("", p["module"])
        assertEquals("11430", p["clientver"]) // 显式 clientver 不被默认覆盖
        assertEquals("DFID123", p["dfid"])
        assertEquals("trackercdn.kugou.com", prepared.headers["x-router"])
        assertTrue(prepared.url.contains("/v5/url?"))
        assertNotNull(p["key"]) // V5 key 注入
        assertNotNull(p["signature"])
    }

    @Test
    fun playUrlRequestGuards() {
        val session = KgSession()
        session.normalize()
        // dfid 占位 -> 随机 24 位 specific_dfid
        val req = SongApi.buildPlayUrlRequest(song, AudioQuality.Standard, "-")
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        assertEquals(24, prepared.mergedParams["dfid"]!!.length)
        // album_audio_id 非数字 -> "0"（music_api_song.dart 守卫）
        val bad = song.copy(albumAudioId = "hashlike", albumId = "")
        val req2 = SongApi.buildPlayUrlRequest(bad, AudioQuality.Lossless, "DFID")
        val p2 = KgTransport.prepare(session, req2, nowSecs = 1700000000L).mergedParams
        assertEquals("0", p2["album_audio_id"])
        assertEquals("0", p2["album_id"])
        assertEquals("flac", p2["quality"])
    }

    @Test
    fun playUrlParseSuccessAndVipAndError() {
        val ok = SongApi.parsePlayUrl(
            json("""{"status":1,"error_code":0,"data":{"url":["https://cdn/a.mp3"],"hash":"abc","priv_status":0}}"""),
        )
        assertTrue(ok is KgApiResult.Success)
        assertEquals("https://cdn/a.mp3", (ok as KgApiResult.Success).value.urls.first())

        val vip = SongApi.parsePlayUrl(
            json("""{"status":1,"data":{"url":[],"priv_status":1}}"""),
        )
        assertTrue(vip is KgApiResult.Failure)
        // priv_status 经 PlayUrlData 判定（引擎文案路径）
        assertTrue(PlayUrlData.fromJson(json("""{"url":[],"priv_status":1}""")).requiresVip)
        assertTrue(PlayUrlData.fromJson(json("""{"url":[],"priv_status":10}""")).requiresAlbumPurchase)

        val err = SongApi.parsePlayUrl(json("""{"status":0,"errcode":20028}"""))
        assertTrue(err is KgApiResult.Failure)
        assertEquals(20028L, (err as KgApiResult.Failure).errorCode)
    }

    // ===== 搜索 =====

    @Test
    fun searchRequestAndParse() {
        val session = KgSession()
        session.normalize()
        val prepared = KgTransport.prepare(
            session, SongApi.buildSearchRequest("周杰伦", 2, 30), nowSecs = 1700000000L,
        )
        val p = prepared.mergedParams
        assertEquals("周杰伦", p["keyword"])
        assertEquals("2", p["page"])
        assertEquals("30", p["pagesize"])
        assertEquals("AndroidFilter", p["platform"])
        assertEquals("1", p["iscorrection"])
        assertEquals("complexsearch.kugou.com", prepared.headers["x-router"])
        assertTrue(prepared.url.contains("/v3/search/song?"))

        val parsed = SongApi.parseSearch(
            json(
                """{"status":1,"data":{"total":1,"lists":[{"FileHash":"H1","FileName":"歌",""" +
                    """"SingerName":"歌手","AlbumID":9,"AlbumName":"专辑","Duration":200,""" +
                    """"Image":"https://img/{size}/x.jpg","MixSongID":777}]}}""",
            ),
        )
        assertTrue(parsed is KgApiResult.Success)
        val first = (parsed as KgApiResult.Success).value.songs.first()
        assertEquals("H1", first.hash)
        assertEquals("777", first.albumAudioId)
        assertEquals("https://img/400/x.jpg", first.cover())

        val failed = SongApi.parseSearch(json("""{"status":0,"error_code":500}"""))
        assertTrue(failed is KgApiResult.Failure)
    }

    // ===== 歌词候选/解码 =====

    @Test
    fun lyricCandidateAliasesAndContainers() {
        val direct = SongApi.findLyricCandidate(
            json("""{"candidates":[{"id":11,"accesskey":"KEY"}]}"""),
        )
        assertEquals("11", direct?.id)
        assertEquals("KEY", direct?.accessKey)

        val nested = SongApi.findLyricCandidate(
            json("""{"data":{"list":[{"lyrics_id":"22","access_key":"K2"}]}}"""),
        )
        assertEquals("22", nested?.id)
        assertEquals("K2", nested?.accessKey)

        assertNull(SongApi.findLyricCandidate(json("""{"candidates":[]}""")))
        assertNull(SongApi.findLyricCandidate(json("""{"id":1}"""))) // 缺 accesskey
    }

    @Test
    fun lyricDecodeBranches() {
        val lrc = "[00:01.00]第一行"
        val b64 = Base64.getEncoder().encodeToString(lrc.toByteArray(Charsets.UTF_8))
        // fmt=lrc -> base64 utf8
        assertEquals(
            lrc,
            SongApi.decodeLyricResponse(json("""{"content":"$b64","contenttype":0}"""), "lrc"),
        )
        // contenttype!=0 即使 fmt=krc 也走 base64
        assertEquals(
            lrc,
            SongApi.decodeLyricResponse(json("""{"content":"$b64","contenttype":1}"""), "krc"),
        )
        // 空 content -> null
        assertNull(SongApi.decodeLyricResponse(json("""{"content":"","contenttype":0}"""), "krc"))
        assertNull(SongApi.decodeLyricResponse(json("""{"status":0}"""), "krc"))
    }

    @Test
    fun lyricRequestParams() {
        val session = KgSession()
        session.normalize()
        val search = KgTransport.prepare(
            session, SongApi.buildLyricSearchRequest("HASH", "456", null), nowSecs = 1700000000L,
        )
        assertEquals("456", search.mergedParams["album_audio_id"])
        assertEquals("0", search.mergedParams["duration"])
        assertEquals("HASH", search.mergedParams["hash"])
        assertEquals("1", search.mergedParams["lrctxt"])
        assertEquals("no", search.mergedParams["man"])
        assertTrue(search.url.startsWith("https://lyrics.kugou.com/v1/search?"))

        val download = KgTransport.prepare(
            session, SongApi.buildLyricDownloadRequest("11", "KEY", "krc"), nowSecs = 1700000000L,
        )
        assertEquals("1", download.mergedParams["ver"])
        assertEquals("android", download.mergedParams["client"])
        assertEquals("krc", download.mergedParams["fmt"])
        assertEquals("utf8", download.mergedParams["charset"])
        assertTrue(download.url.startsWith("https://lyrics.kugou.com/download?"))
    }

    // ===== S-12 t1 刷新链 =====

    @Test
    fun refreshRequestBodyShape() {
        val session = KgSession(
            userid = "1001", token = "TOK", t1 = "OLDT1",
            installGuid = "guid", installMac = "mac", installDev = "dev",
        )
        val (req, tempKey) = TokenRefresh.buildRefreshRequest(session, dateMs = 1700000000000L)
        val prepared = KgTransport.prepare(session, req, nowSecs = 1700000000L)
        assertTrue(prepared.url.contains("/v5/login_by_token?"))
        assertEquals("login.user.kugou.com", prepared.headers["x-router"])
        val body = JsonParser.parseString(String(prepared.bodyBytes!!, Charsets.UTF_8)).asJsonObject
        assertEquals("-", body.get("dfid").asString)
        assertEquals(1, body.get("plat").asInt)
        assertEquals("MCwwLDAsMCwwLDAsMCwwLDA=", body.get("t3").asString)
        assertEquals("1001", body.get("userid").asString)
        assertEquals(1700000000000L, body.get("clienttime_ms").asLong)
        assertEquals("dev", body.get("dev").asString)
        for (field in listOf("p3", "t1", "t2", "pk", "params")) {
            assertTrue(field, body.get(field).asString.isNotEmpty())
        }
        assertTrue(tempKey.isNotEmpty())
        // params 可用 tempKey 解回 "{}"
        assertEquals("{}", KgCrypto.aesDecrypt(body.get("params").asString, tempKey))
    }

    @Test
    fun refreshResponseParseAndGuards() {
        val ok = TokenRefresh.parseRefreshResponse(
            json(
                """{"status":1,"error_code":0,"data":{"userid":1001,"token":"NEW",""" +
                    """"vip_type":2,"vip_token":"VT","t1":"NEWT1"}}""",
            ),
        )
        assertNotNull(ok)
        assertEquals("1001", ok!!.userid)
        assertEquals("NEW", ok.token)
        assertEquals("2", ok.vipType)
        assertEquals("NEWT1", ok.t1)

        // 业务失败信封不写会话
        assertNull(TokenRefresh.parseRefreshResponse(json("""{"status":0,"error_code":20001}""")))
        // 缺 token 不写
        assertNull(TokenRefresh.parseRefreshResponse(json("""{"status":1,"userid":1001}""")))
        // userid 无效不写
        assertNull(
            TokenRefresh.parseRefreshResponse(json("""{"status":1,"userid":0,"token":"X"}""")),
        )
    }

    @Test
    fun secuParamsDecryptMerge() {
        val key = "tempkey123456789"
        val secret = """{"token":"SECU","t1":"T1X"}"""
        val cipher = KgCrypto.aesEncrypt(secret, key).cipherText
        val root = TokenRefresh.decryptSecuParams(
            json("""{"status":1,"userid":1001,"secu_params":"$cipher"}"""), key,
        )
        val update = TokenRefresh.parseRefreshResponse(root)
        assertEquals("SECU", update?.token)
        assertEquals("T1X", update?.t1)
        // 坏密文降级不崩
        val bad = TokenRefresh.decryptSecuParams(
            json("""{"status":1,"secu_params":"zz"}"""), key,
        )
        assertNull(TokenRefresh.parseRefreshResponse(bad))
    }

    @Test
    fun sessionInvalidDetection() {
        assertTrue(TokenRefresh.isSessionInvalid(json("""{"status":0,"errcode":20028}""")))
        assertTrue(TokenRefresh.isSessionInvalid(json("""{"status":0,"error_code":20017}""")))
        assertFalse(TokenRefresh.isSessionInvalid(json("""{"status":0,"error_code":500}""")))
        assertFalse(TokenRefresh.isSessionInvalid(json("""{"status":1,"error_code":20028}""")))
        assertFalse(TokenRefresh.isSessionInvalid(json("""{"status":0}""")))
    }
}
