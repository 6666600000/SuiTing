package com.suiting.car.ui

import com.suiting.car.data.queueSnapshotWindow
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.resolveSizePlaceholder
import com.suiting.car.player.seekTargetClamp
import org.junit.Assert.assertEquals
import org.junit.Test

/** 批5 中低清销纯函数单测（播放/UI/封面/快照）。 */
class Batch5MidLowTest {
    @Test
    fun formatTimeCarriesHours() {
        assertEquals("0:00", formatTime(0))
        assertEquals("59:59", formatTime(3599))
        assertEquals("1:00:00", formatTime(3600))
        assertEquals("1:15:00", formatTime(4500))
        assertEquals("0:00", formatTime(-5))
    }

    @Test
    fun seekClampStopsBeforeEnd() {
        assertEquals(0L, seekTargetClamp(-100L, 180_000L))
        assertEquals(60_000L, seekTargetClamp(60_000L, 180_000L))
        // 拖到末端钳在时长前 500ms，不触发自动下一首
        assertEquals(179_500L, seekTargetClamp(180_000L, 180_000L))
        assertEquals(179_500L, seekTargetClamp(999_000L, 180_000L))
        // 时长未知不钳上界
        assertEquals(60_000L, seekTargetClamp(60_000L, 0L))
    }

    @Test
    fun selectedQueueIndicesByEntryId() {
        val ids = listOf(11L, 12L, 13L, 14L)
        assertEquals(setOf(1, 3), selectedQueueIndices(ids, setOf(12L, 14L)))
        // 已消失条目自动剔除，重排后按 entryId 跟随
        assertEquals(setOf(0), selectedQueueIndices(ids, setOf(11L, 99L)))
        assertEquals(
            setOf(3),
            selectedQueueIndices(listOf(12L, 13L, 14L, 11L), setOf(11L)),
        )
    }

    @Test
    fun snapshotWindowCentersCurrent() {
        val songs = (0 until 500).toList()
        val (window, index) = queueSnapshotWindow(songs, 400, 200)
        assertEquals(200, window.size)
        assertEquals(400, window[index])
        val (head, headIndex) = queueSnapshotWindow(songs, 3, 200)
        assertEquals(0, head.first())
        assertEquals(3, head[headIndex])
        val (tail, tailIndex) = queueSnapshotWindow(songs, 499, 200)
        assertEquals(499, tail[tailIndex])
        val (small, smallIndex) =
            queueSnapshotWindow(listOf(1, 2, 3), 2, 200)
        assertEquals(listOf(1, 2, 3), small)
        assertEquals(2, smallIndex)
    }

    @Test
    fun coverUrlNormalization() {
        // {SIZE} 大写占位同口径
        assertEquals(
            "http://imge.kugou.com/stdmusic/400/x.jpg",
            resolveSizePlaceholder(
                "http://imge.kugou.com/stdmusic/{SIZE}/x.jpg", "400",
            ),
        )
        // 多段路径 800 降 400
        assertEquals(
            "http://imge.kugou.com/a/b/c/400/x.jpg",
            coverRequestUrl("http://imge.kugou.com/a/b/c/800/x.jpg"),
        )
        assertEquals(
            "http://imge.kugou.com/stdmusic/400/x.jpg",
            coverRequestUrl("http://imge.kugou.com/stdmusic/{size}/x.jpg"),
        )
        // SongInfo.cover 解析层 800 同降 400（通知/HUD 不拉大图）
        assertEquals(
            "http://imge.kugou.com/stdmusic/400/x.jpg",
            SongInfo(image = "http://imge.kugou.com/stdmusic/800/x.jpg")
                .cover(),
        )
    }
}
