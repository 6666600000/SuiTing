// S-12 t1 刷新链。规格出处：
// - rust/src/services/login.rs refresh_token（/v5/login_by_token，t1/t2/p3/pk/params
//   构造逐字；API_HOST=http://login.user.kugou.com，router login.user.kugou.com）
// - login.rs try_decrypt_response / decrypt_secu_params_into（secu_params 解密合并，
//   根级与 data 级两种形态）
// - rust/src/engine.rs LoginAuthUpdate::from_response（成功信封 + 有效 userid/token
//   才写会话，业务失败不改动）/ is_session_invalid_response（status=0 + 20xxx）
// - lib/controllers/auth_controller.dart：冷启恢复后刷新、扫码登录无 t1 时刷新补 t1
package com.suiting.car.kugou.api

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suiting.car.kugou.KgCrypto
import com.suiting.car.kugou.KgMethod
import com.suiting.car.kugou.KgRequest
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.KgTransport
import com.suiting.car.kugou.SignatureType
import okhttp3.OkHttpClient

/** engine.rs LoginAuthUpdate：刷新成功后写回会话的凭证组。 */
data class LoginAuthUpdate(
    val userid: String,
    val token: String,
    val vipType: String,
    val vipToken: String,
    val t1: String,
)

object TokenRefresh {
    // login.rs 常量逐字
    private const val LITE_T1_KEY = "5e4ef500e9597fe004bd09a46d8add98"
    private const val LITE_T1_IV = "04bd09a46d8add98"
    private const val LITE_T2_KEY = "fd14b35e3f81af3817a20ae7adae7020"
    private const val LITE_T2_IV = "17a20ae7adae7020"
    private const val T2_FIXED_HASH = "0f607264fc6318a92b9e13c65db7cd3c"
    private const val LITE_APP_KEY = "c24f74ca2820225badc01946dba4fdf7"
    private const val LITE_APP_IV = "adc01946dba4fdf7"
    private const val API_HOST = "http://login.user.kugou.com"
    private const val LOGIN_ROUTER = "login.user.kugou.com"

    /**
     * login.rs refresh_token 请求构造。dateMs 可注入供单测确定性；
     * 返回请求 + params 临时 key（响应 secu_params 解密用）。
     * 无有效 token/userid 时原版直接报错，调用方先判 isLoggedIn。
     */
    fun buildRefreshRequest(
        session: KgSession,
        dateMs: Long = System.currentTimeMillis(),
    ): Pair<KgRequest, String> {
        val clienttimeSec = dateMs / 1000
        val t1Raw = if (session.t1.isEmpty()) "|$dateMs" else "${session.t1}|$dateMs"
        val t1Enc = KgCrypto.aesEncrypt(t1Raw, LITE_T1_KEY, LITE_T1_IV).cipherText
        val t2Raw = "${session.installGuid}|$T2_FIXED_HASH|${session.installMac}|" +
            "${session.installDev}|$dateMs"
        val t2Enc = KgCrypto.aesEncrypt(t2Raw, LITE_T2_KEY, LITE_T2_IV).cipherText
        val p3Data = JsonObject().apply {
            addProperty("clienttime", clienttimeSec)
            addProperty("token", session.token)
        }
        val p3Enc = KgCrypto.aesEncrypt(p3Data.toString(), LITE_APP_KEY, LITE_APP_IV).cipherText
        val paramsEnc = KgCrypto.aesEncrypt("{}")
        val pkData = JsonObject().apply {
            addProperty("clienttime_ms", dateMs)
            addProperty("key", paramsEnc.tempKey)
        }
        val pk = KgCrypto.rsaEncryptNoPadding(pkData.toString(), true).uppercase()
        val body = JsonObject().apply {
            addProperty("dfid", "-")
            addProperty("p3", p3Enc)
            addProperty("plat", 1)
            addProperty("t1", t1Enc)
            addProperty("t2", t2Enc)
            addProperty("t3", "MCwwLDAsMCwwLDAsMCwwLDA=")
            addProperty("pk", pk)
            addProperty("params", paramsEnc.cipherText)
            addProperty("userid", session.userid)
            addProperty("clienttime_ms", dateMs)
            addProperty("dev", session.installDev)
        }
        val req = KgRequest.get("/v5/login_by_token")
            .method(KgMethod.POST)
            .baseUrl(API_HOST)
            .router(LOGIN_ROUTER)
            .jsonBody(body)
            .signatureType(SignatureType.Default)
        return req to paramsEnc.tempKey
    }

