// 自查 C 段：队列拖拽重排 / 音质自动档起始档 / 缓存上限迁移单测。
package com.suiting.car.player

import com.suiting.car.data.migrateCacheLimitMb
import com.suiting.car.kugou.api.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueQualityTest {

    @Test
    fun queueMoveAndCurrentIndex() {
        val list = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), QueueOrder.move(list, 0, 2))
        assertEquals(listOf("d", "a", "b", "c"), QueueOrder.move(list, 3, 0))
        assertEquals(list, QueueOrder.move(list, 1, 1))
        assertEquals(list, QueueOrder.move(list, 9, 0))
        // 当前曲本身被拖
        assertEquals(2, QueueOrder.currentIndexAfterMove(0, 0, 2))
        // 前面的曲拖到当前之后，当前前移一位
        assertEquals(1, QueueOrder.currentIndexAfterMove(2, 0, 3))
        // 后面的曲拖到当前之前，当前后移一位
        assertEquals(2, QueueOrder.currentIndexAfterMove(1, 3, 0))
        // 不跨当前不变
        assertEquals(0, QueueOrder.currentIndexAfterMove(0, 2, 3))
    }

    @Test
    fun qualityAutoStartsLossless() {
        assertEquals(
            AudioQuality.Lossless,
            qualityStartFor(auto = true, manual = AudioQuality.Standard),
        )
        assertEquals(
            AudioQuality.High,
            qualityStartFor(auto = false, manual = AudioQuality.High),
        )
    }

    @Test
    fun cacheLimitMigration() {
        assertEquals(2048, migrateCacheLimitMb(256))
        assertEquals(2048, migrateCacheLimitMb(512))
        assertEquals(2048, migrateCacheLimitMb(2048))
        assertEquals(5120, migrateCacheLimitMb(5120))
        assertEquals(10240, migrateCacheLimitMb(0))
        assertEquals(10240, migrateCacheLimitMb(10240))
    }
}
