// 随听入口：主题 + 三窗格壳 + 登录网关 + 播放引擎装配。
// S-12 t1 刷新链时机：冷启恢复登录态后主动刷新；扫码登录成功后刷新补 t1
// （auth_controller.dart 两处口径）；会话失效重放在 KgClient。
package com.suiting.car

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.suiting.car.data.SessionStore
import com.suiting.car.kugou.KgSession
import com.suiting.car.kugou.api.AuthApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerHub
import com.suiting.car.ui.QrAuthGateway
import com.suiting.car.ui.QrKey
import com.suiting.car.ui.QrPoll
import com.suiting.car.ui.SuiTingShell
import com.suiting.car.ui.theme.SuiTingTheme
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // edge-to-edge 后 WindowInsets.safeDrawing 真实上报，Shell 画布据此避让状态栏/导航栏/dock
        enableEdgeToEdge()
        requestNotificationPermission()
        val engine = PlayerHub.getOrCreate(this)
        val kg = engine.kgClientRef
        val store = SessionStore(this)
        val session = kg.session
        if (session.isLoggedIn) {
            lifecycleScope.launch { kg.refreshSession() }
        }
        val gateway = KugouQrGateway(kg.http, session)
        setContent {
            SuiTingTheme(isDark = isSystemInDarkTheme()) {
                SuiTingShell(
                    gateway = gateway,
                    engine = engine,
                    onLoginSuccess = { poll ->
                        session.updateAuth(
                            userid = poll.userId ?: "0",
                            token = poll.token ?: "",
                            vipType = session.vipType,
                            vipToken = session.vipToken,
                            t1 = session.t1,
                        )
                        store.save(session)
                        // C-M12：登录换号清旧取流缓存
                        engine.clearResolveCaches()
                        // 登录响应带 nickname/pic，立即持久化，
                        // 首页/设置/资料库首帧即显真实头像
                        val prefs = com.suiting.car.data
                            .PlayerPrefs(this@MainActivity)
                        poll.nickname?.let { prefs.accountNickname = it }
                        poll.avatar?.let { prefs.accountAvatarUrl = it }
                        lifecycleScope.launch { kg.refreshSession() }
                    },
                )
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1,
            )
        }
    }
}

/** AuthApi 到 UI 网关的适配：状态码原版语义直通（0过期/1待扫/2待确认/4成功）。 */
private class KugouQrGateway(
    private val client: OkHttpClient,
    private val session: KgSession,
) : QrAuthGateway {
    override suspend fun fetchQrKey(): QrKey =
        when (val r = AuthApi.getQrKey(client, session)) {
            is KgApiResult.Success -> QrKey(key = r.value.key, imageUrl = r.value.imageUrl)
            is KgApiResult.Failure -> throw IllegalStateException(
                "获取二维码失败 错误码 ${r.errorCode} status=${r.status}",
            )
        }

    override suspend fun sendSmsCode(mobile: String) {
        when (val r = AuthApi.sendSmsCode(client, session, mobile)) {
            is KgApiResult.Success -> Unit
            is KgApiResult.Failure -> throw IllegalStateException(
                "发送验证码失败 错误码 ${r.errorCode} status=${r.status}",
            )
        }
    }

    override suspend fun loginByMobile(
        mobile: String,
        code: String,
        userid: String?,
    ): AuthApi.MobileLoginResult =
        AuthApi.loginByMobile(client, session, mobile, code, userid)

    override suspend fun pollQr(key: String): QrPoll {
        val r = AuthApi.checkQrStatus(client, session, key)
        return QrPoll(
            status = r.status,
            token = r.token,
            userId = r.userId,
            nickname = r.nickname,
            avatar = r.avatar,
            errorCode = r.errorCode,
        )
    }
}
