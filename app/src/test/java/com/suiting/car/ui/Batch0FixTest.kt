// 批0功能bug先行修复单测：队列稳定key / 静态列表稳定key / EQ拇指偏移dp。
package com.suiting.car.ui

import com.suiting.car.kugou.SongInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch0FixTest {

    private fun song(hash: String) = SongInfo(hash = hash, name = hash)

    @Test
    fun queueEntryKeyStableAndUniqueForDuplicates() {
        val a = song("h1")
        // 同曲重复入队靠实例标识区分，不撞 key
        assertNotEquals(queueEntryKey(a, 1L), queueEntryKey(a, 2L))
        // 同一实例重排后 key 不变（不含 index）
        assertEquals(queueEntryKey(a, 7L), queueEntryKey(a, 7L))
        assertTrue(!queueEntryKey(a, 7L).contains("_"))
    }

    @Test
    fun stableSongKeysUniqueAndReorderStable() {
        val songs = listOf(song("a"), song("b"), song("a"), song("c"))
        val keys = stableSongKeys(songs)
        assertEquals(keys.size, keys.toSet().size)
        // 唯一曲换序后 key 跟随歌曲不变
        val reordered = listOf(song("c"), song("b"), song("a"))
        val reKeys = stableSongKeys(reordered)
        assertEquals(keys[3], reKeys[0])
        assertEquals(keys[1], reKeys[1])
        assertEquals(keys[0], reKeys[2])
    }

    @Test
    fun eqThumbOffsetDpEndpoints() {
        // fraction=0 拇指中心在轨底上方 5dp；=1 在轨顶下方 5dp
        assertEquals(5f, eqThumbOffsetDp(300, 0f), 0.001f)
        assertEquals(-295f, eqThumbOffsetDp(300, 1f), 0.001f)
        assertEquals(-145f, eqThumbOffsetDp(300, 0.5f), 0.001f)
        assertEquals(-115f, eqThumbOffsetDp(240, 0.5f), 0.001f)
    }
}
