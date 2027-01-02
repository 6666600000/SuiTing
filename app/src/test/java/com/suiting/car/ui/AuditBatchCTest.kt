// 自查修复批C 共享层单测：搜索世代号竞态（中7，双端共用）。
package com.suiting.car.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditBatchCTest {

    // 中7：新搜索领新世代，旧响应后到整段作废
    @Test
    fun searchGenerationRejectsStaleResponse() {
        val generation = SearchGeneration()
        val first = generation.next()
        assertTrue(generation.accepts(first))
        val second = generation.next()
        assertFalse(generation.accepts(first))
        assertTrue(generation.accepts(second))
    }

    // 中7：清词/回初始 invalidate，在途响应全部作废，
    // 之后新搜索仍可正常领世代落状态
    @Test
    fun searchGenerationInvalidateDropsInFlight() {
        val generation = SearchGeneration()
        val inFlight = generation.next()
        generation.invalidate()
        assertFalse(generation.accepts(inFlight))
        val afterClear = generation.next()
        assertTrue(generation.accepts(afterClear))
        assertFalse(generation.accepts(inFlight))
    }

    // 中7：切 tab 重搜同词也领新世代，旧 tab 响应不串新 tab
    @Test
    fun searchGenerationTabSwitchSupersedes() {
        val generation = SearchGeneration()
        val songTab = generation.next()
        val playlistTab = generation.next()
        val albumTab = generation.next()
        assertFalse(generation.accepts(songTab))
        assertFalse(generation.accepts(playlistTab))
        assertTrue(generation.accepts(albumTab))
    }
}
