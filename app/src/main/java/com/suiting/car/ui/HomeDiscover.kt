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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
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
import androidx.compose.ui.graphics.Color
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
            contentPadding = PaddingValues(
                start = Contract.PANE_PADDING_START_DP.dp,
                end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                top = 24.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
 * 轮播卡片目标权重（纯函数，单测覆盖）：相对主卡偏移 0 为主卡
 * flex1.9，偏移 1/2 为 small flex.62，其余隐藏权重 0。切换时
 * 每卡权重以 expressive spatial 弹簧连续形变——旧主卡缩出、
 * small 涨成主卡、新卡从边缘涨入，不硬跳。
 */
internal fun carouselTargetWeight(offset: Int): Float = when (offset) {
    0 -> 1.9f
    1, 2 -> 0.62f
    else -> 0f
}

/**
 * 形变弹簧安全钳制（纯函数，单测覆盖）：expressive spatial
 * 弹簧阻尼 <1 必过冲，目标 0 时权重/间距会冲到负值。权重
 * 负值 Row 直接抛、间距负值 padding 抛
 * IllegalArgumentException「Padding must be non-negative」——
 * 0.7.13 滑动一次闪退根因（gap 12→0 过冲约 -0.18dp 未钳制）。
 * 凡弹簧动画值进 weight/padding 前必须过此钳制。
 */
internal fun carouselSafeWeight(animated: Float): Float =
    animated.coerceAtLeast(0.0001f)

internal fun carouselSafeGapDp(animated: Float): Float =
    animated.coerceAtLeast(0f)

/**
 * 首页轮播（v14 .carousel 高216 gap12）：主卡 flex1.9 + 两张
 * small flex.62 露出，圆角28；主卡左上 12sp letter-spacing 标签、
 * 标题26/800 left24 bottom20、副14、播放钮56 right16 bottom16；
 * small 卡标题18/800。无圆点。点主卡进详情、点播放钮直达播放
 * （原行为），点 small 卡切换为主卡；5s 自动轮换主卡。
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
    // 手动切换（横滑/点小卡）后重置自动轮换计时，不刚滑完就被轮走。
    var autoRotateKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(items.size, autoRotateKey) {
        while (true) {
            delay(5000)
            if (items.size > 1) {
                mainIndex = (mainIndex + 1) % items.size
            }
        }
    }
    var dragXPx by remember { mutableFloatStateOf(0f) }
    val motion = MaterialTheme.motionScheme
    // 大小卡形变动画（0.7.12，用户反馈只有整行滑动、大小卡硬跳）：
    // 卡片按身份 keyed 固定在循环序中，每卡权重走 expressive
    // spatial default 弹簧连续形变——旧主卡缩成 0 退出、small
    // 涨成主卡、新 small 从右边缘涨入；后退时上一张从左边缘
    // 涨成主卡、旧主卡缩成 small。自动轮换/横滑/点小卡三路径
    // 只改 mainIndex，形变统一。标签/副题/播放钮随形变进度
    // 淡入淡出，标题字号随进度插值。
    // 循环序从主卡前一张起排，退出/进入卡都在正确边缘，
    // 非零卡相对顺序不变，位置连续不跳。
    val size = items.size
    val orderedIndices = items.indices.map {
        (mainIndex - 1 + it + size) % size
    }
    Row(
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
        orderedIndices.forEach { itemIndex ->
            key(itemIndex) {
                val item = items[itemIndex]
                val offset = (itemIndex - mainIndex + size) % size
                val isMain = offset == 0
                val weight by animateFloatAsState(
                    targetValue = carouselTargetWeight(offset),
                    animationSpec = motion.defaultSpatialSpec(),
                    label = "carouselCardWeight",
                )
                // 卡间距随形变：可见卡右侧 12dp，退出/末卡收 0，
                // 总宽恒定不挤压。
                val gap by animateFloatAsState(
                    targetValue = if (offset in 0..1) 12f else 0f,
                    animationSpec = motion.defaultSpatialSpec(),
                    label = "carouselCardGap",
                )
                // 主卡进度 0=small 1=主卡，随权重连续变化。
                val mainProgress = ((weight - 0.62f) / (1.9f - 0.62f))
                    .coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(carouselSafeWeight(weight))
                        .fillMaxSize()
                        .padding(end = carouselSafeGapDp(gap).dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(
                                RoundedCornerShape(
                                    Contract.SHAPE_EXTRA_LARGE_DP.dp,
                                ),
                            )
                            .clickable(enabled = offset in 0..2) {
                                if (isMain) {
                                    if (item.playlist == null) {
                                        onOpenDaily()
                                    } else {
                                        onOpenPlaylist(item.playlist)
                                    }
                                } else {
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
                                    end = if (isMain) {
                                        Contract.PLAY_BUTTON_DP.dp
                                    } else {
                                        16.dp
                                    },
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
                                maxLines = if (isMain) 1 else 2,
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

private enum class QuickShape { A, B, C, D }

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
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
            val (shape, container, onContainer) = when (entry.shape) {
                QuickShape.A -> Triple(
                    MaterialShapes.Cookie4Sided.toShape(),
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )
                QuickShape.B -> Triple(
                    MaterialShapes.Clover4Leaf.toShape(),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                )
                QuickShape.C -> Triple(
                    MaterialShapes.Heart.toShape(),
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                )
                QuickShape.D -> Triple(
                    MaterialShapes.PuffyDiamond.toShape(),
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.onSurface,
                )
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(Contract.SONG_ROW_MIN_HEIGHT_DP.dp)
                    .clickable { entry.onClick() },
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                            .clip(shape)
                            .background(container),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            entry.icon,
                            contentDescription = null,
                            tint = onContainer,
                            modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                        )
                    }
                    Column {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.titleMediumEmphasized
                                .copy(
                                    fontSize = Contract.QUICK_TITLE_FONT_SP.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            maxLines = 1,
                        )
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = Contract.QUICK_SUBTITLE_FONT_SP.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedCardItem(
    card: RecommendedSongCard,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
) {
    Column(
        Modifier
            .width(240.dp)
            .clickable { onOpen() },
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
                    .clickable { onDirectPlay() },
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
                top = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "发现",
                    style = paneTitleStyle(),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        openRoute(ContentRoute(kind = RouteKind.RankList, title = "排行榜"))
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("排行榜", style = MaterialTheme.typography.labelLarge)
                }
            }
            // 官方 ButtonGroup 连接组四页签（S40 档，合同 BUTTON_GROUP_HEIGHT_DP）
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
        contentPadding = PaddingValues(
            start = Contract.PANE_PADDING_START_DP.dp,
            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            top = 16.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            // 全部 + 分组标签（主题/语种/风格/年代/心情/场景，接口下发顺序）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TagChipRow(
                    groupName = null,
                    tags = listOf(PlaylistTag.ALL),
                    selectedTagId = selectedTagId,
                    onSelect = onSelectTag,
                )
                tagGroups.forEach { group ->
                    TagChipRow(
                        groupName = group.name,
                        tags = group.tags,
                        selectedTagId = selectedTagId,
                        onSelect = onSelectTag,
                    )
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
                    FeaturedWideCard(
                        playlist = playlists.first(),
                        tagName = selectedTagName,
                        onOpen = { openRoute(playlists.first().toRoute()) },
                        onPlay = {
                            scope.launch {
                                directPlayPlaylist(
                                    engine, playlists.first(), false, onNotice,
                                )
                            }
                        },
                        onShuffle = {
                            scope.launch {
                                directPlayPlaylist(
                                    engine, playlists.first(), true, onNotice,
                                )
                            }
                        },
                    )
                }
                item { SectionTitle("编辑精选") }
                items(playlists.drop(1).chunked(3)) { rowPlaylists ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
        contentPadding = PaddingValues(
            start = Contract.PANE_PADDING_START_DP.dp,
            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            top = 16.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionTitle("新碟上架", showActionIcon = false) }
        when {
            loading -> item { LoadingState("正在加载专辑…") }
            error != null -> item { ErrorState(error) { onRetry() } }
            albums.isEmpty() -> item { EmptyState("暂无新碟") }
            else -> items(albums.chunked(4)) { rowAlbums ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    rowAlbums.forEach { album ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable {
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
        contentPadding = PaddingValues(
            start = Contract.PANE_PADDING_START_DP.dp,
            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            top = 16.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SectionTitle("热门歌手", showActionIcon = false) }
        when {
            loading -> item { LoadingState("正在加载歌手…") }
            error != null -> item { ErrorState(error) { onRetry() } }
            singers.isEmpty() -> item { EmptyState("暂无歌手") }
            else -> items(singers.chunked(4)) { rowSingers ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    rowSingers.forEach { singer ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable {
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

@Composable
private fun TagChipRow(
    groupName: String?,
    tags: List<PlaylistTag>,
    selectedTagId: String,
    onSelect: (PlaylistTag) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (groupName != null) {
            Text(
                groupName,
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.width(48.dp),
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(tags, key = { it.id + it.name }) { tag ->
                val selected = tag.id == selectedTagId
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(tag) },
                    label = { Text(tag.name, style = MaterialTheme.typography.labelLarge) },
                    leadingIcon = if (selected) {
                        { ChipCheckIcon() }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/**
 * 发现精选卡（v14 .feat：横卡 gap20、surfaceContainerLow、圆角28、
 * padding20；封面120×120 圆角16；标签12/700 ls.12em tertiary、
 * 标题22/800、副14 onSurfaceVariant）。
 */
@Composable
private fun FeaturedWideCard(
    playlist: PlaylistSummary,
    tagName: String,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                url = playlist.coverUrl,
                contentDescription = playlist.title,
                modifier = Modifier
                    .size(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                    .clip(RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp)),
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "编辑精选",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.12.em,
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.titleLargeEmphasized
                        .copy(fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    playlist.songCount?.takeIf { it > 0 }?.let { "${it}首" },
                    playlist.subtitleWithPlayCount().takeIf { it.isNotEmpty() },
                    playlist.intro?.takeIf { it.isNotEmpty() },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPlay,
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("播放", style = MaterialTheme.typography.bodyMedium)
                }
                FilledTonalButton(
                    onClick = onShuffle,
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("随机", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
