// 首页轮播横滑判定单测：左滑下一张/右滑上一张/循环/未过阈值不切。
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
    fun targetWeightMorphsMainSmallHidden() {
        // 大小卡形变：偏移0主卡1.9、偏移1/2 small .62、其余隐藏0，
        // 权重弹簧连续形变不硬跳（0.7.12）。
        assertEquals(1.9f, carouselTargetWeight(0), 0.0001f)
        assertEquals(0.62f, carouselTargetWeight(1), 0.0001f)
        assertEquals(0.62f, carouselTargetWeight(2), 0.0001f)
        assertEquals(0f, carouselTargetWeight(3), 0.0001f)
        assertEquals(0f, carouselTargetWeight(4), 0.0001f)
    }

    @Test
    fun singleItemNeverSwitches() {
        assertNull(carouselSwipeTarget(0, 1, -200f, threshold))
        assertNull(carouselSwipeTarget(0, 1, 200f, threshold))
        assertNull(carouselSwipeTarget(0, 0, -200f, threshold))
    }
}
