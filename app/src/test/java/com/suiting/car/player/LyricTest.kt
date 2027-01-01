// 歌词解析 + 蓝牙/通知标题矩阵单测。
// 解析口径 music_api_lyric_parser.dart parseLyrics（批5 逐行移植）：
// KRC 逐字/language 变体直挂与对齐、LRC 同戳翻译合并、offset 相加、
// 空行跳过+duration 空档；矩阵口径 player_controller.lyrics.dart。
package com.suiting.car.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        // 原版 _parseLrc 跳过空文本行（间奏空档靠 KRC duration 判定）
        assertEquals(3, lines.size)
        assertEquals(1000L, lines[0].timeMs)
        assertEquals(5500L, lines[1].timeMs)
        assertEquals(15000L, lines[2].timeMs)
        assertEquals(-1, LyricParser.indexAt(lines, 500))
        assertEquals(0, LyricParser.indexAt(lines, 1000))
        assertEquals(1, LyricParser.indexAt(lines, 9000))
        assertEquals("第二行", LyricParser.lineAt(lines, 9000))
        assertNull(LyricParser.lineAt(lines, 0))
    }

    @Test
    fun krcParseKeepsWordTimings() {
        val krc = LyricParser.parse(
            "[1000,1200]<0,500,0>你<500,500,0>好\n[3000,1000]<0,1000,0>世界",
        )
        assertEquals(2, krc.size)
        assertEquals("你好", krc[0].text)
        assertEquals(1200L, krc[0].durationMs)
        assertEquals(2, krc[0].words.size)
        assertEquals(1000L, krc[0].words[0].timeMs)
        assertEquals(500L, krc[0].words[0].durationMs)
        assertEquals(1500L, krc[0].words[1].timeMs)
        assertEquals(3000L, krc[1].timeMs)
        // duration 已过且下一行未到 = 间奏空档
        assertNull(LyricParser.lineAt(krc, 2500))
        assertEquals("世界", LyricParser.lineAt(krc, 3500))
    }

    @Test
    fun multiTagAndOffset() {
        // 原版 _extractOffset 直接相加（start+offset）
        val parsed = LyricParser.parse("[offset:500]\n[00:10.00][00:20.00]副歌")
        assertEquals(2, parsed.size)
        assertEquals(10500L, parsed[0].timeMs)
        assertEquals(20500L, parsed[1].timeMs)
    }

    @Test
    fun lrcSameTimeTranslationMerged() {
        val parsed = LyricParser.parse(
            "[00:01.00]Hello world\n[00:01.00]你好世界\n[00:05.00]Next line",
        )
        assertEquals(2, parsed.size)
        assertEquals("Hello world", parsed[0].text)
        assertEquals("你好世界", parsed[0].translation)
        assertNull(parsed[1].translation)
    }

    @Test
    fun krcLanguageVariantDirectIndex() {
        // 变体行数与原始 KRC 行严格 1:1（含首行空占位）按原始行号直挂
        val language =
            "W3sidHlwZSI6IDEsICJseXJpY0NvbnRlbnQiOiBbW10sIFsiVHJhbnNsYXRpb24gb25lIl0sIFsiVHJhbnNsYXRpb24gdHdvIl1dfV0="
        val parsed = LyricParser.parse(
            "[language:$language]\n" +
                "[0,1000]<0,1000,0>Credits\n" +
                "[1000,2000]<0,2000,0>第一行\n" +
                "[3000,2000]<0,2000,0>第二行",
        )
        assertEquals(3, parsed.size)
        assertNull(parsed[0].translation)
        assertEquals("Translation one", parsed[1].translation)
        assertEquals("Translation two", parsed[2].translation)
    }

    @Test
    fun krcRomanizationAndTranslation() {
        val language =
            "W3sidHlwZSI6IDAsICJseXJpY0NvbnRlbnQiOiBbWyJuaSBoYW8iXSwgWyJzaGkgamllIl1dfSwgeyJ0eXBlIjogMSwgImx5cmljQ29udGVudCI6IFtbIkhlbGxvIl0sIFsiV29ybGQiXV19XQ=="
        val parsed = LyricParser.parse(
            "[language:$language]\n" +
                "[1000,2000]<0,2000,0>你好\n" +
                "[3000,2000]<0,2000,0>世界",
        )
        assertEquals(2, parsed.size)
        assertEquals("ni hao", parsed[0].romanization)
        assertEquals("Hello", parsed[0].translation)
        assertEquals("shi jie", parsed[1].romanization)
        assertEquals("World", parsed[1].translation)
    }

    @Test
    fun sungFractionWordWeighted() {
        val krc = LyricParser.parse("[1000,2000]<0,1000,0>你<1000,1000,0>好")
        val line = krc[0]
        assertEquals(0f, LyricParser.sungFraction(line, 1000), 0.001f)
        // 1500ms：第一字唱一半，第二字未唱 → 0.25
        assertEquals(0.25f, LyricParser.sungFraction(line, 1500), 0.001f)
        assertEquals(0.5f, LyricParser.sungFraction(line, 2000), 0.001f)
        assertEquals(1f, LyricParser.sungFraction(line, 3000), 0.001f)
        // LRC 无逐字按下一行线性
        val lrc = LyricParser.parse("[00:01.00]第一行\n[00:03.00]第二行")
        assertEquals(
            0.5f,
            LyricParser.sungFraction(lrc[0], 2000, lrc[1].timeMs),
            0.001f,
        )
        assertTrue(LyricParser.sungFraction(lrc[1], 9000) == 1f)
    }

    @Test
    fun sungCharCountWordByWord() {
        val krc = LyricParser.parse("[1000,2000]<0,1000,0>你<1000,1000,0>好")
        val line = krc[0]
        assertEquals(0, LyricParser.sungCharCount(line, 1000))
        assertEquals(0, LyricParser.sungCharCount(line, 1500))
        assertEquals(1, LyricParser.sungCharCount(line, 2000))
        assertEquals(2, LyricParser.sungCharCount(line, 3000))
        // LRC 无逐字线性折算
        val lrc = LyricParser.parse("[00:01.00]第一行歌词\n[00:03.00]第二行")
        assertEquals(2, LyricParser.sungCharCount(lrc[0], 2000, lrc[1].timeMs))
    }

    @Test
    fun bluetoothLeadAndMatrix() {
        assertEquals(400L, LyricMetadataMatrix.BLUETOOTH_LEAD_MS)
        // 位置 5200：准时行=第一行，蓝牙提前400 -> 5600 第二行
        val both = LyricMetadataMatrix.compose(
            songTitle = "歌", singer = "歌手", lines = lines, positionMs = 5200,
            playing = true, bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("第二行", both.title)
        assertEquals("第一行", both.artist)
        assertEquals("歌 - 歌手", both.displayTitle)

        val btOnly = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, true,
            bluetoothEnabled = true, notificationEnabled = false,
        )
        assertEquals("第二行", btOnly.title)
        assertEquals("歌手", btOnly.artist)
        assertEquals("歌", btOnly.displayTitle)

        val paused = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, false,
            bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("歌", paused.title)
        assertEquals("歌手", paused.artist)
        assertEquals("歌", paused.displayTitle)

        val off = LyricMetadataMatrix.compose(
            "歌", "歌手", lines, 5200, true,
            bluetoothEnabled = false, notificationEnabled = false,
        )
        assertEquals("歌", off.title)
        assertEquals("歌手", off.artist)

        // KRC 间奏空档恢复歌名/歌手
        val krc = LyricParser.parse(
            "[1000,1000]<0,1000,0>第一行\n[10000,1000]<0,1000,0>第二行",
        )
        val gap = LyricMetadataMatrix.compose(
            "歌", "歌手", krc, 5000, true,
            bluetoothEnabled = true, notificationEnabled = true,
        )
        assertEquals("歌", gap.title)
        assertEquals("歌手", gap.artist)
    }

    @Test
    fun playModeCycle() {
        assertEquals(PlayMode.Shuffle, PlayMode.Sequence.next())
        assertEquals(PlayMode.RepeatOne, PlayMode.Shuffle.next())
        assertEquals(PlayMode.RepeatAll, PlayMode.RepeatOne.next())
        assertEquals(PlayMode.Sequence, PlayMode.RepeatAll.next())
        assertEquals("列表循环", PlayMode.RepeatAll.label)
        assertEquals(PlayMode.Sequence, PlayMode.fromName(null))
        assertEquals(PlayMode.Shuffle, PlayMode.fromName("Shuffle"))
    }
}
