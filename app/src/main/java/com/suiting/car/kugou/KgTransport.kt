// 规格出处：rust/src/kugou/transport.rs（send 八步注入顺序逐行对齐）。
// HTTP 用 OkHttp 5.5.1；JSON 用 Gson 2.15.0（disableHtmlEscaping 对齐 serde_json 不转义 <>&）；
// 协程 1.11.0。Base64 用 java.util.Base64。
package com.suiting.car.kugou

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Base64
import java.util.TreeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** transport.rs send 的上游错误（AppError::Upstream 等价物）。 */
class KgUpstreamException(message: String, cause: Throwable? = null) : Exception(message, cause)

object KgTransport {
    /** 响应体上限 16MB（S-04：原版无上限，车机内存小，超限走失败分支不 OOM）。 */
    const val MAX_RESPONSE_BYTES = 16L * 1024 * 1024

    private val gson = GsonBuilder().disableHtmlEscaping().create()

    /** transport.rs now_secs。 */
    fun nowSecs(): Long = System.currentTimeMillis() / 1000

    /** transport.rs percent_encode_rfc3986：未保留字符 [A-Za-z0-9-._~] 不转义，其余 %HH 大写。 */
    fun percentEncodeRfc3986(s: String): String {
        val sb = StringBuilder(s.length)
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            val unreserved = c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code ||
                c in '0'.code..'9'.code || c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code
            if (unreserved) sb.append(c.toChar()) else sb.append("%%%02X".format(c))
        }
        return sb.toString()
    }

    /** transport.rs build_query：字节序排序参数，k=v 以 & 连接，k/v 均 RFC3986 转义。 */
    fun buildQuery(params: Map<String, String>): String =
        params.entries.sortedWith(compareBy(KgSigner.BYTE_ORDER) { it.key })
            .joinToString("&") { "${percentEncodeRfc3986(it.key)}=${percentEncodeRfc3986(it.value)}" }

    /** prepare 产物：最终 URL/headers/body，供 send 与单测断言注入结果。 */
    class Prepared(
        val url: String,
        val method: KgMethod,
        val headers: Map<String, String>,
        val bodyBytes: ByteArray?,
        val contentType: String?,
        /** 合并+签名后的最终参数（含 signature），单测对拍用。 */
        val mergedParams: Map<String, String>,
    )

    /**
     * transport.rs send 步骤 1–7（不含发送）：设备身份解析、默认参数注入、V5 key、
     * body 重建、签名、URL、headers。nowSecs 可注入以便单测确定性。
     */
    fun prepare(session: KgSession, req: KgRequest, nowSecs: Long = nowSecs()): Prepared {
        // 步骤 1：解析设备身份（dfid 优先级 override > specific > session）
        val dfid = req.sessionOverrides?.get("dfid") ?: req.specificDfid ?: session.dfid
        val (mid, uuid) = KgSession.deriveDeviceIdentity(dfid)
        val userid = req.sessionOverrides?.get("userid") ?: session.userid
        val token = req.sessionOverrides?.get("token") ?: session.token

        // 步骤 2：合并参数 + 注入默认参数（已有键不覆盖，token 空不注入）
        val merged = TreeMap<String, String>(KgSigner.BYTE_ORDER)
        merged.putAll(req.params)
        if (!req.clearDefaultParams) {
            merged.putIfAbsent("appid", KgConfig.APP_ID)
            merged.putIfAbsent("clientver", KgConfig.CLIENT_VER)
            merged.putIfAbsent("dfid", dfid)
            merged.putIfAbsent("mid", mid)
            merged.putIfAbsent("uuid", uuid)
            merged.putIfAbsent("userid", userid)
            merged.putIfAbsent("clienttime", nowSecs.toString())
            if (token.isNotEmpty()) merged.putIfAbsent("token", token)
        }

        // 步骤 3：V5 额外 key 参数
        if (req.signatureType == SignatureType.V5 && merged.containsKey("hash")) {
            val paramMid = merged["mid"] ?: mid
            val paramUserid = merged["userid"] ?: userid
            merged["key"] = KgSigner.calcV5Key(merged["hash"] ?: "", paramUserid, paramMid)
        }

        // 步骤 4：重建 body 作为签名输入（raw > binary base64 > JSON）
        val jsonBody: String = when {
            req.rawBody != null -> req.rawBody!!
            req.binaryBody != null -> Base64.getEncoder().encodeToString(req.binaryBody)
            req.body != null -> gson.toJson(req.body)
            else -> ""
        }

        // 步骤 5：签名（Web 不含 body；binary 用二进制签名；其余 post 签名）
        if (!req.notSignature && req.signatureType != SignatureType.None) {
            val salt = if (req.signatureType == SignatureType.OfficialAndroid) {
                KgConfig.OFFICIAL_SALT
            } else {
                KgConfig.LITE_SALT
            }
            val signature = when {
                req.signatureType == SignatureType.Web -> KgSigner.calcWebQrSignature(merged)
                req.binaryBody != null -> KgSigner.calcPostSignatureBinary(merged, req.binaryBody!!, salt)
                else -> KgSigner.calcPostSignature(merged, jsonBody, salt)
            }
            if (signature.isNotEmpty()) merged["signature"] = signature
        }

        // 步骤 6：构建 URL
        val base = (req.baseUrl ?: KgConfig.DEFAULT_GATEWAY).trimEnd('/')
        val path = req.path.trimStart('/')
        val url = "$base/$path?${buildQuery(merged)}"

        // 步骤 7：headers（x-router / UA / dfid / mid / clienttime / kg-* / Cookie / custom）
        val headers = LinkedHashMap<String, String>()
        req.specificRouter?.let { headers["x-router"] = it }
        val hasCustomUa = req.customHeaders?.keys?.any { it.equals("user-agent", ignoreCase = true) } == true
        if (!hasCustomUa) headers["User-Agent"] = KgConfig.USER_AGENT
        headers["dfid"] = dfid
        headers["mid"] = mid
        merged["clienttime"]?.let { headers["clienttime"] = it }
        headers["kg-rc"] = KgConfig.KG_RC
        headers["kg-thash"] = KgConfig.KG_THASH
        headers["kg-rec"] = KgConfig.KG_REC
        headers["kg-rf"] = KgConfig.KG_RF
        // transport.rs Cookie 串：userid/token/vip_type/vip_token 取 session 原值（非 override）。
        // 注：规格文件该行中段在读取时被工具脱敏，按命名参数 uid/tok/vt/vtt 推定此格式，待对拍确认。
        headers["Cookie"] =
            "userid=${session.userid}; token=${session.token}; " +
                "vip_type=${session.vipType}; vip_token=${session.vipToken}"
        req.customHeaders?.forEach { (k, v) -> headers[k] = v }

        // body 字节（GET 不带 body；binary > raw > JSON，与 transport.rs 一致）
        var bodyBytes: ByteArray? = null
        var contentType: String? = null
        if (req.method != KgMethod.GET) {
            when {
                req.binaryBody != null -> {
                    bodyBytes = req.binaryBody; contentType = req.contentType
                }
                req.rawBody != null -> {
                    bodyBytes = req.rawBody!!.toByteArray(Charsets.UTF_8); contentType = req.contentType
                }
                req.body != null -> {
                    bodyBytes = gson.toJson(req.body).toByteArray(Charsets.UTF_8)
                    contentType = req.contentType
                }
            }
        }
        return Prepared(url, req.method, headers, bodyBytes, contentType, merged)
    }

    /**
     * transport.rs send 步骤 8：发送、读字节、解析 JSON（非 JSON 包 __raw_base64__）、
     * api_response 解包；失败时返回原始 root（错误码由上层露出，不吞）。
     * HTTP/IO 失败抛 [KgUpstreamException]。
     */
    suspend fun send(client: OkHttpClient, session: KgSession, req: KgRequest): JsonElement {
        val prepared = prepare(session, req)
        val builder = Request.Builder().url(prepared.url)
        prepared.headers.forEach { (k, v) -> builder.header(k, v) }
        if (prepared.method == KgMethod.GET) {
            builder.get()
        } else {
            val body = (prepared.bodyBytes ?: ByteArray(0))
                .toRequestBody(prepared.contentType?.toMediaTypeOrNull())
            builder.post(body)
        }
        val bytes = withContext(Dispatchers.IO) {
            try {
                client.newCall(builder.build()).execute().use { resp ->
                    val body = resp.body ?: return@use ByteArray(0)
                    val source = body.source()
                    source.request(MAX_RESPONSE_BYTES + 1)
                    if (source.buffer.size > MAX_RESPONSE_BYTES) {
                        throw KgUpstreamException(
                            "响应体超过上限 ${MAX_RESPONSE_BYTES / 1024 / 1024}MB",
                        )
                    }
                    source.buffer.readByteArray()
                }
            } catch (e: Exception) {
                throw KgUpstreamException("HTTP 发送失败: ${e.message}", e)
            }
        }
        val root: JsonElement = try {
            JsonParser.parseString(String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            JsonObject().apply {
                addProperty("__raw_base64__", Base64.getEncoder().encodeToString(bytes))
            }
        }
        return when (val parsed = KgApiResponse.parse(root)) {
            is ParsedResponse.Success -> parsed.value
            is ParsedResponse.Failure -> parsed.root
        }
    }
}
