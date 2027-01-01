package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverPagerTest {
    @Test
    fun decisionThresholdAndFling() {
        // 72dp 阈值（旧过半页 168dp 太难滑）
        assertEquals(1, coverPagerDecision(-73f))
        assertEquals(-1, coverPagerDecision(73f))
        assertEquals(0, coverPagerDecision(-72f))
        assertEquals(0, coverPagerDecision(0f))
        // 甩速切歌
        assertEquals(1, coverPagerDecision(-20f, -400f))
        assertEquals(-1, coverPagerDecision(20f, 400f))
        assertEquals(0, coverPagerDecision(-20f, -300f))
    }

    @Test
    fun rotateKeepsCenterPixel() {
        val urls = Triple("a", "b", "c")
        // 落位 -1 页时 c 在中心；轮转+归零后 c 仍在中心
        assertEquals(Triple("b", "c", ""), coverPagerRotate(urls, 1))
        assertEquals(Triple("", "a", "b"), coverPagerRotate(urls, -1))
        assertEquals(urls, coverPagerRotate(urls, 0))
    }

    @Test
    fun oldTripleDoesNotRevertCenterAfterSettle() {
        // 落位轮转后中心 c，引擎旧三元组 (a,b,c) 迟到：
        // 中心不得被写回 b（落位回退闪）
        val rotated = coverPagerRotate(Triple("a", "b", "c"), 1)
        assertEquals(
            Triple("b", "c", ""),
            coverPagerEffectiveUrls(rotated, Triple("a", "b", "c")),
        )
        // 引擎新三元组到达（中心 c）：派生权威补邻位
        assertEquals(
            Triple("b", "c", "d"),
            coverPagerEffectiveUrls(rotated, Triple("b", "c", "d")),
        )
        // 非滑动切歌：无轮转直接派生参数，与标题同帧
        assertEquals(
            Triple("b", "c", "d"),
            coverPagerEffectiveUrls(null, Triple("b", "c", "d")),
        )
    }

    @Test
    fun coverRequestUrlDowngradesKugou800To400() {
        // 真实形态：解析层 normalize 把 {size} 升 800
        assertEquals(
            "http://imge.kugou.com/stdmusic/400/20260101/x.jpg",
            coverRequestUrl("http://imge.kugou.com/stdmusic/800/20260101/x.jpg"),
        )
        assertEquals(
            "https://img.kugou.com/cover/400/a.jpg",
            coverRequestUrl("https://img.kugou.com/cover/800/a.jpg"),
        )
        // 非酷狗域/无尺寸段/已 400 原样
        assertEquals(
            "https://example.com/800/x.jpg",
            coverRequestUrl("https://example.com/800/x.jpg"),
        )
        assertEquals(
            "http://imge.kugou.com/stdmusic/400/x.jpg",
            coverRequestUrl("http://imge.kugou.com/stdmusic/400/x.jpg"),
        )
        assertEquals("", coverRequestUrl(""))
    }

    @Test
    fun slotsAreOnePageApart() {
        assertEquals(-320f, coverPagerSlotDp(-1, 0f, 320f), 0.01f)
        assertEquals(0f, coverPagerSlotDp(0, 0f, 320f), 0.01f)
        assertEquals(320f, coverPagerSlotDp(1, 0f, 320f), 0.01f)
        // 拖 -160：当前与下一首各露一半，无缝无重叠
        assertEquals(-160f, coverPagerSlotDp(0, -160f, 320f), 0.01f)
        assertEquals(160f, coverPagerSlotDp(1, -160f, 320f), 0.01f)
    }
}
