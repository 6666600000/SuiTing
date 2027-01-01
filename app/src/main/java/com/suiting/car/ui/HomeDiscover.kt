// 批3 首页/发现。规格：v14 首页屏（三卡轮播 216 + 形状快捷 + 推荐歌曲 glist）、
// 发现屏（ButtonGroup 四页签歌单/专辑/歌手/电台 + 精选宽卡/FilterChip/网格）；功能口径对 KuPlay
// home_page.dart 数据装配（每日推荐/推荐歌单/新歌速递/推荐歌曲卡并发、
// 单组失败不拖垮首屏）与 recommended_playlists_page.dart（标签分组发现）。
// 偏差保留：形状快捷有机 blob 形状（contract.json deviations）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.Radio
import io.github.hlcaptain.symbols.material.rounded.vectors.Leaderboard
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import io.github.hlcaptain.symbols.material.rounded.vectors.Star
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.DailyRecommend
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.PlaylistTag
import com.suiting.car.kugou.PlaylistTagGroup
import com.suiting.car.kugou.RecommendedSongCard
import com.suiting.car.kugou.SearchArtistResult
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
                onNotice("播放「${playlist.title}」${songs.size} 首")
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

private object DiscoverPageCache {
    var tagGroups: List<PlaylistTagGroup> = emptyList()
    var playlists: List<PlaylistSummary> = emptyList()
    var playlistsLoadedFor: Pair<String, Int>? = null
    var albums: List<ArtistAlbum> = emptyList()
    var albumsLoaded: Boolean = false
    var singers: List<SearchArtistResult> = emptyList()
    var singersLoaded: Boolean = false
}

