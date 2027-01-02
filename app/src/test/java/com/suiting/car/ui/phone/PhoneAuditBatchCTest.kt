// 手机版自查修复批C 单测：返回层级判定（中11）、
// 路由状态键（中12）、详情缓存判定/LRU/身份（中15）。
package com.suiting.car.ui.phone

import com.suiting.car.kugou.SongInfo
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAuditBatchCTest {

    // 中11：壳层五档层级——登录>播放>二级栈>非首页回首页>系统
    @Test
    fun shellBackActionHierarchy() {
        assertEquals(
            PhoneShellBackAction.CloseLogin,
            phoneShellBackAction(
                showLogin = true,
                showPlayer = true,
                routeDepth = 2,
                isHomeDestination = false,
            ),
        )
        assertEquals(
            PhoneShellBackAction.ClosePlayer,
            phoneShellBackAction(
                showLogin = false,
                showPlayer = true,
                routeDepth = 2,
                isHomeDestination = false,
            ),
        )
        assertEquals(
            PhoneShellBackAction.PopRoute,
            phoneShellBackAction(
                showLogin = false,
                showPlayer = false,
                routeDepth = 1,
                isHomeDestination = false,
            ),
        )
        assertEquals(
            PhoneShellBackAction.GoHome,
            phoneShellBackAction(
                showLogin = false,
                showPlayer = false,
                routeDepth = 0,
                isHomeDestination = false,
            ),
        )
        assertEquals(
            PhoneShellBackAction.System,
            phoneShellBackAction(
                showLogin = false,
                showPlayer = false,
                routeDepth = 0,
                isHomeDestination = true,
            ),
        )
    }

    // 中11：详情内层——多选先于筛选，皆无交壳层 pop
    @Test
    fun detailBackActionInnerFirst() {
        assertEquals(
            PhoneDetailBackAction.ExitMultiSelect,
            phoneDetailBackAction(selecting = true, filterOpen = true),
        )
        assertEquals(
            PhoneDetailBackAction.ExitMultiSelect,
            phoneDetailBackAction(selecting = true, filterOpen = false),
        )
        assertEquals(
            PhoneDetailBackAction.CloseFilter,
            phoneDetailBackAction(selecting = false, filterOpen = true),
        )
        assertEquals(
            PhoneDetailBackAction.None,
            phoneDetailBackAction(selecting = false, filterOpen = false),
        )
    }

    // 中11：搜索态任一成立先回初始，初始态交壳层回首页
    @Test
    fun searchBackToInitialDecision() {
        assertTrue(
            phoneSearchBackToInitial(
                searchedKeyword = "周杰伦",
                hasSuggestions = false,
                query = "周杰伦",
            ),
        )
        assertTrue(
            phoneSearchBackToInitial(
                searchedKeyword = "",
                hasSuggestions = true,
                query = "周",
            ),
        )
        assertTrue(
            phoneSearchBackToInitial(
                searchedKeyword = "",
                hasSuggestions = false,
                query = "周",
            ),
        )
        assertFalse(
            phoneSearchBackToInitial(
                searchedKeyword = "",
                hasSuggestions = false,
                query = "",
            ),
        )
        assertFalse(
            phoneSearchBackToInitial(
                searchedKeyword = "",
                hasSuggestions = false,
                query = "  ",
            ),
        )
    }

    // 中12：路由状态键深度+编码串，push/pop 同源生成
    @Test
    fun routeStateKeyByDepthAndRoute() {
        val route = ContentRoute(
            kind = RouteKind.Playlist,
            id = "123",
            title = "歌单",
        )
        assertEquals(
            "route-1-${route.encode()}",
            phoneRouteStateKey(1, route.encode()),
        )
        // 同路由不同深度键不同（艺人→专辑→艺人链不串状态）
        assertTrue(
            phoneRouteStateKey(1, route.encode()) !=
                phoneRouteStateKey(2, route.encode()),
        )
    }

    // 中15：缓存键只取 kind+id，入口标题/封面不同仍命中
    @Test
    fun detailCacheKeyIgnoresEntryMetadata() {
        val fromSearch = ContentRoute(
            kind = RouteKind.Playlist,
            id = "42",
            title = "搜索来的标题",
            coverUrl = "a.jpg",
        )
        val fromHome = ContentRoute(
            kind = RouteKind.Playlist,
            id = "42",
            title = "首页标题",
            coverUrl = "b.jpg",
        )
        assertEquals(
            phoneDetailCacheKey(fromSearch),
            phoneDetailCacheKey(fromHome),
        )
        assertEquals("Playlist:42", phoneDetailCacheKey(fromSearch))
        val album = ContentRoute(kind = RouteKind.Album, id = "42")
        assertTrue(
            phoneDetailCacheKey(album) !=
                phoneDetailCacheKey(fromSearch),
        )
    }

    // 中15：登录身份键——游客恒定、登录按 userid、异常值回游客
    @Test
    fun detailCacheIdentityByLogin() {
        assertEquals("guest", phoneDetailCacheIdentity(false, "0"))
        assertEquals("guest", phoneDetailCacheIdentity(false, "999"))
        assertEquals("user:999", phoneDetailCacheIdentity(true, "999"))
        assertEquals("guest", phoneDetailCacheIdentity(true, "0"))
        assertEquals("guest", phoneDetailCacheIdentity(true, ""))
    }

    // 中15：可用判定——身份一致且非强制刷新
    @Test
    fun detailCacheUsableDecision() {
        assertTrue(
            phoneDetailCacheUsable("guest", "guest", forceRefresh = false),
        )
        assertFalse(
            phoneDetailCacheUsable("guest", "guest", forceRefresh = true),
        )
        assertFalse(
            phoneDetailCacheUsable(
                "guest",
                "user:999",
                forceRefresh = false,
            ),
        )
        assertFalse(
            phoneDetailCacheUsable(
                "user:111",
                "user:999",
                forceRefresh = false,
            ),
        )
    }

    // 中15：命中/身份不一致清条目/强制刷新绕过但不删
    @Test
    fun detailCacheStoreHitAndIdentityEvict() {
        val store = PhoneDetailCacheStore(capacity = 4)
        val payload = PhoneRankDetailPayload(
            songs = listOf(SongInfo(name = "歌", hash = "h1")),
        )
        store.put("Rank:1", "guest", payload)
        assertEquals(
            payload,
            store.get("Rank:1", "guest", forceRefresh = false),
        )
        // 强制刷新绕过（重试重拉），条目保留供失败保底
        assertNull(store.get("Rank:1", "guest", forceRefresh = true))
        assertEquals(
            payload,
            store.get("Rank:1", "guest", forceRefresh = false),
        )
        // 登录后身份不一致：不可用且旧条目清除
        assertNull(
            store.get("Rank:1", "user:999", forceRefresh = false),
        )
        assertEquals(0, store.size())
        assertNull(store.get("Rank:404", "guest", forceRefresh = false))
    }

    // 中15：LRU 超限淘汰最久未用，命中刷新使用序
    @Test
    fun detailCacheStoreLruEviction() {
        val store = PhoneDetailCacheStore(capacity = 3)
        fun payload(name: String) = PhoneRankDetailPayload(
            songs = listOf(SongInfo(name = name, hash = name)),
        )
        store.put("Rank:1", "guest", payload("a"))
        store.put("Rank:2", "guest", payload("b"))
        store.put("Rank:3", "guest", payload("c"))
        // 命中 Rank:1 后其变为最近使用，Rank:2 成最久未用
        store.get("Rank:1", "guest", forceRefresh = false)
        store.put("Rank:4", "guest", payload("d"))
        assertEquals(3, store.size())
        assertNull(store.get("Rank:2", "guest", forceRefresh = false))
        assertEquals(
            payload("a"),
            store.get("Rank:1", "guest", forceRefresh = false),
        )
        assertEquals(
            payload("d"),
            store.get("Rank:4", "guest", forceRefresh = false),
        )
        store.clear()
        assertEquals(0, store.size())
    }
}
