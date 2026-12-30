// 规格出处：rust/src/kugou/api_response.rs（parse/is_success/replace_size_placeholders 逐行对齐）。
// JSON 用 Gson JsonElement（主代码统一 Gson）。
package com.suiting.car.kugou

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive

/** api_response.rs ParsedResponse：成功携带提升后的节点，失败携带 status/err_code + 原始 root。 */
sealed interface ParsedResponse {
    data class Success(val value: JsonElement) : ParsedResponse
    data class Failure(val status: Long?, val errCode: Long?, val root: JsonElement) : ParsedResponse
}

object KgApiResponse {
    /** api_response.rs replace_size_placeholders：递归把字符串里 {size} 换成 400（原地改副本）。 */
    private fun replaceSizePlaceholders(value: JsonElement): JsonElement = when {
        value.isJsonPrimitive && value.asJsonPrimitive.isString -> {
            val s = value.asString
            if (s.contains("{size}")) JsonPrimitive(s.replace("{size}", "400")) else value
        }
        value.isJsonArray -> com.google.gson.JsonArray().apply {
            value.asJsonArray.forEach { add(replaceSizePlaceholders(it)) }
        }
        value.isJsonObject -> JsonObject().apply {
            value.asJsonObject.entrySet().forEach { (k, v) -> add(k, replaceSizePlaceholders(v)) }
        }
        else -> value
    }

    /** serde_json Value::as_i64 语义：仅整数 JSON number 有值，浮点/字符串为 null。 */
    internal fun JsonElement?.asLongOrNull(): Long? {
        if (this == null || !isJsonPrimitive) return null
        val p = asJsonPrimitive
        if (!p.isNumber) return null
        val raw = p.asNumber.toString()
        return raw.toLongOrNull()
    }

    internal fun JsonElement?.field(name: String): JsonElement? =
        if (this != null && isJsonObject) asJsonObject.get(name) else null

    /** api_response.rs is_success_pair：status ∈ {1, 200} 且 error_code 缺失或 0。 */
    private fun isSuccessPair(rootStatus: Long?, rootErrCode: Long?): Boolean =
        (rootStatus == 1L || rootStatus == 200L) && (rootErrCode == null || rootErrCode == 0L)

    private fun errCodeOf(root: JsonElement): Long? =
        root.field("error_code").asLongOrNull() ?: root.field("errcode").asLongOrNull()

    /**
     * api_response.rs parse：先递归替换 {size}；成功且 data 非 null 时提升 data 为根，
     * 并在提升对象缺 status 时补 root status、缺 error_code/errcode 时补 err_code（缺失补 0）；
     * 成功无 data 返回 root；失败返回 status/err_code/root。
     */
    fun parse(rootInput: JsonElement): ParsedResponse {
        val root = replaceSizePlaceholders(rootInput.deepCopy())
        val rootStatus = root.field("status").asLongOrNull()
        val rootErrCode = errCodeOf(root)
        if (!isSuccessPair(rootStatus, rootErrCode)) {
            return ParsedResponse.Failure(rootStatus, rootErrCode, root)
        }
        val data = root.field("data")
        if (data != null && !data.isJsonNull) {
            val promoted = data.deepCopy()
            if (promoted.isJsonObject) {
                val obj = promoted.asJsonObject
                if (!obj.has("status") && rootStatus != null) {
                    obj.addProperty("status", rootStatus)
                }
                if (!obj.has("error_code") && !obj.has("errcode")) {
                    obj.addProperty("error_code", rootErrCode ?: 0L)
                }
            }
            return ParsedResponse.Success(promoted)
        }
        return ParsedResponse.Success(root)
    }

    /** api_response.rs is_success：便捷判定（不做 {size} 替换、不提升）。 */
    fun isSuccess(root: JsonElement): Boolean =
        isSuccessPair(root.field("status").asLongOrNull(), errCodeOf(root))
}
