// 手机版批3 单测：三封面分页落位决策、迷你条滑切阈值、
// 队列操作纯函数（队列抽屉手机/车机共用同一实现）。
package com.suiting.car.ui

import com.suiting.car.player.QueueOrder
import com.suiting.car.ui.phone.PhoneCoverPagerDecision
import com.suiting.car.ui.phone.PhoneMiniSwipeDecision
import com.suiting.car.ui.phone.phoneCoverPagerDecision
import com.suiting.car.ui.phone.phoneMiniSwipeDecision
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneBatch3Test {

    @Test
    fun coverPagerStayOnCenterPage() {
        // 中页落位不动，与邻位有无无关
        assertEquals(
            PhoneCoverPagerDecision.Stay,
            phoneCoverPagerDecision(1, hasPrevious = true, hasNext = true),
        )
        assertEquals(
            PhoneCoverPagerDecision.Stay,
            phoneCoverPagerDecision(1, hasPrevious = false, hasNext = false),
        )
    }

    @Test
    fun coverPagerPreviousAndNextWithNeighbours() {
        assertEquals(
            PhoneCoverPagerDecision.Previous,
            phoneCoverPagerDecision(0, hasPrevious = true, hasNext = true),
        )
        assertEquals(
            PhoneCoverPagerDecision.Next,
            phoneCoverPagerDecision(2, hasPrevious = true, hasNext = true),
        )
        // 只有单侧邻位时该侧仍可切
        assertEquals(
            PhoneCoverPagerDecision.Previous,
            phoneCoverPagerDecision(0, hasPrevious = true, hasNext = false),
        )
        assertEquals(
            PhoneCoverPagerDecision.Next,
            phoneCoverPagerDecision(2, hasPrevious = false, hasNext = true),
        )
    }

    @Test
    fun coverPagerRejectWithoutNeighbour() {
        // 无邻位落到空页：拒绝并回弹中页（已经是第一/最后一首）
        assertEquals(
            PhoneCoverPagerDecision.Reject,
            phoneCoverPagerDecision(0, hasPrevious = false, hasNext = true),
        )
        assertEquals(
            PhoneCoverPagerDecision.Reject,
            phoneCoverPagerDecision(2, hasPrevious = true, hasNext = false),
        )
        assertEquals(
            PhoneCoverPagerDecision.Reject,
            phoneCoverPagerDecision(0, hasPrevious = false, hasNext = false),
        )
        assertEquals(
            PhoneCoverPagerDecision.Reject,
            phoneCoverPagerDecision(2, hasPrevious = false, hasNext = false),
        )
    }

    @Test
    fun miniSwipeThresholdBoundary() {
        val threshold = Contract.PHONE_MINI_SWIPE_THRESHOLD_DP.toFloat()
        // 左滑过阈值（含边界）下一首
        assertEquals(
            PhoneMiniSwipeDecision.Next,
            phoneMiniSwipeDecision(-threshold, threshold),
        )
        assertEquals(
            PhoneMiniSwipeDecision.Next,
            phoneMiniSwipeDecision(-threshold - 1f, threshold),
        )
        // 右滑过阈值（含边界）上一首
        assertEquals(
            PhoneMiniSwipeDecision.Previous,
            phoneMiniSwipeDecision(threshold, threshold),
        )
        assertEquals(
            PhoneMiniSwipeDecision.Previous,
            phoneMiniSwipeDecision(threshold + 1f, threshold),
        )
        // 未过阈值不切（点按打开播放页）
        assertEquals(
            PhoneMiniSwipeDecision.Stay,
            phoneMiniSwipeDecision(-threshold + 1f, threshold),
        )
        assertEquals(
            PhoneMiniSwipeDecision.Stay,
            phoneMiniSwipeDecision(threshold - 1f, threshold),
        )
        assertEquals(
            PhoneMiniSwipeDecision.Stay,
            phoneMiniSwipeDecision(0f, threshold),
        )
    }

    @Test
    fun queueMoveRemoveAndCurrentIndex() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), QueueOrder.move(list, 0, 2))
        assertEquals(listOf("d", "a", "b", "c"), QueueOrder.move(list, 3, 0))
        assertEquals(list, QueueOrder.move(list, 1, 1))
        assertEquals(list, QueueOrder.move(list, -1, 0))
        assertEquals(list, QueueOrder.move(list, 0, 9))
        assertEquals(
            listOf("b", "d"),
            QueueOrder.removeIndices(list, setOf(0, 2)),
        )
        assertEquals(list, QueueOrder.removeIndices(list, emptySet()))
        assertEquals(emptyList<String>(), QueueOrder.removeIndices(list, setOf(0, 1, 2, 3)))
        // 当前曲本身被拖 / 跨当前拖动 / 不跨当前
        assertEquals(2, QueueOrder.currentIndexAfterMove(0, 0, 2))
        assertEquals(1, QueueOrder.currentIndexAfterMove(2, 0, 3))
        assertEquals(2, QueueOrder.currentIndexAfterMove(1, 3, 0))
        assertEquals(0, QueueOrder.currentIndexAfterMove(0, 2, 3))
        assertEquals(3, QueueOrder.currentIndexAfterMove(3, 0, 1))
    }

    @Test
    fun selectedQueueIndicesMapsEntryIds() {
        val ids = listOf(11L, 12L, 13L, 14L)
        assertEquals(setOf(1, 3), selectedQueueIndices(ids, setOf(12L, 14L)))
        // 已消失条目自动剔除
        assertEquals(setOf(0), selectedQueueIndices(ids, setOf(11L, 99L)))
        assertEquals(emptySet<Int>(), selectedQueueIndices(ids, emptySet()))
        // 重排后按 entryId 重新映射，不按旧下标
        assertEquals(
            setOf(3),
            selectedQueueIndices(listOf(12L, 13L, 14L, 11L), setOf(11L)),
        )
    }
}
