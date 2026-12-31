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
    fun springOvershootNeverGoesNegative() {
        // 0.7.13 闪退回归：expressive spatial 弹簧阻尼<1，
        // gap 12→0 过冲约 -0.18dp，未钳制 padding 抛
        // IllegalArgumentException 滑动一次即崩。
        assertEquals(0f, carouselSafeGapDp(-0.18f), 0.0001f)
        assertEquals(0f, carouselSafeGapDp(-12f), 0.0001f)
        assertEquals(6f, carouselSafeGapDp(6f), 0.0001f)
        assertEquals(12.18f, carouselSafeGapDp(12.18f), 0.0001f)
        assertTrue(carouselSafeWeight(-0.03f) > 0f)
        assertEquals(1.9f, carouselSafeWeight(1.9f), 0.0001f)
    }

    @Test
    fun swipeThenWeightsStaySafeForEveryIndex() {
        // 滑动后每个索引下全部卡片目标权重/间距经钳制恒合法。
        for (size in 2..5) {
            for (main in 0 until size) {
                val next = carouselSwipeTarget(main, size, -80f, threshold)!!
                for (item in 0 until size) {
                    val offset = (item - next + size) % size
                    assertTrue(carouselSafeWeight(carouselTargetWeight(offset)) > 0f)
                    assertTrue(carouselSafeGapDp(if (offset in 0..1) 12f else 0f) >= 0f)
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
