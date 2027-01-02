// 批3动画高：抓取接管/落位方向/队列整行/按压分档/封面阻力纯函数单测。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimationBatch3Test {

    @Test
    fun carouselGrabContinuesFromCurrentProgress() {
        // 动画中途抓取：以当前进度 0.6 为起点叠加拖拽，不瞬跳归零
        assertEquals(0.6f, carouselGrabProgress(0.6f, 0f, 156f), 0.001f)
        // 继续左拖 78dp（半程）→ 1.1 软阻力后约 1.025
        val p = carouselGrabProgress(0.6f, -78f, 156f)
        assertTrue(p in 1.0f..1.05f)
        // 反向拖回过零
        assertTrue(carouselGrabProgress(0.6f, 156f, 156f) < 0f)
        // 极端过拉钳 1.15
        assertEquals(1.15f, carouselGrabProgress(0f, -10000f, 156f), 0.001f)
    }

    @Test
    fun carouselSettleVelocityWins() {
        // 反向 fling 优先于位移
        assertEquals(-1, carouselSettleDirection(0.8f, 400f, 0.3f))
        assertEquals(1, carouselSettleDirection(-0.8f, -400f, 0.3f))
        // 无甩速按进度阈值
        assertEquals(1, carouselSettleDirection(0.31f, 0f, 0.3f))
        assertEquals(0, carouselSettleDirection(0.3f, 0f, 0.3f))
        assertEquals(-1, carouselSettleDirection(-0.31f, 0f, 0.3f))
    }

    @Test
    fun queueDragHalfRowAndNeighborShift() {
        // 半行 37dp 换格（旧版须拖满 74dp）
        assertEquals(1, queueDragTargetDelta(38f, 74f))
        assertEquals(0, queueDragTargetDelta(36f, 74f))
        assertEquals(-1, queueDragTargetDelta(-38f, 74f))
        assertEquals(2, queueDragTargetDelta(120f, 74f))
        // 邻行让位：from=1 target=3，2/3 行上移一格，其余不动
        assertEquals(-74f, queueNeighborShiftPx(2, 1, 3, 74f, true), 0.001f)
        assertEquals(-74f, queueNeighborShiftPx(3, 1, 3, 74f, true), 0.001f)
        assertEquals(0f, queueNeighborShiftPx(4, 1, 3, 74f, true), 0.001f)
        assertEquals(0f, queueNeighborShiftPx(1, 1, 3, 74f, true), 0.001f)
        // 向上拖 from=3 target=1，1/2 行下移
        assertEquals(74f, queueNeighborShiftPx(1, 3, 1, 74f, true), 0.001f)
        assertEquals(74f, queueNeighborShiftPx(2, 3, 1, 74f, true), 0.001f)
        // 未拖拽不让位
        assertEquals(0f, queueNeighborShiftPx(2, 1, 3, 74f, false), 0.001f)
    }

    @Test
    fun pressScaleTieredByWidth() {
        assertEquals(0.94f, pressTargetScale(48f), 0.001f)
        assertEquals(0.94f, pressTargetScale(0f), 0.001f)
        // 443dp 主卡缩量封顶约 6dp → 0.986
        assertEquals(0.986f, pressTargetScale(443f), 0.002f)
        // 240dp 卡约 0.975
        assertEquals(0.975f, pressTargetScale(240f), 0.002f)
    }

    @Test
    fun coverDecisionVelocityPriorityAndResistance() {
        // 左拖 100dp 但右甩 400dp/s → 上一首（旧 OR 逻辑误切下一首）
        assertEquals(-1, coverPagerDecision(-100f, 400f))
        assertEquals(1, coverPagerDecision(100f, -400f))
        assertEquals(1, coverPagerDecision(-73f, 0f))
        // 无下一首左拖阻力衰减
        assertEquals(-35f, coverPagerDragOffset(-100f, 336f, false, true), 0.001f)
        assertEquals(35f, coverPagerDragOffset(100f, 336f, true, false), 0.001f)
        // 有邻位直跟钳一页
        assertEquals(-336f, coverPagerDragOffset(-500f, 336f, true, true), 0.001f)
    }

    @Test
    fun sheetOfficialThresholdsAndDampen() {
        // 官方 56dp / 125dp/s（density=2 → 112px / 250px/s）
        assertTrue(sheetDragShouldClose(113f, 800f, 0f, 2f))
        assertTrue(!sheetDragShouldClose(112f, 800f, 0f, 2f))
        assertTrue(sheetDragShouldClose(0f, 800f, 251f, 2f))
        assertTrue(!sheetDragShouldClose(0f, 800f, -1000f, 2f))
        // 上拖阻力衰减
        assertEquals(-30f, sheetDragDisplayOffset(-100f), 0.001f)
        assertEquals(100f, sheetDragDisplayOffset(100f), 0.001f)
    }
}
