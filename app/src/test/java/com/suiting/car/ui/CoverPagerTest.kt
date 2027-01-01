package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverPagerTest {
    @Test
    fun decisionThresholdAndFling() {
        // 72dp 阈值（旧过半页 168dp 太难滑）
        assertEquals(1, coverPagerDecision(-73f))
        assertEquals(-1, coverPagerDecision(73f))
        assertEquals(0, coverPagerDecision(-72f))
        assertEquals(0, coverPagerDecision(0f))
        // 甩速切歌
        assertEquals(1, coverPagerDecision(-20f, -400f))
        assertEquals(-1, coverPagerDecision(20f, 400f))
        assertEquals(0, coverPagerDecision(-20f, -300f))
    }

    @Test
    fun rotateKeepsCenterPixel() {
        val urls = Triple("a", "b", "c")
        // 落位 -1 页时 c 在中心；轮转+归零后 c 仍在中心
        assertEquals(Triple("b", "c", ""), coverPagerRotate(urls, 1))
        assertEquals(Triple("", "a", "b"), coverPagerRotate(urls, -1))
        assertEquals(urls, coverPagerRotate(urls, 0))
    }

    @Test
    fun slotsAreOnePageApart() {
        assertEquals(-320f, coverPagerSlotDp(-1, 0f, 320f), 0.01f)
        assertEquals(0f, coverPagerSlotDp(0, 0f, 320f), 0.01f)
        assertEquals(320f, coverPagerSlotDp(1, 0f, 320f), 0.01f)
        // 拖 -160：当前与下一首各露一半，无缝无重叠
        assertEquals(-160f, coverPagerSlotDp(0, -160f, 320f), 0.01f)
        assertEquals(160f, coverPagerSlotDp(1, -160f, 320f), 0.01f)
    }
}
