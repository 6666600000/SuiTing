// 通知权限（手机版自查修复批E 中9）：首次真播放时请求一次，
// 但仅 Activity resumed（前台）时才请求并消耗机会——后台开播
// （方控/蓝牙/自动播放）触发时系统无弹窗，旧版先置已请求把机会
// 白白消耗。拒绝后双端设置页同口径引导行跳系统设置（手机
// 「歌词与通知」/车机「车载歌词」共用本文件引导卡）。
package com.suiting.car.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Notifications

/**
 * 是否应发起通知权限请求（纯函数单测）：播放中 + 未请求过 +
 * Activity 前台 resumed + SDK>=33 + 未授予，五者全成立才请求。
 * 后台触发返回 false 且调用方不得置已请求，回前台仍可请求。
 */
internal fun shouldRequestNotificationPermission(
    isPlaying: Boolean,
    alreadyRequested: Boolean,
    activityResumed: Boolean,
    sdkInt: Int,
    granted: Boolean,
): Boolean = isPlaying && !alreadyRequested && activityResumed &&
    sdkInt >= 33 && !granted

/** 当前通知权限是否已授予（SDK<33 无此权限恒 true）。 */
internal fun notificationPermissionGranted(
    context: android.content.Context,
): Boolean = android.os.Build.VERSION.SDK_INT < 33 ||
    androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.POST_NOTIFICATIONS,
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED

/**
 * 通知权限未开启引导卡（双端共用，拒绝后补引导行）：
 * 已授予时不渲染；从系统设置返回（ON_RESUME）自动重查重组消失。
 * minHeightDp 手机传 57 档、车机默认 64 档。
 */
@Composable
fun NotificationPermissionGuideCard(
    onNotice: (String) -> Unit,
    minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP,
) {
    val context = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner =
        androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver {
                _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val granted = remember(resumeTick) {
        notificationPermissionGranted(context)
    }
    if (granted) return
    SettingsCard(title = "通知权限") {
        SettingsNavRow(
            minHeightDp = minHeightDp,
            icon = Symbols.Material.Rounded.Filled.Notifications,
            title = "通知权限未开启",
            subtitle = "锁屏与通知栏媒体卡不显示，点按去系统设置开启",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(
                            android.provider.Settings
                                .ACTION_APP_NOTIFICATION_SETTINGS,
                        ).putExtra(
                            android.provider.Settings
                                .EXTRA_APP_PACKAGE,
                            context.packageName,
                        ),
                    )
                }.onFailure {
                    onNotice("无法打开系统通知设置")
                }
            },
        )
    }
}

/** Activity 是否 resumed（前台）状态跟踪，供权限请求时机判定。 */
@Composable
internal fun rememberActivityResumed(): Boolean {
    val lifecycleOwner =
        androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(
                androidx.lifecycle.Lifecycle.State.RESUMED,
            ),
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver {
                _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME ->
                    resumed = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE ->
                    resumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return resumed
}
