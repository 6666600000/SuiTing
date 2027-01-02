// 手机版批1 单测：宽度断点切换 + 迷你条进度比例。
// 自查批A 中3：notice seq 同文案重弹。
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

    // 中3：同文案连续触发 seq 自增，LaunchedEffect 键变化重弹
    @Test
    fun noticeSeqIncrementsForSameText() {
        val first = nextPhoneNotice(null, "已经是最后一首")
        val second = nextPhoneNotice(first, "已经是最后一首")
        assertEquals(1, first.seq)
        assertEquals(2, second.seq)
        assertEquals(first.text, second.text)
        assertFalse(first == second)
    }

    @Test
    fun miniProgressFractionClamps() {
        assertEquals(0f, miniProgressFraction(1000, 0), 0.001f)
        assertEquals(0f, miniProgressFraction(0, 200000), 0.001f)
        assertEquals(0.5f, miniProgressFraction(100000, 200000), 0.001f)
        assertEquals(1f, miniProgressFraction(300000, 200000), 0.001f)
    }
}
