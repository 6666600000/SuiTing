// 批3 定位/排序/多选矩阵 + 搜索历史 + 路由编码单测。
// 规格：car_song_list_actions.dart、search_history_service.dart、S-16 状态保持。
package com.suiting.car.ui

import com.suiting.car.data.mergeSearchHistory
import com.suiting.car.kugou.SongInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongListActionsTest {

    private fun song(
        name: String,
        singer: String = "歌手",
        album: String = "专辑",
        hash: String = name,
        id: String = "",
    ) = SongInfo(
        hash = hash,
        name = name,
        singer = singer,
        albumName = album,
        id = id,
    )

    @Test
    fun sortModesPinyinOrder() {
        val songs = listOf(
            song("陈情令"),
            song("爱你"),
            song("白月光"),
            song("Apple"),
        )
        // 默认序保持原序（歌单默认序/榜单官方序）
        assertEquals(
            listOf("陈情令", "爱你", "白月光", "Apple"),
            songs.sortedByMode(SongSortMode.DefaultOrder).map { it.name },
        )
        // 拼音序：爱(ai) < 白(bai) < 陈(chen)，英文在中文前（Collator zh）
        val byTitle = songs.sortedByMode(SongSortMode.ByTitle).map { it.name }
        assertTrue(byTitle.indexOf("爱你") < byTitle.indexOf("白月光"))
        assertTrue(byTitle.indexOf("白月光") < byTitle.indexOf("陈情令"))
        assertEquals("Apple", byTitle.first())

        val byArtist = listOf(
            song("歌1", singer = "周杰伦"),
            song("歌2", singer = "阿妹"),
        ).sortedByMode(SongSortMode.ByArtist)
        assertEquals("阿妹", byArtist.first().singer)

        val byAlbum = listOf(
            song("歌1", album = "星尘集"),
            song("歌2", album = "爱在西元前"),
        ).sortedByMode(SongSortMode.ByAlbum)
        assertEquals("爱在西元前", byAlbum.first().albumName)
    }

    @Test
    fun sortByDurationAndAddedTime() {
        // 按时长升序，未知时长（0）排最后
        val byDuration = listOf(
            SongInfo(name = "长", hash = "a", duration = 300),
            SongInfo(name = "未知", hash = "b", duration = 0),
            SongInfo(name = "短", hash = "c", duration = 120),
        ).sortedByMode(SongSortMode.ByDuration).map { it.name }
        assertEquals(listOf("短", "长", "未知"), byDuration)
        // 按添加时间降序（最近在前），无添加时间排最后
        val byAdded = listOf(
            SongInfo(name = "旧", hash = "a", addedAtMs = 1_000L),
            SongInfo(name = "无时间", hash = "b"),
            SongInfo(name = "新", hash = "c", addedAtMs = 9_000L),
        ).sortedByMode(SongSortMode.ByAddedTime).map { it.name }
        assertEquals(listOf("新", "旧", "无时间"), byAdded)
    }

    @Test
    fun sortMatrixKinds() {
        // 歌单类三者都有；其余只有定位+多选
        assertTrue(SongListKind.Playlist.hasSort)
        assertFalse(SongListKind.OrderedOnly.hasSort)
    }

    @Test
    fun selectionLogicSelectAll() {
        val pool = listOf(song("a"), song("b"), song("c"))
        var state = SongSelectionState().enter()
        assertTrue(state.selecting)
        assertEquals(0, state.count(pool))

        state = state.toggle(pool[0])
        assertTrue(state.isSelected(pool[0]))
        assertEquals(1, state.count(pool))
        state = state.toggle(pool[0])
        assertFalse(state.isSelected(pool[0]))

        // 逻辑全选 + 排除
        state = state.toggleSelectAll(pool)
        assertTrue(state.allSelected(pool))
        assertEquals(3, state.count(pool))
        state = state.toggle(pool[1])
        assertFalse(state.isSelected(pool[1]))
        assertEquals(listOf("a", "c"), state.selectedSongs(pool).map { it.name })

        // 再次全选切换为清空
        state = state.toggleSelectAll(pool)
        assertTrue(state.allSelected(pool))
        state = state.toggleSelectAll(pool)
        assertEquals(0, state.count(pool))

        state = state.exit()
        assertFalse(state.selecting)
        assertEquals(0, state.count(pool))
    }

    @Test
    fun selectionKeyFallbackToId() {
        val noHash = song("下架歌", hash = "", id = "123")
        var state = SongSelectionState().enter()
        state = state.toggle(noHash)
        assertTrue(state.isSelected(noHash))
        val noKey = song("无键歌", hash = "", id = "")
        assertFalse(state.toggle(noKey).isSelected(noKey))
    }

    @Test
    fun locateCurrent() {
        val songs = listOf(song("a"), song("b"), song("c"))
        assertEquals(1, locateCurrentIndex(songs, "b"))
        assertEquals(-1, locateCurrentIndex(songs, "x"))
        assertEquals(-1, locateCurrentIndex(songs, null))
        assertEquals(-1, locateCurrentIndex(songs, ""))
    }

    @Test
    fun searchHistoryMerge() {
        var history = emptyList<String>()
        history = mergeSearchHistory(history, "夜航")
        history = mergeSearchHistory(history, "爵士")
        assertEquals(listOf("爵士", "夜航"), history)
        // 重复移到最前
        history = mergeSearchHistory(history, "夜航")
        assertEquals(listOf("夜航", "爵士"), history)
        // 空关键词不入历史
        assertEquals(history, mergeSearchHistory(history, "  "))
        // 上限 10
        var many = emptyList<String>()
        for (i in 1..12) many = mergeSearchHistory(many, "词$i")
        assertEquals(10, many.size)
        assertEquals("词12", many.first())
        assertEquals("词3", many.last())
    }

    @Test
    fun routeEncodeDecodeRoundTrip() {
        val route = ContentRoute(
            kind = RouteKind.Playlist,
            id = "collection_3_1_2_0",
            title = "雨天咖啡馆 | 精选",
            coverUrl = "https://img.example.com/a b.jpg",
            subtitle = "48首 · 5970.7万播放",
            extra = "59707000",
        )
        val decoded = ContentRoute.decode(route.encode())
        assertEquals(route, decoded)
        assertEquals(null, ContentRoute.decode("bad"))
        assertEquals(null, ContentRoute.decode("Nope|1|2|3|4|5"))
    }

    @Test
    fun cleanSongTitleRules() {
        assertEquals(
            "夜航星",
            com.suiting.car.kugou.cleanSongTitle("林晚舟 - 夜航星", "林晚舟", emptyList()),
        )
        // 前缀与歌手无关保留原名
        assertEquals(
            "Part 1 - The Beginning",
            com.suiting.car.kugou.cleanSongTitle(
                "Part 1 - The Beginning", "林晚舟", emptyList(),
            ),
        )
        // 未知艺人剥离前缀
        assertEquals(
            "夜航星",
            com.suiting.car.kugou.cleanSongTitle("某人 - 夜航星", "未知艺人", emptyList()),
        )
    }
}
