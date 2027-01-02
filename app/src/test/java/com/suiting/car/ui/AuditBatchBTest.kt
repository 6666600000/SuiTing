// 自查修复批B 共享层单测：发现失败不缓存（中6）、电台结局、
// 搜索恢复一致性（中7）、关注错误（中8）、首页部分失败合并。
package com.suiting.car.ui

import com.suiting.car.kugou.DailyRecommend
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditBatchBTest {

    // 中6：只有成功才置 Loaded 写缓存，失败重进可重试
    @Test
    fun discoverFailureDoesNotCacheLoaded() {
        assertTrue(discoverShouldCacheLoaded(success = true))
        assertFalse(discoverShouldCacheLoaded(success = false))
    }

    // 中6：失败不置 Loaded 后错误优先，不掩成永久 loading
    @Test
    fun discoverTabLoadingYieldsToError() {
        assertTrue(discoverTabLoading(loading = true, loaded = false, error = null))
        assertTrue(discoverTabLoading(loading = false, loaded = false, error = null))
        assertFalse(
            discoverTabLoading(
                loading = false,
                loaded = false,
                error = "专辑加载失败",
            ),
        )
        assertFalse(discoverTabLoading(loading = false, loaded = true, error = null))
    }

    // 同类：电台双路结局四分（真空不报假错误、部分不静默）
    @Test
    fun radioOutcomeFourWays() {
        assertEquals(
            "content",
            radioLoadOutcome(true, true, groupsEmpty = false, recommendedEmpty = true),
        )
        assertEquals(
            "empty",
            radioLoadOutcome(true, true, groupsEmpty = true, recommendedEmpty = true),
        )
        assertEquals(
            "partial",
            radioLoadOutcome(false, true, groupsEmpty = true, recommendedEmpty = false),
        )
        assertEquals(
            "error",
            radioLoadOutcome(false, true, groupsEmpty = true, recommendedEmpty = true),
        )
        assertEquals(
            "error",
            radioLoadOutcome(false, false, groupsEmpty = true, recommendedEmpty = true),
        )
    }

    // 中7：已搜词恢复而结果丢失/不一致才重拉，一致不重拉
    @Test
    fun searchRestoreOnlyOnMismatch() {
        assertTrue(searchNeedsRestore("周杰伦", ""))
        assertTrue(searchNeedsRestore("周杰伦", "林俊杰"))
        assertFalse(searchNeedsRestore("周杰伦", "周杰伦"))
        assertFalse(searchNeedsRestore("", ""))
        assertFalse(searchNeedsRestore("", "周杰伦"))
    }

    // 中8：关注成功清错、失败明示错误码/网络
    @Test
    fun followsErrorWording() {
        assertNull(followsSyncError(success = true, errorCode = null, status = null))
        assertEquals(
            "关注歌手同步失败 错误码 123",
            followsSyncError(success = false, errorCode = 123L, status = null),
        )
        // 批E 离线感知：无错误码时按在线/离线分文案
        assertEquals(
            "关注歌手同步失败，服务暂时不可用，稍后重试",
            followsSyncError(
                success = false, errorCode = null, status = null,
                online = true,
            ),
        )
        assertEquals(
            "关注歌手同步失败，当前无网络连接，联网后重试",
            followsSyncError(
                success = false, errorCode = null, status = null,
                online = false,
            ),
        )
    }

    // 首页部分失败：失败分区保留旧数据，成功分区更新
    @Test
    fun homeMergeKeepsFailedSections() {
        val old = HomeLoadResult(
            daily = DailyRecommend(title = "旧每日"),
            playlists = listOf(PlaylistSummary(id = "p1", title = "旧歌单")),
            topSongs = listOf(SongInfo(hash = "t1", name = "旧新歌")),
        )
        val loaded = HomeLoadResult(
            daily = null,
            playlists = listOf(PlaylistSummary(id = "p2", title = "新歌单")),
            topSongs = emptyList(),
            failedSections = listOf("每日推荐", "新歌速递"),
        )
        val merged = mergeHomeRefresh(old, loaded)
        assertEquals("旧每日", merged.daily?.title)
        assertEquals("p2", merged.playlists.first().id)
        assertEquals("t1", merged.topSongs.first().hash)
        assertNull(merged.error)
        assertEquals(loaded.failedSections, merged.failedSections)
    }

    // 首页部分失败：成功空是真空要更新，不保留旧数据冒充
    @Test
    fun homeMergeAcceptsSuccessfulEmpty() {
        val old = HomeLoadResult(
            topSongs = listOf(SongInfo(hash = "t1", name = "旧新歌")),
        )
        val merged = mergeHomeRefresh(old, HomeLoadResult())
        assertTrue(merged.topSongs.isEmpty())
        assertTrue(merged.error != null)
    }

    // 首页部分失败：无旧内容直接用新结果；文案分保留/未保留
    @Test
    fun homePartialNoticeWording() {
        val loaded = HomeLoadResult(
            topSongs = listOf(SongInfo(hash = "t1", name = "新歌")),
            failedSections = listOf("每日推荐"),
        )
        assertEquals(loaded, mergeHomeRefresh(HomeLoadResult(), loaded))
        assertNull(homePartialFailureNotice(emptyList(), retainedOld = true))
        assertTrue(
            homePartialFailureNotice(listOf("每日推荐"), retainedOld = true)!!
                .contains("已保留当前内容"),
        )
        assertTrue(
            homePartialFailureNotice(listOf("每日推荐"), retainedOld = false)!!
                .contains("稍后重试"),
        )
    }
}
