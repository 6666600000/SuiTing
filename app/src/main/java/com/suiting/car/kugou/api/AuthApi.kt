// 规格出处：
// - rust/src/services/login.rs get_qr_key / check_qr_status（WEB_HOST、路径、参数逐字对齐，Web 签名）
// - lib/models/user_vip.dart QrCodeInfo / QrCheckResult（字段与状态码语义）
// 错误码 error_code/errcode 露出不吞：失败走 KgApiResult.Failure / QrCheckResult.errorCode。
package com.suiting.car.kugou.api

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.suiting.car.kugou.KgCrypto
import com.suiting.car.kugou.KgMethod
import com.suiting.car.kugou.KgRequest
import com.suiting.car.kugou.KgSigner
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.KgTransport
import com.suiting.car.kugou.SignatureType
import okhttp3.OkHttpClient

/** 类型化 API 结果：成功值，或失败（status/errorCode 原样露出 + 原始 root）。 */
sealed interface KgApiResult<out T> {
    data class Success<T>(val value: T) : KgApiResult<T>
    data class Failure(val status: Long?, val errorCode: Long?, val root: JsonElement) : KgApiResult<Nothing>
}

/** user_vip.dart QrCodeInfo：qrcode→key，qrcode_img→imageUrl（原样透传，不改写）。 */
data class QrCodeInfo(val key: String, val imageUrl: String)

/**
 * user_vip.dart QrCheckResult：status/token/userid/nickname/pic。
 * 状态码：0 过期 / 1 待扫 / 2 待确认 / 4 成功（成功还须 token 非空）。
 * [errorCode] 为上游 error_code/errcode（无则 null），不吞。
 */
data class QrCheckResult(
    val status: Int,
    val token: String? = null,
    val userId: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
    val errorCode: Long? = null,
) {
    val isWaitingForScan: Boolean get() = status == 1
    val isWaitingForConfirm: Boolean get() = status == 2
    val isExpired: Boolean get() = status == 0
    val isSuccess: Boolean get() = status == 4 && !token.isNullOrEmpty()
}

object AuthApi {
    /** login.rs WEB_HOST */
    const val WEB_HOST = "https://login-user.kugou.com"

    /**
     * login.rs get_qr_key：GET /v2/qrcode，参数逐字：
     * appid=1001, clientver=11040, type=1, plat=4, srcappid=2919,
     * qrcode_txt=https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=3116&
     * Web 签名；默认参数注入同 transport（appid/clientver 已显式给出不被覆盖）。
     */
    suspend fun getQrKey(client: OkHttpClient, session: KgSession): KgApiResult<QrCodeInfo> {
        val req = KgRequest.get("/v2/qrcode")
            .baseUrl(WEB_HOST)
            .param("appid", "1001")
            .param("clientver", "11040")
            .param("type", "1")
            .param("plat", "4")
            .param("srcappid", "2919")
            .param("qrcode_txt", "https://h5.kugou.com/apps/loginQRCode/html/index.html?appid=3116&")
            .signatureType(SignatureType.Web)
        return parseQrCodeInfo(KgTransport.send(client, session, req))
    }

    /**
     * login.rs check_qr_status：GET /v2/get_userinfo_qrcode，参数逐字：
     * plat=4, appid=3116, srcappid=2919, qrcode=key。Web 签名。
     */
    suspend fun checkQrStatus(
        client: OkHttpClient,
        session: KgSession,
        key: String,
    ): QrCheckResult {
        val req = KgRequest.get("/v2/get_userinfo_qrcode")
            .baseUrl(WEB_HOST)
            .param("plat", "4")
            .param("appid", "3116")
            .param("srcappid", "2919")
            .param("qrcode", key)
            .signatureType(SignatureType.Web)
        return parseQrCheckResult(KgTransport.send(client, session, req))
    }

    // ===== 解析（协议映射单测直接喂模拟原版 JSON）=====
    // transport 已把成功响应的 data 提升为根并补 status/error_code；这里同时兼容
    // 未提升的原始信封 {status,error_code,data:{...}}，两种形态映射一致。

    private fun JsonElement?.field(name: String): JsonElement? =
        if (this != null && isJsonObject) asJsonObject.get(name) else null

