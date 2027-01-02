// 手机版批4 单测：导航栈 push/pop、底栏隐藏判定、路由构造、
// 榜单三榜挑选（切榜判定）、收藏歌单 tab 过滤、资料库五态、
// 多选判定（SongSelectionState 手机多选栏共用逻辑）。
package com.suiting.car.ui.phone

import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.RankCategory
import com.suiting.car.kugou.SingerLite
import com.suiting.car.kugou.SongInfo
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.SongSelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneBatch4Test {

    @Test
    fun routeStackPushPop() {
        val playlist = ContentRoute(
            kind = RouteKind.Playlist,
            id = "g1",
            title = "夜航电台",
        )
        val artist = ContentRoute(
            kind = RouteKind.Artist,
            id = "a1",
            title = "林晚舟",
        )
        var stack = emptyList<String>()
        stack = phoneRoutePush(stack, playlist)
        stack = phoneRoutePush(stack, artist)
        assertEquals(2, stack.size)
        // 栈顶解码回原路由（艺人→专辑链路靠编码串保持）
        assertEquals(artist, ContentRoute.decode(stack.last()))
        stack = phoneRoutePop(stack)
        assertEquals(playlist, ContentRoute.decode(stack.last()))
        stack = phoneRoutePop(stack)
        assertTrue(stack.isEmpty())
        // 空栈 pop 原样返回，不崩
        assertTrue(phoneRoutePop(stack).isEmpty())
    }

    @Test
    fun bottomBarHiddenOnSecondaryPages() {
        assertTrue(phoneBottomBarVisible(0))
        assertFalse(phoneBottomBarVisible(1))
        assertFalse(phoneBottomBarVisible(3))
    }

    @Test
    fun routeBuildersCarryIds() {
        val playlist = PlaylistSummary(
            id = "g9",
            title = "海边自驾",
            coverUrl = "https://img/1.jpg",
            playCount = 12345L,
        )
        val route = playlistRoute(playlist)
        assertEquals(RouteKind.Playlist, route.kind)
        assertEquals("g9", route.id)
        assertEquals("12345", route.extra)

        val song = SongInfo(
            hash = "h1",
            name = "夜航星",
            singer = "林晚舟",
            singers = listOf(
                SingerLite(id = "", name = "佚名"),
                SingerLite(id = "a7", name = "林晚舟"),
            ),
            albumId = "al3",
            albumName = "星尘集",
        )
        // 跳过空 id 歌手，取首个有 id 的
        assertEquals("a7", songArtistRoute(song)?.id)
        assertEquals("al3", songAlbumRoute(song)?.id)
        // 无 id 时菜单项不出现（null），不画死入口
        assertNull(
            songArtistRoute(SongInfo(hash = "h2")),
        )
        assertNull(
            songAlbumRoute(SongInfo(hash = "h2", albumId = "0")),
        )
    }

    @Test
    fun featuredRanksMatchKeywordsThenFallback() {
        val categories = listOf(
            RankCategory(
                rankId = 1,
                rankName = "官方榜",
                children = listOf(
                    RankCategory(rankId = 11, rankName = "热歌榜"),
                    RankCategory(rankId = 12, rankName = "飙升榜"),
                    RankCategory(rankId = 13, rankName = "流行指数榜"),
                ),
            ),
            RankCategory(
                rankId = 2,
                rankName = "地区榜",
                children = listOf(
                    RankCategory(rankId = 21, rankName = "内地榜"),
                    RankCategory(rankId = 22, rankName = "新歌榜"),
                ),
            ),
        )
        val featured = phoneFeaturedRanks(categories)
        // 飙升/热歌/新歌按名匹配，顺序固定（切榜页签序）
        assertEquals(
            listOf("飙升榜", "热歌榜", "新歌榜"),
            featured.map { it.rankName },
        )
        // 无关键词命中时兜底叶子前 3，不硬编码 rankId
        val fallback = phoneFeaturedRanks(
            listOf(
                RankCategory(rankId = 31, rankName = "摇滚榜"),
                RankCategory(rankId = 32, rankName = "民谣榜"),
                RankCategory(rankId = 33, rankName = "爵士榜"),
                RankCategory(rankId = 34, rankName = "古典榜"),
            ),
        )
        assertEquals(
            listOf("摇滚榜", "民谣榜", "爵士榜"),
            fallback.map { it.rankName },
        )
        assertTrue(phoneFeaturedRanks(emptyList()).isEmpty())
    }

    @Test
    fun collectedFilterByTab() {
        val created = listOf(
            PlaylistSummary(id = "c1", title = "夜航收藏"),
        )
        val collected = listOf(
            PlaylistSummary(id = "s1", title = "城市霓虹"),
            PlaylistSummary(id = "s2", title = "海边自驾"),
        )
        assertEquals(
            listOf("c1" to true, "s1" to false, "s2" to false),
            phoneCollectedFilter(
                PhoneCollectedTab.All, created, collected,
            ).map { it.first.id to it.second },
        )
        assertEquals(
            1,
            phoneCollectedFilter(
                PhoneCollectedTab.Created, created, collected,
            ).size,
        )
        assertEquals(
            2,
            phoneCollectedFilter(
                PhoneCollectedTab.Collected, created, collected,
            ).size,
        )
    }

    @Test
    fun libraryStateKeyPriority() {
        // guest > loading > error > syncOff > empty > content
        assertEquals(
            "guest",
            phoneLibraryStateKey(true, true, true, false, true),
        )
        assertEquals(
            "loading",
            phoneLibraryStateKey(false, true, true, true, true),
        )
        assertEquals(
            "error",
            phoneLibraryStateKey(false, false, true, true, true),
        )
        assertEquals(
            "syncOff",
            phoneLibraryStateKey(false, false, false, false, true),
        )
        assertEquals(
            "empty",
            phoneLibraryStateKey(false, false, false, true, true),
        )
        // 有内容时 loading/error 不盖内容
        assertEquals(
            "content",
            phoneLibraryStateKey(false, true, true, true, false),
        )
    }

    @Test
    fun multiSelectSelectionState() {
        val songs = listOf(
            SongInfo(hash = "h1", name = "一"),
            SongInfo(hash = "h2", name = "二"),
            SongInfo(hash = "", name = "无 hash"),
        )
        var selection = SongSelectionState().enter()
        assertTrue(selection.selecting)
        selection = selection.toggle(songs[0])
        assertEquals(1, selection.count(songs))
        assertTrue(selection.isSelected(songs[0]))
        assertFalse(selection.isSelected(songs[1]))
        // 无 hash 曲不可选（key 空），多选栏不计入
        selection = selection.toggle(songs[2])
        assertEquals(1, selection.count(songs))
        // 全选为逻辑标记：pool 内可播曲全中
        selection = selection.toggleSelectAll(songs)
        assertTrue(selection.allSelected(songs.take(2)))
        assertEquals(
            listOf("h1", "h2"),
            selection.selectedSongs(songs).map { it.hash },
        )
        // 全选态再点一首走 excluded
        selection = selection.toggle(songs[0])
        assertFalse(selection.isSelected(songs[0]))
        assertEquals(1, selection.count(songs))
        // 退出清空
        assertFalse(selection.exit().selecting)
    }
}
