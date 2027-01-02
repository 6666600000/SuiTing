// 共享首页 loader 单测（手机版批2 抽取）：推荐合并去重/兜底/取6、
// 四路全空才报错误（车机/手机双端同口径）。
package com.suiting.car.ui

import com.suiting.car.kugou.RecommendedSongCard
import com.suiting.car.kugou.SongInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLoaderTest {

    private fun song(hash: String) = SongInfo(hash = hash, name = hash)

    @Test
    fun recommendedDedupesAndCapsAtSix() {
        val cards = listOf(
            RecommendedSongCard(
                cardId = 1,
                title = "卡一",
                songs = (1..5).map { song("h$it") },
            ),
            RecommendedSongCard(
                cardId = 2,
                title = "卡二",
                songs = listOf(song("h1")) +
                    (6..9).map { song("h$it") },
            ),
        )
        val result = recommendedSongsOf(cards, listOf(song("top")))
        assertEquals(6, result.size)
        assertEquals("h1", result.first().hash)
        assertEquals(result.map { it.hash }.distinct().size, result.size)
    }

    @Test
    fun recommendedFallsBackToTopSongs() {
        val top = (1..8).map { song("t$it") }
        val result = recommendedSongsOf(emptyList(), top)
        assertEquals(6, result.size)
        assertEquals("t1", result.first().hash)
    }

    @Test
    fun errorOnlyWhenAllFourEmpty() {
        assertTrue(
            homeLoadError(null, emptyList(), emptyList(), emptyList())
                != null,
        )
        assertNull(
            homeLoadError(
                null,
                emptyList(),
                listOf(song("t1")),
                emptyList(),
            ),
        )
    }
}