private data class HomeData(
    val daily: DailyRecommend? = null,
    val playlists: List<PlaylistSummary> = emptyList(),
    val topSongs: List<SongInfo> = emptyList(),
    val cards: List<RecommendedSongCard> = emptyList(),
    val error: String? = null,
)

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
        val client = engine.kgClientRef
        val loaded = coroutineScope {
            val dailyDeferred = async {
                runCatching { ContentApi.dailyRecommend(client) }.getOrNull()
            }
            val playlistsDeferred = async {
                runCatching { ContentApi.recommendedPlaylists(client) }.getOrNull()
            }
            val topSongsDeferred = async {
                runCatching { ContentApi.topSongs(client) }.getOrNull()
            }
            val cardsDeferred = async {
                runCatching { ContentApi.recommendedSongCards(client) }
                    .getOrDefault(emptyList())
            }
            val daily = (dailyDeferred.await() as? KgApiResult.Success)?.value
            val playlists = (playlistsDeferred.await() as? KgApiResult.Success)?.value
                ?: emptyList()
            val topSongs = (topSongsDeferred.await() as? KgApiResult.Success)?.value
                ?: emptyList()
            val cards = cardsDeferred.await()
            val allEmpty = daily == null && playlists.isEmpty() &&
                topSongs.isEmpty() && cards.isEmpty()
            HomeData(
                daily = daily,
                playlists = playlists,
                topSongs = topSongs,
                cards = cards,
                error = if (allEmpty) "首页加载失败，检查网络后重试" else null,
            )
        }
        // 刷新失败保留旧数据：全空结果不覆盖已有内容（旧实现整表替换，
        // 一次网络抖动首页就被刷没）；首屏无数据时才进错误态。
        val hasContent = data.daily != null || data.playlists.isNotEmpty() ||
            data.topSongs.isNotEmpty() || data.cards.isNotEmpty()
        if (loaded.error != null && hasContent) {
            onNotice("刷新失败，已保留当前内容")
            HomePageCache.loadedRefreshKey = key
        } else {
            data = loaded
            if (loaded.error == null) {
                HomePageCache.data = loaded
                HomePageCache.loadedRefreshKey = key
            }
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
                    // 头像 iconbtn tonal large 56（图标 28）
                    FilledTonalIconButton(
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
                        modifier = Modifier.size(
                            Contract.ICON_BUTTON_LARGE_DP.dp,
                        ),
                    ) {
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
            when {
                loading -> item { LoadingState("正在为你准备歌单…") }
                data.error != null -> item {
                    ErrorState(data.error!!) { requestRefresh() }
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
                                    onNotice("播放每日推荐 ${songs.size} 首")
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
                    val recommendedSongs = data.cards
                        .flatMap { it.songs }
                        .distinctBy { it.hash.ifEmpty { it.name } }
                        .ifEmpty { data.topSongs }
                        .take(6)
                    if (recommendedSongs.isNotEmpty()) {
                        item {
                            SectionTitle(
                                "推荐歌曲",
                                actionLabel = "换一批",
                                onAction = { requestRefresh() },
                            )
                        }
                        item {
                            Column(
                                verticalArrangement = Arrangement
                                    .spacedBy(2.dp),
                            ) {
                                recommendedSongs.forEachIndexed { index, song ->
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
                                            onNotice("播放「${song.name}」")
                                        },
                                        onPlayNext = {
                                            engine.playNext(listOf(song))
                                            onNotice("下一首播放「${song.name}」")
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
                                    )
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
                                                    onPlayNext = {
                                                        engine.playNext(
                                                            listOf(song),
                                                        )
                                                        onNotice(
                                                            "下一首播放「${song.name}」",
                                                        )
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
                                            onNotice("播放「${card.title}」")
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
 * 首页轮播（v15 .carousel 高216 gap12，批2 N1/N2 槽位动画）：
 * BoxWithConstraints 取 pane 内宽，每卡 Animatable x/width 向
 * [carouselSlot] 目标以 expressive spatial 弹簧形变——主卡恒左置，
 * 旧主卡左滑退出、small 涨成主卡、新卡从隐藏侧入场（入场先 snap
 * 到裁切区外不可见位置再滑入，不从可见区跳入）。自动轮换/横滑/
 * 点小卡三路径只改 mainIndex + direction，形变统一；标签/副题/
 * 播放钮 alpha 与标题字号/内边距/maxLines 随 width 插值的主卡进度。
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
    var mainIndex by remember(items.size) { mutableIntStateOf(0) }
    // 切换方向：+1 下一张（左滑/自动/点小卡），-1 上一张（右滑）；
    // 隐藏卡入场/退出侧由方向决定。
    var direction by remember { mutableIntStateOf(1) }
    // 手动切换（横滑/点小卡）后重置自动轮换计时，不刚滑完就被轮走。
    var autoRotateKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(items.size, autoRotateKey) {
        while (true) {
            delay(5000)
            if (items.size > 1) {
                direction = 1
                mainIndex = (mainIndex + 1) % items.size
            }
        }
    }
    var dragXPx by remember { mutableFloatStateOf(0f) }
    val motion = MaterialTheme.motionScheme
    val size = items.size
    val visibleCount = minOf(size, 3)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(Contract.CAROUSEL_HEIGHT_DP.dp)
            .clipToBounds()
            // 推荐歌单横滑：左滑下一张、右滑上一张。横向拖拽在此
            // 消费，纵向下拉仍归官方 PullToRefreshBox，互不抢。
            .pointerInput(size) {
                if (size <= 1) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragXPx = 0f },
                    onDragEnd = {
                        carouselSwipeTarget(
                            mainIndex = mainIndex,
                            size = size,
                            dragPx = dragXPx,
                            thresholdPx = Contract.TOUCH_TARGET_MIN_DP.dp.toPx(),
                        )?.let { target ->
                            direction = if (dragXPx < 0) 1 else -1
                            mainIndex = target
                            autoRotateKey++
                        }
                        dragXPx = 0f
                    },
                    onDragCancel = { dragXPx = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    dragXPx += dragAmount
                }
            },
    ) {
        val paneWidthDp = maxWidth.value
        val mainW = carouselSlot(0, size, paneWidthDp).widthDp
        val smallW = if (size >= 2) {
            carouselSlot(1, size, paneWidthDp).widthDp
        } else {
            mainW
        }
        items.indices.forEach { itemIndex ->
            key(itemIndex) {
                val item = items[itemIndex]
                val offset = (itemIndex - mainIndex + size) % size
                val isMain = offset == 0
                val visible = offset < visibleCount
                // 隐藏槽：按方向停在裁切区外（前进停左侧、后退停右侧）
                val slot = if (visible) {
                    carouselSlot(offset, size, paneWidthDp)
                } else if (direction > 0) {
                    CarouselSlot(-smallW - 12f, smallW)
                } else {
                    CarouselSlot(paneWidthDp + 12f, smallW)
                }
                val xAnim = remember { Animatable(slot.xDp) }
                val widthAnim = remember { Animatable(slot.widthDp) }
                var prevOffset by remember { mutableIntStateOf(offset) }
                LaunchedEffect(mainIndex, size, paneWidthDp) {
                    val wasVisible = prevOffset < visibleCount
                    when {
                        !wasVisible && visible -> {
                            // 隐藏侧入场 snap：先落裁切区外（不可见）
                            // 再滑入槽位，不从可见区瞬移。
                            xAnim.snapTo(
                                if (direction > 0) {
                                    paneWidthDp + 12f
                                } else {
                                    -slot.widthDp - 12f
                                },
                            )
                            widthAnim.snapTo(slot.widthDp)
                            xAnim.animateTo(
                                slot.xDp,
                                motion.defaultSpatialSpec(),
                            )
                        }
                        !wasVisible && !visible -> {
                            xAnim.snapTo(slot.xDp)
                            widthAnim.snapTo(slot.widthDp)
                        }
                        else -> {
                            launch {
                                widthAnim.animateTo(
                                    slot.widthDp,
                                    motion.defaultSpatialSpec(),
                                )
                            }
                            xAnim.animateTo(
                                slot.xDp,
                                motion.defaultSpatialSpec(),
                            )
                        }
                    }
                    prevOffset = offset
                }
                val cardWidthDp = carouselClampWidthDp(widthAnim.value)
                // 主卡进度由 width 插值：small 宽=0、主卡宽=1
                val mainProgress = if (size <= 1) {
                    1f
                } else {
                    ((cardWidthDp - smallW) / (mainW - smallW))
                        .coerceIn(0f, 1f)
                }
                if (cardWidthDp > 0.5f) {
                    Box(
                        Modifier
                            .offset(x = xAnim.value.dp)
                            .width(cardWidthDp.dp)
                            .height(Contract.CAROUSEL_HEIGHT_DP.dp)
                            .clip(
                                RoundedCornerShape(
                                    Contract.SHAPE_EXTRA_LARGE_DP.dp,
                                ),
                            )
                            .clickable(enabled = visible) {
                                if (isMain) {
                                    if (item.playlist == null) {
                                        onOpenDaily()
                                    } else {
                                        onOpenPlaylist(item.playlist)
                                    }
                                } else {
                                    direction = 1
                                    mainIndex = itemIndex
                                    autoRotateKey++
                                }
                            },
                    ) {
                        CoverBackdrop(url = item.coverUrl)
                        HeroScrim()
                        if (mainProgress > 0.01f) {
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
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 24.dp, top = 18.dp)
                                    .graphicsLayer { alpha = mainProgress },
                            )
                        }
                        Column(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(
                                    start = 24.dp,
                                    // end 内边距随进度插值：small16→主80
                                    // （给播放钮让位），不硬跳
                                    end = (16f + (Contract.PLAY_BUTTON_DP - 16) *
                                        mainProgress).dp,
                                    bottom = 20.dp,
                                ),
                        ) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography
                                    .headlineSmallEmphasized.copy(
                                        fontSize = (
                                            Contract
                                                .CAROUSEL_SMALL_TITLE_FONT_SP +
                                                (Contract
                                                    .CAROUSEL_TITLE_FONT_SP -
                                                    Contract
                                                        .CAROUSEL_SMALL_TITLE_FONT_SP) *
                                                mainProgress
                                            ).sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                color = coverTextColor(),
                                maxLines = if (mainProgress > 0.5f) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (mainProgress > 0.01f) {
                                Text(
                                    item.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = coverTextColor(0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = mainProgress
                                    },
                                )
                            }
                        }
                        if (mainProgress > 0.01f) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 16.dp, bottom = 16.dp)
                                    .size(Contract.SIDE_BUTTON_DP.dp)
                                    .graphicsLayer { alpha = mainProgress }
                                    .clickable(enabled = isMain) {
                                        if (item.playlist == null) {
                                            onPlayDaily()
                                        } else {
                                            onDirectPlay(item.playlist)
                                        }
                                    },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme
                                    .primaryContainer,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Symbols.Material.Rounded.Filled
                                            .PlayArrow,
                                        contentDescription = "播放${item.title}",
                                        tint = MaterialTheme.colorScheme
                                            .onPrimaryContainer,
                                        modifier = Modifier.size(
                                            Contract.ICON_SIZE_LARGE_DP.dp,
                                        ),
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
    val entries = listOf(
        QuickEntry(
            "我喜欢",
            "收藏的歌",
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
            "继续上次",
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
    Column(
        modifier
            .width(240.dp)
            .pressClickable { onOpen() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp)),
        ) {
            CoverImage(
                url = card.coverUrl,
                contentDescription = card.title,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(Contract.CARD_PLAY_BUTTON_DP.dp)
                    .pressClickable { onDirectPlay() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Symbols.Material.Rounded.Filled.PlayArrow,
                        contentDescription = "播放${card.title}",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            card.title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            card.description ?: card.songSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
        if (groupsResult is KgApiResult.Success) {
            tagGroups = groupsResult.value
            DiscoverPageCache.tagGroups = groupsResult.value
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
                error = "歌单加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    LaunchedEffect(selectedTab, reloadKey) {
        val client = engine.kgClientRef
        if (selectedTab == 1 && !albumsLoaded) {
            albumsLoading = true
            albumsError = null
            when (val r = runCatching {
                ContentApi.newAlbums(client)
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    albums = r.value
                    DiscoverPageCache.albums = r.value
                }
                is KgApiResult.Failure -> {
                    albums = emptyList()
                    albumsError =
                        "专辑加载失败 错误码 ${r.errorCode ?: r.status}"
                }
                null -> {
                    albums = emptyList()
                    albumsError = "专辑加载失败，检查网络后重试"
                }
            }
            albumsLoaded = true
            DiscoverPageCache.albumsLoaded = true
            albumsLoading = false
        }
        if (selectedTab == 2 && !singersLoaded) {
            singersLoading = true
            singersError = null
            when (val r = runCatching {
                ContentApi.singerList(client)
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    singers = r.value
                    DiscoverPageCache.singers = r.value
                }
                is KgApiResult.Failure -> {
                    singers = emptyList()
                    singersError =
                        "歌手加载失败 错误码 ${r.errorCode ?: r.status}"
                }
                null -> {
                    singers = emptyList()
                    singersError = "歌手加载失败，检查网络后重试"
                }
            }
            singersLoaded = true
            DiscoverPageCache.singersLoaded = true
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
            // 页头只留标题（批2 H4：删排行榜钮，入口在首页快捷卡）
            Text(
                "发现",
                style = paneTitleStyle(),
            )
            // 官方 ButtonGroup 连接组四页签（S40 档）；全宽下置登记
            // contract.json registeredGaps（合同屏为标题同行）
            ConnectedTabGroup(
                tabs = DISCOVER_TABS,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // 页签切换淡入淡出走 effects 轨（alpha 无过冲）
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(animationSpec = motion.defaultEffectsSpec()) togetherWith
                    fadeOut(animationSpec = motion.fastEffectsSpec())
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
            label = "discoverTab",
        ) { tab ->
            when (tab) {
                0 -> DiscoverPlaylistsTab(
                    tagGroups = tagGroups,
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
                    loading = albumsLoading || !albumsLoaded,
                    error = albumsError,
                    onRetry = {
                        albumsLoaded = false
                        reloadKey++
                    },
                    openRoute = openRoute,
                )
                2 -> DiscoverSingersTab(
                    singers = singers,
                    loading = singersLoading || !singersLoaded,
                    error = singersError,
                    onRetry = {
                        singersLoaded = false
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
        item {
            // 标签单行（批2 H4）：全部 + 组名内联小标签 + chips，
            // LazyRow gap8 高48 横滑，选中项滚动定位入视野。
            val entries = buildList<Pair<String?, PlaylistTag?>> {
                add(null to PlaylistTag.ALL)
                tagGroups.forEach { group ->
                    add(group.name to null)
                    group.tags.forEach { tag -> add(group.name to tag) }
                }
            }
            val tagListState = rememberLazyListState()
            LaunchedEffect(selectedTagId, tagGroups) {
                val index = entries.indexOfFirst {
                    it.second?.id == selectedTagId
                }
                if (index >= 0) tagListState.animateScrollToItem(index)
            }
            LazyRow(
                state = tagListState,
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(
                    entries,
                    key = { (groupName, tag) ->
                        if (tag == null) {
                            "group-$groupName"
                        } else {
                            "tag-$groupName-${tag.id}-${tag.name}"
                        }
                    },
                ) { (groupName, tag) ->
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
                                            .defaultSpatialSpec(),
                                    ) + fadeIn(
                                        animationSpec = chipMotion
                                            .fastEffectsSpec(),
                                    ),
                                    exit = shrinkHorizontally(
                                        animationSpec = chipMotion
                                            .defaultSpatialSpec(),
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
            loading -> item { LoadingState() }
            error != null -> item { ErrorState(error) { onRetry() } }
            playlists.isEmpty() -> item {
                EmptyState("「$selectedTagName」暂无歌单")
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
            loading -> item { LoadingState("正在加载专辑…") }
            error != null -> item { ErrorState(error) { onRetry() } }
            albums.isEmpty() -> item { EmptyState("暂无新碟") }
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
                        Column(
                            Modifier
                                .weight(1f)
                                .pressClickable {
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
                        ) {
                            CoverImage(
                                url = album.coverUrl,
                                contentDescription = album.name,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                                    .clip(
                                        RoundedCornerShape(
                                            Contract.SHAPE_LARGE_INCREASED_DP.dp,
                                        ),
                                    ),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                album.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val meta = listOfNotNull(
                                album.authorName?.takeIf { it.isNotEmpty() },
                                album.publishDate?.takeIf { it.isNotEmpty() },
                            ).joinToString(" · ")
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme
                                        .onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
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
            loading -> item { LoadingState("正在加载歌手…") }
            error != null -> item { ErrorState(error) { onRetry() } }
            singers.isEmpty() -> item { EmptyState("暂无歌手") }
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
                        Column(
                            Modifier
                                .weight(1f)
                                .pressClickable {
                                    openRoute(
                                        ContentRoute(
                                            kind = RouteKind.Artist,
                                            id = singer.id,
                                            title = singer.name,
                                            coverUrl = singer.avatarUrl,
                                        ),
                                    )
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CoverImage(
                                url = singer.avatarUrl,
                                contentDescription = singer.name,
                                modifier = Modifier
                                    .size(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                singer.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(4 - rowSingers.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
