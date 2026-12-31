// 歌词解析 + 蓝牙/通知标题矩阵单测（口径 player_controller.lyrics.dart）。
package com.suiting.car.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricTest {

    private val lines = LyricParser.parse(
        """
        [ti:歌名]
        [00:01.00]第一行
        [00:05.50]第二行
        [00:10.00]
        [00:15.00]第四行
        """.trimIndent(),
    )

    @Test
    fun lrcParseAndIndex() {
        assertEquals(4, lines.size)
        assertEquals(1000L, lines[0].timeMs)
        assertEquals(5500L, lines[1].timeMs)
        assertEquals("", lines[2].text) // 空行保留
        assertEquals(-1, LyricParser.indexAt(lines, 500))
        assertEquals(0, LyricParser.indexAt(lines, 1000))
        assertEquals(1, LyricParser.indexAt(lines, 9000))
        assertEquals("第二行", LyricParser.lineAt(lines, 9000))
        assertNull(LyricParser.lineAt(lines, 0))
    }

    @Test
    fun krcParseStripsWordTags() {
        val krc = LyricParser.parse("[1000,2000]<0,500,0>你<500,500,0>好\n[3000,1000]<0,1000,0>世界")
        assertEquals(2, krc.size)
        assertEquals("你好", krc[0].text)
        assertEquals(3000L, krc[1].timeMs)
    }

    @Test
    fun multiTagAndOffset() {
        val parsed = LyricParser.parse("[offset:500]\n[00:10.00][00:20.00]副歌")
        assertEquals(2, parsed.size)
        assertEquals(9500L, parsed[0].timeMs)
        assertEquals(19500L, parsed[1].timeMs)
    }

    @Test
    fun bluetoothLeadAndMatrix() {
        assertEquals(400L, LyricMetadataMatrix.BLUETOOTH_LEAD_MS)
        // 位置 5200：准时行=第二行(5500未到->第一行)，蓝牙提前400 -> 5600 第二行
        val both = LyricMetadataMatrix.compose(
            songTitle = "歌", singer = "歌手", lines = lines, positionMs = 5200,
            playing = true, bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("第二行", both.title) // 蓝牙提前行占 title
        assertEquals("第一行", both.artist) // 通知准时行占 artist
        assertEquals("歌 - 歌手", both.displayTitle)

        // 只开蓝牙：displayTitle 回歌名，artist 歌手
        val btOnly = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, true,
            bluetoothEnabled = true, notificationEnabled = false,
        )
        assertEquals("第二行", btOnly.title)
        assertEquals("歌手", btOnly.artist)
        assertEquals("歌", btOnly.displayTitle)

        // 暂停恢复歌名/歌手
        val paused = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, false,
            bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("歌", paused.title)
        assertEquals("歌手", paused.artist)
        assertEquals("歌", paused.displayTitle)

        // 空行恢复歌名（位置 11000 准时空行，蓝牙 11400 仍空行）
        val emptyLine = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 11000, true,
            bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("歌", emptyLine.title)
        assertEquals("歌手", emptyLine.artist)

        // 双关全恢复
        val off = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, true,
            bluetoothEnabled = false, notificationEnabled = false,
        )
        assertEquals("歌", off.title)
        assertEquals("歌手", off.artist)
    }

    @Test
    fun playModeCycle() {
        assertEquals(PlayMode.Shuffle, PlayMode.Sequence.next())
        assertEquals(PlayMode.RepeatOne, PlayMode.Shuffle.next())
        assertEquals(PlayMode.Sequence, PlayMode.RepeatOne.next())
        assertEquals(PlayMode.Sequence, PlayMode.fromName(null))
        assertEquals(PlayMode.Shuffle, PlayMode.fromName("Shuffle"))
    }
}