    /**
     * 执行刷新：发送 → secu_params 解密合并 → LoginAuthUpdate 解析。
     * 成功返回凭证组（调用方写回会话+落盘）；业务失败/缺凭证返回 null 且不动会话
     * （engine.rs persist_login 语义）；网络失败抛 KgUpstreamException。
     */
    suspend fun refresh(client: OkHttpClient, session: KgSession): LoginAuthUpdate? {
        if (!session.isLoggedIn) return null
        val (req, tempKey) = buildRefreshRequest(session)
        val resp = KgTransport.send(client, session, req)
        return parseRefreshResponse(decryptSecuParams(resp, tempKey))
    }

    /** login.rs try_decrypt_response：根级 secu_params 先，data 级后。 */
    fun decryptSecuParams(response: JsonElement, aesKey: String): JsonElement {
        if (!response.isJsonObject) return response
        val root = response.asJsonObject
        if (decryptInto(root, aesKey)) return root
        val data = root.get("data")
        if (data != null && data.isJsonObject) decryptInto(data.asJsonObject, aesKey)
        return root
    }

    private fun decryptInto(container: JsonObject, aesKey: String): Boolean {
        val secu = container.get("secu_params")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            ?: return false
        val plain = KgCrypto.tryAesDecrypt(secu, aesKey) ?: return false
        val decrypted = runCatching { JsonParser.parseString(plain) }.getOrNull() ?: return false
        if (!decrypted.isJsonObject) return false
        for ((k, v) in decrypted.asJsonObject.entrySet()) container.add(k, v)
        return true
    }

    /** engine.rs LoginAuthUpdate::from_response 逐条。 */
    fun parseRefreshResponse(resp: JsonElement): LoginAuthUpdate? {
        val payload = payloadOf(resp)
        val status = longField(resp, "status") ?: longField(payload, "status")
        val errCode = longField(resp, "error_code") ?: longField(resp, "errcode")
            ?: longField(payload, "error_code") ?: longField(payload, "errcode")
        val success = (status == 1L || status == 200L) && (errCode == null || errCode == 0L)
        if (!success) return null
        val userid = stringField(payload, "userid") ?: stringField(resp, "userid") ?: ""
        if (userid.isEmpty() || userid == "0") return null
        val token = stringField(payload, "token") ?: stringField(resp, "token") ?: return null
        if (token.isEmpty()) return null
        return LoginAuthUpdate(
            userid = userid,
            token = token,
            vipType = (stringField(payload, "vip_type") ?: stringField(resp, "vip_type"))
                ?.takeIf { it.isNotEmpty() } ?: "0",
            vipToken = stringField(payload, "vip_token") ?: stringField(resp, "vip_token") ?: "",
            t1 = stringField(payload, "t1") ?: stringField(resp, "t1") ?: "",
        )
    }

    /** engine.rs is_session_invalid_response：status=0 + error_code/errcode ∈ 20xxx。 */
    fun isSessionInvalid(resp: JsonElement): Boolean {
        if (longField(resp, "status") != 0L) return false
        val code = longField(resp, "error_code") ?: longField(resp, "errcode") ?: return false
        return code in 20000..20099
    }

    private fun payloadOf(root: JsonElement): JsonElement {
        val data = if (root.isJsonObject) root.asJsonObject.get("data") else null
        return if (data != null && data.isJsonObject) data else root
    }

    private fun longField(root: JsonElement, name: String): Long? {
        val el = if (root.isJsonObject) root.asJsonObject.get(name) else null
        if (el == null || !el.isJsonPrimitive) return null
        val p = el.asJsonPrimitive
        return when {
            p.isNumber -> p.asNumber.toString().toLongOrNull()
            p.isString -> p.asString.trim().toLongOrNull()
            else -> null
        }
    }

    private fun stringField(root: JsonElement, name: String): String? {
        val el = if (root.isJsonObject) root.asJsonObject.get(name) else null
        if (el == null || el.isJsonNull || !el.isJsonPrimitive) return null
        val p = el.asJsonPrimitive
        return when {
            p.isString -> p.asString
            p.isNumber -> p.asNumber.toString()
            else -> null
        }
    }
}
