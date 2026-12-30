// 规格出处：rust/src/kugou/signer.rs（post/binary/v5/web/login/official/cloud 全部签名）。
// 易错点对齐 signer.rs 头注释：排序字节序、k=v 无分隔符、hex 小写、签名作查询参数。
package com.suiting.car.kugou

import java.security.MessageDigest

object KgSigner {
    /**
     * signer.rs 排序用字节序（Rust str Ord = UTF-8 字节序，等价 C# Ordinal）。
     * Kotlin String 自然序是 UTF-16 码元序，ASCII key 相同，非 ASCII 会分叉，故显式按 UTF-8 字节比较。
     */
    val BYTE_ORDER: Comparator<String> = Comparator { a, b ->
        val ba = a.toByteArray(Charsets.UTF_8)
        val bb = b.toByteArray(Charsets.UTF_8)
        val n = minOf(ba.size, bb.size)
        for (i in 0 until n) {
            val d = (ba[i].toInt() and 0xFF) - (bb[i].toInt() and 0xFF)
            if (d != 0) return@Comparator d
        }
        ba.size - bb.size
    }

    /** signer.rs sorted_kv_concat：key 字节序排序后无分隔符拼 k1=v1k2=v2… */
    fun sortedKvConcat(params: Map<String, String>): String =
        params.entries.sortedWith(compareBy(BYTE_ORDER) { it.key })
            .joinToString("") { "${it.key}=${it.value}" }

    /**
     * signer.rs calc_post_signature（字符串 body 版）：
     * md5(salt + sorted(k=v) + body + salt)，body 为空不附加。
     * Default/V5/Register/OfficialAndroid 共用（salt 不同）。
     */
    fun calcPostSignature(queryParams: Map<String, String>, jsonBody: String, salt: String): String {
        val sb = StringBuilder()
        sb.append(salt).append(sortedKvConcat(queryParams))
        if (jsonBody.isNotEmpty()) sb.append(jsonBody)
        sb.append(salt)
        return KgCrypto.md5Str(sb.toString())
    }

    /**
     * signer.rs calc_post_signature_binary（二进制 body 版，听歌识曲 PCM）：
     * 二进制 body 总是参与（空也按 0 长度），流式喂同一 md5。无空串怪癖。
     */
    fun calcPostSignatureBinary(queryParams: Map<String, String>, binaryBody: ByteArray, salt: String): String {
        val md = MessageDigest.getInstance("MD5")
        md.update(salt.toByteArray(Charsets.UTF_8))
        for ((k, v) in queryParams.entries.sortedWith(compareBy(BYTE_ORDER) { it.key })) {
            md.update(k.toByteArray(Charsets.UTF_8))
            md.update('='.code.toByte())
            md.update(v.toByteArray(Charsets.UTF_8))
        }
        md.update(binaryBody)
        md.update(salt.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** signer.rs calc_v5_key：md5(hash + V5KeySalt + AppId + mid + userid)，与 signature 是两个独立参数。 */
    fun calcV5Key(hash: String, userid: String, mid: String): String =
        KgCrypto.md5Str(hash + KgConfig.V5_KEY_SALT + KgConfig.APP_ID + mid + userid)

    /** signer.rs calc_web_qr_signature：md5(webSalt + sorted(k=v) + webSalt)，body 不参与。 */
    fun calcWebQrSignature(params: Map<String, String>): String =
        KgCrypto.md5Str(KgConfig.WEB_SIGNATURE_SALT + sortedKvConcat(params) + KgConfig.WEB_SIGNATURE_SALT)

    /**
     * signer.rs calc_login_key：md5(AppId + LiteSalt + ClientVer + clienttime)。
     * 单位调用方负责：login_by_mobile 传毫秒，user_cloud 传秒。
     */
    fun calcLoginKey(clienttime: Long): String =
        KgCrypto.md5Str(KgConfig.APP_ID + KgConfig.LITE_SALT + KgConfig.CLIENT_VER + clienttime)

    /** signer.rs calc_official_key：md5(officialAppid + OfficialSalt + officialClientver + clienttime)，fm.service 专用。 */
    fun calcOfficialKey(clienttime: Long): String =
        KgCrypto.md5Str(
            KgConfig.OFFICIAL_APP_ID + KgConfig.OFFICIAL_SALT + KgConfig.OFFICIAL_CLIENT_VER + clienttime
        )

    /** signer.rs calc_cloud_key：md5("musicclound" + hash + pid + 硬编码 salt)。 */
    fun calcCloudKey(hash: String, pid: Long): String =
        KgCrypto.md5Str("musicclound" + hash + pid + CLOUD_SALT)

    /** signer.rs calc_cloud_key 内硬编码 salt。 */
    private const val CLOUD_SALT = "ebd1ac3134c880bda6a2194537843caa0162e2e7"
}
