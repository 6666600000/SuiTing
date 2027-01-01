// 批4包D 动画扫尾纯逻辑单测：A2 拖拽跟手插值、L8/L7 自动
// 轮换暂停、L7 减少动效判定、L9 触觉档、四态键优先级。
package com.suiting.car.ui

import com.suiting.car.ui.theme.reducedMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch4DTest {

    // A2：左滑为正进度、右滑为负，满程钳 ±1
    @Test
    fun dragProgressSignAndClamp() {
        val full = 156.5f
        assertEquals(0f, carouselDragProgress(0f, full), 0.0001f)
        assertEquals(0.5f, carouselDragProgress(-78.25f, full), 0.0001f)
        assertEquals(-0.5f, carouselDragProgress(78.25f, full), 0.0001f)
        assertEquals(1f, carouselDragProgress(-400f, full), 0.0001f)
        assertEquals(-1f, carouselDragProgress(400f, full), 0.0001f)
        assertEquals(0f, carouselDragProgress(-80f, 0f), 0.0001f)
    }

    // A2：进度 0=当前构图、1=下一张构图、-1=上一张构图
    @Test
    fun dragSlotEndpointsNext() {
        val size = 5
        val pane = 756f
        for (offset in 0..2) {
            assertEquals(
                carouselSlot(offset, size, pane),
                carouselDragSlot(offset, size, pane, 0f),
            )
        }
        // 下一张：small1 涨成主卡、主卡退左隐藏、隐藏首卡入 slot2
        assertEquals(
            carouselSlot(0, size, pane),
            carouselDragSlot(1, size, pane, 1f),
        )
        val mainOut = carouselDragSlot(0, size, pane, 1f)
        assertTrue(mainOut.xDp < 0f)
        assertEquals(
            carouselSlot(2, size, pane),
            carouselDragSlot(3, size, pane, 1f),
        )
    }

    @Test
    fun dragSlotEndpointsPrevious() {
        val size = 5
        val pane = 756f
        // 上一张：末卡从左隐藏入主槽、主卡退 slot1、末可见退右隐藏
        assertEquals(
            carouselSlot(0, size, pane),
            carouselDragSlot(size - 1, size, pane, -1f),
        )
        assertEquals(
            carouselSlot(1, size, pane),
            carouselDragSlot(0, size, pane, -1f),
        )
        val lastOut = carouselDragSlot(2, size, pane, -1f)
        assertTrue(lastOut.xDp >= pane)
    }

    // A2：半程插值在两构图之间，宽度单调不负
    @Test
    fun dragSlotHalfwayInterpolates() {
        val half = carouselDragSlot(1, 5, 756f, 0.5f)
        val small = carouselSlot(1, 5, 756f)
        val main = carouselSlot(0, 5, 756f)
        assertEquals(
            (small.widthDp + main.widthDp) / 2f,
            half.widthDp,
            0.01f,
        )
        assertTrue(half.xDp < small.xDp && half.xDp > main.xDp)
        for (progress in listOf(-1f, -0.5f, 0f, 0.5f, 1f)) {
            for (offset in 0 until 5) {
                val slot = carouselDragSlot(offset, 5, 756f, progress)
                assertTrue(carouselClampWidthDp(slot.widthDp) > 0f)
            }
        }
    }

    // A2：size=2 两方向目标同为交换构图
    @Test
    fun dragSlotSizeTwoSwapsBothWays() {
        fun assertSlotEquals(expected: CarouselSlot, actual: CarouselSlot) {
            assertEquals(expected.xDp, actual.xDp, 0.01f)
            assertEquals(expected.widthDp, actual.widthDp, 0.01f)
        }
        assertSlotEquals(
            carouselSlot(0, 2, 756f),
            carouselDragSlot(1, 2, 756f, 1f),
        )
        assertSlotEquals(
            carouselSlot(0, 2, 756f),
            carouselDragSlot(1, 2, 756f, -1f),
        )
        assertSlotEquals(
            carouselSlot(1, 2, 756f),
            carouselDragSlot(0, 2, 756f, -1f),
        )
    }

    // L8/L7：overlay/减少动效/拖拽/单卡任一暂停轮换
    @Test
    fun autoRotatePausedConditions() {
        assertFalse(
            carouselAutoRotatePaused(
                overlayVisible = false,
                reducedMotion = false,
                dragging = false,
                size = 5,
            ),
        )
        assertTrue(
            carouselAutoRotatePaused(true, false, false, 5),
        )
        assertTrue(
            carouselAutoRotatePaused(false, true, false, 5),
        )
        assertTrue(
            carouselAutoRotatePaused(false, false, true, 5),
        )
        assertTrue(
            carouselAutoRotatePaused(false, false, false, 1),
        )
    }

    // L7：animatorDurationScale=0 才降级，非 0 不降
    @Test
    fun reducedMotionOnlyAtZeroScale() {
        assertTrue(reducedMotionEnabled(0f))
        assertFalse(reducedMotionEnabled(0.5f))
        assertFalse(reducedMotionEnabled(1f))
        assertFalse(reducedMotionEnabled(1.5f))
    }

    // L9：播放/收藏强档，切歌/模式轻档
    @Test
    fun keyHapticStrengthMapping() {
        assertTrue(keyHapticStrong(KeyHapticAction.Play))
        assertTrue(keyHapticStrong(KeyHapticAction.Favorite))
        assertFalse(keyHapticStrong(KeyHapticAction.Skip))
        assertFalse(keyHapticStrong(KeyHapticAction.Mode))
    }

    // 四态键优先级 loading > error > empty > content
    @Test
    fun fourStateKeyPriority() {
        assertEquals("loading", fourStateKey(true, true, true))
        assertEquals("error", fourStateKey(false, true, true))
        assertEquals("empty", fourStateKey(false, false, true))
        assertEquals("content", fourStateKey(false, false, false))
    }

    // 0.7.27/0.7.29：单一进度插值全程（含弹簧过冲 ±1.2）
    // 相邻卡 gap 恒 12 不重叠
    // （旧每卡独立弹簧切换中途重叠、标题重影，实机视频实证）。
    // size=2 交换、size=3 上一张三卡全可见循环移位路径
    // 交叉属登记形态（实际条目每日+4歌单=5），只测 size>=4。
    @Test
    fun dragSlotNeverOverlapsDuringTransition() {
        for (size in 4..6) {
            var progress = -1.2f
            while (progress <= 1.2001f) {
                val slots = (0 until size).map { offset ->
                    carouselDragSlot(offset, size, 756f, progress)
                }.sortedBy { it.xDp }
                for (i in 0 until slots.size - 1) {
                    val gap = slots[i + 1].xDp -
                        (slots[i].xDp + slots[i].widthDp)
                    assertTrue(
                        "size=$size progress=$progress gap=$gap",
                        gap >= 11.9f,
                    )
                }
                progress += 0.05f
            }
        }
    }

    // 0.7.29：过冲外推形变可见——主卡涨过 443、标题/圆角
    // 随进度插值（旧钳 0..1 过冲段冻结，用户报动画没了）
    @Test
    fun overshootMorphVisible() {
        val main = carouselSlot(0, 5, 756f)
        val small = carouselSlot(1, 5, 756f)
        val over = carouselDragSlot(1, 5, 756f, 1.1f)
        assertTrue(over.widthDp > main.widthDp)
        assertTrue(over.xDp < main.xDp)
        val half = carouselDragSlot(1, 5, 756f, 0.5f)
        assertTrue(half.widthDp > small.widthDp)
        assertTrue(half.widthDp < main.widthDp)
        assertEquals(0f, carouselMainProgress(small.widthDp, small.widthDp, main.widthDp), 0.001f)
        assertEquals(1f, carouselMainProgress(main.widthDp, small.widthDp, main.widthDp), 0.001f)
        assertTrue(carouselMainProgress(over.widthDp, small.widthDp, main.widthDp) > 1f)
        assertEquals(20f, carouselCornerDp(0f), 0.001f)
        assertEquals(28f, carouselCornerDp(1f), 0.001f)
        assertEquals(24f, carouselCornerDp(0.5f), 0.001f)
        // B方案：标题 55% 前不可见、副题 65% 前不可见，
        // 终点全显，过冲不超 1，退出反向淡出同曲线
        assertEquals(0f, carouselTitleAlpha(0f), 0.001f)
        assertEquals(0f, carouselTitleAlpha(0.55f), 0.001f)
        assertEquals(0f, carouselTitleAlpha(0.5f), 0.001f)
        assertEquals(1f, carouselTitleAlpha(1f), 0.001f)
        assertEquals(1f, carouselTitleAlpha(1.2f), 0.001f)
        assertTrue(carouselTitleAlpha(0.8f) in 0.5f..0.6f)
        assertEquals(0f, carouselSubtitleAlpha(0.65f), 0.001f)
        assertEquals(0f, carouselSubtitleAlpha(0.6f), 0.001f)
        assertEquals(1f, carouselSubtitleAlpha(1f), 0.001f)
        assertTrue(carouselSubtitleAlpha(0.8f) < carouselTitleAlpha(0.8f))
        assertEquals(10f, carouselTitleRiseDp(0f), 0.001f)
        assertEquals(0f, carouselTitleRiseDp(1f), 0.001f)
        assertEquals(5f, carouselTitleRiseDp(0.5f), 0.001f)
    }
}