    private fun JsonElement?.asLongOrNull(): Long? {
        if (this == null || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        return when {
            p.isNumber -> p.asNumber.toString().toLongOrNull()
            p.isString -> p.asString.trim().toLongOrNull()
            else -> null
        }
    }

    private fun JsonElement?.asStringOrNull(): String? {
        if (this == null || isJsonNull || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        return when {
            p.isString -> p.asString
            p.isNumber -> p.asNumber.toString()
            else -> null
        }
    }

    private fun errorCodeOf(root: JsonElement, payload: JsonElement?): Long? =
        root.field("error_code").asLongOrNull()
            ?: root.field("errcode").asLongOrNull()
            ?: payload.field("error_code").asLongOrNull()
            ?: payload.field("errcode").asLongOrNull()

    /** 业务 payload：有 data 对象则取 data（原始信封），否则 root 本身（已提升）。 */
    private fun payloadOf(root: JsonElement): JsonElement {
        val data = root.field("data")
        return if (data != null && data.isJsonObject) data else root
    }

    /**
     * 解析 get_qr_key 响应 → QrCodeInfo；qrcode 缺失/为空或 error_code 非 0 时 Failure，
     * status/errorCode 原样露出。qrcode_img 原样透传（缺失为空串，对齐 Dart ?? ''）。
     */
    fun parseQrCodeInfo(root: JsonElement): KgApiResult<QrCodeInfo> {
        val payload = payloadOf(root)
        val errorCode = errorCodeOf(root, payload)
        val key = payload.field("qrcode").asStringOrNull()
        if (key.isNullOrEmpty() || (errorCode != null && errorCode != 0L)) {
            return KgApiResult.Failure(root.field("status").asLongOrNull(), errorCode, root)
        }
        return KgApiResult.Success(
            QrCodeInfo(key = key, imageUrl = payload.field("qrcode_img").asStringOrNull() ?: "")
        )
    }

    /**
     * 解析 check_qr_status 响应 → QrCheckResult（Dart fromJson 语义：
     * status 缺失默认 0，token/userid/nickname/pic 可空）。
     * QR 状态取 payload.status；原始信封时 payload=data，不与外层信封 status 混淆。
     * error_code/errcode 露出到 errorCode，不吞。
     */
    fun parseQrCheckResult(root: JsonElement): QrCheckResult {
        val payload = payloadOf(root)
        return QrCheckResult(
            status = payload.field("status").asLongOrNull()?.toInt() ?: 0,
            token = payload.field("token").asStringOrNull(),
            userId = payload.field("userid").asStringOrNull(),
            nickname = payload.field("nickname").asStringOrNull(),
            avatar = payload.field("pic").asStringOrNull(),
            errorCode = errorCodeOf(root, payload),
        )
    }

    // ---------------------------------------------------------------- 短信登录（批4）
    // 规格出处：rust/src/services/login.rs send_sms_code / login_by_mobile /
    // process_login_response（解密 secu_params → 多账号归一 → 凭证守卫）。

    /** login.rs API_HOST / LOGIN_ROUTER / LOGIN_RETRY_HOST。 */
    const val API_HOST = "http://login.user.kugou.com"
    const val LOGIN_ROUTER = "login.user.kugou.com"
    const val LOGIN_RETRY_HOST = "https://loginserviceretry.kugou.com"

    /** login.rs MULTI_ACCOUNT_ERROR_CODE。 */
    const val MULTI_ACCOUNT_ERROR_CODE = 34175L

    private const val LITE_T1_KEY = "5e4ef500e9597fe004bd09a46d8add98"
    private const val LITE_T1_IV = "04bd09a46d8add98"
    private const val LITE_T2_KEY = "fd14b35e3f81af3817a20ae7adae7020"
    private const val LITE_T2_IV = "17a20ae7adae7020"
    private const val T2_FIXED_HASH = "0f607264fc6318a92b9e13c65db7cd3c"

    /** user_vip.dart MobileLoginAccount（多账号候选）。 */
    data class MobileAccount(
        val userId: String,
        val nickname: String? = null,
        val avatar: String? = null,
        val appId: Long? = null,
        val username: String? = null,
    ) {
        val displayName: String
            get() = nickname?.takeIf { it.isNotBlank() }
                ?: username?.takeIf { it.isNotBlank() }
                ?: "账号 $userId"
    }

    /** 短信登录结果：成功凭证 / 多账号待选 / 失败（错误码露出）。 */
    sealed interface MobileLoginResult {
        data class Success(
            val token: String,
            val userId: String,
            val nickname: String? = null,
            val avatar: String? = null,
        ) : MobileLoginResult

        data class AccountSelection(
            val accounts: List<MobileAccount>,
            val message: String,
        ) : MobileLoginResult

        data class Failure(val errorCode: Long?, val message: String) : MobileLoginResult
    }

    /** login.rs send_sms_code：POST /v7/send_mobile_code，body businessid=5/mobile/plat=3。 */
    fun buildSendSmsRequest(mobile: String): KgRequest {
        val body = JsonObject().apply {
            addProperty("businessid", 5)
            addProperty("mobile", mobile)
            addProperty("plat", 3)
        }
        return KgRequest.get("/v7/send_mobile_code")
            .method(KgMethod.POST)
            .baseUrl(API_HOST)
            .router(LOGIN_ROUTER)
            .jsonBody(body)
            .signatureType(SignatureType.Default)
    }

    suspend fun sendSmsCode(
        client: OkHttpClient,
        session: KgSession,
        mobile: String,
    ): KgApiResult<Unit> {
        val root = com.suiting.car.kugou.KgTransport.send(
            client, session, buildSendSmsRequest(mobile),
        )
        val status = root.field("status").asLongOrNull()
        val errorCode = errorCodeOf(root, payloadOf(root))
        val ok = (status == null || status == 1L) &&
            (errorCode == null || errorCode == 0L)
        return if (ok) {
            KgApiResult.Success(Unit)
        } else {
            KgApiResult.Failure(status, errorCode, root)
        }
    }

    /** login_by_mobile 请求 + 响应解密 key。 */
    class MobileLoginRequest(val request: KgRequest, val aesKey: String)

    /**
     * login.rs login_by_mobile：t1/t2 AES 固定 key、payload {mobile,code}
     * 随机 key AES、pk=RSA无填充({clienttime_ms,key})大写、mobile 脱敏
     * （前2+*****+第11位）、key=calcLoginKey(dateMs)、gitversion=5f0b7c4、
     * support-calm=1 头；userid 选中账号时以字符串下发。
     */
    fun buildMobileLoginRequest(
        session: KgSession,
        mobile: String,
        code: String,
        userid: String? = null,
        dateMs: Long = System.currentTimeMillis(),
    ): MobileLoginRequest {
        val t1Enc = KgCrypto.aesEncrypt("|$dateMs", LITE_T1_KEY, LITE_T1_IV).cipherText
        val t2Raw = "${session.installGuid}|$T2_FIXED_HASH|" +
            "${session.installMac}|${session.installDev}|$dateMs"
        val t2Enc = KgCrypto.aesEncrypt(t2Raw, LITE_T2_KEY, LITE_T2_IV).cipherText
        val payload = JsonObject().apply {
            addProperty("mobile", mobile)
            addProperty("code", code)
        }
        val payloadEnc = KgCrypto.aesEncrypt(payload.toString())
        val pkData = JsonObject().apply {
            addProperty("clienttime_ms", dateMs)
            addProperty("key", payloadEnc.tempKey)
        }
        val pk = KgCrypto.rsaEncryptNoPadding(pkData.toString(), true).uppercase()
        val masked = if (mobile.length > 10) {
            mobile.substring(0, 2) + "*****" + mobile[10]
        } else {
            mobile
        }
        val body = JsonObject().apply {
            addProperty("plat", 1)
            addProperty("support_multi", 1)
            addProperty("t1", t1Enc)
            addProperty("t2", t2Enc)
            addProperty("clienttime_ms", dateMs)
            addProperty("mobile", masked)
            addProperty("key", KgSigner.calcLoginKey(dateMs))
            addProperty("pk", pk)
            addProperty("params", payloadEnc.cipherText)
            addProperty("dfid", "-")
            addProperty("dev", session.installDev)
            addProperty("gitversion", "5f0b7c4")
        }
        val loginUserid = userid?.takeIf { it.isNotEmpty() } ?: session.userid
        if (loginUserid.isNotEmpty() && loginUserid != "0") {
            body.addProperty("userid", loginUserid)
        }
        val req = KgRequest.get("/v7/login_by_verifycode")
            .method(KgMethod.POST)
            .baseUrl(LOGIN_RETRY_HOST)
            .router(LOGIN_ROUTER)
            .jsonBody(body)
            .customHeader("support-calm", "1")
            .signatureType(SignatureType.Default)
        return MobileLoginRequest(req, payloadEnc.tempKey)
    }

    suspend fun loginByMobile(
        client: OkHttpClient,
        session: KgSession,
        mobile: String,
        code: String,
        userid: String? = null,
    ): MobileLoginResult {
        val built = buildMobileLoginRequest(session, mobile, code, userid)
        val root = com.suiting.car.kugou.KgTransport.send(client, session, built.request)
        return processMobileLoginResponse(root, built.aesKey)
    }

    /**
     * login.rs process_login_response：解密 secu_params（根或 data）→
     * 多账号 34175 归一 → 成功信封缺凭证降级失败。
     */
    fun processMobileLoginResponse(
        root: JsonElement,
        aesKey: String,
    ): MobileLoginResult {
        val decrypted = decryptSecuParams(root, aesKey)
        // 多账号判定：根非零错误码优先，根 0/缺失才看 data
        val rootCode = decrypted.field("error_code").asLongOrNull()
            ?: decrypted.field("errcode").asLongOrNull()
        val nestedCode = decrypted.field("data").field("error_code").asLongOrNull()
            ?: decrypted.field("data").field("errcode").asLongOrNull()
        val isMulti = when {
            rootCode == MULTI_ACCOUNT_ERROR_CODE -> true
            rootCode == null || rootCode == 0L ->
                nestedCode == MULTI_ACCOUNT_ERROR_CODE
            else -> false
        }
        if (isMulti) {
            val accounts = parseMobileAccounts(decrypted)
            val message = mobileAccountMessage(decrypted)
            return if (accounts.isEmpty()) {
                MobileLoginResult.Failure(MULTI_ACCOUNT_ERROR_CODE, message)
            } else {
                MobileLoginResult.AccountSelection(accounts, message)
            }
        }
        val payload = payloadOf(decrypted)
        val status = decrypted.field("status").asLongOrNull()
            ?: payload.field("status").asLongOrNull()
        val errorCode = errorCodeOf(decrypted, payload)
        val token = payload.field("token").asStringOrNull()
        val userId = payload.field("userid").asStringOrNull()
        val successEnvelope = status == 1L && (errorCode == null || errorCode == 0L)
        if (successEnvelope) {
            if (!token.isNullOrEmpty() && !userId.isNullOrEmpty() && userId != "0") {
                return MobileLoginResult.Success(
                    token = token,
                    userId = userId,
                    nickname = payload.field("nickname").asStringOrNull(),
                    avatar = payload.field("pic").asStringOrNull()
                        ?: payload.field("avatar").asStringOrNull(),
                )
            }
            return MobileLoginResult.Failure(0L, "登录响应缺少凭证，请重试")
        }
        val message = listOf("msg", "message", "errmsg", "error_msg", "error")
            .firstNotNullOfOrNull { payload.field(it).asStringOrNull() }
            ?: listOf("msg", "message", "errmsg", "error_msg", "error")
                .firstNotNullOfOrNull { decrypted.field(it).asStringOrNull() }
            ?: "登录失败"
        return MobileLoginResult.Failure(errorCode, message)
    }

    /** login.rs try_decrypt_response：根 secu_params 优先，其次 data.secu_params。 */
    private fun decryptSecuParams(root: JsonElement, aesKey: String): JsonElement {
        if (!root.isJsonObject) return root
        val copy = JsonParser.parseString(root.toString()).asJsonObject
        if (decryptInto(copy, aesKey)) return copy
        val data = copy.get("data")
        if (data != null && data.isJsonObject) {
            decryptInto(data.asJsonObject, aesKey)
        }
        return copy
    }

    private fun decryptInto(container: JsonObject, aesKey: String): Boolean {
        val secu = container.get("secu_params")
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString ?: return false
        val plain = KgCrypto.tryAesDecrypt(secu, aesKey) ?: return false
        val decrypted = runCatching { JsonParser.parseString(plain) }.getOrNull()
            ?: return false
        if (!decrypted.isJsonObject) return false
        for ((key, value) in decrypted.asJsonObject.entrySet()) {
            container.add(key, value)
        }
        return true
    }

    /** login.rs multi_account_list + normalize_account。 */
    private fun parseMobileAccounts(root: JsonElement): List<MobileAccount> {
        val list = root.field("data").field("info_list")
            ?.takeIf { it.isJsonArray }
            ?: root.field("info_list")?.takeIf { it.isJsonArray }
            ?: return emptyList()
        return list.asJsonArray.filter { it.isJsonObject }.mapNotNull { item ->
            val userid = listOf("userid", "userId", "user_id", "id")
                .firstNotNullOfOrNull { item.field(it).asLongOrNull() }
                ?.takeIf { it > 0 } ?: return@mapNotNull null
            fun firstStr(vararg names: String): String? =
                names.firstNotNullOfOrNull { item.field(it).asStringOrNull() }
            MobileAccount(
                userId = userid.toString(),
                nickname = firstStr("nickname", "name"),
                avatar = firstStr("pic", "avatar", "headpic", "img", "imgurl"),
                appId = listOf("appid", "appId")
                    .firstNotNullOfOrNull { item.field(it).asLongOrNull() },
                username = firstStr("username"),
            )
        }
    }

    /** login.rs multi_account_message。 */
    private fun mobileAccountMessage(root: JsonElement): String {
        val data = root.field("data")
        if (data != null && data.isJsonPrimitive && data.asJsonPrimitive.isString) {
            data.asString.trim().takeIf { it.isNotEmpty() }?.let { return it }
        }
        listOf("message", "msg").firstNotNullOfOrNull {
            data.field(it).asStringOrNull()
        }?.let { return it }
        listOf("msg", "message", "errmsg", "error_msg", "error")
            .firstNotNullOfOrNull { root.field(it).asStringOrNull() }
            ?.let { return it }
        return "该手机号绑定了多个账号，请选择要登录的账号"
    }

}
