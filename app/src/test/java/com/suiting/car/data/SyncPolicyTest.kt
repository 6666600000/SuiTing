// 自查 B 段单测：同步开关两态门控（高严重度 6）。
package com.suiting.car.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPolicyTest {

    @Test
    fun syncOnAllowsAutoAndManual() {
        assertTrue(shouldSync(syncEnabled = true, manual = false))
        assertTrue(shouldSync(syncEnabled = true, manual = true))
    }

    @Test
    fun syncOffStopsAutoButManualStillWorks() {
        // 关掉真停：自动刷新入口不放行
        assertFalse(shouldSync(syncEnabled = false, manual = false))
        // 手动同步键/重试仍放行，开关不把同步键变假控件
        assertTrue(shouldSync(syncEnabled = false, manual = true))
    }
}
