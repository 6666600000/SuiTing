@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批3 首页/发现。规格：v14 首页屏（三卡轮播 216 + 形状快捷 + 推荐歌曲 glist）、
// 发现屏（ButtonGroup 四页签歌单/专辑/歌手/电台 + 精选宽卡/FilterChip/网格）；功能口径对 KuPlay
// home_page.dart 数据装配（每日推荐/推荐歌单/新歌速递/推荐歌曲卡并发、
// 单组失败不拖垮首屏）与 recommended_playlists_page.dart（标签分组发现）。
// 偏差保留：形状快捷有机 blob 形状（contract.json deviations）。
package com.suiting.car.ui

import com.suiting.car.data.loadFailureText


import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.Radio
import io.github.hlcaptain.symbols.material.rounded.vectors.Leaderboard
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import io.github.hlcaptain.symbols.material.rounded.vectors.Star
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.suiting.car.ui.theme.LocalReducedMotion
import kotlinx.coroutines.Job
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.suiting.car.data.LibraryStore
import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.PlaylistTag
import com.suiting.car.kugou.PlaylistTagGroup
import com.suiting.car.kugou.RecommendedSongCard
import com.suiting.car.kugou.SearchArtistResult
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun greetingForHour(hour: Int): String = when (hour) {
    in 5..8 -> "早上好"
    in 9..11 -> "上午好"
    in 12..13 -> "中午好"
    in 14..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

/** 歌单直达播放：拉全量曲目整队播（卡片右下播放键）。 */
internal suspend fun directPlayPlaylist(
    engine: PlayerEngine,
    playlist: PlaylistSummary,
    shuffle: Boolean,
    onNotice: (String) -> Unit,
) {
    onNotice("正在加载「${playlist.title}」…")
    when (val r = ContentApi.playlistTracksAll(engine.kgClientRef, playlist.id)) {
        is KgApiResult.Success -> {
            val songs = r.value.songs
            if (songs.isEmpty()) {
                onNotice("「${playlist.title}」暂无可播放歌曲")
            } else {
                engine.playQueue(if (shuffle) songs.shuffled() else songs, 0)
                onNotice("正在加载「${playlist.title}」${songs.size} 首")
            }
        }
        is KgApiResult.Failure ->
            onNotice("加载失败 错误码 ${r.errorCode ?: r.status}")
    }
}

/**
 * 首页/发现数据缓存（进程级）：AnimatedContent 换页销毁页面组合，
 * plain remember 数据随之丢失、LaunchedEffect 重跑，表现为切回首页
 * 重新加载闪「正在为你准备歌单…」（S-16 只保了目的地/路由栈，
 * 没保页面数据）。缓存已加载数据 + 已加载的 refreshKey，切回直接
 * 恢复不请求；仅下拉刷新/换一批（refreshKey 变化）才重载。
 */
private object HomePageCache {
    var data: HomeData? = null
    var loadedRefreshKey: Int = -1
}

/**
 * 发现专辑/歌手失败不缓存判定（批B 中6，纯函数单测，双端共用）：
 * 只有成功才置 Loaded 写进程缓存；失败/异常不置，重进页签
 * 自动重试、错误态重试钮可达，不再缓存成「暂无」假空杀进程才恢复。
 */
internal fun discoverShouldCacheLoaded(success: Boolean): Boolean =
    success

/**
 * 发现页签 loading 判定（纯函数单测）：未加载或加载中呈
 * loading，但已有错误时错误优先（失败不置 Loaded 后
 * !loaded 不得把错误态掩成永久 loading）。
 */
internal fun discoverTabLoading(
    loading: Boolean,
    loaded: Boolean,
    error: String?,
): Boolean = (loading || !loaded) && error == null

/**
 * 电台双路结局（批B 同类部分失败，纯函数单测，双端共用）：
 * 双成功有内容 content、双成功全空 empty（真空不报假错误）、
 * 一成一败 partial（有内容明示部分失败不缓存）、
 * 有失败且全空 error（错误态可重试）。
 */
internal fun radioLoadOutcome(
    groupsSuccess: Boolean,
    recommendedSuccess: Boolean,
    groupsEmpty: Boolean,
    recommendedEmpty: Boolean,
): String = when {
    groupsSuccess && recommendedSuccess ->
        if (groupsEmpty && recommendedEmpty) "empty" else "content"
    groupsEmpty && recommendedEmpty -> "error"
    else -> "partial"
}

private object DiscoverPageCache {
    var tagGroups: List<PlaylistTagGroup> = emptyList()
    var playlists: List<PlaylistSummary> = emptyList()
    var playlistsLoadedFor: Pair<String, Int>? = null
    var albums: List<ArtistAlbum> = emptyList()
    var albumsLoaded: Boolean = false
    var singers: List<SearchArtistResult> = emptyList()
    var singersLoaded: Boolean = false
}

// 首页数据形态与四路加载走共享 HomeLoader（手机版批2 抽取，双端共用）
private typealias HomeData = HomeLoadResult

@Composable
fun HomePage(
    accountLabel: String,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }
    var data by remember { mutableStateOf(HomePageCache.data ?: HomeData()) }
    var loading by remember { mutableStateOf(HomePageCache.data == null) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val playerState by engine.state.collectAsState()

    // 刷新入口统一守卫：加载/刷新中重复触发（下拉+换一批连点）直接忽略，
    // 不再取消在途请求重发导致指示器闪烁与数据反复清空。
    val requestRefresh: () -> Unit = {
        if (!loading && !refreshing) refreshKey++
    }
    LaunchedEffect(refreshKey) {
        val key = refreshKey
        // 切回首页且该 refreshKey 已加载过：直接恢复缓存不请求不闪加载态
        if (HomePageCache.data != null &&
            HomePageCache.loadedRefreshKey == key
        ) {
            data = HomePageCache.data!!
            loading = false
            refreshing = false
            return@LaunchedEffect
        }
        if (HomePageCache.data == null) loading = true else refreshing = true
        val loaded = loadHomeContent(engine.kgClientRef)
        // 刷新失败保留旧数据（批B 首页部分失败双端同口径）：
        // 失败分区保留旧分区、成功分区更新，不整表替换刷没首页；
        // 部分失败明示路名不静默；全空无旧内容才进错误态。
        // 缓存只存无错误合并结果，部分失败不落缓存冒充全量成功。
        val hadContent = data.hasContent
        data = mergeHomeRefresh(data, loaded)
        if (data.hasContent) {
            homePartialFailureNotice(
                loaded.failedSections,
                retainedOld = hadContent,
            )?.let { onNotice(it) }
        }
        if (loaded.error == null && loaded.failedSections.isEmpty()) {
            HomePageCache.data = data
            HomePageCache.loadedRefreshKey = key
        } else if (hadContent && loaded.error != null) {
            HomePageCache.loadedRefreshKey = key
        }
        if (refreshKey == key) {
            loading = false
            refreshing = false
        }
    }

    PullRefreshBox(
        refreshing = refreshing,
        onRefresh = requestRefresh,
        modifier = Modifier.fillMaxSize(),
        enabled = !loading,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // .pane padding:24px 32px 24px 28px、gap:16
            contentPadding = paneContentPadding(),
            verticalArrangement = Arrangement.spacedBy(
                Contract.PANE_GAP_DP.dp,
            ),
        ) {
            item {
                // 页头 + account_circle 账号入口（v14；rail 无账号键）
                val account = LocalAccount.current
                val onOpenLogin = LocalOpenLogin.current
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // pane-head h2 32/800；副标题 14 onSurfaceVariant
                        // （昵称 + slogan，昵称来源 profile，登记合同）
                        Text(
                            greetingForHour(java.util.Calendar.getInstance()
                                .get(java.util.Calendar.HOUR_OF_DAY)),
                            style = paneTitleStyle(),
                        )
                        Text(
                            "$accountLabel · ${Contract.SLOGAN}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // 头像 iconbtn tonal large 56（图标 28，共享件 A-07）
                    TonalLargeIconButton(
                        onClick = {
                            if (account?.isLoggedIn == true) {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Account,
                                        title = "账号",
                                    ),
                                )
                            } else {
                                onOpenLogin()
                            }
                        },
                    ) {
                        val avatar = account?.avatarUrl
                        if (!avatar.isNullOrEmpty()) {
                            CoverImage(
                                url = avatar,
                                contentDescription = "账号头像",
                                modifier = Modifier
                                    .size(Contract.ICON_BUTTON_LARGE_DP.dp)
                                    .clip(
                                        androidx.compose.foundation.shape
                                            .CircleShape,
                                    ),
                            )
                        } else {
                            Icon(
                                Symbols.Material.Rounded.Filled.AccountCircle,
                                contentDescription = "账号",
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_LARGE_DP.dp,
                                ),
                            )
                        }
                    }
                }
            }
            when {
                loading -> item(key = "home-loading") {
                    LoadingState(
                        "正在为你准备歌单…",
                        modifier = animatedItemModifier(),
                    )
                }
                data.error != null -> item(key = "home-error") {
                    ErrorState(
                        data.error!!,
                        animatedItemModifier(),
                    ) { requestRefresh() }
                }
                else -> {
                    item {
                        HomeCarousel(
                            data = data,
                            onOpenDaily = {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Daily,
                                        title = data.daily?.title ?: "每日推荐",
                                        coverUrl = data.daily?.coverUrl,
                                        subtitle = data.daily?.subtitle,
                                    ),
                                )
                            },
                            onOpenPlaylist = { playlist ->
                                openRoute(playlist.toRoute())
                            },
                            onPlayDaily = {
                                val songs = data.daily?.songs.orEmpty()
                                if (songs.isEmpty()) {
                                    onNotice("每日推荐暂无可播放歌曲")
                                } else {
                                    engine.playQueue(songs, 0)
                                    onNotice("正在加载每日推荐 ${songs.size} 首")
                                }
                            },
                            onDirectPlay = { playlist ->
                                scope.launch {
                                    directPlayPlaylist(engine, playlist, false, onNotice)
                                }
                            },
                        )
                    }
                    item {
                        QuickRow(openRoute = openRoute)
                    }
                    // .secrow「推荐歌曲」+ 换一批 refresh + .glist 歌曲行
                    // （min72 分段圆角、thumb48 r12、标题16/600、副14、
                    // dur14、more_vert、播放行 secondaryContainer+eq）。
                    // 数据：推荐歌曲卡曲目展平去重，空则新歌速递兜底；
                    // 换一批 refreshKey++ 真刷新。推荐歌单网格在发现页
                    // 「编辑精选」（合同发现屏），首页不重复。
                    val recommendedSongs =
                        recommendedSongsOf(data.cards, data.topSongs)
                    if (recommendedSongs.isNotEmpty()) {
                        item {
                            SectionTitle(
                                "推荐歌曲",
                                actionLabel = "换一批",
                                onAction = { requestRefresh() },
                            )
                        }
                        item {
                            // 推荐歌曲双列与新歌速递统一（用户拍板）：
                            // 仍6首3行，chunked(2)+weight1+窄行去more
                            Column(
                                verticalArrangement = Arrangement
                                    .spacedBy(8.dp),
                            ) {
                                recommendedSongs.chunked(2)
                                    .forEachIndexed { rowIndex, rowSongs ->
                                    Row(
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp),
                                    ) {
                                    rowSongs.forEachIndexed { colIndex, song ->
                                        val index = rowIndex * 2 + colIndex
                                    SongRow(
                                        song = song,
                                        isCurrent = song.hash.isNotEmpty() &&
                                            song.hash ==
                                            playerState.current?.hash,
                                        isPlaying = playerState.isPlaying,
                                        groupIndex = index,
                                        groupCount = recommendedSongs.size,
                                        onClick = {
                                            engine.playQueue(
                                                recommendedSongs, index,
                                            )
                                            onNotice("正在加载「${song.name}」")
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
                                                            coverUrl = artist
                                                                .singerPic
                                                                .takeIf {
                                                                    it.isNotEmpty()
                                                                },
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
                                                                .takeIf {
                                                                    it.isNotEmpty()
                                                                },
                                                            subtitle = song.singer,
                                                        ),
                                                    )
                                                }
                                            },
                                        modifier = Modifier.weight(1f),
                                        showMore = false,
                                    )
                                    }
                                    if (rowSongs.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                    }
                                    }
                            }
                        }
                    }
                    if (data.topSongs.isNotEmpty()) {
                        item {
                            SectionTitle(
                                "新歌速递",
                                actionLabel = "查看全部",
                                onAction = {
                                    openRoute(
                                        ContentRoute(
                                            kind = RouteKind.NewSongs,
                                            title = "新歌速递",
                                            coverUrl = data.topSongs.firstOrNull()
                                                ?.image?.takeIf { it.isNotEmpty() },
                                        ),
                                    )
                                },
                                showActionIcon = false,
                            )
                        }
                        item {
                            Column(
                                verticalArrangement = Arrangement
                                    .spacedBy(8.dp),
                            ) {
                                data.topSongs.take(6).chunked(2)
                                    .forEach { rowSongs ->
                                        Row(
                                            horizontalArrangement =
                                                Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowSongs.forEach { song ->
                                                SongRow(
                                                    song = song,
                                                    isCurrent =
                                                        song.hash.isNotEmpty() &&
                                                            song.hash ==
                                                            playerState.current
                                                                ?.hash,
                                                    isPlaying =
                                                        playerState.isPlaying,
                                                    onClick = {
                                                        val pool = data.topSongs
                                                        val index = pool
                                                            .indexOfFirst {
                                                                it.hash == song.hash
                                                            }
                                                        if (index >= 0) {
                                                            engine.playQueue(
                                                                pool, index,
                                                            )
                                                            onNotice(
                                                                "播放「${song.name}」",
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                    // A-12 两列窄行去 more
                                                    // 钮（同热门行 N8 口径），
                                                    // 标题可用宽约 +48dp
                                                    showMore = false,
                                                    onPlayNext = {
                                                        if (engine.playNext(listOf(song)) > 0) {
                                                            onNotice(
                                                                "下一首播放「${song.name}」",
                                                            )
                                                        } else {
                                                            onNotice("这首歌暂不可播放")
                                                        }
                                                    },
                                                )
                                            }
                                            if (rowSongs.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                            }
                        }
                    }
                    if (data.cards.isNotEmpty()) {
                        item { SectionTitle("推荐歌曲卡", showActionIcon = false) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(data.cards, key = { it.cardId }) { card ->
                                    RecommendedCardItem(
                                        modifier = animatedItemModifier(),
                                        card = card,
                                        onOpen = {
                                            openRoute(
                                                ContentRoute(
                                                    kind = RouteKind.Card,
                                                    id = card.cardId.toString(),
                                                    title = card.title,
                                                    coverUrl = card.coverUrl,
                                                    subtitle = card.description
                                                        ?: card.songSummary,
                                                ),
                                            )
                                        },
                                        onDirectPlay = {
                                            engine.playQueue(card.songs, 0)
                                            onNotice("正在加载「${card.title}」")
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

internal fun PlaylistSummary.toRoute(): ContentRoute = ContentRoute(
    kind = RouteKind.Playlist,
    id = id,
    title = title,
    coverUrl = coverUrl,
    subtitle = listOfNotNull(
        songCount?.takeIf { it > 0 }?.let { "${it}首" },
        subtitleWithPlayCount().takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { null },
    extra = playCount?.toString(),
)

private data class CarouselItem(
    val title: String,
    val subtitle: String,
    val label: String,
    val coverUrl: String?,
    val playlist: PlaylistSummary?,
)

/**
 * 轮播横滑判定（纯函数，单测覆盖）：左滑（dragPx 为负）下一张、
 * 右滑上一张，循环；未过阈值或只有一张返回 null 不切换。
 */
internal fun carouselSwipeTarget(
    mainIndex: Int,
    size: Int,
    dragPx: Float,
    thresholdPx: Float,
): Int? {
    if (size <= 1) return null
    return when {
        dragPx <= -thresholdPx -> (mainIndex + 1) % size
        dragPx >= thresholdPx -> (mainIndex - 1 + size) % size
        else -> null
    }
}

/**
 * 轮播槽位（纯函数，单测覆盖，批2 N1/N2）：pane 内宽 756、gap12，
 * flex 主1.9/small.62 精确分配——3 张主443/small144.5、主卡恒左置
 * （offset0/1/2 三槽）；2 张主561/small183 撑满；1 张全宽 756
 * （退化形态登记 contract.json registeredGaps）。
 */
internal data class CarouselSlot(val xDp: Float, val widthDp: Float)

internal fun carouselSlot(
    offset: Int,
    size: Int,
    paneWidthDp: Float = 756f,
): CarouselSlot {
    if (size <= 1) return CarouselSlot(0f, paneWidthDp)
    val gap = 12f
    return if (size == 2) {
        val avail = paneWidthDp - gap
        val mainW = avail * 1.9f / (1.9f + 0.62f)
        val smallW = avail * 0.62f / (1.9f + 0.62f)
        if (offset == 0) {
            CarouselSlot(0f, mainW)
        } else {
            CarouselSlot(mainW + gap, smallW)
        }
    } else {
        val avail = paneWidthDp - gap * 2
        val totalFlex = 1.9f + 0.62f + 0.62f
        val mainW = avail * 1.9f / totalFlex
        val smallW = avail * 0.62f / totalFlex
        when (offset) {
            0 -> CarouselSlot(0f, mainW)
            1 -> CarouselSlot(mainW + gap, smallW)
            else -> CarouselSlot(mainW + gap + smallW + gap, smallW)
        }
    }
}

/**
 * 宽度钳制（纯函数，单测覆盖）：expressive spatial 弹簧阻尼<1
 * 过冲可为负，width 负值抛异常（0.7.13 闪退同类），进 Modifier 前钳 ≥0。
 */
internal fun carouselClampWidthDp(animated: Float): Float =
    animated.coerceAtLeast(0f)

/**
 * 拖拽跟手进度（批4包D A2，纯函数单测覆盖）：dragDp 左滑为负
 * → 进度为正（向下一张形变），右滑为负（向上一张）；满程
 * [fullDp]=small 槽 pitch（smallW+gap12），拖满一槽即完整
 * 形变到目标构图，超出钳 ±1 不过拉。松手仍走
 * [carouselSwipeTarget] 48dp 阈值判定（阈值逻辑保留）。
 */
internal fun carouselDragProgress(dragDp: Float, fullDp: Float): Float =
    if (fullDp <= 0f) {
        0f
    } else {
        (-dragDp / fullDp).coerceIn(-1f, 1f)
    }

/**
 * 抓取接管进度（B03 纯函数）：动画中途抓取以当前进度为起点
 * 叠加拖拽增量，不提交不 snap 瞬跳；超出 ±1 软阻力衰减
 * （B14 不再硬停），上限 1.15 防槽位外推过远。
 */
internal fun carouselGrabProgress(
    baseProgress: Float,
    dragDp: Float,
    fullDp: Float,
): Float {
    if (fullDp <= 0f) return baseProgress
    val raw = baseProgress - dragDp / fullDp
    val magnitude = kotlin.math.abs(raw)
    if (magnitude <= 1f) return raw
    val soft = 1f + (magnitude - 1f) * 0.25f
    return (if (raw > 0f) soft else -soft).coerceIn(-1.15f, 1.15f)
}

/**
 * 松手落位方向（B14 纯函数）：甩速优先（左甩<-350dp/s 下一张、
 * 右甩>350 上一张，与封面分页同口径），否则按总进度过阈值；
 * 反向 fling 不再被位移 OR 逻辑无视。
 */
internal fun carouselSettleDirection(
    totalProgress: Float,
    velocityDpPerSec: Float,
    thresholdProgress: Float,
): Int = when {
    velocityDpPerSec < -350f -> 1
    velocityDpPerSec > 350f -> -1
    totalProgress > thresholdProgress -> 1
    totalProgress < -thresholdProgress -> -1
    else -> 0
}

/**
 * 槽位插值（A2 纯函数）：progress 0=from、1=to，x/width 线性。
 * 不钳 0..1（0.7.29）：expressive spatial 弹簧过冲 progress>1
 * 时线性外推，相邻卡 x/width 同步外推 gap 恒 12 不重叠
 * （单测扫 ±1.2 断言）；旧钳制把过冲段画面冻结在终构图，
 * 可见形变只剩约 150ms，用户实机报「动画改没了」。
 */
internal fun carouselLerpSlot(
    from: CarouselSlot,
    to: CarouselSlot,
    progress: Float,
): CarouselSlot = CarouselSlot(
    xDp = from.xDp + (to.xDp - from.xDp) * progress,
    widthDp = from.widthDp + (to.widthDp - from.widthDp) * progress,
)

/**
 * 主卡进度（纯函数单测覆盖）：卡宽 small=0、主卡=1，弹簧
 * 过冲时 >1（标题/圆角随之外推），钳 ±0.2 防极端值；
 * alpha 使用处另钳 0..1。
 */
internal fun carouselMainProgress(
    cardWidthDp: Float,
    smallWidthDp: Float,
    mainWidthDp: Float,
): Float = if (mainWidthDp <= smallWidthDp) {
    1f
} else {
    ((cardWidthDp - smallWidthDp) / (mainWidthDp - smallWidthDp))
        .coerceIn(-0.2f, 1.2f)
}

/** 封面圆角随主卡进度插值：small 20（largeIncreased）→主 28。 */
internal fun carouselCornerDp(mainProgress: Float): Float =
    (20f + (28f - 20f) * mainProgress).coerceIn(16f, 32f)

/**
 * 标题 B 方案（用户选定）：字号固定最终档不随形变插值，
 * 形变进度过 55% 才淡入（小卡不显示标题），退出主卡反向
 * 淡出；副题 65% 后跟进。旧字号插值致省略号截断点逐帧
 * 跳、文字拉伸感（0.7.30 实机视频逐帧实证）。
 */
internal fun carouselTitleAlpha(mainProgress: Float): Float {
    val start = Contract.CAROUSEL_TITLE_FADE_START_PERCENT / 100f
    // B10：55% 起点为用户 B 方案保留，曲线改 smoothstep
    // 缓入缓出，淡入不再挤在形变尾段线性压缩
    val t = ((mainProgress - start) / (1f - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun carouselSubtitleAlpha(mainProgress: Float): Float {
    val start = Contract.CAROUSEL_SUBTITLE_FADE_START_PERCENT / 100f
    val t = ((mainProgress - start) / (1f - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 标题淡入上移：alpha 0 时下沉 10dp，alpha 1 落位。 */
internal fun carouselTitleRiseDp(alpha: Float): Float =
    Contract.CAROUSEL_TITLE_RISE_DP * (1f - alpha.coerceIn(0f, 1f))

/**
 * 拖拽中单卡槽位（A2 纯函数单测覆盖）：[progress] 带符号
 * （正=向下一张、负=向上一张），在当前构图与目标构图间插值。
 * 目标构图按 offset 平移：下一张 offset-1（主卡退左隐藏槽、
 * 隐藏首卡 offset=visibleCount 从右隐藏槽入 slot2），上一张
 * offset+1（末可见卡退右隐藏槽、末卡 offset=size-1 从左
 * 隐藏槽入主槽）；其余隐藏卡停隐藏槽不动。size=2 两方向
 * 目标同为交换构图（offset 互换），插值方向由符号区分。
 */
internal fun carouselDragSlot(
    offset: Int,
    size: Int,
    paneWidthDp: Float,
    progress: Float,
): CarouselSlot {
    val visibleCount = minOf(size, 3)
    val smallW = if (size >= 2) {
        carouselSlot(1, size, paneWidthDp).widthDp
    } else {
        paneWidthDp
    }
    val leftHidden = CarouselSlot(-smallW - 12f, smallW)
    // 隐藏槽按 pitch 递增排开（0.7.27）：上一张方向隐藏卡也要
    // 整体右移一槽，旧实现全停同一右隐藏槽与退出卡重叠穿帮。
    fun slotFor(off: Int): CarouselSlot = when {
        off < 0 -> leftHidden
        off < visibleCount -> carouselSlot(off, size, paneWidthDp)
        else -> CarouselSlot(
            paneWidthDp + 12f + (off - visibleCount) * (smallW + 12f),
            smallW,
        )
    }
    if (size <= 1 || progress == 0f) return slotFor(offset)
    return if (progress > 0f) {
        // 当前构图：隐藏卡停右隐藏槽（入场侧）
        carouselLerpSlot(slotFor(offset), slotFor(offset - 1), progress)
    } else {
        // 当前构图：末卡停左隐藏槽（上一张入场侧），其余隐藏
        // 卡停右隐藏槽；目标 offset+1，末卡目标主槽
        val from = if (offset == size - 1 && offset >= visibleCount) {
            leftHidden
        } else {
            slotFor(offset)
        }
        val to = if (offset == size - 1) {
            carouselSlot(0, size, paneWidthDp)
        } else {
            slotFor(offset + 1)
        }
        carouselLerpSlot(from, to, -progress)
    }
}

/**
 * 自动轮换暂停判定（批4包D L8+L7，纯函数单测覆盖）：overlay
 * 盖住（LocalCanvasOverlay 有可见条目）/减少动效/拖拽中/
 * 单卡任一成立即暂停，不在遮罩下偷偷轮换。
 */
internal fun carouselAutoRotatePaused(
    overlayVisible: Boolean,
    reducedMotion: Boolean,
    dragging: Boolean,
    size: Int,
): Boolean = overlayVisible || reducedMotion || dragging || size <= 1

/**
 * 首页轮播（v15 .carousel 高216 gap12）：单一进度动画
 * （0.7.27 重构）。旧实现每卡独立 Animatable x/width 弹簧，
 * 起点/行程不同步，切换中途卡片互相重叠、标题重影错位
 * （0.7.26 实机视频逐帧实证：右缘两卡重叠约 60px）。
 * 现全卡槽位由同一 progress 经 [carouselDragSlot] 插值导出，
 * 相邻卡 gap 恒 12dp（单测全程扫描断言），封面/标题/副题/
 * 标签/播放钮同组随槽位移动，旧卡文字不残留。
 * progress +1=下一张、-1=上一张；拖拽跟手直接映射进度，
 * 松手过 48dp 阈值弹簧落位、未过回弹；自动轮换/点小卡
 * 同走进度动画。L8 overlay 盖住/L7 减少动效/拖拽中暂停
 * 自动轮换。N3 标签/副题/播放钮常驻定高 alpha 显隐、标题
 * maxLines 恒 1，隐藏卡 clearAndSetSemantics 不进无障碍树。
 */
@Composable
private fun HomeCarousel(
    data: HomeData,
    onOpenDaily: () -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onPlayDaily: () -> Unit,
    onDirectPlay: (PlaylistSummary) -> Unit,
) {
    val items = buildList {
        data.daily?.let { daily ->
            add(
                CarouselItem(
                    title = daily.title,
                    subtitle = daily.subtitle
                        ?: "${daily.songs.size} 首 · 为你更新",
                    label = "每日推荐",
                    coverUrl = daily.coverUrl
                        ?: daily.songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
                    playlist = null,
                ),
            )
        }
        data.playlists.take(4).forEach { playlist ->
            add(
                CarouselItem(
                    title = playlist.title,
                    subtitle = playlist.subtitleWithPlayCount()
                        .ifEmpty { "推荐歌单" },
                    label = "推荐歌单",
                    coverUrl = playlist.coverUrl,
                    playlist = playlist,
                ),
            )
        }
    }
    if (items.isEmpty()) return
    val size = items.size
    val visibleCount = minOf(size, 3)
    var mainIndex by remember(items.size) { mutableIntStateOf(0) }
    // 单一进度：0=当前构图，+1=下一张构图，-1=上一张构图。
    val progressAnim = remember { Animatable(0f) }
    var transitioning by remember { mutableStateOf(false) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }
    var dragXPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    // B03：抓取接管起点进度（动画中途抓取不瞬跳）
    var dragBaseProgress by remember { mutableFloatStateOf(0f) }
    val carouselVelocityTracker = remember { VelocityTracker() }
    // 手动切换后重置自动轮换计时，不刚滑完就被轮走。
    var autoRotateKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
    val density = LocalDensity.current
    var paneWidthDpState by remember { mutableFloatStateOf(756f) }
    // pointerInput 捕获审计：轮播手势读最新 mainIndex/transitioning/
    // density/size/窗宽，自动轮换后不拿旧下标 settle
    val mainIndexNow by rememberUpdatedState(mainIndex)
    val transitioningNow by rememberUpdatedState(transitioning)
    val densityNow by rememberUpdatedState(density)
    val sizeNow by rememberUpdatedState(size)
    val paneWidthNow by rememberUpdatedState(paneWidthDpState)
    val motionNow by rememberUpdatedState(motion)

    fun animateProgressTo(
        target: Float,
        commitDir: Int,
        initialVelocity: Float = 0f,
        fast: Boolean = false,
        onDone: () -> Unit = {},
    ) {
        transitionJob?.cancel()
        transitioning = true
        transitionJob = scope.launch {
            // 换页走 slowSpatial（合同动效表：换页 slow，
            // expressive 200/0.8）；多步连跳每步 defaultSpatial
            // 不串行两段 slow（B14）；松手带释放速度动量不断裂
            progressAnim.animateTo(
                targetValue = target,
                animationSpec = if (fast) {
                    motionNow.defaultSpatialSpec()
                } else {
                    motionNow.slowSpatialSpec()
                },
                initialVelocity = initialVelocity,
            )
            if (commitDir != 0) {
                mainIndex = (mainIndexNow + commitDir + sizeNow) % sizeNow
                progressAnim.snapTo(0f)
            }
            transitioning = false
            onDone()
        }
    }

    fun goSteps(steps: Int, resetTimer: Boolean) {
        if (size <= 1 || transitioning || dragging) return
        if (resetTimer) autoRotateKey++
        fun step(remaining: Int) {
            if (remaining <= 0) return
            animateProgressTo(
                1f,
                commitDir = 1,
                fast = steps > 1,
            ) {
                step(remaining - 1)
            }
        }
        step(steps)
    }

    // L8：overlay 盖住暂停轮换；L7：减少动效停轮换。
    val overlayVisible = LocalCanvasOverlay.current
        ?.entries?.any { it.visible } ?: false
    val reducedMotion = LocalReducedMotion.current
    val autoRotatePaused = carouselAutoRotatePaused(
        overlayVisible = overlayVisible,
        reducedMotion = reducedMotion,
        dragging = dragging,
        size = size,
    )
    LaunchedEffect(items.size, autoRotateKey, autoRotatePaused) {
        if (autoRotatePaused) return@LaunchedEffect
        while (true) {
            delay(5000)
            goSteps(1, resetTimer = false)
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(Contract.CAROUSEL_HEIGHT_DP.dp)
            .clipToBounds()
            // 横向拖拽在此消费，纵向下拉仍归官方
            // PullToRefreshBox，互不抢。
            .pointerInput(size > 1) {
                if (sizeNow <= 1) return@pointerInput
                fun settle(allowSwitch: Boolean) {
                    val endDragPx = dragXPx
                    val smallW = carouselSlot(
                        1, sizeNow, paneWidthNow,
                    ).widthDp
                    val fullDp = smallW + 12f
                    val totalProgress = carouselGrabProgress(
                        dragBaseProgress,
                        endDragPx / densityNow.density,
                        fullDp,
                    )
                    val velocityDp = carouselVelocityTracker
                        .calculateVelocity().x / densityNow.density
                    val dir = if (allowSwitch) {
                        carouselSettleDirection(
                            totalProgress = totalProgress,
                            velocityDpPerSec = velocityDp,
                            thresholdProgress =
                                Contract.TOUCH_TARGET_MIN_DP / fullDp,
                        )
                    } else {
                        0
                    }
                    scope.launch {
                        // 进度接管拖拽位再清 dragXPx，显示无缝
                        // 接弹簧，不跳回旧构图；带释放速度
                        progressAnim.snapTo(totalProgress)
                        dragXPx = 0f
                        dragBaseProgress = 0f
                        if (dir != 0) {
                            autoRotateKey++
                            animateProgressTo(
                                dir.toFloat(),
                                commitDir = dir,
                                initialVelocity =
                                    -velocityDp / fullDp,
                            )
                        } else {
                            animateProgressTo(
                                0f,
                                commitDir = 0,
                                initialVelocity =
                                    -velocityDp / fullDp,
                            )
                        }
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        // B03 抓取接管：停表并以当前进度为拖拽
                        // 起点，不提交 mainIndex、不 snapTo(0)
                        // 瞬跳（旧版提交帧与归零帧还多闪一帧）
                        transitionJob?.cancel()
                        transitioning = false
                        dragBaseProgress = progressAnim.value
                            .coerceIn(-1f, 1f)
                        carouselVelocityTracker.resetTracking()
                        dragging = true
                        dragXPx = 0f
                    },
                    onDragEnd = {
                        dragging = false
                        settle(allowSwitch = true)
                    },
                    onDragCancel = {
                        dragging = false
                        settle(allowSwitch = false)
                    },
                ) { change, dragAmount ->
                    change.consume()
                    carouselVelocityTracker.addPosition(
                        change.uptimeMillis,
                        change.position,
                    )
                    dragXPx += dragAmount
                }
            },
    ) {
        val paneWidthDp = maxWidth.value
        SideEffect {
            if (paneWidthDpState != paneWidthDp) {
                paneWidthDpState = paneWidthDp
            }
        }
        val mainW = carouselSlot(0, size, paneWidthDp).widthDp
        val smallW = if (size >= 2) {
            carouselSlot(1, size, paneWidthDp).widthDp
        } else {
            mainW
        }
        // B15：进度只在 layout/graphicsLayer 阶段读取，
        // 动画帧不触发整卡重组与文字逐帧 measure
        val displayProgressState = remember(dragging, smallW) {
            derivedStateOf {
                if (dragging) {
                    carouselGrabProgress(
                        baseProgress = dragBaseProgress,
                        dragDp = dragXPx / density.density,
                        fullDp = smallW + 12f,
                    )
                } else {
                    progressAnim.value
                }
            }
        }
        items.indices.forEach { itemIndex ->
            key(itemIndex) {
                val item = items[itemIndex]
                val offset = (itemIndex - mainIndex + size) % size
                val isMain = offset == 0
                val visible = offset < visibleCount ||
                    offset == visibleCount || offset == size - 1
                val cardSource = remember {
                    MutableInteractionSource()
                }
                // 主卡进度（layout/layer 阶段算，纯函数）
                fun mainProgressOf(progress: Float): Float {
                    if (size <= 1) return 1f
                    val slot = carouselDragSlot(
                        offset, size, paneWidthDp, progress,
                    )
                    return carouselMainProgress(
                        carouselClampWidthDp(slot.widthDp),
                        smallW, mainW,
                    )
                }
                Box(
                    Modifier
                        // 几何在 layout 阶段读进度：measure 定宽
                        // 内容（mainW）不随形变重测文字
                        .layout { measurable, _ ->
                            val slot = carouselDragSlot(
                                offset, size, paneWidthDp,
                                displayProgressState.value,
                            )
                            val wPx = with(density) {
                                carouselClampWidthDp(slot.widthDp)
                                    .dp.roundToPx()
                            }
                            val hPx = with(density) {
                                Contract.CAROUSEL_HEIGHT_DP.dp
                                    .roundToPx()
                            }
                            val placeable = measurable.measure(
                                Constraints.fixed(wPx, hPx),
                            )
                            layout(wPx, hPx) {
                                placeable.place(
                                    with(density) {
                                        slot.xDp.dp.roundToPx()
                                    }, 0,
                                )
                            }
                        }
                        .then(
                            if (!visible) {
                                Modifier.clearAndSetSemantics { }
                            } else {
                                Modifier
                            },
                        )
                        .pressScale(cardSource)
                        .graphicsLayer {
                            val mp = mainProgressOf(
                                displayProgressState.value,
                            )
                            shape = RoundedCornerShape(
                                carouselCornerDp(mp).dp,
                            )
                            clip = true
                        }
                        .clickable(
                            interactionSource = cardSource,
                            indication = LocalIndication.current,
                            enabled = visible && !transitioning,
                        ) {
                            if (isMain) {
                                if (item.playlist == null) {
                                    onOpenDaily()
                                } else {
                                    onOpenPlaylist(item.playlist)
                                }
                            } else {
                                goSteps(offset, resetTimer = true)
                            }
                        },
                ) {
                    // 内容定宽 mainW 左锚，卡宽形变只裁切，
                    // 文字/封面不逐帧重测
                    Box(
                        Modifier
                            .width(mainW.dp)
                            .height(Contract.CAROUSEL_HEIGHT_DP.dp),
                    ) {
                        CoverBackdrop(url = item.coverUrl)
                        HeroScrim(
                            bottomAlpha = 0.28f,
                            transparentFraction = 0.55f,
                        )
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelMedium
                                .copy(
                                    fontSize = Contract
                                        .CAROUSEL_LABEL_FONT_SP.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.14.em,
                                ),
                            color = coverTextColor(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 24.dp, top = 18.dp)
                                .height(16.dp)
                                .graphicsLayer {
                                    alpha = carouselTitleAlpha(
                                        mainProgressOf(
                                            displayProgressState.value,
                                        ),
                                    )
                                },
                        )
                        Column(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(
                                    start = 24.dp,
                                    end = Contract.PLAY_BUTTON_DP.dp,
                                    bottom = 20.dp,
                                ),
                        ) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography
                                    .headlineSmallEmphasized.copy(
                                        fontSize = Contract
                                            .CAROUSEL_TITLE_FONT_SP.sp,
                                        lineHeight = Contract
                                            .CAROUSEL_TITLE_LINE_HEIGHT_SP
                                            .sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                color = coverTextColor(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer {
                                    val a = carouselTitleAlpha(
                                        mainProgressOf(
                                            displayProgressState.value,
                                        ),
                                    )
                                    alpha = a
                                    translationY =
                                        carouselTitleRiseDp(a) *
                                            density.density
                                },
                            )
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = coverTextColor(0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .height(20.dp)
                                    .graphicsLayer {
                                        val a = carouselSubtitleAlpha(
                                            mainProgressOf(
                                                displayProgressState.value,
                                            ),
                                        )
                                        alpha = a
                                        translationY =
                                            carouselTitleRiseDp(a) *
                                                density.density
                                    },
                            )
                        }
                        CardPlayButton(
                            description = "播放${item.title}",
                            onClick = {
                                if (item.playlist == null) {
                                    onPlayDaily()
                                } else {
                                    onDirectPlay(item.playlist)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 16.dp)
                                .graphicsLayer {
                                    alpha = carouselSubtitleAlpha(
                                        mainProgressOf(
                                            displayProgressState.value,
                                        ),
                                    )
                                },
                            sizeDp = Contract.SIDE_BUTTON_DP,
                            iconSizeDp = Contract.ICON_SIZE_LARGE_DP,
                            enabled = isMain &&
                                !transitioning && !dragging,
                        )
                    }
                }
            }
        }
    }
}

private data class QuickEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val shape: QuickShape,
    val onClick: () -> Unit,
)

/**
 * 首页快捷入口（v14 .quickrow/.quick：min72、padding12/14、圆角20
 * r-li、gap12、ic48 四形状 sh-a/b/c/d、b15/700、span13）：
 * 我喜欢 sh-c errorContainer / 私人 FM sh-b tertiaryContainer /
 * 排行榜 sh-a secondaryContainer / 最近播放 sh-d
 * surfaceContainerHighest。形状用官方 MaterialShapes 对应
 * （登记 contract.json registeredGaps）。我喜欢已登录打开 liked
 * 歌单、未登录直达登录（不假装有数据）。
 */
@Composable
private fun QuickRow(
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val onOpenLogin = LocalOpenLogin.current
    // L5：快捷卡真实计数——我喜欢取歌单 songCount（未加载回退
    // likedSongs 缓存数）、最近播放取本机历史数；私人 FM/排行榜
    // 无计数数据源，副标题保持功能描述不编造数字
    val context = LocalContext.current
    val recentCount = remember {
        LibraryStore(context).recentCount()
    }
    val likedCount = account?.likedPlaylist?.songCount
        ?.takeIf { it > 0 }
        ?: account?.likedSongs?.size?.toLong()?.takeIf { it > 0 }
    val entries = listOf(
        QuickEntry(
            "我喜欢",
            when {
                account?.isLoggedIn != true -> "登录后同步"
                likedCount != null -> "$likedCount 首"
                else -> "收藏的歌"
            },
            Symbols.Material.Rounded.Filled.Favorite,
            QuickShape.C,
        ) {
            val liked = account?.likedPlaylist
            if (account?.isLoggedIn == true && liked != null) {
                openRoute(liked.toRoute())
            } else if (account?.isLoggedIn == true) {
                openRoute(
                    ContentRoute(kind = RouteKind.Account, title = "账号"),
                )
            } else {
                onOpenLogin()
            }
        },
        QuickEntry(
            "私人 FM",
            "无限播放",
            Symbols.Material.Rounded.Filled.Radio,
            QuickShape.B,
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.PersonalFm, title = "私人 FM"),
            )
        },
        QuickEntry(
            "排行榜",
            "飙升榜更新",
            Symbols.Material.Rounded.Filled.Leaderboard,
            QuickShape.A,
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.RankList, title = "排行榜"),
            )
        },
        QuickEntry(
            "最近播放",
            if (recentCount > 0) "$recentCount 首 · 继续上次" else "继续上次",
            Symbols.Material.Rounded.Filled.History,
            QuickShape.D,
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.Recent, title = "最近播放"),
            )
        },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.forEach { entry ->
            // 快捷卡共享件（批2 H3 抽 SharedComponents，与资料库共用）
            QuickEntryCard(
                title = entry.title,
                subtitle = entry.subtitle,
                icon = entry.icon,
                shape = entry.shape,
                onClick = entry.onClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RecommendedCardItem(
    card: RecommendedSongCard,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CoverCard(
        title = card.title,
        subtitle = card.description ?: card.songSummary,
        coverUrl = card.coverUrl,
        onClick = onOpen,
        modifier = modifier.width(240.dp),
    ) {
        CardPlayButton(
            description = "播放${card.title}",
            onClick = onDirectPlay,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        )
    }
}

// ---------------------------------------------------------------- 发现

/** 发现四页签（合同歌单/专辑/歌手/电台，自查 B 段补齐）。 */
private val DISCOVER_TABS = listOf("歌单", "专辑", "歌手", "电台")

@Composable
fun DiscoverPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedTagId by rememberSaveable { mutableStateOf("") }
    var selectedTagName by rememberSaveable { mutableStateOf(PlaylistTag.ALL.name) }
    var tagGroups by remember { mutableStateOf(DiscoverPageCache.tagGroups) }
    var tagGroupsError by remember { mutableStateOf<String?>(null) }
    var playlists by remember { mutableStateOf(DiscoverPageCache.playlists) }
    var loading by remember {
        mutableStateOf(DiscoverPageCache.playlistsLoadedFor == null)
    }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    // 专辑/歌手发现（top_album / singer_list 真接口，首次进页签才拉）
    var albums by remember { mutableStateOf(DiscoverPageCache.albums) }
    var albumsLoaded by remember { mutableStateOf(DiscoverPageCache.albumsLoaded) }
    var albumsLoading by remember { mutableStateOf(false) }
    var albumsError by remember { mutableStateOf<String?>(null) }
    var singers by remember { mutableStateOf(DiscoverPageCache.singers) }
    var singersLoaded by remember { mutableStateOf(DiscoverPageCache.singersLoaded) }
    var singersLoading by remember { mutableStateOf(false) }
    var singersError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        if (DiscoverPageCache.tagGroups.isNotEmpty() && reloadKey == 0) {
            tagGroups = DiscoverPageCache.tagGroups
            return@LaunchedEffect
        }
        val client = engine.kgClientRef
        val groupsResult = runCatching {
            ContentApi.playlistTagGroups(client.http)
        }.getOrNull()
        // 批B 同类静默失败：标签组失败明示可重试，不只剩「全部」
        // chip 伪装无分类；失败不写缓存，重进/重试再拉
        when (groupsResult) {
            is KgApiResult.Success -> {
                tagGroups = groupsResult.value
                DiscoverPageCache.tagGroups = groupsResult.value
                tagGroupsError = null
            }
            is KgApiResult.Failure -> tagGroupsError =
                "歌单分类加载失败 错误码 " +
                    "${groupsResult.errorCode ?: groupsResult.status}"
            null -> tagGroupsError = loadFailureText("歌单分类加载")
        }
    }

    LaunchedEffect(selectedTagId, reloadKey) {
        // 切回发现且同标签已加载：恢复缓存不请求不闪加载态
        if (DiscoverPageCache.playlistsLoadedFor ==
            (selectedTagId to reloadKey)
        ) {
            playlists = DiscoverPageCache.playlists
            loading = false
            return@LaunchedEffect
        }
        loading = playlists.isEmpty()
        error = null
        val client = engine.kgClientRef
        val result = runCatching {
            if (selectedTagId.isEmpty()) {
                ContentApi.recommendedPlaylists(client)
            } else {
                ContentApi.playlistsByTag(client.http, selectedTagId)
            }
        }.getOrNull()
        when (result) {
            is KgApiResult.Success -> {
                playlists = result.value
                DiscoverPageCache.playlists = result.value
                DiscoverPageCache.playlistsLoadedFor =
                    selectedTagId to reloadKey
            }
            is KgApiResult.Failure -> {
                playlists = emptyList()
                error = "歌单加载失败 错误码 ${result.errorCode ?: result.status}"
            }
            null -> {
                playlists = emptyList()
                error = loadFailureText("歌单加载")
            }
        }
        loading = false
    }

    LaunchedEffect(selectedTab, reloadKey) {
        val client = engine.kgClientRef
        if (selectedTab == 1 && !albumsLoaded) {
            albumsLoading = true
            albumsError = null
            val albumsResult = runCatching {
                ContentApi.newAlbums(client)
            }.getOrNull()
            when (albumsResult) {
                is KgApiResult.Success -> {
                    albums = albumsResult.value
                    DiscoverPageCache.albums = albumsResult.value
                }
                is KgApiResult.Failure -> {
                    albums = emptyList()
                    albumsError = "专辑加载失败 错误码 " +
                        "${albumsResult.errorCode ?: albumsResult.status}"
                }
                null -> {
                    albums = emptyList()
                    albumsError = loadFailureText("专辑加载")
                }
            }
            // 批B 中6：失败不置 Loaded/不写缓存，重进自动重试
            if (discoverShouldCacheLoaded(
                    albumsResult is KgApiResult.Success,
                )
            ) {
                albumsLoaded = true
                DiscoverPageCache.albumsLoaded = true
            }
            albumsLoading = false
        }
        if (selectedTab == 2 && !singersLoaded) {
            singersLoading = true
            singersError = null
            val singersResult = runCatching {
                ContentApi.singerList(client)
            }.getOrNull()
            when (singersResult) {
                is KgApiResult.Success -> {
                    singers = singersResult.value
                    DiscoverPageCache.singers = singersResult.value
                }
                is KgApiResult.Failure -> {
                    singers = emptyList()
                    singersError = "歌手加载失败 错误码 " +
                        "${singersResult.errorCode ?: singersResult.status}"
                }
                null -> {
                    singers = emptyList()
                    singersError = loadFailureText("歌手加载")
                }
            }
            if (discoverShouldCacheLoaded(
                    singersResult is KgApiResult.Success,
                )
            ) {
                singersLoaded = true
                DiscoverPageCache.singersLoaded = true
            }
            singersLoading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(
                start = Contract.PANE_PADDING_START_DP.dp,
                end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                top = Contract.PANE_PADDING_VERTICAL_DP.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(
                Contract.PANE_GAP_DP.dp,
            ),
        ) {
            // 页头只留标题（批2 H4：删排行榜钮，入口在首页快捷卡）；
            // A-04 容器 min56 与 pane-head 同档，页签起点齐平
            Box(
                Modifier.heightIn(
                    min = Contract.PANE_HEAD_MIN_HEIGHT_DP.dp,
                ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    "发现",
                    style = paneTitleStyle(),
                )
            }
            // 官方 ButtonGroup 连接组四页签（S40 档）；全宽下置登记
            // contract.json registeredGaps（合同屏为标题同行）
            ConnectedTabGroup(
                tabs = DISCOVER_TABS,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // B11：同级页签 lateral 滑动（Transitions），方向按
        // 页签序；退场 fastSpatial 加速。必须叠 fade：只滑
        // full/8 无淡入淡出时新旧两页 7/8 面积同屏叠加
        // 重影（2027-01-02 实机视频），与 Shell 二级页同式
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = targetState > initialState
                val enter = slideInHorizontally(
                    animationSpec = motion.defaultSpatialSpec(),
                ) { full -> if (forward) full / 8 else -full / 8 } +
                    fadeIn(animationSpec = motion.defaultEffectsSpec())
                val exit = slideOutHorizontally(
                    animationSpec = motion.fastSpatialSpec(),
                ) { full -> if (forward) -full / 8 else full / 8 } +
                    fadeOut(animationSpec = motion.fastEffectsSpec())
                enter togetherWith exit
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "discoverTab",
        ) { tab ->
            when (tab) {
                0 -> DiscoverPlaylistsTab(
                    tagGroups = tagGroups,
                    tagGroupsError = tagGroupsError,
                    selectedTagId = selectedTagId,
                    selectedTagName = selectedTagName,
                    playlists = playlists,
                    loading = loading,
                    error = error,
                    onSelectTag = { tag ->
                        selectedTagId = tag.id
                        selectedTagName = tag.name
                    },
                    onRetry = { reloadKey++ },
                    engine = engine,
                    onNotice = onNotice,
                    openRoute = openRoute,
                )
                1 -> DiscoverAlbumsTab(
                    albums = albums,
                    loading = discoverTabLoading(
                        albumsLoading,
                        albumsLoaded,
                        albumsError,
                    ),
                    error = albumsError,
                    onRetry = {
                        albumsLoaded = false
                        DiscoverPageCache.albumsLoaded = false
                        reloadKey++
                    },
                    openRoute = openRoute,
                )
                2 -> DiscoverSingersTab(
                    singers = singers,
                    loading = discoverTabLoading(
                        singersLoading,
                        singersLoaded,
                        singersError,
                    ),
                    error = singersError,
                    onRetry = {
                        singersLoaded = false
                        DiscoverPageCache.singersLoaded = false
                        reloadKey++
                    },
                    openRoute = openRoute,
                )
                else -> RadioPage(
                    engine = engine,
                    onNotice = onNotice,
                    onBack = { selectedTab = 0 },
                    openRoute = openRoute,
                    embedded = true,
                )
            }
        }
    }
}

@Composable
private fun DiscoverPlaylistsTab(
    tagGroups: List<PlaylistTagGroup>,
    tagGroupsError: String?,
    selectedTagId: String,
    selectedTagName: String,
    playlists: List<PlaylistSummary>,
    loading: Boolean,
    error: String?,
    onSelectTag: (PlaylistTag) -> Unit,
    onRetry: () -> Unit,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val scope = rememberCoroutineScope()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = paneContentPadding(topDp = Contract.PANE_GAP_DP),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        if (tagGroupsError != null) {
            item(key = "discover-tag-groups-error") {
                ErrorState(tagGroupsError, animatedItemModifier()) {
                    onRetry()
                }
            }
        }
        item {
            // 标签换行流式（2027-01-02 用户指出横滑裁切）：全部 + 组名
            // 内联小标签 + chips，FlowRow 间距 8/8 全显不横滑。
            val entries = buildList<Pair<String?, PlaylistTag?>> {
                add(null to PlaylistTag.ALL)
                tagGroups.forEach { group ->
                    add(group.name to null)
                    group.tags.forEach { tag -> add(group.name to tag) }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                entries.forEach { (groupName, tag) ->
                    if (tag == null) {
                        Text(
                            groupName ?: "",
                            style = MaterialTheme.typography.labelMedium
                                .copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            modifier = animatedItemModifier()
                                .padding(start = 8.dp),
                        )
                    } else {
                        val selected = tag.id == selectedTagId
                        val chipMotion = MaterialTheme.motionScheme
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTag(tag) },
                            modifier = animatedItemModifier(),
                            label = {
                                Text(
                                    tag.name,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            // 勾显隐走横向展开+淡入（批3 B1/L5），
                            // 不再硬出现致 chip 宽跳；槽位常驻，
                            // 塌陷时靠官方 icon 间距抵 start padding
                            leadingIcon = {
                                AnimatedVisibility(
                                    visible = selected,
                                    enter = expandHorizontally(
                                        animationSpec = chipMotion
                                            .fastSpatialSpec(),
                                    ) + fadeIn(
                                        animationSpec = chipMotion
                                            .fastEffectsSpec(),
                                    ),
                                    exit = shrinkHorizontally(
                                        animationSpec = chipMotion
                                            .fastSpatialSpec(),
                                    ) + fadeOut(
                                        animationSpec = chipMotion
                                            .fastEffectsSpec(),
                                    ),
                                ) {
                                    ChipCheckIcon()
                                }
                            },
                        )
                    }
                }
            }
        }
        when {
            loading -> item(key = "discover-loading") {
                LoadingState(modifier = animatedItemModifier())
            }
            error != null -> item(key = "discover-error") {
                ErrorState(error, animatedItemModifier()) { onRetry() }
            }
            playlists.isEmpty() -> item(key = "discover-empty") {
                EmptyState(
                    "「$selectedTagName」暂无歌单",
                    modifier = animatedItemModifier(),
                )
            }
            else -> {
                item {
                    // 精选横卡共享件 FeatCard（批2 H5 抽 SharedComponents）；
                    // 重复 secrow「编辑精选」已删（批2 H4，卡内标签已有）
                    val featured = playlists.first()
                    FeatCard(
                        coverUrl = featured.coverUrl,
                        label = "编辑精选",
                        title = featured.title,
                        subtitle = listOfNotNull(
                            featured.songCount?.takeIf { it > 0 }
                                ?.let { "${it}首" },
                            featured.subtitleWithPlayCount()
                                .takeIf { it.isNotEmpty() },
                            featured.intro?.takeIf { it.isNotEmpty() },
                        ).joinToString(" · ").ifEmpty { null },
                        onOpen = { openRoute(featured.toRoute()) },
                    ) {
                        SplitPlayButton(
                            label = "播放",
                            onPlay = {
                                scope.launch {
                                    directPlayPlaylist(
                                        engine, featured, false, onNotice,
                                    )
                                }
                            },
                            onTrailing = {
                                scope.launch {
                                    directPlayPlaylist(
                                        engine, featured, true, onNotice,
                                    )
                                }
                            },
                        )
                    }
                }
                items(
                    playlists.drop(1).chunked(3),
                    key = { row ->
                        row.joinToString("-") { it.id.ifEmpty { it.title } }
                    },
                ) { rowPlaylists ->
                    Row(
                        modifier = animatedItemModifier(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        rowPlaylists.forEach { playlist ->
                            PlaylistCard(
                                playlist = playlist,
                                onOpen = { openRoute(playlist.toRoute()) },
                                onDirectPlay = {
                                    scope.launch {
                                        directPlayPlaylist(
                                            engine, playlist, false, onNotice,
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                coverHeightDp = Contract
                                    .DISCOVER_PLAYLIST_COVER_HEIGHT_DP,
                            )
                        }
                        repeat(3 - rowPlaylists.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** 专辑发现：新碟上架（top_album 真接口），点卡进专辑详情。 */
@Composable
private fun DiscoverAlbumsTab(
    albums: List<ArtistAlbum>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = paneContentPadding(topDp = Contract.PANE_GAP_DP),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        item { SectionTitle("新碟上架", showActionIcon = false) }
        when {
            loading -> item(key = "albums-loading") {
                LoadingState(
                    "正在加载专辑…",
                    modifier = animatedItemModifier(),
                )
            }
            error != null -> item(key = "albums-error") {
                ErrorState(error, animatedItemModifier()) { onRetry() }
            }
            albums.isEmpty() -> item(key = "albums-empty") {
                EmptyState(
                    "暂无新碟",
                    modifier = animatedItemModifier(),
                )
            }
            else -> items(
                albums.chunked(4),
                key = { row ->
                    row.joinToString("-") { it.id.ifEmpty { it.name } }
                },
            ) { rowAlbums ->
                Row(
                    modifier = animatedItemModifier(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    rowAlbums.forEach { album ->
                        CoverCard(
                            title = album.name,
                            subtitle = listOfNotNull(
                                album.authorName?.takeIf { it.isNotEmpty() },
                                album.publishDate?.takeIf { it.isNotEmpty() },
                            ).joinToString(" · "),
                            coverUrl = album.coverUrl,
                            onClick = {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Album,
                                        id = album.id,
                                        title = album.name,
                                        coverUrl = album.coverUrl,
                                        subtitle = album.authorName,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowAlbums.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 歌手发现：热门歌手（singer_list 真接口），点卡进艺人页。 */
@Composable
private fun DiscoverSingersTab(
    singers: List<SearchArtistResult>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = paneContentPadding(topDp = Contract.PANE_GAP_DP),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        item { SectionTitle("热门歌手", showActionIcon = false) }
        when {
            loading -> item(key = "singers-loading") {
                LoadingState(
                    "正在加载歌手…",
                    modifier = animatedItemModifier(),
                )
            }
            error != null -> item(key = "singers-error") {
                ErrorState(error, animatedItemModifier()) { onRetry() }
            }
            singers.isEmpty() -> item(key = "singers-empty") {
                EmptyState(
                    "暂无歌手",
                    modifier = animatedItemModifier(),
                )
            }
            else -> items(
                singers.chunked(4),
                key = { row ->
                    row.joinToString("-") { it.id.ifEmpty { it.name } }
                },
            ) { rowSingers ->
                Row(
                    modifier = animatedItemModifier(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    rowSingers.forEach { singer ->
                        CoverCard(
                            title = singer.name,
                            subtitle = null,
                            coverUrl = singer.avatarUrl,
                            onClick = {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Artist,
                                        id = singer.id,
                                        title = singer.name,
                                        coverUrl = singer.avatarUrl,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                            circularCover = true,
                        )
                    }
                    repeat(4 - rowSingers.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
