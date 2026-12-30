// 规格出处：
// - rust/src/services/login.rs get_qr_key / check_qr_status（WEB_HOST、路径、参数逐字对齐，Web 签名）
// - lib/models/user_vip.dart QrCodeInfo / QrCheckResult（字段与状态码语义）
// 错误码 error_code/errcode 露出不吞：失败走 KgApiResult.Failure / QrCheckResult.errorCode。
package com.suiting.car.kugou.api

import com.google.gson.JsonElement
import com.suiting.car.kugou.KgRequest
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
}
