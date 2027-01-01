// 定位/排序/多选共享逻辑。口径：lib/ui/widgets/car_song_list_actions.dart
// （CarSongSortMode / CarSongSelection）+ 用户拍板矩阵：歌单类定位+排序+多选
// 三者都有；专辑/每日推荐/排行榜/新歌速递/艺人/云盘/播放队列只有定位+多选，
// 原始顺序本身是信息（榜单名次/专辑曲序/服务端序/队列序），不给排序。
package com.suiting.car.ui

import com.suiting.car.kugou.SongInfo
import java.text.Collator
import java.util.Locale

/** car_song_list_actions.dart CarSongSortMode。 */
enum class SongSortMode(val label: String) {
    DefaultOrder("默认顺序"),
    ByTitle("按歌名"),
    ByArtist("按歌手"),
    ByAlbum("按专辑"),
    ByDuration("按时长"),
    ByAddedTime("按添加时间"),
    ;

    fun labelWithDefault(defaultLabel: String): String =
        if (this == DefaultOrder) defaultLabel else label

    companion object {
        fun fromName(name: String?): SongSortMode =
            entries.firstOrNull { it.name == name } ?: DefaultOrder
    }
}

/**
 * PinyinUtils.comparePinyin 等价物：中文按拼音序。
 * Dart 用 lpinyin 转拼音 key；Kotlin 侧用平台 Collator(zh)（默认拼音排序），
 * 拼音相同按原字符串兜底，与原版 comparePinyin 的两段比较一致。
 */
object PinyinCompare {
    private val collator: Collator = Collator.getInstance(Locale.CHINA)

    fun compare(a: String, b: String): Int {
        val result = collator.compare(a, b)
        return if (result != 0) result else a.compareTo(b)
    }
}

/** CarSongSortMode.sorted：返回新列表，不修改原列表。 */
fun List<SongInfo>.sortedByMode(mode: SongSortMode): List<SongInfo> = when (mode) {
    SongSortMode.DefaultOrder -> this
    SongSortMode.ByTitle -> sortedWith { a, b -> PinyinCompare.compare(a.name, b.name) }
    SongSortMode.ByArtist -> sortedWith { a, b -> PinyinCompare.compare(a.singer, b.singer) }
    SongSortMode.ByAlbum -> sortedWith { a, b ->
        PinyinCompare.compare(a.albumName, b.albumName)
    }
    // 按时长升序（自查 C 段）；时长未知（0）排最后保持原序稳定
    SongSortMode.ByDuration -> sortedWith(
        compareBy<SongInfo> { if (it.duration > 0) 0 else 1 }
            .thenBy { it.duration },
    )
    // 按添加时间降序（最近添加在前）；无添加时间排最后保持原序稳定
    SongSortMode.ByAddedTime -> sortedWith(
        compareBy<SongInfo> { if (it.addedAtMs != null) 0 else 1 }
            .thenByDescending { it.addedAtMs ?: Long.MIN_VALUE },
    )
}

/** 列表页类别，决定定位/排序/多选矩阵。 */
enum class SongListKind(val hasSort: Boolean) {
    /** 歌单类：定位+排序+多选。 */
    Playlist(hasSort = true),

    /** 专辑/每日推荐/排行榜/新歌速递/艺人/电台/推荐卡：定位+多选。 */
    OrderedOnly(hasSort = false),
}

/**
 * car_song_list_actions.dart CarSongSelection：已加载列表范围多选，
 * 全选为逻辑全选标记（selectAll + excluded），非逐条勾选。
 * 状态可序列化（S-16 rememberSaveable）：selecting/selectAll/selected/excluded。
 */
data class SongSelectionState(
    val selecting: Boolean = false,
    val selectAll: Boolean = false,
    val selected: Set<String> = emptySet(),
    val excluded: Set<String> = emptySet(),
) {
    fun enter(): SongSelectionState = SongSelectionState(selecting = true)

    fun exit(): SongSelectionState = SongSelectionState()

    fun isSelected(song: SongInfo): Boolean {
        val key = keyOf(song)
        if (key.isEmpty()) return false
        return if (selectAll) key !in excluded else key in selected
    }

    fun toggle(song: SongInfo): SongSelectionState {
        val key = keyOf(song)
        if (key.isEmpty()) return this
        return if (selectAll) {
            copy(excluded = if (key in excluded) excluded - key else excluded + key)
        } else {
            copy(selected = if (key in selected) selected - key else selected + key)
        }
    }

    fun allSelected(pool: List<SongInfo>): Boolean =
        pool.isNotEmpty() && pool.all { isSelected(it) }

    fun toggleSelectAll(pool: List<SongInfo>): SongSelectionState =
        if (allSelected(pool)) {
            copy(selectAll = false, selected = emptySet(), excluded = emptySet())
        } else {
            copy(selectAll = true, selected = emptySet(), excluded = emptySet())
        }

    fun count(pool: List<SongInfo>): Int = pool.count { isSelected(it) }

    fun selectedSongs(pool: List<SongInfo>): List<SongInfo> =
        pool.filter { isSelected(it) }

    companion object {
        /** CarSongSelection.keyOf：hash 优先，空则 id。 */
        fun keyOf(song: SongInfo): String = song.hash.ifEmpty { song.id }
    }
}

/** 队列行稳定 key：歌曲 id + 队列实例唯一标识（不含 index，重排/删除不串位、重复曲不撞 key）。 */
fun queueEntryKey(song: SongInfo, entryId: Long): String =
    "${SongSelectionState.keyOf(song)}#$entryId"

/**
 * 静态歌曲列表稳定 key：歌曲 id + 同 id 第几次出现（不含 index）。
 * 唯一曲排序/过滤后 key 不变；重复曲靠出现次序区分不撞 key。
 */
fun stableSongKeys(songs: List<SongInfo>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return songs.map { song ->
        val base = SongSelectionState.keyOf(song).ifEmpty { song.name }
        val occurrence = seen.getOrDefault(base, 0)
        seen[base] = occurrence + 1
        "$base#$occurrence"
    }
}

/** 定位：当前播放曲在展示列表中的下标（hash 匹配），不在列表返回 -1。 */
fun locateCurrentIndex(songs: List<SongInfo>, currentHash: String?): Int {
    if (currentHash.isNullOrEmpty()) return -1
    return songs.indexOfFirst { it.hash == currentHash }
}
