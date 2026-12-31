// 会话失效自动刷新重放。规格出处：rust/src/engine.rs request /
// refresh_after_session_invalid（status=0+20xxx → single-flight 刷新 →
// 拿到新凭证才重放一次；刷新失败保持原失败响应；并发共享同一次刷新）。
// 登录类请求（扫码/刷新本身）不走本类，避免递归。
package com.suiting.car.kugou

import com.google.gson.JsonElement
import com.suiting.car.kugou.api.TokenRefresh
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient

class KgClient(
    val http: OkHttpClient,
    val session: KgSession,
    /** 刷新成功写回会话后回调落盘（SessionStore.save）。 */
    private val onSessionUpdated: () -> Unit = {},
) {
    private val refreshGate = Mutex()

    /** 发送请求；会话失效时刷新 token 后重放一次（请求须可重建，签名含时间戳）。 */
    suspend fun send(build: () -> KgRequest): JsonElement {
        val failedToken = session.token
        val result = KgTransport.send(http, session, build())
        if (!TokenRefresh.isSessionInvalid(result)) return result
        val refreshed = refreshAfterInvalid(failedToken)
        return if (refreshed) KgTransport.send(http, session, build()) else result
    }

    /**
     * 冷启恢复 / 扫码无 t1 时的主动刷新（auth_controller.dart 两处时机）。
     * 未登录直接返回 false；失败不抛错、不动会话。
     */
    suspend fun refreshSession(): Boolean {
        if (!session.isLoggedIn) return false
        return refreshGate.withLock { doRefresh() }
    }

    private suspend fun refreshAfterInvalid(failedToken: String): Boolean {
        // 快路径：失败请求在途期间并发请求已刷新（token 已变），直接重放。
        if (session.token != failedToken && session.isLoggedIn) return true
        return refreshGate.withLock {
            if (session.token != failedToken && session.isLoggedIn) {
                true
            } else {
                doRefresh()
            }
        }
    }

    private suspend fun doRefresh(): Boolean {
        val update = runCatching { TokenRefresh.refresh(http, session) }.getOrNull()
            ?: return false
        session.updateAuth(
            userid = update.userid,
            token = update.token,
            vipType = update.vipType,
            vipToken = update.vipToken,
            t1 = update.t1,
        )
        onSessionUpdated()
        return true
    }
}
