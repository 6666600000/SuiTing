// 黄金向量：全部独立复算，不从旧代码抄。
// 复算方法：Python hashlib.md5 / int(md5hex,16) / zlib+base64 构造 KRC /
// openssl enc -aes-256-cbc|-aes-128-cbc（key/iv 为 ASCII 字节的 hex）/
// Python pow(m, e, n)（n/e 由 openssl pkey 解析 config.rs Lite 公钥 PEM 后 DER 手工解出）。
package com.suiting.car.kugou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KgGoldenVectorTest {

    @Test
    fun md5VectorsAndEmptyQuirk() {
        // crypto.rs 怪癖：空串返回空串（标准 md5 为 d41d8cd98f00b204e9800998ecf8427e）
        assertEquals("", KgCrypto.md5Str(""))
        // hashlib.md5(b"abc")
        assertEquals("900150983cd24fb0d6963f7d28e17f72", KgCrypto.md5Str("abc"))
        // hashlib.md5(b"suiting")
        assertEquals("10bf3b3f694908ee3484f766993e7987", KgCrypto.md5Str("suiting"))
    }

    @Test
    fun postSignatureVector() {
        // hashlib.md5(LITE_SALT + "a=1b=2" + '{"x":1}' + LITE_SALT)
        val params = mapOf("b" to "2", "a" to "1")
        assertEquals(
            "0cc24ebed44f4ec5933d487656c75695",
            KgSigner.calcPostSignature(params, "{\"x\":1}", KgConfig.LITE_SALT),
        )
        // 空 body 不附加：hashlib.md5(LITE_SALT + "a=1b=2" + LITE_SALT)
        assertEquals(
            "bc040a436f0cfec4f1489d8c8674833f",
            KgSigner.calcPostSignature(params, "", KgConfig.LITE_SALT),
        )
    }

    @Test
    fun binarySignatureVector() {
        // hashlib.md5(LITE_SALT + b"a=1" + bytes([0,1,2,255]) + LITE_SALT)
        assertEquals(
            "d09cfab4ba2c72ce725b372c97c94161",
            KgSigner.calcPostSignatureBinary(
                mapOf("a" to "1"), byteArrayOf(0, 1, 2, 0xFF.toByte()), KgConfig.LITE_SALT
            ),
        )
    }

    @Test
    fun webSignatureVector() {
        // hashlib.md5(WEB_SALT + "appid=1001plat=4" + WEB_SALT)
        assertEquals(
            "83fd159ff6dc0d10edea66b86bf497e8",
            KgSigner.calcWebQrSignature(mapOf("plat" to "4", "appid" to "1001")),
        )
    }

    @Test
    fun v5LoginOfficialCloudKeyVectors() {
        // hashlib.md5("ABCDEF0123456789" + V5_KEY_SALT + "3116" + "123456789" + "98765")
        assertEquals("6148cfed57d4b269bcfd145077d34296",
            KgSigner.calcV5Key("ABCDEF0123456789", "98765", "123456789"))
        // hashlib.md5("3116" + LITE_SALT + "11440" + "1700000000000")
        assertEquals("d0ea4884a9807886a7c7e582cda713fa", KgSigner.calcLoginKey(1_700_000_000_000))
        // hashlib.md5("1005" + OFFICIAL_SALT + "20489" + "1700000000000")
        assertEquals("a16d61ca1308a00264f488e64029b29a", KgSigner.calcOfficialKey(1_700_000_000_000))
        // hashlib.md5("musicclound" + "HASH123" + "42" + cloud salt)
        assertEquals("44e97a15366c4ac5c6e8b7957c7baf99", KgSigner.calcCloudKey("HASH123", 42))
    }

    @Test
    fun calcNewMidVector() {
        // int(hashlib.md5(b"testdfid").hexdigest(), 16)
        assertEquals("199995946986794682085318826601228660391", KgCrypto.calcNewMid("testdfid"))
        // 空 guid 走 md5 空串怪癖 → "0"
        assertEquals("0", KgCrypto.calcNewMid(""))
    }

    @Test
    fun aes256ExplicitKeyVector() {
        // openssl enc -aes-256-cbc -K hex("5e4ef500e9597fe004bd09a46d8add98")
        //   -iv hex("04bd09a46d8add98") <<< "|1700000000000"（无换行）
        val enc = KgCrypto.aesEncrypt(
            "|1700000000000", "5e4ef500e9597fe004bd09a46d8add98", "04bd09a46d8add98"
        )
        assertEquals("7586bc68c78aa9b94609abd54a220dbe", enc.cipherText)
        assertEquals("5e4ef500e9597fe004bd09a46d8add98", enc.tempKey)
    }

    @Test
    fun aes256TempKeyPathVectorAndRoundtrip() {
        // tempKey="abcdefghijklmnop"：md5=1d64dce239c4437b7736041db089e1b9，
        // key=该 hex 全串，iv=末 16 字符 7736041db089e1b9；
        // openssl enc -aes-256-cbc 对 "hello suit" 的密文：
        val enc = KgCrypto.aesEncrypt("hello suit", key = "abcdefghijklmnop")
        assertEquals("7efa8510b9ec01fec646fc072ffb77d3", enc.cipherText)
        assertEquals("hello suit", KgCrypto.aesDecrypt(enc.cipherText, enc.tempKey))
        assertEquals("hello suit", KgCrypto.tryAesDecrypt(enc.cipherText, enc.tempKey))
        // try 版非法输入返回 null 不抛
        assertNull(KgCrypto.tryAesDecrypt("not-hex", "key"))
        assertNull(KgCrypto.tryAesDecrypt("", "key"))
        assertNull(KgCrypto.tryAesDecrypt("00".repeat(15), "key"))
        assertNull(KgCrypto.tryAesDecrypt("00".repeat(16), ""))
    }

    @Test
    fun playlistAes128VectorAndRoundtrip() {
        // key="abc123"：md5=e99a18c428cb38d5f260853678922e03，
        // encryptKey=前16 e99a18c428cb38d5，iv=后16 f260853678922e03；
        // openssl enc -aes-128-cbc 对 '{"brand":"Redmi"}' 的密文 base64：
        val enc = KgCrypto.playlistAesEncrypt("{\"brand\":\"Redmi\"}", key = "abc123")
        assertEquals("cNsZtufnZzZF7bs4v8AyqLkcE/A3WNXCWBsh67nJoZM=", enc.cipherText)
        assertEquals("abc123", enc.tempKey)
        assertEquals("{\"brand\":\"Redmi\"}", KgCrypto.playlistAesDecrypt(enc.cipherText, "abc123"))
    }

    @Test
    fun krcDecodeVector() {
        // Python 构造：zlib.compress(b"[00:01.00]hello krc") 与 16 字节 key 循环异或，
        // 前置 4 字节 "KRC1" 后 base64。
        assertEquals(
            "[00:01.00]hello krc",
            KgCrypto.decodeLyrics("S1JDMTjb6kFugkZ3hQUBpQOao6CJEKlZFDR0dRgzhw=="),
        )
        assertEquals("", KgCrypto.decodeLyrics(""))
        assertEquals("", KgCrypto.decodeLyrics("!!!not-base64!!!"))
    }

    @Test
    fun rsaBareModPowVector() {
        // Python pow(m, 65537, n)：m = b'{"clienttime_ms":1,"key":"abc"}' 右填充 0 到 128 字节大端，
        // n 为 config.rs Lite 公钥模数（openssl pkey 验证 1024 bit）。
        val out = KgCrypto.rsaEncryptNoPadding("{\"clienttime_ms\":1,\"key\":\"abc\"}", isLite = true)
        assertEquals(
            "a2431dc86158ff3d5d4f62efdcb285a43efdc2916d1cbc39acfd49451839cdec" +
                "99d069cafe7f1a90adf86f3483e217ff24254f09ee564b5cf40d972ff14cfef5" +
                "febcb5d0f2b7456683cc7e969a7d8da7b2bf41d0957a2dc798e105956d7d02f" +
                "deff85f20e76b159a677c7940f5f6bf7f5421c6fb6460cdf49812d3a838cc5354",
            out,
        )
    }

    @Test
    fun rsaPkcs1Shape() {
        // PKCS1 随机填充无确定向量，只断言形态：128 字节小写 hex，两次结果不同。
        val data = "{\"aes\":\"abc\",\"uid\":\"0\",\"token\":\"\"}"
        val a = KgCrypto.rsaEncryptPkcs1(data, isLite = true)
        val b = KgCrypto.rsaEncryptPkcs1(data, isLite = true)
        assertEquals(256, a.length)
        assertTrue(a.all { it in '0'..'9' || it in 'a'..'f' })
        assertTrue(a != b)
    }

    @Test
    fun byteOrderSort() {
        // signer.rs byte_order_sort：字节序 A(0x41) < a(0x61) < b(0x62)
        assertEquals("A=2a=3b=1",
            KgSigner.sortedKvConcat(mapOf("b" to "1", "A" to "2", "a" to "3")))
    }
}
