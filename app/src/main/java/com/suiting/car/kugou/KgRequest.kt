// 规格出处：rust/src/kugou/request.rs（SignatureType 四策略 + KgRequest builder 逐字段对齐）。
// JSON body 用 Gson JsonElement（主代码统一 Gson，见 KgTransport 注明）。
package com.suiting.car.kugou

import com.google.gson.JsonElement
import java.util.TreeMap

/**
 * request.rs SignatureType。活跃四种：Default / V5 / Web / OfficialAndroid；
 * Register 枚举保留（实际等价 Default，源码未单独处理）；None 不签名。
 */
enum class SignatureType {
    Default,
    OfficialAndroid,
    V5,
    Web,
    Register,
    None,
}

/** request.rs method：transport 只区分 GET 与非 GET（非 GET 一律 POST）。 */
enum class KgMethod { GET, POST }

/**
 * request.rs KgRequest：描述"要怎么打酷狗"，不含签名（transport 发送前注入）。
 * builder 链式方法与 request.rs 一一对应；jsonBody/rawBody/binaryBody 自动切 POST。
 */
class KgRequest private constructor(val path: String) {
    var method: KgMethod = KgMethod.GET
        private set

    /** 查询参数（不含签名）；字节序 TreeMap 对齐 signer.rs 排序。 */
    val params: TreeMap<String, String> = TreeMap(KgSigner.BYTE_ORDER)

    var body: JsonElement? = null
        private set
    var signatureType: SignatureType = SignatureType.Default
        private set
    var clearDefaultParams: Boolean = false
        private set
    var notSignature: Boolean = false
        private set
    var specificRouter: String? = null
        private set
    var specificDfid: String? = null
        private set
    var baseUrl: String? = null
        private set
    var rawBody: String? = null
        private set
    var binaryBody: ByteArray? = null
        private set
    var contentType: String = "application/json"
        private set
    var customHeaders: TreeMap<String, String>? = null
        private set
    var sessionOverrides: TreeMap<String, String>? = null
        private set

    fun method(method: KgMethod): KgRequest = apply { this.method = method }
    fun param(key: String, value: String): KgRequest = apply { params[key] = value }
    fun signatureType(t: SignatureType): KgRequest = apply { signatureType = t }
    fun router(router: String): KgRequest = apply { specificRouter = router }
    fun baseUrl(url: String): KgRequest = apply { baseUrl = url }

    /** request.rs json_body：设置 JSON body 且 method 自动 POST。 */
    fun jsonBody(value: JsonElement): KgRequest = apply { body = value; method = KgMethod.POST }

    /** request.rs raw_body：原始字符串 body（注册接口 Base64 文本），method 自动 POST。 */
    fun rawBody(raw: String): KgRequest = apply { rawBody = raw; method = KgMethod.POST }

    /** request.rs binary_body：二进制 body（云盘 AES bytes / 识曲 PCM），method 自动 POST。 */
    fun binaryBody(bytes: ByteArray): KgRequest = apply { binaryBody = bytes; method = KgMethod.POST }

    fun specificDfid(dfid: String): KgRequest = apply { specificDfid = dfid }
    fun clearDefaultParams(): KgRequest = apply { clearDefaultParams = true }
    fun notSignature(): KgRequest = apply { notSignature = true }
    fun contentType(contentType: String): KgRequest = apply { this.contentType = contentType }

    /** request.rs custom_header：多次调用累积。 */
    fun customHeader(key: String, value: String): KgRequest = apply {
        (customHeaders ?: TreeMap<String, String>(KgSigner.BYTE_ORDER).also { customHeaders = it })[key] = value
    }

    /** request.rs session_override：覆盖 session 字段（dfid/userid/token）。 */
    fun sessionOverride(key: String, value: String): KgRequest = apply {
        (sessionOverrides ?: TreeMap<String, String>(KgSigner.BYTE_ORDER).also { sessionOverrides = it })[key] = value
    }

    companion object {
        /** request.rs KgRequest::get：GET + path，其余默认。 */
        fun get(path: String): KgRequest = KgRequest(path)
    }
}
