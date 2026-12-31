// 首页轮播横滑判定单测：左滑下一张/右滑上一张/循环/未过阈值不切。
// 回归背景：0.7.7 轮播无横滑手势，右滑被下拉刷新抢走。
package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun forwardDirectionForNextAndWrap() {
        assertTrue(carouselForward(0, 1, 5))
        assertTrue(carouselForward(4, 0, 5))
        assertTrue(carouselForward(0, 2, 5))
    }

    @Test
    fun backwardDirectionForPreviousAndWrap() {
        assertFalse(carouselForward(2, 1, 5))
        assertFalse(carouselForward(0, 4, 5))
    }

    @Test
    fun singleItemNeverSwitches() {
        assertNull(carouselSwipeTarget(0, 1, -200f, threshold))
        assertNull(carouselSwipeTarget(0, 1, 200f, threshold))
        assertNull(carouselSwipeTarget(0, 0, -200f, threshold))
    }
}
