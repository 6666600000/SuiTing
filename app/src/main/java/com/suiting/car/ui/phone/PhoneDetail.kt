@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import com.suiting.car.data.loadFailureText

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.FmStation
import com.suiting.car.kugou.RankCategory
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.formatPlaylistPlayCount
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.AddToPlaylistSheet
import com.suiting.car.ui.AnimatedStateContent
import com.suiting.car.ui.CanvasDropdownMenu
import com.suiting.car.ui.CanvasMenuItem
import com.suiting.car.ui.CanvasSearchBar
import com.suiting.car.ui.ConnectedTabGroup
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.EmptyState
import com.suiting.car.ui.ErrorState
import com.suiting.car.player.QueueSource
import com.suiting.car.ui.HeroScrim
import com.suiting.car.ui.HeroTopScrim
import com.suiting.car.ui.LoadingState
import com.suiting.car.ui.LocalAccount
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.SongListKind
import com.suiting.car.ui.SongRow
import com.suiting.car.ui.SongSelectionState
import com.suiting.car.ui.SongSortMode
import com.suiting.car.ui.animateScrollToItemWithSpec
import com.suiting.car.ui.animatedItemModifier
import com.suiting.car.ui.fourStateKey
import com.suiting.car.ui.locateCurrentIndex
import com.suiting.car.ui.sortedByMode
import com.suiting.car.ui.stableSongKeys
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
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import io.github.hlcaptain.symbols.material.rounded.vectors.Schedule
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import io.github.hlcaptain.symbols.material.rounded.vectors.SelectAll
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.Sort
import io.github.hlcaptain.symbols.material.rounded.vectors.SortByAlpha
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 手机版批4 二级页（定稿 v3 11/14/15/19–22/28 屏）：导航栈
 * push/pop 由 PhoneShell 持有，二级页隐藏底栏只留迷你条。
 * 数据/逻辑复用车机 DetailPages 同接口同口径（ContentApi、
 * SongSelectionState 多选、sortedByMode 排序、locateCurrentIndex
 * 定位、SongRow 全功能菜单、AccountController 收藏），形态按
 * 手机定稿窄屏排布，不照搬车机 pane Hero/herobar 尺寸。
 * 定位/排序/多选矩阵同车机：歌单类三者都有，其余定位+多选
 * （SongListKind），每日推荐 forceSort+收藏全部同车机。
 */
@Composable
internal fun PhoneRoutePage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    when (route.kind) {
        RouteKind.Playlist ->
            PhonePlaylistPage(route, engine, onNotice, onBack)
        RouteKind.Daily ->
            PhoneDailyPage(route, engine, onNotice, onBack)
        RouteKind.NewSongs ->
            PhoneNewSongsPage(route, engine, onNotice, onBack)
        RouteKind.Card ->
            PhoneCardPage(route, engine, onNotice, onBack)
        RouteKind.RankList ->
            PhoneRankListPage(engine, onNotice, onBack)
        RouteKind.RankMore ->
            PhoneRankMorePage(engine, onNotice, onBack)
        RouteKind.Rank ->
            PhoneRankDetailPage(route, engine, onNotice, onBack)
        RouteKind.Radio, RouteKind.FmStation ->
            PhoneFmStationPage(route, engine, onNotice, onBack)
        RouteKind.PersonalFm ->
            PhonePersonalFmPage(engine, onNotice, onBack)
        RouteKind.Artist ->
            PhoneArtistPage(route, engine, onNotice, onBack)
        RouteKind.Album ->
            PhoneAlbumPage(route, engine, onNotice, onBack)
        RouteKind.CollectedPlaylists, RouteKind.CollectedAlbums,
        RouteKind.Cloud, RouteKind.Recent, RouteKind.Follows,
        RouteKind.Account ->
            PhoneLibraryRoutePage(route, engine, onNotice, onBack)
    }
}

private fun phoneTotalDurationLabel(songs: List<SongInfo>): String? {
    val totalSec = songs.sumOf { it.duration }
    if (totalSec <= 0) return null
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    return if (hours > 0) "$hours 小时 $minutes 分" else "$minutes 分钟"
}

/** 详情内层返回动作（批C 中11，纯函数单测）。 */
internal enum class PhoneDetailBackAction {
    ExitMultiSelect,
    CloseFilter,
    None,
}

/**
 * 详情内层返回判定（批C 中11）：多选态先退多选（筛选开着
 * 也先退多选，工具行在多选态隐藏），其次关筛选，最后交
 * 壳层 pop 二级栈。排序菜单/加入歌单抽屉/歌曲菜单为
 * 原生弹窗返回关闭，不在此判定内。
 */
internal fun phoneDetailBackAction(
    selecting: Boolean,
    filterOpen: Boolean,
): PhoneDetailBackAction = when {
    selecting -> PhoneDetailBackAction.ExitMultiSelect
    filterOpen -> PhoneDetailBackAction.CloseFilter
    else -> PhoneDetailBackAction.None
}

/** 二级页头形态：Hero=11 模板头图；Plain=云盘容量副标题形态。 */
internal enum class PhoneListHeaderMode { Hero, Plain }

/**
 * Hero edge-to-edge 路由判定（批D 实机新增，纯函数单测）：
 * 头图页顶状态栏（壳层不加 statusBarsPadding，Hero 内
 * 顶 scrim+白图标保可读）；其余二级页壳层照常避让。
 */
internal fun phoneRouteHeroEdgeToEdge(kind: RouteKind?): Boolean =
    kind in setOf(
        RouteKind.Playlist, RouteKind.Daily, RouteKind.NewSongs,
        RouteKind.Card, RouteKind.Rank, RouteKind.Radio,
        RouteKind.FmStation, RouteKind.PersonalFm,
        RouteKind.Artist, RouteKind.Album, RouteKind.Recent,
    )

/** 队列来源构造（批D 低3）：kicker 决定「播放自X」口径。 */
internal fun phoneQueueSource(
    kicker: String?,
    title: String,
): QueueSource? {
    val name = title.trim()
    if (name.isEmpty()) return null
    val kindLabel = when (kicker) {
        "歌单" -> "播放自歌单"
        "专辑" -> "播放自专辑"
        "排行榜" -> "播放自排行榜"
        "歌手" -> "播放自歌手"
        null, "" -> "播放自"
        else -> "播放自$kicker"
    }
    return QueueSource(kindLabel = kindLabel, name = name)
}

/**
 * 手机歌曲列表脚手架（11 模板 + 22 标注差异 + 28 多选栏）：
 * Hero 264 底圆角 32（D-P4）+ 播放全部/收藏动作行 + 工具行
 * 定位/排序/多选/筛选（图标 20 文字 13 规格节）+ SongRow
 * 分组列表；多选态页头切已选数、底部操作栏下一首/加入歌单/
 * 收藏/全选（28 屏，D-P14）。空/加载/错误走共享状态件
 * （29 状态拼屏口径），游客收藏走账号中枢明示需登录。
 */
