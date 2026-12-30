// 随听入口：主题 + 三窗格壳 + 登录网关接线（AuthApi -> QrAuthGateway）。
package com.suiting.car

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import com.suiting.car.data.SessionStore
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.api.AuthApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.ui.QrAuthException
import com.suiting.car.ui.QrAuthGateway
import com.suiting.car.ui.QrKey
import com.suiting.car.ui.QrPoll
import com.suiting.car.ui.SuiTingShell
import com.suiting.car.ui.theme.SuiTingTheme
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SessionStore(this)
        val session = store.load()
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val gateway = KugouQrGateway(client, session)
        setContent {
            SuiTingTheme(isDark = isSystemInDarkTheme()) {
                SuiTingShell(
                    gateway = gateway,
                    onLoginSuccess = { success ->
                        session.updateAuth(
                            userid = success.userId ?: "0",
                            token = success.token,
                            vipType = session.vipType,
                            vipToken = session.vipToken,
                            t1 = session.t1,
                        )
                        store.save(session)
                    },
                )
            }
        }
    }
}

/** AuthApi 到 UI 网关的适配：状态码原版语义直通（0过期/1待扫/2待确认/4成功）。 */
private class KugouQrGateway(
    private val client: OkHttpClient,
    private val session: KgSession,
) : QrAuthGateway {
    override suspend fun getQrKey(): QrKey =
        when (val r = AuthApi.getQrKey(client, session)) {
            is KgApiResult.Success -> QrKey(key = r.value.key, imageUrl = r.value.imageUrl)
            is KgApiResult.Failure -> throw QrAuthException(
                errorCode = (r.errorCode ?: r.status ?: "QR_KEY_FAILED").toString(),
            )
        }

    override suspend fun check(key: String): QrPoll {
        val r = AuthApi.checkQrStatus(client, session, key)
        return QrPoll(
            status = r.status,
            token = r.token,
            userId = r.userId,
            nickname = r.nickname,
            avatar = r.avatar,
            errorCode = r.errorCode?.toString(),
        )
    }
}
