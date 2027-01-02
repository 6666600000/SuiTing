// 手机版自查修复批B 单测：换一批轮换窗口（中2）、
// 播放错误上提判定（中1）。
package com.suiting.car.ui.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuditBatchBTest {

    // 中2：偏移推进真换一批，同池不同窗口
    @Test
    fun rotationWindowAdvancesToDifferentSongs() {
        val pool = (1..18).map { "s$it" }
        val first = phoneRotatedWindow(pool, 0, PHONE_RECOMMENDED_WINDOW)
        val offset = phoneNextRotationOffset(
            0,
            PHONE_RECOMMENDED_WINDOW,
            pool.size,
        )
        val second = phoneRotatedWindow(pool, offset, PHONE_RECOMMENDED_WINDOW)
        assertEquals(6, first.size)
        assertEquals(6, offset)
        assertEquals(listOf("s7", "s8", "s9", "s10", "s11", "s12"), second)
        assertTrue(first.intersect(second.toSet()).isEmpty())
    }

    // 中2：池尾窗口绕回头部，偏移绕回不越界
    @Test
    fun rotationWindowWrapsAtPoolEnd() {
        val pool = (1..15).map { "s$it" }
        assertEquals(
            listOf("s13", "s14", "s15", "s1", "s2", "s3"),
            phoneRotatedWindow(pool, 12, 6),
        )
        assertEquals(3, phoneNextRotationOffset(12, 6, 15))
        // 刷新后池变小、旧偏移越界：取模归一不崩
        assertEquals(
            listOf("s3", "s4", "s5", "s6", "s7", "s8"),
            phoneRotatedWindow((1..10).map { "s$it" }, 12, 6),
        )
    }

    // 中2：池不大于窗口无可换，整池返回且偏移恒 0
    @Test
    fun rotationWindowSmallPoolStaysWhole() {
        val pool = listOf("a", "b", "c")
        assertEquals(pool, phoneRotatedWindow(pool, 6, 6))
        assertEquals(0, phoneNextRotationOffset(0, 6, 3))
        assertEquals(0, phoneNextRotationOffset(0, 6, 6))
        assertTrue(phoneRotatedWindow(emptyList<String>(), 0, 6).isEmpty())
    }

    // 中1：错误上提常驻层判定——有错误必弹、无/空不弹
    @Test
    fun playbackErrorNoticeDecision() {
        assertEquals(
            "播放失败，已跳下一首",
            phonePlaybackErrorNotice("播放失败，已跳下一首"),
        )
        assertNull(phonePlaybackErrorNotice(null))
        assertNull(phonePlaybackErrorNotice(""))
    }
}
