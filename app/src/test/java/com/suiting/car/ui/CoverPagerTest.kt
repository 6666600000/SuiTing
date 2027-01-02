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
        // 轮转外侧槽位 ±2 填充，守卫期连滑不露占位
        assertEquals(
            Triple("b", "c", "d"),
            coverPagerRotate(urls, 1, fillNext = "d"),
        )
        assertEquals(
            Triple("z", "a", "b"),
            coverPagerRotate(urls, -1, fillPrevious = "z"),
        )
    }

    @Test
    fun settleDoneOnCrossingNotSpringTail() {
        // 越过目标页即完成（旧钳制冻结约0.31s回归防线）
        assertEquals(true, coverPagerSettleDone(-333f, -336f, 3.36f))
        assertEquals(true, coverPagerSettleDone(-340f, -336f, 3.36f))
        assertEquals(false, coverPagerSettleDone(-300f, -336f, 3.36f))
        assertEquals(true, coverPagerSettleDone(333f, 336f, 3.36f))
        assertEquals(false, coverPagerSettleDone(300f, 336f, 3.36f))
        // 回弹近零完成，未近零不完成
        assertEquals(true, coverPagerSettleDone(2f, 0f, 3.36f))
        assertEquals(false, coverPagerSettleDone(50f, 0f, 3.36f))
    }

    @Test
    fun oldTripleDoesNotRevertCenterAfterSettle() {
        // 落位轮转后中心 c，引擎旧三元组 (a,b,c) 迟到：
        // 中心不得被写回 b（落位回退闪）
        val guard = CoverPagerGuard(
            rotated = coverPagerRotate(Triple("a", "b", "c"), 1),
            staleEntryId = 2L,
        )
        assertEquals(
            Triple("b", "c", ""),
            coverPagerEffectiveUrls(guard, Triple("a", "b", "c"), 2L),
        )
        // 引擎新三元组到达（中心 c）：派生权威补邻位
        assertEquals(
            Triple("b", "c", "d"),
            coverPagerEffectiveUrls(guard, Triple("b", "c", "d"), 3L),
        )
        // 非滑动切歌：无守卫直接派生参数，与标题同帧
        assertEquals(
            Triple("b", "c", "d"),
            coverPagerEffectiveUrls(null, Triple("b", "c", "d"), 3L),
        )
    }

    @Test
    fun guardReleasesOnRandomAndAutoNext() {
        // 0.7.45 卡死回归：守卫永不释放，标题连切封面恒旧图。
        // 滑动落位守卫（旧中心 b、轮转中心 c）后：
        val guard = CoverPagerGuard(
            rotated = Triple("b", "c", ""),
            staleEntryId = 2L,
        )
        // 随机模式引擎落到 x（非队列下一首 c）：立即释放
        assertEquals(
            Triple("b", "x", "y"),
            coverPagerEffectiveUrls(guard, Triple("b", "x", "y"), 9L),
        )
        // 顺序落地 c 后自动下一首 d：守卫残留也不得压 d
        assertEquals(
            Triple("c", "d", "e"),
            coverPagerEffectiveUrls(guard, Triple("c", "d", "e"), 4L),
        )
        // 连续切歌序列中心逐首跟随，不卡同一张
        val centers = listOf("c", "x", "d", "f").map { center ->
            coverPagerEffectiveUrls(
                guard, Triple("", center, ""), center.hashCode().toLong(),
            ).second
        }
        assertEquals(listOf("c", "x", "d", "f"), centers)
    }

    @Test
    fun guardIdentityIsEntryIdNotCoverUrl() {
        // 同专辑连播中心 URL 相同：entryId 变即释放，不压邻位 1s
        val guard = CoverPagerGuard(
            rotated = Triple("same", "same", ""),
            staleEntryId = 10L,
        )
        assertEquals(
            Triple("same", "same", "next"),
            coverPagerEffectiveUrls(
                guard, Triple("same", "same", "next"), 11L,
            ),
        )
        // 空封面同理：URL 恒空，entryId 变即释放
        val emptyGuard = CoverPagerGuard(
            rotated = Triple("", "", ""),
            staleEntryId = 10L,
        )
        assertEquals(
            Triple("", "", "next"),
            coverPagerEffectiveUrls(emptyGuard, Triple("", "", "next"), 11L),
        )
        // 未落地（entryId 未变）仍挡旧三元组
        assertEquals(
            Triple("same", "same", ""),
            coverPagerEffectiveUrls(
                guard, Triple("prev", "same", "same"), 10L,
            ),
        )
    }

    @Test
    fun coverCacheByteCapAndSample() {
        // 800 方图 2.56MB；1279 宽/窄高图双维采样压 ≤1279
        assertEquals(800L * 800 * 4, coverBitmapBytes(800, 800))
        assertEquals(1, coverSampleSize(800, 800))
        assertEquals(1, coverSampleSize(1279, 1279))
        assertEquals(2, coverSampleSize(1280, 1280))
        assertEquals(4, coverSampleSize(200, 4000))
        assertEquals(1, coverSampleSize(0, 0))
        // 字节 LRU：3×16MB 上限 32MB 淘汰最旧 1 条
        val mb = 1024L * 1024
        assertEquals(1, coverCacheEvictions(listOf(16 * mb, 16 * mb, 16 * mb), 32 * mb))
        assertEquals(0, coverCacheEvictions(listOf(16 * mb, 16 * mb), 32 * mb))
        assertEquals(1, coverCacheEvictions(listOf(40 * mb, 1L, 1L), 32 * mb))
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
