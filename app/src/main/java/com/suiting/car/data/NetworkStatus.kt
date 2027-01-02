// 离线感知（手机版自查修复批E，状态态结论）：全 App 此前无离线判定，
// 离线与服务端错误同文案「检查网络后重试」。最小判定：错误发生时同步查
// ConnectivityManager 当前网络（ACCESS_NETWORK_STATE 已在 manifest，
// minSdk 24，activeNetwork/getNetworkCapabilities 均为 API 23+）。
// 不要求 NET_CAPABILITY_VALIDATED：车机热点/ captive 场景未验证也可能
// 真能通，要求 VALIDATED 会把在线误报离线；无活跃网络或无 INTERNET
// 能力才判离线。文案纯函数单测覆盖，双端共用同一出口。
package com.suiting.car.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object NetworkStatus {
    @Volatile
    private var appContext: Context? = null

    /** 幂等初始化（PlayerHub 建引擎 + Shell 各调一次，存 applicationContext）。 */
    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    /**
     * 当前是否在线。未初始化/查询异常时按在线处理（不把未知误报离线，
     * 文案走服务端口径，与旧行为一致）。
     */
    fun isOnline(): Boolean {
        val context = appContext ?: return true
        return runCatching {
            val manager = context.getSystemService(
                Context.CONNECTIVITY_SERVICE,
            ) as? ConnectivityManager ?: return true
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network)
                ?: return false
            capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET,
            )
        }.getOrDefault(true)
    }
}

/** 离线/服务端错误文案（纯函数）：action 不带「失败」后缀，如「歌单加载」。 */
internal fun networkErrorText(action: String, online: Boolean): String =
    if (online) {
        "${action}失败，服务暂时不可用，稍后重试"
    } else {
        "${action}失败，当前无网络连接，联网后重试"
    }

/** 按当前网络状态生成错误文案（双端所有「检查网络后重试」旧文案统一走此）。 */
fun loadFailureText(action: String): String =
    networkErrorText(action, NetworkStatus.isOnline())

/** 无动作名的离线/服务端提示（空态副标题等，纯函数）。 */
internal fun networkHintText(online: Boolean): String =
    if (online) {
        "服务暂时不可用，稍后重试"
    } else {
        "当前无网络连接，联网后重试"
    }

fun networkHintText(): String = networkHintText(NetworkStatus.isOnline())
