// 批1 播放止血单测：邻位真相/错误熔断/队列移除/EAS 身份。
package com.suiting.car.player

import com.suiting.car.eas.easSongChanged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStopBleedTest {

    @Test
    fun neighborIndicesMatchModeTruth() {
        // 顺序/单曲循环手动移动：首尾无邻位，中间相邻
        assertEquals(
            -1 to 1,
            neighborIndices(PlayMode.Sequence, 0, 3, -1, 1),
        )
        assertEquals(
            1 to -1,
            neighborIndices(PlayMode.RepeatOne, 2, 3, 1, -1),
        )
        // 列表循环首尾绕回；A5 单曲无邻位防守卫空白
        assertEquals(
            2 to 1,
            neighborIndices(PlayMode.RepeatAll, 0, 3, -1, 1),
        )
        assertEquals(
            1 to 0,
            neighborIndices(PlayMode.RepeatAll, 2, 3, 1, -1),
        )
        assertEquals(
            -1 to -1,
            neighborIndices(PlayMode.RepeatAll, 0, 1, -1, -1),
        )
        // 随机用 player 预抽序，预览=落位
        assertEquals(
            5 to 2,
            neighborIndices(PlayMode.Shuffle, 1, 6, 5, 2),
        )
        assertEquals(-1 to -1, neighborIndices(PlayMode.Sequence, -1, 0, -1, -1))
    }

    @Test
    fun errorSkipKeepsIntentAndCaps() {
        // 暂停/预载报错不抢播不跳
        assertFalse(errorSkipDecision(false, 1, 10, true))
        // 播放中报错跳下一首
        assertTrue(errorSkipDecision(true, 1, 10, true))
        // 连续失败达队列规模熔断（随机/列表循环也不无限跳）
        assertFalse(errorSkipDecision(true, 10, 10, true))
        assertFalse(errorSkipDecision(true, 1, 1, true))
        assertFalse(errorSkipDecision(true, 1, 10, false))
    }

    @Test
    fun removeIndicesUsesRemovableSet() {
        // 当前曲 index=1 被原始 indices 含入时，状态过滤 removable
        // 后当前曲保留、队列与 player 不脱节
        val queue = listOf("a", "b", "c", "d")
        assertEquals(
            listOf("b", "d"),
            QueueOrder.removeIndices(queue, setOf(0, 2)),
        )
        assertEquals(queue, QueueOrder.removeIndices(queue, emptySet()))
    }

    @Test
    fun easSongChangedByTrackKey() {
        // 同名同歌手不同版本（hash 不同）算切歌，清旧歌词
        assertTrue(
            easSongChanged("h1", "h2", "歌", "歌", "歌手", "歌手"),
        )
        assertFalse(
            easSongChanged("h1", "h1", "歌", "歌", "歌手", "歌手"),
        )
        // 无 key 时回退标题/歌手
        assertTrue(easSongChanged("", "", "歌", "另一首", "歌手", "歌手"))
        assertFalse(easSongChanged("", "", "歌", "歌", "歌手", "歌手"))
    }
}
