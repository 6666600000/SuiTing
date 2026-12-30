// 会话加密落盘：AndroidKeyStore AES-GCM，密文存 SharedPreferences。
package com.suiting.car.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.suiting.car.kugou.KgSession
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SessionStore(context: Context) {
    /** S-06：有密文但解密失败（密钥失效）与从未登录区分。 */
    var loadFailed: Boolean = false
        private set
    private val prefs = context.getSharedPreferences("suiting_session", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun save(session: KgSession) {
        val plain = listOf(
            session.userid, session.token, session.vipType, session.vipToken,
            session.dfid, session.mid, session.uuid,
            session.installDev, session.installMac, session.installGuid, session.t1,
        ).joinToString("\n")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ct = Base64.encodeToString(cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
        prefs.edit().putString("iv", iv).putString("ct", ct).commit() // S-07 关键写入同步落盘
    }

    fun load(): KgSession {
        val session = KgSession()
        val iv = prefs.getString("iv", null)
        val ct = prefs.getString("ct", null)
        if (iv != null && ct != null) {
            val ok = runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE, key(),
                    GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)),
                )
                val parts = String(cipher.doFinal(Base64.decode(ct, Base64.NO_WRAP))).split("\n")
                if (parts.size == 11) {
                    session.userid = parts[0]; session.token = parts[1]
                    session.vipType = parts[2]; session.vipToken = parts[3]
                    session.dfid = parts[4]; session.mid = parts[5]; session.uuid = parts[6]
                    session.installDev = parts[7]; session.installMac = parts[8]
                    session.installGuid = parts[9]; session.t1 = parts[10]
                }
            }.isSuccess
            loadFailed = !ok
        }
        val before = listOf(session.installGuid, session.installMac, session.installDev, session.mid)
        session.normalize()
        // S-05：新生成设备指纹立即回存，冷启不变
        if (before != listOf(session.installGuid, session.installMac, session.installDev, session.mid)) {
            save(session)
        }
        return session
    }

    companion object { private const val ALIAS = "suiting_session_key" }
}
