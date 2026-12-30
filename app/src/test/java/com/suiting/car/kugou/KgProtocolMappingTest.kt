// 协议映射单测：模拟原版 QR 响应 JSON 喂解析器，断言状态机映射与字段透传。
// 规格：login.rs get_qr_key/check_qr_status + user_vip.dart QrCodeInfo/QrCheckResult
// + api_response.rs parse/is_success + transport.rs prepare 注入。
package com.suiting.car.kugou

import com.google.gson.JsonParser
import com.suiting.car.kugou.api.AuthApi
import com.suiting.car.kugou.api.KgApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KgProtocolMappingTest {

    private fun json(s: String) = JsonParser.parseString(s)

    // ===== QrCodeInfo 映射 =====

    @Test
    fun qrCodeInfoPromotedAndEnvelopeAndImgPassthrough() {
        val img = "https://login-user.kugou.com/v2/qrcode_img?x=1&y=%2F"
        // transport 提升后形态
        val promoted = AuthApi.parseQrCodeInfo(
            json("""{"qrcode":"KEY123","qrcode_img":"$img","status":1,"error_code":0}""")
        )
        assertTrue(promoted is KgApiResult.Success)
        promoted as KgApiResult.Success
        assertEquals("KEY123", promoted.value.key)
        assertEquals(img, promoted.value.imageUrl) // qrcode_img 原样透传

        // 原始信封形态映射一致
        val envelope = AuthApi.parseQrCodeInfo(
            json("""{"status":1,"error_code":0,"data":{"qrcode":"KEY123","qrcode_img":"$img"}}""")
        )
        assertEquals(promoted, envelope)
    }

    @Test
    fun qrCodeInfoFailureExposesErrorCode() {
        val r = AuthApi.parseQrCodeInfo(json("""{"status":0,"error_code":9001,"data":{}}"""))
        assertTrue(r is KgApiResult.Failure)
        r as KgApiResult.Failure
        assertEquals(0L, r.status)
        assertEquals(9001L, r.errorCode)

        // errcode 别名同样露出
        val r2 = AuthApi.parseQrCodeInfo(json("""{"status":0,"errcode":5}"""))
        assertEquals(5L, (r2 as KgApiResult.Failure).errorCode)
    }

    // ===== QrCheckResult 状态机映射（0过期/1待扫/2待确认/4成功）=====

    @Test
    fun qrCheckStateMachine() {
        val expired = AuthApi.parseQrCheckResult(json("""{"status":0,"error_code":0}"""))
        assertTrue(expired.isExpired)
        assertFalse(expired.isSuccess)

        val waiting = AuthApi.parseQrCheckResult(
            json("""{"status":1,"error_code":0,"data":{"status":1}}""")
        )
        assertTrue(waiting.isWaitingForScan)

        val confirm = AuthApi.parseQrCheckResult(
            json("""{"status":2,"nickname":"小明","pic":"https://img/{size}/a.jpg"}""")
        )
        assertTrue(confirm.isWaitingForConfirm)
        assertEquals("小明", confirm.nickname)
        assertEquals("https://img/{size}/a.jpg", confirm.avatar) // 解析层不改写，{size} 由 api_response 层处理

        val success = AuthApi.parseQrCheckResult(
            json(
                """{"status":1,"error_code":0,"data":{"status":4,"token":"TOK","userid":12345,""" +
                    """"nickname":"小明","pic":"https://img/a.jpg"}}"""
            )
        )
        assertTrue(success.isSuccess)
        assertEquals("TOK", success.token)
        assertEquals("12345", success.userId) // userid 数字转字符串（Dart asString 语义）
        assertEquals(0L, success.errorCode)
    }

    @Test
    fun qrCheckSuccessRequiresTokenAndErrorCodeExposed() {
        // status=4 但无 token → 不算成功（user_vip.dart isSuccess）
        val noToken = AuthApi.parseQrCheckResult(json("""{"status":4}"""))
        assertFalse(noToken.isSuccess)
        assertNull(noToken.token)
        assertNull(noToken.errorCode)

        // 错误码露出不吞
        val err = AuthApi.parseQrCheckResult(json("""{"status":0,"error_code":34175}"""))
        assertEquals(34175L, err.errorCode)
        val errAlias = AuthApi.parseQrCheckResult(json("""{"status":0,"errcode":7}"""))
        assertEquals(7L, errAlias.errorCode)

        // status 缺失默认 0（Dart asInt ?? 0）
        assertEquals(0, AuthApi.parseQrCheckResult(json("""{}""")).status)
    }

    // ===== api_response parse/isSuccess（api_response.rs）=====

    @Test
    fun apiResponsePromotionAndSuccessRules() {
        val ok = KgApiResponse.parse(json("""{"status":1,"error_code":0,"data":{"lists":[1,2]}}"""))
        assertTrue(ok is ParsedResponse.Success)
        val v = (ok as ParsedResponse.Success).value.asJsonObject
        assertEquals(1L, v.get("status").asLong)
        assertEquals(0L, v.get("error_code").asLong)
        assertTrue(v.has("lists"))

        // 网关 status=200 成功；200+error_code 非 0 失败
        assertTrue(KgApiResponse.isSuccess(json("""{"status":200,"error_code":0}""")))
        assertFalse(KgApiResponse.isSuccess(json("""{"status":200,"error_code":200}""")))
        // errcode 别名
        assertFalse(KgApiResponse.isSuccess(json("""{"status":1,"errcode":5}""")))
        // status=2 不是信封成功
        val fail = KgApiResponse.parse(json("""{"status":2}"""))
        assertEquals(2L, (fail as ParsedResponse.Failure).status)

        // {size} 递归替换 400
        val sized = KgApiResponse.parse(
            json("""{"status":1,"data":{"pic":"http://i/{size}/a.jpg","arr":["http://i/{size}/b.jpg"]}}""")
        ) as ParsedResponse.Success
        assertEquals("http://i/400/a.jpg", sized.value.asJsonObject.get("pic").asString)
        assertEquals(
            "http://i/400/b.jpg",
            sized.value.asJsonObject.getAsJsonArray("arr")[0].asString,
        )
    }

    // ===== transport prepare 注入（transport.rs 八步中的 1–7）=====

    @Test
    fun transportInjectsDefaultsAndWebSignature() {
        val session = KgSession().apply { normalize() }
        val req = KgRequest.get("/v2/qrcode")
            .baseUrl(AuthApi.WEB_HOST)
            .param("appid", "1001")
            .param("clientver", "11040")
            .param("type", "1")
            .param("plat", "4")
            .param("srcappid", "2919")
            .param("qrcode_txt", "https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=3116&")
            .signatureType(SignatureType.Web)
        val p = KgTransport.prepare(session, req, nowSecs = 1_700_000_000)
        // 显式 appid/clientver 不被默认覆盖；默认参数已注入
        assertEquals("1001", p.mergedParams["appid"])
        assertEquals("11040", p.mergedParams["clientver"])
        assertEquals("-", p.mergedParams["dfid"])
        assertEquals("0", p.mergedParams["userid"])
        assertEquals("1700000000000".take(10), p.mergedParams["clienttime"])
        assertFalse(p.mergedParams.containsKey("token")) // token 空不注入
        // signature = web 签名（对签名前的合并参数复算）
        val unsigned = p.mergedParams - "signature"
        assertEquals(KgSigner.calcWebQrSignature(unsigned), p.mergedParams["signature"])
        assertTrue(p.url.startsWith("https://login-user.kugou.com/v2/qrcode?"))
        assertEquals(KgConfig.USER_AGENT, p.headers["User-Agent"])
        assertEquals(KgConfig.KG_RF, p.headers["kg-rf"])
    }

    @Test
    fun transportV5KeyAndClearDefaultParams() {
        val session = KgSession(userid = "98765", token = "TOK").apply { normalize() }
        val req = KgRequest.get("/v5/url")
            .param("hash", "ABCDEF0123456789")
            .signatureType(SignatureType.V5)
        val p = KgTransport.prepare(session, req, nowSecs = 1_700_000_000)
        assertEquals(
            KgSigner.calcV5Key("ABCDEF0123456789", "98765", p.mergedParams.getValue("mid")),
            p.mergedParams["key"],
        )
        assertEquals("TOK", p.mergedParams["token"])

        val cleared = KgTransport.prepare(
            session,
            KgRequest.get("/x").param("a", "1").clearDefaultParams().notSignature(),
            nowSecs = 1_700_000_000,
        )
        assertEquals(mapOf("a" to "1"), cleared.mergedParams)
    }

    @Test
    fun sessionNormalizeUpdateAuthLogout() {
        val s = KgSession()
        assertFalse(s.isLoggedIn)
        s.normalize()
        assertEquals(32, s.installGuid.length)
        assertEquals(16, s.installDev.length)
        assertTrue(s.mid.all { it.isDigit() })
        assertEquals("-", s.uuid) // dfid="-" 时 uuid 强制 "-"
        s.updateAuth("12345", "tok", "1", "viptok", "t1val")
        assertTrue(s.isLoggedIn)
        s.logout()
        assertFalse(s.isLoggedIn)
        assertEquals("0", s.userid)
        assertEquals("-", s.dfid)
    }
}
