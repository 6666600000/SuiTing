// 手机版自查修复批E 单测（共享层）：通知权限请求判定（中9）、
// clearQueue 快照世代（中10）、离线/服务端错误文案判定。
package com.suiting.car.ui.phone

import com.suiting.car.data.networkErrorText
import com.suiting.car.data.networkHintText
import com.suiting.car.data.queueSnapshotWriteAllowed
import com.suiting.car.ui.shouldRequestNotificationPermission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuditBatchETest {

    // 中9：前台首次播放未授予才请求
    @Test
    fun notificationRequestOnlyForegroundFirstPlay() {
        assertTrue(
            shouldRequestNotificationPermission(
                isPlaying = true, alreadyRequested = false,
                activityResumed = true, sdkInt = 33, granted = false,
            ),
        )
        // 后台开播不请求（不消耗机会，回前台仍可请求）
        assertFalse(
            shouldRequestNotificationPermission(
                isPlaying = true, alreadyRequested = false,
                activityResumed = false, sdkInt = 33, granted = false,
            ),
        )
        // 已请求过（拒绝后）不反复弹，靠设置引导行
        assertFalse(
            shouldRequestNotificationPermission(
                isPlaying = true, alreadyRequested = true,
                activityResumed = true, sdkInt = 33, granted = false,
            ),
        )
        // 未播放不请求（不冷启弹）
        assertFalse(
            shouldRequestNotificationPermission(
                isPlaying = false, alreadyRequested = false,
                activityResumed = true, sdkInt = 33, granted = false,
            ),
        )
        // 已授予 / SDK<33 无此权限不请求
        assertFalse(
            shouldRequestNotificationPermission(
                isPlaying = true, alreadyRequested = false,
                activityResumed = true, sdkInt = 33, granted = true,
            ),
        )
        assertFalse(
            shouldRequestNotificationPermission(
                isPlaying = true, alreadyRequested = false,
                activityResumed = true, sdkInt = 32, granted = false,
            ),
        )
    }

    // 中10：清队列后旧世代快照写不落盘，新世代正常
    @Test
    fun clearQueueGenerationInvalidatesStaleSnapshot() {
        // 播放中写快照世代5，清队列递增到6：旧写作废
        assertFalse(queueSnapshotWriteAllowed(5L, 6L))
        // 清队列自身的 remove 世代6 可落盘
        assertTrue(queueSnapshotWriteAllowed(6L, 6L))
        // 清后新队列写世代7 在当前7 时可落盘
        assertTrue(queueSnapshotWriteAllowed(7L, 7L))
        // 更晚的清（世代8）使7的写也作废
        assertFalse(queueSnapshotWriteAllowed(7L, 8L))
    }

    // 离线感知：离线/服务端文案区分，双端同口径
    @Test
    fun offlineVsServerErrorWording() {
        assertEquals(
            "歌单加载失败，当前无网络连接，联网后重试",
            networkErrorText("歌单加载", online = false),
        )
        assertEquals(
            "歌单加载失败，服务暂时不可用，稍后重试",
            networkErrorText("歌单加载", online = true),
        )
        assertEquals(
            "当前无网络连接，联网后重试",
            networkHintText(online = false),
        )
        assertEquals(
            "服务暂时不可用，稍后重试",
            networkHintText(online = true),
        )
    }
}
