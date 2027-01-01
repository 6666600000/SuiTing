// 首页轮播单测：横滑判定 + 批2 槽位布局/退化/宽度钳制。
// 回归背景：0.7.7 轮播无横滑手势，右滑被下拉刷新抢走。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselSwipeTest {

    private val threshold = 48f

    @Test
    fun swipeLeftGoesNext() {
        assertEquals(1, carouselSwipeTarget(0, 5, -80f, threshold))
        assertEquals(3, carouselSwipeTarget(2, 5, -48f, threshold))
    }

    @Test
    fun swipeRightGoesPrevious() {
        assertEquals(1, carouselSwipeTarget(2, 5, 80f, threshold))
        assertEquals(0, carouselSwipeTarget(1, 5, 48f, threshold))
    }

    @Test
    fun wrapsAroundBothEnds() {
        assertEquals(0, carouselSwipeTarget(4, 5, -80f, threshold))
        assertEquals(4, carouselSwipeTarget(0, 5, 80f, threshold))
    }

    @Test
    fun belowThresholdDoesNotSwitch() {
        assertNull(carouselSwipeTarget(2, 5, -47f, threshold))
        assertNull(carouselSwipeTarget(2, 5, 47f, threshold))
        assertNull(carouselSwipeTarget(2, 5, 0f, threshold))
    }

    @Test
    fun slotLayoutThreeCardsMainLeft() {
        // 批2 N1：pane756 gap12 flex1.9/.62，主443/small144.5，主卡左置
        val main = carouselSlot(0, 3)
        val small1 = carouselSlot(1, 3)
        val small2 = carouselSlot(2, 3)
        assertEquals(0f, main.xDp, 0.01f)
        assertEquals(443f, main.widthDp, 0.5f)
        assertEquals(144.5f, small1.widthDp, 0.5f)
        assertEquals(144.5f, small2.widthDp, 0.5f)
        assertEquals(main.widthDp + 12f, small1.xDp, 0.01f)
        assertEquals(756f, small2.xDp + small2.widthDp, 0.01f)
        // ≥4 张静止构图同 3 张三槽
        assertEquals(main, carouselSlot(0, 5))
        assertEquals(small2, carouselSlot(2, 5))
    }

    @Test
    fun slotLayoutDegenerateSizes() {
        // 批2 N2 登记：2 张主561/small183 撑满，1 张全宽
        val main2 = carouselSlot(0, 2)
        val small2 = carouselSlot(1, 2)
        assertEquals(561f, main2.widthDp, 0.5f)
        assertEquals(183f, small2.widthDp, 0.5f)
        assertEquals(756f, small2.xDp + small2.widthDp, 0.01f)
        assertEquals(CarouselSlot(0f, 756f), carouselSlot(0, 1))
    }

    @Test
    fun springOvershootWidthNeverNegative() {
        // expressive spatial 弹簧阻尼<1 过冲负值，width 钳制 ≥0
        assertEquals(0f, carouselClampWidthDp(-0.18f), 0.0001f)
        assertEquals(0f, carouselClampWidthDp(-12f), 0.0001f)
        assertEquals(144.5f, carouselClampWidthDp(144.5f), 0.0001f)
    }

    @Test
    fun swipeThenSlotsStayValidForEveryIndex() {
        for (size in 2..5) {
            for (main in 0 until size) {
                val next = carouselSwipeTarget(main, size, -80f, threshold)!!
                for (item in 0 until size) {
                    val offset = (item - next + size) % size
                    if (offset < minOf(size, 3)) {
                        val slot = carouselSlot(offset, size)
                        assertTrue(slot.xDp >= 0f)
                        assertTrue(carouselClampWidthDp(slot.widthDp) > 0f)
                        assertTrue(slot.xDp + slot.widthDp <= 756.01f)
                    }
                }
            }
        }
    }

    @Test
    fun singleItemNeverSwitches() {
        assertNull(carouselSwipeTarget(0, 1, -200f, threshold))
        assertNull(carouselSwipeTarget(0, 1, 200f, threshold))
        assertNull(carouselSwipeTarget(0, 0, -200f, threshold))
    }
}
