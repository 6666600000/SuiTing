@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 歌曲列表页脚手架（批1 共享件落地）：pane 内 Hero + herobar +
// 定位/排序/多选矩阵。规格：v15 歌单详情屏（Hero pane内756×252
// 四角28、herobar SplitButton56+likebtn+toolbtn）、多选态屏
// （Hero200 close/已选N首、herobar 三 tonal52+全选 toolbtn）、
// 排序菜单屏（popmenu300 mrow 图标+16/600）；
// car_song_list_actions.dart 矩阵与多选批量动作
// （下一首/加入歌单/收藏，播放所选并入下一首/播放全部语义外
// 不再底部悬浮条，M15）。
// S-16：排序/多选/筛选词 rememberSaveable，列表滚动
// rememberLazyListState 自带保持。
package com.suiting.car.ui

import androidx.compose.material3.IconButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Album
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Checklist
import io.github.hlcaptain.symbols.material.rounded.vectors.Close
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.MyLocation
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import io.github.hlcaptain.symbols.material.rounded.vectors.Schedule
import io.github.hlcaptain.symbols.material.rounded.vectors.SelectAll
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.Sort
import io.github.hlcaptain.symbols.material.rounded.vectors.SortByAlpha
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.SongInfo
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.launch

/**
 * 页头形态（批2 H8）：Hero=歌单详情模板（默认，其余调用不变）；
 * PaneHead=云盘形态（返回56+标题+searchbar300+toolbar 容量/定位/多选，
 * 无播放全部，登记 contract.json registeredGaps）。
 */
enum class SongListHeaderMode { Hero, PaneHead }

