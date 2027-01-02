// 手机版批1 单测：宽度断点切换 + 迷你条进度比例。
package com.suiting.car.ui.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneShellTest {

    @Test
    fun phoneWidthBelowBreakpoint() {
        assertTrue(isPhoneWidth(400f))
        assertTrue(isPhoneWidth(599.9f))
    }

    @Test
    fun carWidthAtAndAboveBreakpoint() {
        assertFalse(isPhoneWidth(600f))
        assertFalse(isPhoneWidth(1280f))
    }

    @Test
    fun miniProgressFractionClamps() {
        assertEquals(0f, miniProgressFraction(1000, 0), 0.001f)
        assertEquals(0f, miniProgressFraction(0, 200000), 0.001f)
        assertEquals(0.5f, miniProgressFraction(100000, 200000), 0.001f)
        assertEquals(1f, miniProgressFraction(300000, 200000), 0.001f)
    }
}