@Composable
internal fun PhoneSongListScaffold(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    kicker: String?,
    kind: SongListKind,
    songs: List<SongInfo>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    playLabel: String = "播放全部",
    extraLabel: String? = null,
    extraIcon: ImageVector? = null,
    onExtra: (() -> Unit)? = null,
    showFilter: Boolean = false,
    showNumbers: Boolean = false,
    emphasizeTopNumbers: Boolean = false,
    showMore: Boolean = true,
    forceSort: Boolean = false,
    headerMode: PhoneListHeaderMode = PhoneListHeaderMode.Hero,
    footerLabel: String? = null,
    onFooter: (() -> Unit)? = null,
    emptyText: String = "暂无歌曲",
) {
    val playerState by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val listState = rememberLazyListState()
    val account = LocalAccount.current
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current

    var sortModeName by rememberSaveable {
        mutableStateOf(SongSortMode.DefaultOrder.name)
    }
    val sortMode = SongSortMode.fromName(sortModeName)
    // 批C 中12：多选/筛选/菜单/抽屉瞬时态 remember——
    // pop 后不永驻、重进不复活、进程恢复不带半截多选；
    // 排序模式是视图偏好保留 saveable（pop 时 removeState 清）
    var selecting by remember { mutableStateOf(false) }
    var selectAll by remember { mutableStateOf(false) }
    var selectedKeys by remember {
        mutableStateOf<List<String>>(emptyList())
    }
    var excludedKeys by remember {
        mutableStateOf<List<String>>(emptyList())
    }
    var filterOpen by remember { mutableStateOf(false) }
    var filterQuery by remember { mutableStateOf("") }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }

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

    // 批C 中11：多选/筛选内层返回先退内层，不直接 pop 页
    // （内层后注册先拦截壳层 PopRoute）
    val detailBackAction = phoneDetailBackAction(
        selecting = selecting,
        filterOpen = showFilter && filterOpen,
    )
    BackHandler(
        enabled = detailBackAction != PhoneDetailBackAction.None,
    ) {
        when (detailBackAction) {
            PhoneDetailBackAction.ExitMultiSelect ->
                applySelection(selection.exit())
            PhoneDetailBackAction.CloseFilter -> {
                filterOpen = false
                filterQuery = ""
            }
            PhoneDetailBackAction.None -> Unit
        }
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
    val displayed = if (kind.hasSort || forceSort) {
        filtered.sortedByMode(sortMode)
    } else {
        filtered
    }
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
            engine.playQueue(
                    playablePool, index,
                    source = phoneQueueSource(kicker, title),
                )
            onNotice("正在加载「${song.name}」")
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            // 28 屏多选页头：返回（退出多选）+ 标题/已选 N 首 + 全选
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { applySelection(selection.exit()) },
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.Close,
                        contentDescription = "退出多选",
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "已选 ${selection.count(playablePool)} 首",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        applySelection(
                            selection.toggleSelectAll(playablePool),
                        )
                    },
                ) {
                    Text(
                        if (selection.allSelected(playablePool)) {
                            "取消全选"
                        } else {
                            "全选"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        } else if (headerMode == PhoneListHeaderMode.Hero) {
            PhoneDetailHero(
                coverUrl = coverUrl,
                kicker = kicker,
                title = title,
                subtitle = subtitle,
                onBack = onBack,
            )
        } else {
            Column(
                Modifier.padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 12.dp,
                ),
            ) {
                PhonePageHeader(
                    title = title,
                    subtitle = subtitle,
                    onBack = onBack,
                )
            }
        }

        if (!selecting) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 12.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        if (playablePool.isEmpty()) {
                            onNotice("暂无可播放歌曲")
                        } else {
                            engine.playQueue(
                                playablePool, 0,
                                source = phoneQueueSource(
                                    kicker, title,
                                ),
                            )
                            onNotice(
                                "正在加载全部 ${playablePool.size} 首",
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                    Spacer(Modifier.size(width = 8.dp, height = 8.dp))
                    Text(
                        playLabel,
                        style = MaterialTheme.typography.labelLarge
                            .copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (extraLabel != null && onExtra != null) {
                    FilledTonalButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = onExtra,
                        modifier = Modifier.height(
                            Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                        ),
                    ) {
                        if (extraIcon != null) {
                            Icon(
                                extraIcon,
                                contentDescription = null,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                            Spacer(
                                Modifier.size(width = 8.dp, height = 8.dp),
                            )
                        }
                        Text(
                            extraLabel,
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
            // 工具行（11 屏）：定位/排序/多选/筛选按矩阵出现
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhoneToolAction(
                    icon = Symbols.Material.Rounded.Filled.MyLocation,
                    label = "定位",
                    onClick = {
                        val index = locateCurrentIndex(
                            displayed,
                            currentHash,
                        )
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
                if (kind.hasSort || forceSort) {
                    Box {
                        PhoneToolAction(
                            icon = Symbols.Material.Rounded.Filled.Sort,
                            label = "排序",
                            onClick = { sortMenuOpen = true },
                        )
                        CanvasDropdownMenu(
                            widthDp = Contract.PHONE_MENU_WIDTH_DP,
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            SongSortMode.entries.forEach { mode ->
                                CanvasMenuItem(
                                    label = mode.label,
                                    icon = phoneSortIcon(mode),
                                    unselectedIcon =
                                        phoneSortIconOutlined(mode),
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
                PhoneToolAction(
                    icon = Symbols.Material.Rounded.Filled.Checklist,
                    label = "多选",
                    // 不按数据禁用防入场透明跳灰（同车机口径）
                    onClick = {
                        if (playablePool.isEmpty()) {
                            onNotice("暂无可多选歌曲")
                        } else {
                            applySelection(selection.enter())
                        }
                    },
                )
                if (showFilter) {
                    PhoneToolAction(
                        icon = Symbols.Material.Rounded.Filled.Search,
                        label = "筛选",
                        onClick = {
                            filterOpen = !filterOpen
                            if (!filterOpen) filterQuery = ""
                        },
                    )
                }
            }
            AnimatedVisibility(
                visible = showFilter && filterOpen,
                enter = expandVertically(
                    animationSpec = motion.defaultSpatialSpec(),
                ) + fadeIn(animationSpec = motion.defaultEffectsSpec()),
                exit = shrinkVertically(
                    animationSpec = motion.defaultSpatialSpec(),
                ) + fadeOut(animationSpec = motion.fastEffectsSpec()),
            ) {
                CanvasSearchBar(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    onSearch = { filterQuery = it },
                    placeholder = "在歌单内搜索",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal =
                                Contract.PHONE_PAGE_MARGIN_DP.dp,
                            vertical = 8.dp,
                        ),
                )
            }
        }

        AnimatedStateContent(
            state = fourStateKey(
                loading = loading && displayed.isEmpty(),
                error = error != null && displayed.isEmpty(),
                empty = displayed.isEmpty(),
            ),
            modifier = Modifier.weight(1f),
        ) { current ->
            when (current) {
                "loading" -> LoadingState(
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                )
                "error" -> ErrorState(
                    error ?: "加载失败",
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    onRetry = onRetry,
                )
                "empty" -> EmptyState(
                    if (filterQuery.isNotBlank()) {
                        "没有匹配「$filterQuery」的歌曲"
                    } else {
                        emptyText
                    },
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 12.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val displayedKeys = stableSongKeys(displayed)
                    itemsIndexed(
                        displayed,
                        key = { index, _ -> displayedKeys[index] },
                    ) { index, song ->
                        SongRow(
                            phoneCompact = true,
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
                            numberEmphasis =
                                emphasizeTopNumbers && index < 3,
                            selecting = selecting,
                            showMore = showMore,
                            selected = selection.isSelected(song),
                            onToggleSelect = {
                                applySelection(selection.toggle(song))
                            },
                            onPlayNext = {
                                if (engine.playNext(listOf(song)) > 0) {
                                    onNotice(
                                        "下一首播放「${song.name}」",
                                    )
                                } else {
                                    onNotice("这首歌暂不可播放")
                                }
                            },
                            onOpenArtist = songArtistRoute(song)?.let {
                                route -> { openRoute(route) }
                            },
                            onOpenAlbum = songAlbumRoute(song)?.let {
                                route -> { openRoute(route) }
                            },
                        )
                    }
                    if (footerLabel != null && onFooter != null &&
                        !selecting
                    ) {
                        item(key = "phone-list-footer") {
                            TextButton(
                                onClick = onFooter,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(
                                        Contract.TOUCH_TARGET_MIN_DP.dp,
                                    ),
                            ) {
                                Text(
                                    footerLabel,
                                    style = MaterialTheme.typography
                                        .labelLarge
                                        .copy(
                                            fontWeight = FontWeight.Bold,
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selecting) {
            PhoneMultiSelectBar(
                hasSelection = selectedSongs.isNotEmpty(),
                allSelected = selection.allSelected(playablePool),
                onPlayNext = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else {
                        val added = engine.playNext(selectedSongs)
                        onNotice(
                            if (added > 0) {
                                "已加入下一首 $added 首"
                            } else {
                                "没有可加入的歌曲"
                            },
                        )
                        applySelection(selection.exit())
                    }
                },
                onAddToPlaylist = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else {
                        addToPlaylistOpen = true
                    }
                },
                onFavorite = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else if (account == null || !account.isLoggedIn) {
                        // 游客收藏直达登录页（批5 定稿 07 口径）
                        openLogin()
                    } else {
                        scope.launch {
                            onNotice(
                                account.favoriteSongs(selectedSongs),
                            )
                            applySelection(selection.exit())
                        }
                    }
                },
                onToggleSelectAll = {
                    applySelection(
                        selection.toggleSelectAll(playablePool),
                    )
                },
            )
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

private fun phoneSortIcon(mode: SongSortMode): ImageVector =
    when (mode) {
        SongSortMode.DefaultOrder ->
            Symbols.Material.Rounded.Filled.Sort
        SongSortMode.ByTitle ->
            Symbols.Material.Rounded.Filled.SortByAlpha
        SongSortMode.ByArtist ->
            Symbols.Material.Rounded.Filled.Person
        SongSortMode.ByAlbum ->
            Symbols.Material.Rounded.Filled.Album
        SongSortMode.ByDuration ->
            Symbols.Material.Rounded.Filled.Schedule
        SongSortMode.ByAddedTime ->
            Symbols.Material.Rounded.Filled.History
    }

private fun phoneSortIconOutlined(mode: SongSortMode): ImageVector =
    when (mode) {
        SongSortMode.DefaultOrder -> Symbols.Material.Rounded.Sort
        SongSortMode.ByTitle -> Symbols.Material.Rounded.SortByAlpha
        SongSortMode.ByArtist -> Symbols.Material.Rounded.Person
        SongSortMode.ByAlbum -> Symbols.Material.Rounded.Album
        SongSortMode.ByDuration -> Symbols.Material.Rounded.Schedule
        SongSortMode.ByAddedTime -> Symbols.Material.Rounded.History
    }

/** 工具行单项（批D 低4）：横排药丸 tonal，图标20+文字13。 */
@Composable
internal fun PhoneToolAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable { onClick() },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(Contract.PHONE_TOOL_ICON_DP.dp),
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = Contract.PHONE_SONG_ROW_SUBTITLE_SP.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

/**
 * 多选操作栏（28 屏）：下一首/加入歌单/收藏/全选四项纵排，
 * 高 72（D-P14）；无选中时前三项置灰但可点明示先选歌
 * （不做死控件）。删除不在此栏（自建歌单删曲车机亦无此动作，
 * 删除走收藏歌单页 ⋮，见 19 屏）。
 * 自查批A 低5：全宽直角改浮动圆角卡——边距 12/底距 8 与迷你条
 * 同形态（PHONE_MINI_MARGIN/GAP）、圆角 20、阴影 3；底距叠加
 * PhoneShell 统一 spacer（导航 inset），无当前曲时不贴导航区。
 */
@Composable
internal fun PhoneMultiSelectBar(
    hasSelection: Boolean,
    allSelected: Boolean,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onFavorite: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Contract.PHONE_MINI_MARGIN_DP.dp,
                end = Contract.PHONE_MINI_MARGIN_DP.dp,
                bottom = Contract.PHONE_MINI_GAP_DP.dp,
            ),
        shape = RoundedCornerShape(
            Contract.SHAPE_LARGE_INCREASED_DP.dp,
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(Contract.PHONE_MULTI_BAR_HEIGHT_DP.dp)
                .padding(horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PhoneMultiAction(
                icon = Symbols.Material.Rounded.Filled.SkipNext,
                label = "下一首",
                dimmed = !hasSelection,
                onClick = onPlayNext,
            )
            PhoneMultiAction(
                icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
                label = "加入歌单",
                dimmed = !hasSelection,
                onClick = onAddToPlaylist,
            )
            PhoneMultiAction(
                icon = Symbols.Material.Rounded.Filled.Favorite,
                label = "收藏",
                dimmed = !hasSelection,
                onClick = onFavorite,
            )
            PhoneMultiAction(
                icon = Symbols.Material.Rounded.Filled.SelectAll,
                label = if (allSelected) "取消全选" else "全选",
                dimmed = false,
                onClick = onToggleSelectAll,
            )
        }
    }
}

@Composable
private fun PhoneMultiAction(
    icon: ImageVector,
    label: String,
    dimmed: Boolean,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .alpha(if (dimmed) 0.45f else 1f)
            .clip(RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
        )
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * 详情 Hero（11/14/15 屏，批D 实机新增 edge-to-edge）：
 * 头图顶状态栏，顶部渐变 scrim+白色返回图标保可读
 * （浅图/深图、浅色/深色主题同口径，scrim 恒暗）；
 * 高264（艺人250）为状态栏以下可见高，总高叠状态 inset。
 * 底圆角32、压字恒白。歌单/艺人/专辑/榜单等全覆盖。
 */
@Composable
internal fun PhoneDetailHero(
    coverUrl: String?,
    kicker: String?,
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    heightDp: Int = Contract.PHONE_HERO_HEIGHT_DP,
) {
    val density = LocalDensity.current
    val statusTopDp = with(density) {
        WindowInsets.statusBars.getTop(density).toDp()
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp + statusTopDp)
            .clip(
                RoundedCornerShape(
                    bottomStart =
                        Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
                    bottomEnd =
                        Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
                ),
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        CoverImage(
            url = coverUrl,
            contentDescription = title,
            modifier = Modifier.fillMaxSize(),
        )
        HeroScrim(bottomAlpha = 0.65f, transparentFraction = 0.55f)
        HeroTopScrim(Modifier.align(Alignment.TopStart))
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = statusTopDp + 12.dp)
                .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                .clip(CircleShape)
                .clickable { onBack() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f),
            contentColor = Color.White,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 20.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!kicker.isNullOrEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.scrim
                        .copy(alpha = 0.35f),
                    contentColor = Color.White,
                ) {
                    Text(
                        kicker,
                        style = MaterialTheme.typography.labelMedium
                            .copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(
                            horizontal = 10.dp,
                            vertical = 4.dp,
                        ),
                    )
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge
                    .copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 歌单详情 11

@Composable
private fun PhonePlaylistPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val openLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()
    // 批C 中15：详情缓存命中直接呈现（返回不重拉不闪
    // loading、离线用缓存）；重试 reloadKey>0 强制重拉
    val cacheIdentity = phoneDetailCacheIdentity(
        account?.isLoggedIn == true,
        account?.session?.userid ?: "0",
    )
    val cached = remember(route.id) {
        PhoneDetailCache.store.get(
            phoneDetailCacheKey(route),
            cacheIdentity,
            forceRefresh = false,
        ) as? PhonePlaylistDetailPayload
    }
    var info by remember(route.id) {
        mutableStateOf(cached?.info)
    }
    var songs by remember(route.id) {
        mutableStateOf(cached?.songs ?: emptyList())
    }
    var loading by remember(route.id) {
        mutableStateOf(cached == null)
    }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        if (reloadKey == 0 && cached != null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val client = engine.kgClientRef
        val (infoResult, tracksResult) = coroutineScope {
            val infoDeferred = async {
                runCatching {
                    ContentApi.playlistInfo(client, route.id)
                }.getOrNull()
            }
            val tracksDeferred = async {
                runCatching {
                    ContentApi.playlistTracksAll(client, route.id)
                }.getOrNull()
            }
            infoDeferred.await() to tracksDeferred.await()
        }
        if (infoResult is KgApiResult.Success) info = infoResult.value
        when (tracksResult) {
            is KgApiResult.Success -> {
                songs = tracksResult.value.allSongs
                PhoneDetailCache.store.put(
                    phoneDetailCacheKey(route),
                    cacheIdentity,
                    PhonePlaylistDetailPayload(info, songs),
                )
            }
            is KgApiResult.Failure -> {
                if (songs.isEmpty()) {
                    error = "歌单加载失败 错误码 " +
                        "${tracksResult.errorCode ?: tracksResult.status}"
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
            null -> {
                if (songs.isEmpty()) {
                    error = loadFailureText("歌单加载")
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
        }
        loading = false
    }

    val merged = info
    val playCount = merged?.playCount ?: route.extra?.toLongOrNull()
    val subtitle = listOfNotNull(
        "${songs.size} 首".takeIf { songs.isNotEmpty() },
        phoneTotalDurationLabel(songs),
        formatPlaylistPlayCount(playCount).takeIf { it.isNotEmpty() },
        merged?.creatorName?.takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { route.subtitle }
    PhoneSongListScaffold(
        title = merged?.title?.takeIf { it.isNotEmpty() } ?: route.title,
        subtitle = subtitle,
        coverUrl = merged?.coverUrl ?: route.coverUrl,
        kicker = "歌单",
        kind = SongListKind.Playlist,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        extraLabel = "收藏歌单",
        extraIcon = Symbols.Material.Rounded.Filled.Favorite,
        onExtra = {
            if (account == null || !account.isLoggedIn) {
                openLogin()
            } else {
                scope.launch {
                    onNotice(
                        account.collectPlaylist(
                            merged?.title?.takeIf { it.isNotEmpty() }
                                ?: route.title,
                            route.id,
                        ),
                    )
                }
            }
        },
        showFilter = true,
    )
}

// ---------------------------------------------------------------- 模板六页（22 标注）

@Composable
private fun PhoneDailyPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var title by remember(route.title) { mutableStateOf(route.title) }
    var subtitle by remember(route.subtitle) {
        mutableStateOf(route.subtitle)
    }
    var cover by remember(route.coverUrl) { mutableStateOf(route.coverUrl) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    val account = LocalAccount.current
    val openLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.dailyRecommend(engine.kgClientRef)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                songs = r.value.songs
                title = r.value.title
                subtitle = r.value.subtitle
                    ?: "${songs.size} 首 · 为你更新"
                cover = r.value.coverUrl ?: cover
                    ?: songs.firstOrNull()?.image
                        ?.takeIf { it.isNotEmpty() }
            }
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "每日推荐加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = loadFailureText("每日推荐加载")
            }
        }
        loading = false
    }

    // 模板差异：日期头（接口标题/副题）+ 收藏动作（收藏全部，
    // 同车机 favoriteSongs 真接口）；排序本地真可用（forceSort）
    PhoneSongListScaffold(
        title = title,
        subtitle = subtitle,
        coverUrl = cover,
        kicker = "每日推荐",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        extraLabel = "收藏全部",
        extraIcon = Symbols.Material.Rounded.Filled.Favorite,
        onExtra = {
            if (songs.isEmpty()) {
                onNotice("暂无可收藏歌曲")
            } else if (account == null || !account.isLoggedIn) {
                openLogin()
            } else {
                scope.launch {
                    onNotice(account.favoriteSongs(songs))
                }
            }
        },
        forceSort = true,
    )
}

@Composable
private fun PhoneNewSongsPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var page by rememberSaveable { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        page = 1
        when (val r = runCatching {
            ContentApi.topSongs(engine.kgClientRef, page = 1)
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "新歌速递加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = loadFailureText("新歌速递加载")
            }
        }
        loading = false
    }

    // 模板差异：加载更多尾行（分页去重同车机口径）
    PhoneSongListScaffold(
        title = "新歌速递",
        subtitle = "酷狗新歌榜 · ${songs.size} 首",
        coverUrl = route.coverUrl
            ?: songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
        kicker = "新歌",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        footerLabel = if (loadingMore) "加载中…" else "加载更多",
        onFooter = {
            if (!loadingMore) {
                loadingMore = true
                scope.launch {
                    val nextPage = page + 1
                    when (val r = runCatching {
                        ContentApi.topSongs(
                            engine.kgClientRef,
                            page = nextPage.toLong(),
                        )
                    }.getOrNull()) {
                        is KgApiResult.Success -> {
                            val known = songs.map { it.hash }.toSet()
                            val fresh = r.value.filter {
                                it.hash !in known
                            }
                            if (fresh.isEmpty()) {
                                onNotice("没有更多新歌了")
                            } else {
                                songs = songs + fresh
                                page = nextPage
                                onNotice("已加载 ${songs.size} 首")
                            }
                        }
                        is KgApiResult.Failure -> onNotice(
                            "加载失败 错误码 " +
                                "${r.errorCode ?: r.status}",
                        )
                        null -> onNotice(loadFailureText("加载"))
                    }
                    loadingMore = false
                }
            }
        },
    )
}

@Composable
private fun PhoneCardPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var songs by remember(route.id) {
        mutableStateOf<List<SongInfo>>(emptyList())
    }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val cardId = route.id.toLongOrNull() ?: 1L
        when (val r = runCatching {
            ContentApi.recommendedSongCard(
                engine.kgClientRef, cardId, route.title,
            )
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value.songs
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "推荐歌曲加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = loadFailureText("推荐歌曲加载")
            }
        }
        loading = false
    }

    // 模板差异：卡片头图 + 推荐歌曲
    PhoneSongListScaffold(
        title = route.title,
        subtitle = route.subtitle,
        coverUrl = route.coverUrl,
        kicker = "推荐歌曲",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
    )
}

@Composable
private fun PhoneFmStationPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var songs by remember(route.id) {
        mutableStateOf<List<SongInfo>>(emptyList())
    }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val station = FmStation(
            id = route.id,
            name = route.title,
            type = route.extra?.toLongOrNull() ?: 2L,
        )
        when (val r = runCatching {
            ContentApi.fmSongs(engine.kgClientRef, station)
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "电台加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = loadFailureText("电台加载")
            }
        }
        loading = false
    }

    // 模板差异：头图 + 开始收听
    PhoneSongListScaffold(
        title = route.title,
        subtitle = route.subtitle,
        coverUrl = route.coverUrl,
        kicker = "电台",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        playLabel = "开始收听",
    )
}

// ---------------------------------------------------------------- 私人 FM 22

@Composable
private fun PhonePersonalFmPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.personalFm(engine.kgClientRef)
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "私人 FM 加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = loadFailureText("私人 FM 加载")
            }
        }
        loading = false
    }

    // 22 屏：头图「为你无限播放」+ 换一批真实重拉 + 猜你喜欢列表
    PhoneSongListScaffold(
        title = "私人 FM",
        subtitle = "为你无限播放 · 猜你喜欢",
        coverUrl = songs.firstOrNull()?.image
            ?.takeIf { it.isNotEmpty() },
        kicker = "私人 FM",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        playLabel = "开始收听",
        extraLabel = "换一批",
        extraIcon = Symbols.Material.Rounded.Filled.Refresh,
        onExtra = { reloadKey++ },
    )
}

// ---------------------------------------------------------------- 专辑 15

@Composable
private fun PhoneAlbumPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val openLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()
    // 批C 中15：专辑详情缓存（口径同歌单页）
    val cacheIdentity = phoneDetailCacheIdentity(
        account?.isLoggedIn == true,
        account?.session?.userid ?: "0",
    )
    val cached = remember(route.id) {
        PhoneDetailCache.store.get(
            phoneDetailCacheKey(route),
            cacheIdentity,
            forceRefresh = false,
        ) as? PhoneAlbumDetailPayload
    }
    var detail by remember(route.id) {
        mutableStateOf(cached?.detail)
    }
    var songs by remember(route.id) {
        mutableStateOf(cached?.songs ?: emptyList())
    }
    var loading by remember(route.id) {
        mutableStateOf(cached == null)
    }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        if (reloadKey == 0 && cached != null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val client = engine.kgClientRef
        val (detailResult, songsResult) = coroutineScope {
            val detailDeferred = async {
                runCatching {
                    ContentApi.albumDetail(client, route.id)
                }.getOrNull()
            }
            val songsDeferred = async {
                runCatching {
                    ContentApi.albumSongsAll(client, route.id)
                }.getOrNull()
            }
            detailDeferred.await() to songsDeferred.await()
        }
        if (detailResult is KgApiResult.Success) {
            detail = detailResult.value
        }
        when (songsResult) {
            is KgApiResult.Success -> {
                songs = songsResult.value.allSongs
                PhoneDetailCache.store.put(
                    phoneDetailCacheKey(route),
                    cacheIdentity,
                    PhoneAlbumDetailPayload(detail, songs),
                )
            }
            is KgApiResult.Failure -> {
                if (songs.isEmpty()) {
                    error = "专辑加载失败 错误码 " +
                        "${songsResult.errorCode ?: songsResult.status}"
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
            null -> {
                if (songs.isEmpty()) {
                    error = loadFailureText("专辑加载")
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
        }
        loading = false
    }

    val album = detail
    val subtitle = listOfNotNull(
        album?.authorName?.takeIf { it.isNotEmpty() } ?: route.subtitle,
        album?.publishDate?.take(4)?.takeIf { it.isNotEmpty() },
        "${songs.size} 首".takeIf { songs.isNotEmpty() },
        phoneTotalDurationLabel(songs),
        album?.language?.takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { route.subtitle }
    PhoneSongListScaffold(
        title = album?.name?.takeIf { it.isNotEmpty() } ?: route.title,
        subtitle = subtitle,
        coverUrl = album?.coverUrl ?: route.coverUrl,
        kicker = "专辑",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        showNumbers = true,
        // 车机 N8：专辑行无 more 钮（定稿 15 屏画有 ⋮，
        // 按车机合同口径落地，偏差登记 D-P15 待终裁）
        showMore = false,
        showFilter = true,
        extraLabel = "收藏专辑",
        extraIcon = Symbols.Material.Rounded.Filled.Favorite,
        onExtra = {
            if (account == null || !account.isLoggedIn) {
                openLogin()
            } else {
                scope.launch {
                    onNotice(
                        account.collectAlbum(
                            album?.name?.takeIf { it.isNotEmpty() }
                                ?: route.title,
                            route.id,
                            album?.authorId ?: songs.firstOrNull()
                                ?.singers
                                ?.firstOrNull { it.id.isNotEmpty() }?.id
                                ?: "",
                        ),
                    )
                }
            }
        },
    )
}

// ---------------------------------------------------------------- 艺人 14

@Composable
private fun PhoneArtistPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    // 批C 中15：艺人详情缓存（口径同歌单页）
    val cacheAccount = LocalAccount.current
    val cacheIdentity = phoneDetailCacheIdentity(
        cacheAccount?.isLoggedIn == true,
        cacheAccount?.session?.userid ?: "0",
    )
    val cached = remember(route.id) {
        PhoneDetailCache.store.get(
            phoneDetailCacheKey(route),
            cacheIdentity,
            forceRefresh = false,
        ) as? PhoneArtistDetailPayload
    }
    var detail by remember(route.id) {
        mutableStateOf(cached?.detail)
    }
    var hotSongs by remember(route.id) {
        mutableStateOf(cached?.hotSongs ?: emptyList())
    }
    var albums by remember(route.id) {
        mutableStateOf(cached?.albums ?: emptyList())
    }
    var loading by remember(route.id) {
        mutableStateOf(cached == null)
    }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }
    var tab by rememberSaveable(route.id) { mutableIntStateOf(0) }
    // 批C 中12：多选/抽屉瞬时态 remember（tab 保留 saveable）
    var selecting by remember(route.id) { mutableStateOf(false) }
    var selectAll by remember(route.id) { mutableStateOf(false) }
    var selectedKeys by remember(route.id) {
        mutableStateOf<List<String>>(emptyList())
    }
    var excludedKeys by remember(route.id) {
        mutableStateOf<List<String>>(emptyList())
    }
    var addToPlaylistOpen by remember { mutableStateOf(false) }
    val playerState by engine.state.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val account = LocalAccount.current
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current
    // 关注状态真数据（follow_list 同步结果）：已关注才明示；
    // 关注/取关写接口原版核心无实现、粉丝数无接口（同车机
    // registeredGaps），不做假关注钮，定稿「已关注」为真态呈现
    val isFollowed = account != null && account.isLoggedIn &&
        account.follows.any { it.id == route.id }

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
    val selectedSongs = selection.selectedSongs(hotSongs)

    // 批C 中11：艺人页多选态返回先退多选，不直接 pop 页
    BackHandler(
        enabled = phoneDetailBackAction(
            selecting = selecting,
            filterOpen = false,
        ) == PhoneDetailBackAction.ExitMultiSelect,
    ) {
        applySelection(selection.exit())
    }

    LaunchedEffect(route.id, reloadKey) {
        if (reloadKey == 0 && cached != null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val client = engine.kgClientRef
        val results = coroutineScope {
            val detailDeferred = async {
                runCatching {
                    ContentApi.artistDetail(client, route.id)
                }.getOrNull()
            }
            val audiosDeferred = async {
                runCatching {
                    ContentApi.artistAudios(client, route.id, pageSize = 50)
                }.getOrNull()
            }
            val albumsDeferred = async {
                runCatching {
                    ContentApi.artistAlbums(client, route.id, pageSize = 30)
                }.getOrNull()
            }
            Triple(
                detailDeferred.await(),
                audiosDeferred.await(),
                albumsDeferred.await(),
            )
        }
        if (results.first is KgApiResult.Success) {
            detail = (results.first as KgApiResult.Success).value
        }
        when (val audios = results.second) {
            is KgApiResult.Success -> hotSongs = audios.value
            is KgApiResult.Failure -> {
                if (hotSongs.isEmpty() && albums.isEmpty()) {
                    error = "艺人加载失败 错误码 " +
                        "${audios.errorCode ?: audios.status}"
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
            null -> {
                if (hotSongs.isEmpty() && albums.isEmpty()) {
                    error = loadFailureText("艺人加载")
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
        }
        if (results.third is KgApiResult.Success) {
            albums = (results.third as KgApiResult.Success).value
        }
        // 批C 中15：热门成功才写缓存（失败不缓存假空）
        if (results.second is KgApiResult.Success) {
            PhoneDetailCache.store.put(
                phoneDetailCacheKey(route),
                cacheIdentity,
                PhoneArtistDetailPayload(detail, hotSongs, albums),
            )
        }
        loading = false
    }

    val artist = detail
    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 8.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { applySelection(selection.exit()) },
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.Close,
                        contentDescription = "退出多选",
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        artist?.name?.takeIf { it.isNotEmpty() }
                            ?: route.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "已选 ${selection.count(hotSongs)} 首",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        applySelection(
                            selection.toggleSelectAll(hotSongs),
                        )
                    },
                ) {
                    Text(
                        if (selection.allSelected(hotSongs)) {
                            "取消全选"
                        } else {
                            "全选"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        } else {
            val meta = listOfNotNull(
                "${hotSongs.size} 首热门".takeIf { hotSongs.isNotEmpty() },
                "${albums.size} 张专辑".takeIf { albums.isNotEmpty() },
                artist?.birthday?.takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
            PhoneDetailHero(
                coverUrl = artist?.avatarUrl ?: route.coverUrl,
                kicker = if (isFollowed) "歌手 · 已关注" else "歌手",
                title = artist?.name?.takeIf { it.isNotEmpty() }
                    ?: route.title,
                subtitle = meta.ifEmpty { null },
                onBack = onBack,
                heightDp = Contract.PHONE_ARTIST_HERO_HEIGHT_DP,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 12.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        if (hotSongs.isEmpty()) {
                            onNotice("暂无热门歌曲")
                        } else {
                            engine.playQueue(
                            hotSongs, 0,
                            source = phoneQueueSource(
                                "歌手",
                                artist?.name?.takeIf {
                                    it.isNotEmpty()
                                } ?: route.title,
                            ),
                        )
                            onNotice("正在加载热门 ${hotSongs.size} 首")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                    Spacer(Modifier.size(width = 8.dp, height = 8.dp))
                    Text(
                        "播放热门",
                        style = MaterialTheme.typography.labelLarge
                            .copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (isFollowed) {
                    // 真关注态静态标签（取关写接口缺口同车机登记，
                    // 不做假按钮）
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme
                            .secondaryContainer,
                        contentColor = MaterialTheme.colorScheme
                            .onSecondaryContainer,
                        modifier = Modifier.height(
                            Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                        ),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled
                                    .Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                            Text(
                                "已关注",
                                style = MaterialTheme.typography
                                    .labelLarge
                                    .copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
            PhoneTabRow(
                tabs = listOf("热门", "专辑"),
                selectedIndex = tab,
                onSelect = { tab = it },
            )
            if (tab == 0) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal =
                                Contract.PHONE_PAGE_MARGIN_DP.dp,
                            vertical = 4.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PhoneToolAction(
                        icon = Symbols.Material.Rounded.Filled
                            .MyLocation,
                        label = "定位",
                        onClick = {
                            val index = locateCurrentIndex(
                                hotSongs,
                                playerState.current?.hash,
                            )
                            if (index < 0) {
                                onNotice("当前播放不在此列表")
                            } else {
                                scope.launch {
                                    listState
                                        .animateScrollToItemWithSpec(
                                            index,
                                            motion.defaultSpatialSpec(),
                                        )
                                }
                            }
                        },
                    )
                    PhoneToolAction(
                        icon = Symbols.Material.Rounded.Filled
                            .Checklist,
                        label = "多选",
                        onClick = {
                            if (hotSongs.isEmpty()) {
                                onNotice("暂无可多选歌曲")
                            } else {
                                applySelection(selection.enter())
                            }
                        },
                    )
                }
            }
        }

        AnimatedStateContent(
            state = when {
                // 批C 中15：有缓存/旧数据时刷新不整页闪 loading
                loading && hotSongs.isEmpty() && albums.isEmpty() ->
                    "loading"
                error != null && hotSongs.isEmpty() &&
                    albums.isEmpty() -> "error"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { current ->
            when (current) {
                "loading" -> LoadingState(
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                )
                "error" -> ErrorState(
                    error ?: "加载失败",
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    onRetry = { reloadKey++ },
                )
                else -> PhoneTabContent(
                    selectedIndex = if (selecting) 0 else tab,
                    modifier = Modifier.fillMaxSize(),
                ) { currentTab ->
                    if (currentTab == 1 && !selecting) {
                        if (albums.isEmpty()) {
                            EmptyState(
                                "暂无专辑",
                                phoneLayout = true,
                                modifier = Modifier.fillMaxSize(),
                                icon = Symbols.Material.Rounded.Filled
                                    .Album,
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    horizontal = Contract
                                        .PHONE_PAGE_MARGIN_DP.dp,
                                    vertical = 12.dp,
                                ),
                                verticalArrangement =
                                    Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(
                                    albums.chunked(2),
                                    key = { _, row ->
                                        row.joinToString("-") {
                                            it.id.ifEmpty { it.name }
                                        }
                                    },
                                ) { _, rowAlbums ->
                                    Row(
                                        modifier =
                                            animatedItemModifier(),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(
                                                Contract
                                                    .PHONE_GRID_GAP_DP.dp,
                                            ),
                                    ) {
                                        rowAlbums.forEach { album ->
                                            Column(
                                                Modifier
                                                    .weight(1f)
                                                    .clickable {
                                                        openRoute(
                                                            albumRoute(
                                                                album.id,
                                                                album.name,
                                                                album
                                                                    .coverUrl,
                                                                album
                                                                    .authorName
                                                                    ?: route
                                                                        .title,
                                                            ),
                                                        )
                                                    },
                                            ) {
                                                CoverImage(
                                                    url = album.coverUrl,
                                                    contentDescription =
                                                        album.name,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                Contract
                                                                    .SHAPE_LARGE_INCREASED_DP
                                                                    .dp,
                                                            ),
                                                        ),
                                                )
                                                Spacer(
                                                    Modifier.height(8.dp),
                                                )
                                                Text(
                                                    album.name,
                                                    style = MaterialTheme
                                                        .typography
                                                        .titleMediumEmphasized
                                                        .copy(
                                                            fontWeight =
                                                                FontWeight
                                                                    .SemiBold,
                                                        ),
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow
                                                            .Ellipsis,
                                                )
                                                val albumSubtitle =
                                                    listOfNotNull(
                                                        album.publishDate
                                                            ?.take(4)
                                                            ?.takeIf {
                                                                it.isNotEmpty()
                                                            },
                                                        album.language
                                                            ?.takeIf {
                                                                it.isNotEmpty()
                                                            },
                                                    ).joinToString(" · ")
                                                if (albumSubtitle
                                                        .isNotEmpty()
                                                ) {
                                                    Text(
                                                        albumSubtitle,
                                                        style =
                                                            MaterialTheme
                                                                .typography
                                                                .bodyMedium,
                                                        color =
                                                            MaterialTheme
                                                                .colorScheme
                                                                .onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow =
                                                            TextOverflow
                                                                .Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        repeat(2 - rowAlbums.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                horizontal =
                                    Contract.PHONE_PAGE_MARGIN_DP.dp,
                                vertical = 12.dp,
                            ),
                            verticalArrangement =
                                Arrangement.spacedBy(2.dp),
                        ) {
                            val intro = artist?.introText.orEmpty()
                            if (intro.isNotEmpty() && !selecting) {
                                item(key = "artist-intro") {
                                    Text(
                                        intro,
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(
                                            bottom = 12.dp,
                                        ),
                                    )
                                }
                            }
                            if (hotSongs.isEmpty()) {
                                item(key = "artist-hot-empty") {
                                    EmptyState(
                                        "暂无热门歌曲",
                                        phoneLayout = true,
                                        modifier = animatedItemModifier(),
                                    )
                                }
                            } else {
                                val hotKeys = stableSongKeys(hotSongs)
                                itemsIndexed(
                                    hotSongs,
                                    key = { index, _ -> hotKeys[index] },
                                ) { index, song ->
                                    SongRow(
                                        phoneCompact = true,
                                        modifier = animatedItemModifier(),
                                        groupIndex = index,
                                        groupCount = hotSongs.size,
                                        song = song,
                                        isCurrent = song.hash
                                            .isNotEmpty() &&
                                            song.hash ==
                                            playerState.current?.hash,
                                        isPlaying =
                                            playerState.isPlaying,
                                        onClick = {
                                            engine.playQueue(
                                                hotSongs, index,
                                                source = phoneQueueSource(
                                                    "歌手", route.title,
                                                ),
                                            )
                                            onNotice(
                                                "正在加载「${song.name}」",
                                            )
                                        },
                                        // 批D 低10：艺人热门行补 ⋮
                                        // （D-P15 登记更新，专辑/榜单
                                        // 行仍无 more 待终裁）
                                        showMore = true,
                                        selecting = selecting,
                                        selected =
                                            selection.isSelected(song),
                                        onToggleSelect = {
                                            applySelection(
                                                selection.toggle(song),
                                            )
                                        },
                                        onPlayNext = {
                                            if (engine.playNext(
                                                    listOf(song),
                                                ) > 0
                                            ) {
                                                onNotice(
                                                    "下一首播放" +
                                                        "「${song.name}」",
                                                )
                                            } else {
                                                onNotice(
                                                    "这首歌暂不可播放",
                                                )
                                            }
                                        },
                                        onOpenAlbum =
                                            songAlbumRoute(song)?.let {
                                                albumRoute ->
                                                { openRoute(albumRoute) }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selecting) {
            PhoneMultiSelectBar(
                hasSelection = selectedSongs.isNotEmpty(),
                allSelected = selection.allSelected(hotSongs),
                onPlayNext = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else {
                        val added = engine.playNext(selectedSongs)
                        onNotice(
                            if (added > 0) {
                                "已加入下一首 $added 首"
                            } else {
                                "没有可加入的歌曲"
                            },
                        )
                        applySelection(selection.exit())
                    }
                },
                onAddToPlaylist = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else {
                        addToPlaylistOpen = true
                    }
                },
                onFavorite = {
                    if (selectedSongs.isEmpty()) {
                        onNotice("先选择歌曲")
                    } else if (account == null || !account.isLoggedIn) {
                        // 游客收藏直达登录页（批5 定稿 07 口径）
                        openLogin()
                    } else {
                        scope.launch {
                            onNotice(
                                account.favoriteSongs(selectedSongs),
                            )
                            applySelection(selection.exit())
                        }
                    }
                },
                onToggleSelectAll = {
                    applySelection(
                        selection.toggleSelectAll(hotSongs),
                    )
                },
            )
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

// ---------------------------------------------------------------- 排行榜 20/21

@Composable
private fun PhoneRankListPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var categories by remember {
        mutableStateOf<List<RankCategory>>(emptyList())
    }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var songsByRank by remember {
        mutableStateOf<Map<Long, List<SongInfo>>>(emptyMap())
    }
    var songsLoading by remember { mutableStateOf(false) }
    var songsError by remember { mutableStateOf<String?>(null) }
    val playerState by engine.state.collectAsState()
    val openRoute = LocalPhoneOpenRoute.current

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.rankList(engine.kgClientRef, withSong = 1)
        }.getOrNull()) {
            is KgApiResult.Success -> categories = r.value
            is KgApiResult.Failure -> {
                categories = emptyList()
                error = "排行榜加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                categories = emptyList()
                error = loadFailureText("排行榜加载")
            }
        }
        loading = false
    }

    val featured = phoneFeaturedRanks(categories)
    val selected = featured.getOrNull(selectedTab.coerceIn(0, 2))
    LaunchedEffect(selected?.rankId, reloadKey) {
        val rank = selected ?: return@LaunchedEffect
        if (songsByRank.containsKey(rank.rankId)) return@LaunchedEffect
        songsLoading = true
        songsError = null
        when (val r = runCatching {
            ContentApi.rankAudioAll(engine.kgClientRef, rank.rankId)
        }.getOrNull()) {
            is KgApiResult.Success ->
                songsByRank = songsByRank + (rank.rankId to r.value)
            is KgApiResult.Failure ->
                songsError = "榜单加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            null -> songsError = loadFailureText("榜单加载")
        }
        songsLoading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Text(
                "排行榜",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = phonePageTitleFontSp().sp,
                ),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                shapes = ButtonDefaults.shapes(),
                onClick = {
                    openRoute(
                        ContentRoute(
                            kind = RouteKind.RankMore,
                            title = "更多榜单",
                        ),
                    )
                },
                modifier = Modifier.height(
                    Contract.TOUCH_TARGET_MIN_DP.dp,
                ),
            ) {
                Text(
                    "更多榜单",
                    style = MaterialTheme.typography.labelLarge
                        .copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        AnimatedStateContent(
            state = fourStateKey(
                loading = loading,
                error = error != null,
                empty = featured.isEmpty(),
            ),
            modifier = Modifier.weight(1f),
        ) { rankState ->
            when (rankState) {
                "loading" -> LoadingState(
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                )
                "error" -> ErrorState(
                    error ?: "加载失败",
                    Modifier.fillMaxSize(),
                    phoneLayout = true,
                ) { reloadKey++ }
                "empty" -> EmptyState(
                    "暂无榜单",
                    phoneLayout = true,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 三榜 Connected 页签原地切榜（20 屏，同车机）
                    ConnectedTabGroup(
                        tabs = featured.map { it.rankName },
                        selectedIndex = selectedTab.coerceIn(
                            0,
                            featured.lastIndex.coerceAtLeast(0),
                        ),
                        onSelect = { selectedTab = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal =
                                    Contract.PHONE_PAGE_MARGIN_DP.dp,
                            ),
                    )
                    val songs = selected?.let { songsByRank[it.rankId] }
                    val rankSubtitle = listOfNotNull(
                        selected?.updateFrequency
                            ?.takeIf { it.isNotEmpty() },
                        songs?.let { "共 ${it.size} 首" },
                    ).joinToString(" · ")
                    if (rankSubtitle.isNotEmpty()) {
                        Text(
                            rankSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = Modifier.padding(
                                horizontal =
                                    Contract.PHONE_PAGE_MARGIN_DP.dp,
                            ),
                        )
                    }
                    AnimatedStateContent(
                        state = fourStateKey(
                            loading = songsLoading && songs == null,
                            error = songsError != null && songs == null,
                            empty = songs.isNullOrEmpty(),
                        ),
                        modifier = Modifier.weight(1f),
                    ) { songsState ->
                        when (songsState) {
                            "loading" -> LoadingState(
                                phoneLayout = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                            "error" -> ErrorState(
                                songsError ?: "加载失败",
                                Modifier.fillMaxSize(),
                                phoneLayout = true,
                            ) { reloadKey++ }
                            "empty" -> EmptyState(
                                "暂无歌曲",
                                phoneLayout = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                            else -> {
                                val songList = songs.orEmpty()
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        horizontal = Contract
                                            .PHONE_PAGE_MARGIN_DP.dp,
                                        vertical = 12.dp,
                                    ),
                                    verticalArrangement =
                                        Arrangement.spacedBy(2.dp),
                                ) {
                                    val songKeys =
                                        stableSongKeys(songList)
                                    itemsIndexed(
                                        songList,
                                        key = { index, _ ->
                                            songKeys[index]
                                        },
                                    ) { index, song ->
                                        SongRow(
                                            phoneCompact = true,
                                            modifier =
                                                animatedItemModifier(),
                                            groupIndex = index,
                                            groupCount = songList.size,
                                            song = song,
                                            isCurrent = song.hash
                                                .isNotEmpty() &&
                                                song.hash ==
                                                playerState.current?.hash,
                                            isPlaying =
                                                playerState.isPlaying,
                                            numberLabel = "${index + 1}",
                                            numberEmphasis = index < 3,
                                            // 车机口径：榜单行无 more
                                            showMore = false,
                                            onClick = {
                                                engine.playQueue(
                                                    songList, index,
                                                    source =
                                                        phoneQueueSource(
                                                            "排行榜",
                                                            selected
                                                                ?.rankName
                                                                ?: "排行榜",
                                                        ),
                                                )
                                                onNotice(
                                                    "正在加载" +
                                                        "「${song.name}」",
                                                )
                                            },
                                            onPlayNext = {
                                                if (engine.playNext(
                                                        listOf(song),
                                                    ) > 0
                                                ) {
                                                    onNotice(
                                                        "下一首播放" +
                                                            "「${song.name}」",
                                                    )
                                                } else {
                                                    onNotice(
                                                        "这首歌暂不可播放",
                                                    )
                                                }
                                            },
                                            onOpenArtist =
                                                songArtistRoute(song)
                                                    ?.let { artistRoute ->
                                                        {
                                                            openRoute(
                                                                artistRoute,
                                                            )
                                                        }
                                                    },
                                            onOpenAlbum =
                                                songAlbumRoute(song)
                                                    ?.let { albumRoute ->
                                                        {
                                                            openRoute(
                                                                albumRoute,
                                                            )
                                                        }
                                                    },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneRankMorePage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var categories by remember {
        mutableStateOf<List<RankCategory>>(emptyList())
    }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    val openRoute = LocalPhoneOpenRoute.current

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.rankList(engine.kgClientRef, withSong = 1)
        }.getOrNull()) {
            is KgApiResult.Success -> categories = r.value
            is KgApiResult.Failure -> {
                categories = emptyList()
                error = "排行榜加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            }
            null -> {
                categories = emptyList()
                error = loadFailureText("排行榜加载")
            }
        }
        loading = false
    }

    // 21 屏：父榜分区 + 子榜卡；点子榜开独立榜单详情页
    // （自查 D2 修正口径，非回主页切榜）
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PhonePageHeader(
                title = "更多榜单",
                subtitle = "全部榜单",
                onBack = onBack,
            )
        }
        when {
            loading -> item(key = "rankmore-loading") {
                LoadingState(phoneLayout = true, modifier = animatedItemModifier())
            }
            error != null -> item(key = "rankmore-error") {
                ErrorState(error!!, animatedItemModifier(), phoneLayout = true) {
                    reloadKey++
                }
            }
            categories.isEmpty() -> item(key = "rankmore-empty") {
                EmptyState(
                    "暂无榜单",
                    phoneLayout = true,
                    modifier = animatedItemModifier(),
                )
            }
            else -> {
                categories.forEach { parent ->
                    val children =
                        parent.children.ifEmpty { listOf(parent) }
                    if (parent.children.isNotEmpty()) {
                        item(key = "rank-parent-${parent.rankId}") {
                            PhoneSectionTitle(parent.rankName)
                        }
                    }
                    // 批D 附录：更多榜单 2 列卡（21屏）
                    itemsIndexed(
                        children.chunked(2),
                        key = { _, row ->
                            row.joinToString("-") {
                                "rank-${it.rankId}"
                            }
                        },
                    ) { _, rowCategories ->
                        Row(
                            modifier = animatedItemModifier(),
                            horizontalArrangement = Arrangement.spacedBy(
                                Contract.PHONE_GRID_GAP_DP.dp,
                            ),
                        ) {
                            rowCategories.forEach { category ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(
                                            RoundedCornerShape(
                                                Contract
                                                    .SHAPE_LARGE_INCREASED_DP
                                                    .dp,
                                            ),
                                        )
                                        .clickable {
                                            openRoute(
                                                ContentRoute(
                                                    kind = RouteKind.Rank,
                                                    id = category.rankId
                                                        .toString(),
                                                    title =
                                                        category.rankName,
                                                    coverUrl =
                                                        category
                                                            .cardCoverUrl,
                                                    subtitle = category
                                                        .updateFrequency
                                                        .takeIf {
                                                            it.isNotEmpty()
                                                        },
                                                ),
                                            )
                                        },
                                    shape = RoundedCornerShape(
                                        Contract
                                            .SHAPE_LARGE_INCREASED_DP.dp,
                                    ),
                                    color = MaterialTheme.colorScheme
                                        .surfaceContainerLow,
                                ) {
                                    Column(
                                        Modifier.padding(12.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(4.dp),
                                    ) {
                                        CoverImage(
                                            url = category.cardCoverUrl,
                                            contentDescription =
                                                category.rankName,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1.6f)
                                                .clip(
                                                    RoundedCornerShape(
                                                        Contract
                                                            .SHAPE_MEDIUM_DP
                                                            .dp,
                                                    ),
                                                ),
                                        )
                                        Text(
                                            category.rankName,
                                            style = MaterialTheme
                                                .typography
                                                .titleMediumEmphasized,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis,
                                        )
                                        if (category.updateFrequency
                                                .isNotEmpty()
                                        ) {
                                            Text(
                                                category.updateFrequency,
                                                style = MaterialTheme
                                                    .typography.bodySmall,
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                        category.topPreviews
                                            .take(3)
                                            .forEachIndexed {
                                                    index, preview ->
                                                Text(
                                                    "${index + 1}. " +
                                                        preview.title,
                                                    style = MaterialTheme
                                                        .typography
                                                        .bodySmall,
                                                    color = MaterialTheme
                                                        .colorScheme
                                                        .primary,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow
                                                            .Ellipsis,
                                                )
                                            }
                                    }
                                }
                            }
                            repeat(2 - rowCategories.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneRankDetailPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    // 批C 中15：榜单详情缓存（口径同歌单页）
    val cacheAccount = LocalAccount.current
    val cacheIdentity = phoneDetailCacheIdentity(
        cacheAccount?.isLoggedIn == true,
        cacheAccount?.session?.userid ?: "0",
    )
    val cached = remember(route.id) {
        PhoneDetailCache.store.get(
            phoneDetailCacheKey(route),
            cacheIdentity,
            forceRefresh = false,
        ) as? PhoneRankDetailPayload
    }
    var songs by remember(route.id) {
        mutableStateOf(cached?.songs ?: emptyList())
    }
    var loading by remember(route.id) {
        mutableStateOf(cached == null)
    }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        if (reloadKey == 0 && cached != null) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val rankId = route.id.toLongOrNull() ?: 0L
        when (val r = runCatching {
            ContentApi.rankAudioAll(engine.kgClientRef, rankId)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                songs = r.value
                PhoneDetailCache.store.put(
                    phoneDetailCacheKey(route),
                    cacheIdentity,
                    PhoneRankDetailPayload(songs),
                )
            }
            is KgApiResult.Failure -> {
                if (songs.isEmpty()) {
                    error = "榜单加载失败 错误码 " +
                        "${r.errorCode ?: r.status}"
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
            null -> {
                if (songs.isEmpty()) {
                    error = loadFailureText("榜单加载")
                } else {
                    onNotice("刷新失败，显示上次内容")
                }
            }
        }
        loading = false
    }

    // 榜单详情（自查 M3 补页）：名次列表同 20 下半
    PhoneSongListScaffold(
        title = route.title,
        subtitle = route.subtitle
            ?: if (songs.isNotEmpty()) {
                "共 ${songs.size} 首"
            } else {
                null
            },
        coverUrl = route.coverUrl,
        kicker = "排行榜",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        showNumbers = true,
        emphasizeTopNumbers = true,
        showMore = false,
    )
}