@Composable
fun SongListScaffold(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    kind: SongListKind,
    songs: List<SongInfo>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
    heroKicker: String? = null,
    heroHeightDp: Int = Contract.HERO_HEIGHT_DP,
    showFilter: Boolean = false,
    showNumbers: Boolean = false,
    emphasizeTopNumbers: Boolean = false,
    defaultSortLabel: String = "默认顺序",
    extraActionLabel: String? = null,
    extraActionIcon: ImageVector? = null,
    onExtraAction: (() -> Unit)? = null,
    headerMode: SongListHeaderMode = SongListHeaderMode.Hero,
    filterPlaceholder: String = "在歌单内搜索",
    // N8：专辑行无 more 钮（合同 grow 带 more 的只有
    // 首页推荐/歌单详情/搜索/云盘），专辑页传 false
    showMore: Boolean = true,
) {
    val playerState by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val listState = rememberLazyListState()

    var sortModeName by rememberSaveable { mutableStateOf(SongSortMode.DefaultOrder.name) }
    val sortMode = SongSortMode.fromName(sortModeName)
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectAll by rememberSaveable { mutableStateOf(false) }
    var selectedKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var excludedKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var sortMenuOpen by rememberSaveable { mutableStateOf(false) }
    var addToPlaylistOpen by rememberSaveable { mutableStateOf(false) }

    val selection = SongSelectionState(
        selecting = selecting,
        selectAll = selectAll,
        selected = selectedKeys.toSet(),
        excluded = excludedKeys.toSet(),
    )
    fun applySelection(next: SongSelectionState) {
        selecting = next.selecting
        selectAll = next.selectAll
        selectedKeys = next.selected.toList()
        excludedKeys = next.excluded.toList()
    }

    val filtered = if (showFilter && filterQuery.isNotBlank()) {
        val q = filterQuery.trim()
        songs.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.singer.contains(q, ignoreCase = true) ||
                it.albumName.contains(q, ignoreCase = true)
        }
    } else {
        songs
    }
    val displayed = if (kind.hasSort) filtered.sortedByMode(sortMode) else filtered
    val playablePool = displayed.filter { it.hash.isNotEmpty() }
    val currentHash = playerState.current?.hash
    val selectedSongs = selection.selectedSongs(playablePool)

    fun playFrom(song: SongInfo) {
        if (song.hash.isEmpty()) {
            onNotice("这首歌暂不可播放")
            return
        }
        val index = playablePool.indexOfFirst { it.hash == song.hash }
        if (index >= 0) {
            engine.playQueue(playablePool, index)
            onNotice("正在加载「${song.name}」")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(
                start = Contract.PANE_PADDING_START_DP.dp,
                end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                top = Contract.PANE_PADDING_VERTICAL_DP.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        if (headerMode == SongListHeaderMode.PaneHead) {
            // 云盘 pane-head（批2 H8）：返回 tonal56 + 标题32 +
            // 右 searchbar300 内搜；多选态标题切已选数、隐藏内搜。
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalIconButton(
                    // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                    shapes = IconButtonDefaults.shapes(),
                    onClick = {
                        if (selecting) {
                            applySelection(selection.exit())
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                ) {
                    Icon(
                        if (selecting) {
                            Symbols.Material.Rounded.Filled.Close
                        } else {
                            Symbols.Material.Rounded.Filled.ArrowBack
                        },
                        contentDescription = if (selecting) {
                            "退出多选"
                        } else {
                            "返回"
                        },
                        modifier = Modifier.size(
                            Contract.ICON_SIZE_LARGE_DP.dp,
                        ),
                    )
                }
                Text(
                    if (selecting) {
                        "已选 ${selection.count(playablePool)} 首"
                    } else {
                        title
                    },
                    style = paneTitleStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // B1：多选进出内搜横向展开/收起不硬跳
                AnimatedVisibility(
                    visible = showFilter && !selecting,
                    enter = androidx.compose.animation
                        .expandHorizontally(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) + fadeIn(
                        animationSpec = motion.defaultEffectsSpec(),
                    ),
                    exit = androidx.compose.animation
                        .shrinkHorizontally(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                ) {
                    CanvasSearchBar(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        onSearch = { filterQuery = it },
                        placeholder = filterPlaceholder,
                        modifier = Modifier.width(
                            Contract.CLOUD_SEARCH_BAR_WIDTH_DP.dp,
                        ),
                    )
                }
            }
        } else {
        HeroHeader(
            coverUrl = coverUrl,
            kicker = if (selecting) "多选模式" else heroKicker,
            title = if (selecting) {
                "已选 ${selection.count(playablePool)} 首"
            } else {
                title
            },
            subtitle = if (selecting) {
                "$title · 共 ${displayed.size} 首"
            } else {
                subtitle
            },
            onBack = {
                if (selecting) applySelection(selection.exit()) else onBack()
            },
            heightDp = if (selecting) {
                Contract.HERO_HEIGHT_MULTISELECT_DP
            } else {
                heroHeightDp
            },
            backIcon = if (selecting) {
                Symbols.Material.Rounded.Filled.Close
            } else {
                Symbols.Material.Rounded.Filled.ArrowBack
            },
            backDescription = if (selecting) "退出多选" else "返回",
        )
        }

        if (selecting && headerMode == SongListHeaderMode.PaneHead) {
            // PaneHead 多选 toolbar：三 tonal52 + 全选（无 herobar 重叠）
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TonalLargeButton(
                    label = "下一首播放",
                    icon = Symbols.Material.Rounded.Filled.SkipNext,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = {
                        val added = engine.playNext(selectedSongs)
                        onNotice(
                            if (added > 0) "已加入下一首 $added 首"
                            else "没有可加入的歌曲",
                        )
                        applySelection(selection.exit())
                    },
                )
                TonalLargeButton(
                    label = "加入歌单",
                    icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = { addToPlaylistOpen = true },
                )
                val account = LocalAccount.current
                TonalLargeButton(
                    label = "收藏",
                    icon = Symbols.Material.Rounded.Filled.Favorite,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            onNotice(
                                account?.favoriteSongs(selectedSongs)
                                    ?: "登录后才能收藏，点右上账号扫码登录",
                            )
                            applySelection(selection.exit())
                        }
                    },
                )
                Spacer(Modifier.weight(1f))
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.SelectAll,
                    unselectedIcon = Symbols.Material.Rounded.SelectAll,
                    label = if (selection.allSelected(playablePool)) {
                        "取消全选"
                    } else {
                        "全选"
                    },
                    selected = selection.allSelected(playablePool),
                    onClick = {
                        applySelection(selection.toggleSelectAll(playablePool))
                    },
                )
            }
        } else if (selecting) {
            // 多选 herobar（M15）：三 btn-tonal52 + 全选 toolbtn，
            // 旧胶囊条 checkbox/完成 + 底部悬浮批量栏已删。
            HeroBar(contentHeightDp = Contract.TONAL_LARGE_BUTTON_HEIGHT_DP) {
                TonalLargeButton(
                    label = "下一首播放",
                    icon = Symbols.Material.Rounded.Filled.SkipNext,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = {
                        val added = engine.playNext(selectedSongs)
                        onNotice(
                            if (added > 0) "已加入下一首 $added 首"
                            else "没有可加入的歌曲",
                        )
                        applySelection(selection.exit())
                    },
                )
                TonalLargeButton(
                    label = "加入歌单",
                    icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = { addToPlaylistOpen = true },
                )
                val account = LocalAccount.current
                TonalLargeButton(
                    label = "收藏",
                    icon = Symbols.Material.Rounded.Filled.Favorite,
                    enabled = selectedSongs.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            onNotice(
                                account?.favoriteSongs(selectedSongs)
                                    ?: "登录后才能收藏，点右上账号扫码登录",
                            )
                            applySelection(selection.exit())
                        }
                    },
                )
                Spacer(Modifier.weight(1f))
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.SelectAll,
                    unselectedIcon = Symbols.Material.Rounded.SelectAll,
                    label = if (selection.allSelected(playablePool)) {
                        "取消全选"
                    } else {
                        "全选"
                    },
                    selected = selection.allSelected(playablePool),
                    onClick = {
                        applySelection(selection.toggleSelectAll(playablePool))
                    },
                )
            }
        } else if (headerMode == SongListHeaderMode.PaneHead) {
            // 云盘 toolbar：容量左置 + 定位/多选 toolbtn 右置，无播放全部
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    subtitle ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (extraActionLabel != null && onExtraAction != null) {
                    HeroTonalButton(
                        label = extraActionLabel,
                        onClick = onExtraAction,
                    )
                }
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.MyLocation,
                    label = "定位",
                    onClick = {
                        val index = locateCurrentIndex(displayed, currentHash)
                        if (index < 0) {
                            onNotice("当前播放不在此列表")
                        } else {
                            scope.launch {
                                listState.animateScrollToItemWithSpec(
                                    index,
                                    motion.defaultSpatialSpec(),
                                )
                            }
                        }
                    },
                )
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.Checklist,
                    label = "多选",
                    enabled = playablePool.isNotEmpty(),
                    onClick = { applySelection(selection.enter()) },
                )
            }
        } else {
            HeroBar {
                SplitPlayButton(
                    label = "播放全部",
                    onPlay = {
                        if (playablePool.isEmpty()) {
                            onNotice("暂无可播放歌曲")
                        } else {
                            engine.playQueue(playablePool, 0)
                            onNotice("正在加载全部 ${playablePool.size} 首")
                        }
                    },
                    onTrailing = {
                        if (playablePool.isEmpty()) {
                            onNotice("暂无可播放歌曲")
                        } else {
                            engine.playQueue(playablePool.shuffled(), 0)
                            onNotice("正在随机加载 ${playablePool.size} 首")
                        }
                    },
                )
                if (extraActionLabel != null && onExtraAction != null) {
                    if (extraActionIcon != null) {
                        HeroIconButton(
                            icon = extraActionIcon,
                            description = extraActionLabel,
                            onClick = onExtraAction,
                        )
                    } else {
                        HeroTonalButton(
                            label = extraActionLabel,
                            onClick = onExtraAction,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.MyLocation,
                    label = "定位",
                    onClick = {
                        val index = locateCurrentIndex(displayed, currentHash)
                        if (index < 0) {
                            onNotice("当前播放不在此列表")
                        } else {
                            scope.launch {
                                listState.animateScrollToItemWithSpec(
                                    index,
                                    motion.defaultSpatialSpec(),
                                )
                            }
                        }
                    },
                )
                if (kind.hasSort) {
                    Box {
                        ToolButton(
                            icon = Symbols.Material.Rounded.Filled.Sort,
                            label = "排序",
                            onClick = { sortMenuOpen = true },
                        )
                        CanvasDropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            SongSortMode.entries.forEach { mode ->
                                CanvasMenuItem(
                                    label = mode.labelWithDefault(
                                        defaultSortLabel,
                                    ),
                                    icon = when (mode) {
                                        SongSortMode.DefaultOrder ->
                                            Symbols.Material.Rounded.Filled.Sort
                                        SongSortMode.ByTitle ->
                                            Symbols.Material.Rounded.Filled
                                                .SortByAlpha
                                        SongSortMode.ByArtist ->
                                            Symbols.Material.Rounded.Filled
                                                .Person
                                        SongSortMode.ByAlbum ->
                                            Symbols.Material.Rounded.Filled
                                                .Album
                                        SongSortMode.ByDuration ->
                                            Symbols.Material.Rounded.Filled
                                                .Schedule
                                        SongSortMode.ByAddedTime ->
                                            Symbols.Material.Rounded.Filled
                                                .History
                                    },
                                    unselectedIcon = when (mode) {
                                        SongSortMode.DefaultOrder ->
                                            Symbols.Material.Rounded.Sort
                                        SongSortMode.ByTitle ->
                                            Symbols.Material.Rounded
                                                .SortByAlpha
                                        SongSortMode.ByArtist ->
                                            Symbols.Material.Rounded
                                                .Person
                                        SongSortMode.ByAlbum ->
                                            Symbols.Material.Rounded
                                                .Album
                                        SongSortMode.ByDuration ->
                                            Symbols.Material.Rounded
                                                .Schedule
                                        SongSortMode.ByAddedTime ->
                                            Symbols.Material.Rounded
                                                .History
                                    },
                                    selected = mode == sortMode,
                                    onClick = {
                                        sortModeName = mode.name
                                        sortMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                ToolButton(
                    icon = Symbols.Material.Rounded.Filled.Checklist,
                    label = "多选",
                    enabled = playablePool.isNotEmpty(),
                    onClick = { applySelection(selection.enter()) },
                )
            }
        }

        if (showFilter && headerMode == SongListHeaderMode.Hero) {
            // 详情内搜官方 SearchBar；多选态隐藏（N15 登记），
            // B1 纵向展开/收起动画
            AnimatedVisibility(
                visible = !selecting,
                enter = expandVertically(
                    animationSpec = motion.defaultSpatialSpec(),
                ) + fadeIn(
                    animationSpec = motion.defaultEffectsSpec(),
                ),
                exit = shrinkVertically(
                    animationSpec = motion.defaultSpatialSpec(),
                ) + fadeOut(
                    animationSpec = motion.fastEffectsSpec(),
                ),
            ) {
                CanvasSearchBar(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    onSearch = { filterQuery = it },
                    placeholder = filterPlaceholder,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 四态 AnimatedContent（H8）：loading/error/empty/content
        AnimatedStateContent(
            state = when {
                loading && displayed.isEmpty() -> "loading"
                error != null && displayed.isEmpty() -> "error"
                displayed.isEmpty() -> "empty"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { current ->
            when (current) {
                "loading" -> LoadingState(
                    modifier = Modifier.fillMaxSize(),
                )
                "error" -> ErrorState(
                    error ?: "加载失败",
                    modifier = Modifier.fillMaxSize(),
                    onRetry = onRetry,
                )
                "empty" -> EmptyState(
                    if (filterQuery.isNotBlank()) {
                        "没有匹配「$filterQuery」的歌曲"
                    } else {
                        "暂无歌曲"
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = Contract.PANE_PADDING_VERTICAL_DP.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val displayedKeys = stableSongKeys(displayed)
                    itemsIndexed(
                        displayed,
                        key = { index, _ -> displayedKeys[index] },
                    ) { index, song ->
                        SongRow(
                            modifier = animatedItemModifier(),
                            groupIndex = index,
                            groupCount = displayed.size,
                            song = song,
                            isCurrent = song.hash.isNotEmpty() &&
                                song.hash == currentHash,
                            isPlaying = playerState.isPlaying,
                            onClick = { playFrom(song) },
                            numberLabel = if (showNumbers) {
                                "${index + 1}"
                            } else {
                                null
                            },
                            numberEmphasis = emphasizeTopNumbers && index < 3,
                            selecting = selecting,
                            showMore = showMore,
                            selected = selection.isSelected(song),
                            onToggleSelect = {
                                applySelection(selection.toggle(song))
                            },
                            onPlayNext = {
                                if (engine.playNext(listOf(song)) > 0) {
                                    onNotice("下一首播放「${song.name}」")
                                } else {
                                    onNotice("这首歌暂不可播放")
                                }
                            },
                            onOpenArtist = song.singers
                                .firstOrNull { it.id.isNotEmpty() }
                                ?.let { artist ->
                                    {
                                        openRoute(
                                            ContentRoute(
                                                kind = RouteKind.Artist,
                                                id = artist.id,
                                                title = artist.name,
                                                coverUrl = artist.singerPic
                                                    .takeIf { it.isNotEmpty() },
                                            ),
                                        )
                                    }
                                },
                            onOpenAlbum = song.albumId
                                .takeIf { it.isNotEmpty() && it != "0" }
                                ?.let { albumId ->
                                    {
                                        openRoute(
                                            ContentRoute(
                                                kind = RouteKind.Album,
                                                id = albumId,
                                                title = song.albumName,
                                                coverUrl = song.image
                                                    .takeIf { it.isNotEmpty() },
                                                subtitle = song.singer,
                                            ),
                                        )
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
    if (addToPlaylistOpen) {
        AddToPlaylistSheet(
            songs = selectedSongs,
            onDismiss = {
                addToPlaylistOpen = false
                applySelection(selection.exit())
            },
        )
    }
}
