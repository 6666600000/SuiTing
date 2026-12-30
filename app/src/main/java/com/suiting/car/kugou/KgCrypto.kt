// 规格出处：rust/src/kugou/crypto.rs（md5/random_string/calc_new_mid/decode_lyrics/AES/RSA 逐函数对齐）。
// Base64 用 java.util.Base64（单测可跑，不依赖 android.util）。
package com.suiting.car.kugou

import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object KgCrypto {
    /** crypto.rs RANDOM_CHARS */
    private const val RANDOM_CHARS = "1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val secureRandom = SecureRandom()

    /** crypto.rs random_string：大写字母+数字随机串。 */
    fun randomString(length: Int): String =
        buildString(length) {
            repeat(length) { append(RANDOM_CHARS[secureRandom.nextInt(RANDOM_CHARS.length)]) }
        }

    /**
     * crypto.rs md5_str：小写 hex MD5。
     * **怪癖（已读 crypto.rs 确认）**：空串返回空串，不是标准 md5 的 d41d8cd9…。
     */
    fun md5Str(input: String): String {
        if (input.isEmpty()) return ""
        return md5Hex(input.toByteArray(Charsets.UTF_8))
    }

    /** 原始字节 MD5 小写 hex（无空串怪癖；binary 签名流式等价物）。 */
    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * crypto.rs calc_new_mid：md5(guid) 视为 128 位无符号整数的十进制串；
     * guid 为空时 md5 怪癖返回空串 → "0"。
     */
    fun calcNewMid(guid: String): String {
        val md5Hex = md5Str(guid)
        if (md5Hex.isEmpty()) return "0"
        return BigInteger(md5Hex, 16).toString()
    }

    // ===== KRC 歌词解码（crypto.rs decode_lyrics）=====

    /** crypto.rs decode_lyrics 的 16 字节循环异或 key。 */
    private val KRC_KEY = byteArrayOf(
        64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45,
        206.toByte(), 210.toByte(), 110, 105,
    )

    /**
     * crypto.rs decode_lyrics：base64 解码 → 丢弃前 4 字节 → 16 字节循环 key 异或
     * → zlib 解压 → UTF-8。任何一步失败返回空串。
     */
    fun decodeLyrics(base64Str: String): String {
        if (base64Str.isEmpty()) return ""
        val bytes = try {
            Base64.getDecoder().decode(base64Str)
        } catch (e: IllegalArgumentException) {
            return ""
        }
        if (bytes.size <= 4) return ""
        val krc = ByteArray(bytes.size - 4) { i ->
            (bytes[i + 4].toInt() xor KRC_KEY[i % KRC_KEY.size].toInt()).toByte()
        }
        return try {
            val raw = InflaterInputStream(ByteArrayInputStream(krc)).readBytes()
            // crypto.rs 用 read_to_string：非 UTF-8 即失败返回空串，这里严格解码对齐。
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(raw)).toString()
        } catch (e: Exception) {
            ""
        }
    }

    // ===== AES（crypto.rs Phase 4）=====

    /** crypto.rs AesEncryptResult：密文 + 临时 key 明文。 */
    data class AesEncryptResult(val cipherText: String, val tempKey: String)

    /**
     * crypto.rs aes_encrypt（AES-256-CBC，PKCS7；JCE 的 PKCS5Padding 在 16 字节块上等价）。
     * key+iv 都非空时直接用其 UTF-8 字节（登录 t1/t2/p3），tempKey 回传 key；
     * 否则 tempKey = key（非空时）或随机 16 字符小写，AES key = md5(tempKey) 的
     * 32 字符 hex 作 32 字节，iv = 该 hex 末 16 字符。密文小写 hex。
     */
    fun aesEncrypt(data: String, key: String? = null, iv: String? = null): AesEncryptResult {
        val actualKey: String
        val actualIv: String
        val tempKey: String
        if (!key.isNullOrEmpty() && !iv.isNullOrEmpty()) {
            actualKey = key; actualIv = iv; tempKey = key
        } else {
            tempKey = if (!key.isNullOrEmpty()) key else randomString(16).lowercase()
            val md5k = md5Str(tempKey)
            actualKey = md5k
            actualIv = md5k.substring(md5k.length - 16)
        }
        val cipher = cbc(Cipher.ENCRYPT_MODE, "AES", actualKey.toByteArray(Charsets.UTF_8),
            actualIv.toByteArray(Charsets.UTF_8), data.toByteArray(Charsets.UTF_8))
        return AesEncryptResult(cipher.joinToString("") { "%02x".format(it) }, tempKey)
    }

    /** crypto.rs aes_decrypt（AES-256-CBC，hex 密文，key 为 tempKey 明文）；非法输入抛异常。 */
    fun aesDecrypt(hexData: String, key: String): String {
        val md5k = md5Str(key)
        val iv = md5k.substring(md5k.length - 16)
        val plain = cbc(Cipher.DECRYPT_MODE, "AES", md5k.toByteArray(Charsets.UTF_8),
            iv.toByteArray(Charsets.UTF_8), hexDecode(hexData))
        return String(plain, Charsets.UTF_8)
    }

    /**
     * crypto.rs try_aes_decrypt：同 aesDecrypt，但 hex 非法/长度非 16 倍数/填充非法/
     * 明文非 UTF-8/空 key 时返回 null 不抛。解析不可信上游响应用这个。
     */
    fun tryAesDecrypt(hexData: String, key: String): String? {
        if (key.isEmpty()) return null
        val cipherData = try {
            hexDecode(hexData)
        } catch (e: Exception) {
            return null
        }
        if (cipherData.isEmpty() || cipherData.size % 16 != 0) return null
        val md5k = md5Str(key)
        if (md5k.length < 16) return null
        val iv = md5k.substring(md5k.length - 16)
        val plain = try {
            cbc(Cipher.DECRYPT_MODE, "AES", md5k.toByteArray(Charsets.UTF_8),
                iv.toByteArray(Charsets.UTF_8), cipherData)
        } catch (e: Exception) {
            return null
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(plain)).toString()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * crypto.rs playlist_aes_encrypt（AES-128-CBC，base64 密文）。
     * key 缺省随机 6 字符小写；encryptKey = md5(key) 前 16 字符，iv = 后 16 字符。
     * [key] 显式传入仅为单测黄金向量确定性，生产调用不传。
     */
    fun playlistAesEncrypt(json: String, key: String? = null): AesEncryptResult {
        val actualKey = key ?: randomString(6).lowercase()
        val md5k = md5Str(actualKey)
        val cipher = cbc(Cipher.ENCRYPT_MODE, "AES",
            md5k.substring(0, 16).toByteArray(Charsets.UTF_8),
            md5k.substring(16, 32).toByteArray(Charsets.UTF_8),
            json.toByteArray(Charsets.UTF_8))
        return AesEncryptResult(Base64.getEncoder().encodeToString(cipher), actualKey)
    }

    /** crypto.rs playlist_aes_decrypt（AES-128-CBC，base64 密文）；非法输入抛异常。 */
    fun playlistAesDecrypt(base64Data: String, key: String): String {
        val md5k = md5Str(key)
        val plain = cbc(Cipher.DECRYPT_MODE, "AES",
            md5k.substring(0, 16).toByteArray(Charsets.UTF_8),
            md5k.substring(16, 32).toByteArray(Charsets.UTF_8),
            Base64.getDecoder().decode(base64Data))
        return String(plain, Charsets.UTF_8)
    }

    private fun cbc(mode: Int, algorithm: String, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("$algorithm/CBC/PKCS5Padding")
        cipher.init(mode, SecretKeySpec(key, algorithm), IvParameterSpec(iv.copyOf(16)))
        return cipher.doFinal(data)
    }

    private fun hexDecode(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "hex 长度须为偶数" }
        return ByteArray(hex.length / 2) { i ->
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "非法 hex 字符" }
            ((hi shl 4) or lo).toByte()
        }
    }

    // ===== RSA（crypto.rs rsa_encrypt_no_padding / rsa_encrypt_pkcs1）=====

    private fun rsaPublicKey(isLite: Boolean): RSAPublicKey {
        val pem = if (isLite) KgConfig.PUBLIC_LITE_RSA_KEY_PEM else KgConfig.PUBLIC_RSA_KEY_PEM
        val der = Base64.getMimeDecoder().decode(
            pem.lineSequence().filter { !it.startsWith("-----") }.joinToString("")
        )
        return KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(der)) as RSAPublicKey
    }

    /**
     * crypto.rs rsa_encrypt_no_padding：裸 RSA 模幂（无 padding）。
     * 明文右填充 0 到 key_size 字节作大端无符号整数 m，c = m^e mod n，
     * 结果左填充 0 到 key_size 字节，输出小写 hex（调用方按需 uppercase）。
     */
    fun rsaEncryptNoPadding(data: String, isLite: Boolean = true): String {
        val pub = rsaPublicKey(isLite)
        val keySize = (pub.modulus.bitLength() + 7) / 8
        val dataBytes = data.toByteArray(Charsets.UTF_8)
        val padded = ByteArray(keySize)
        dataBytes.copyInto(padded, 0, 0, minOf(dataBytes.size, keySize))
        val m = BigInteger(1, padded)
        val c = m.modPow(pub.publicExponent, pub.modulus)
        val res = c.toByteArray()
        val out = ByteArray(keySize)
        // BigInteger.toByteArray 可能带符号前导 0；取末 keySize 字节等价 crypto.rs 左填充。
        val copyLen = minOf(res.size, keySize)
        res.copyInto(out, keySize - copyLen, res.size - copyLen, res.size)
        return out.joinToString("") { "%02x".format(it) }
    }

    /**
     * crypto.rs rsa_encrypt_pkcs1：标准 PKCS#1 v1.5（随机填充，不确定性输出）。
     * 设备注册/歌单删除的 p 参数用。输出小写 hex（调用方 uppercase）。
     */
    fun rsaEncryptPkcs1(data: String, isLite: Boolean = true): String {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, rsaPublicKey(isLite))
        return cipher.doFinal(data.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
