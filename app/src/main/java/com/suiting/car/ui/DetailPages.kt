// 批3 详情与二级页。规格：v14 歌单详情屏（通栏 Hero 252 + 浮动操作条）、
// 排行榜屏（名次 tertiary 强调前三）、电台屏（私人 FM 宽卡 + 主题电台网格）、
// 艺人屏（Hero + 热门/专辑）、专辑屏（Hero + 曲目序号）；
// 定位/排序/多选矩阵照 KuPlay 规则（歌单类三者都有，其余定位+多选）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.ThumbDown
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.ArtistAlbum
import com.suiting.car.kugou.ArtistDetail
import com.suiting.car.kugou.FmClassGroup
import com.suiting.car.kugou.FmStation
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.RankCategory
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.formatPlaylistPlayCount
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun ContentRoutePage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    when (route.kind) {
        RouteKind.Playlist -> PlaylistDetailPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.Daily -> DailyPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.NewSongs -> NewSongsPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.Card -> CardPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.RankList -> RankListPage(engine, onNotice, onBack, openRoute)
        RouteKind.Rank -> RankDetailPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.Radio -> RadioPage(engine, onNotice, onBack, openRoute)
        RouteKind.FmStation -> FmStationPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.PersonalFm -> PersonalFmPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.Artist -> ArtistPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.Album -> AlbumPage(route, engine, onNotice, onBack, openRoute)
        RouteKind.CollectedPlaylists, RouteKind.CollectedAlbums, RouteKind.Cloud,
        RouteKind.Recent, RouteKind.Follows, RouteKind.Account ->
            LibraryRoutePage(route, engine, onNotice, onBack, openRoute)
    }
}

private fun totalDurationLabel(songs: List<SongInfo>): String? {
    val totalSec = songs.sumOf { it.duration }
    if (totalSec <= 0) return null
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    return if (hours > 0) "$hours 小时 $minutes 分" else "$minutes 分钟"
}

@Composable
private fun PlaylistDetailPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var info by remember(route.id) { mutableStateOf<PlaylistSummary?>(null) }
    var songs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val client = engine.kgClientRef
        val (infoResult, tracksResult) = coroutineScope {
            val infoDeferred = async {
                runCatching { ContentApi.playlistInfo(client, route.id) }.getOrNull()
            }
            val tracksDeferred = async {
                runCatching { ContentApi.playlistTracksAll(client, route.id) }.getOrNull()
            }
            infoDeferred.await() to tracksDeferred.await()
        }
        if (infoResult is KgApiResult.Success) info = infoResult.value
        when (tracksResult) {
            is KgApiResult.Success -> songs = tracksResult.value.allSongs
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "歌单加载失败 错误码 ${tracksResult.errorCode ?: tracksResult.status}"
            }
            null -> {
                songs = emptyList()
                error = "歌单加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    val merged = info
    val account = LocalAccount.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val playCount = merged?.playCount ?: route.extra?.toLongOrNull()
    val subtitle = listOfNotNull(
        "${songs.size} 首".takeIf { songs.isNotEmpty() },
        totalDurationLabel(songs),
        formatPlaylistPlayCount(playCount).takeIf { it.isNotEmpty() },
        merged?.creatorName?.takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { route.subtitle }
    SongListScaffold(
        title = merged?.title?.takeIf { it.isNotEmpty() } ?: route.title,
        subtitle = subtitle,
        coverUrl = merged?.coverUrl ?: route.coverUrl,
        kind = SongListKind.Playlist,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "歌单",
        showFilter = true,
        extraActionLabel = "收藏歌单",
        onExtraAction = {
            scope.launch {
                onNotice(
                    account?.collectPlaylist(
                        merged?.title?.takeIf { it.isNotEmpty() } ?: route.title,
                        route.id,
                    ) ?: "登录后才能收藏歌单，点右上账号扫码登录",
                )
            }
        },
    )
}

@Composable
private fun DailyPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var title by remember(route.title) { mutableStateOf(route.title) }
    var subtitle by remember(route.subtitle) { mutableStateOf(route.subtitle) }
    var cover by remember(route.coverUrl) { mutableStateOf(route.coverUrl) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.dailyRecommend(engine.kgClientRef)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                songs = r.value.songs
                title = r.value.title
                subtitle = r.value.subtitle ?: "${songs.size} 首 · 为你更新"
                cover = r.value.coverUrl ?: cover
                    ?: songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() }
            }
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "每日推荐加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "每日推荐加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = title,
        subtitle = subtitle,
        coverUrl = cover,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "每日推荐",
    )
}

@Composable
private fun NewSongsPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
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
                error = "新歌速递加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "新歌速递加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = "新歌速递",
        subtitle = "酷狗新歌榜 · ${songs.size} 首",
        coverUrl = route.coverUrl
            ?: songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "新歌",
        extraActionLabel = if (loadingMore) "加载中…" else "加载更多",
        onExtraAction = {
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
                            val fresh = r.value.filter { it.hash !in known }
                            if (fresh.isEmpty()) {
                                onNotice("没有更多新歌了")
                            } else {
                                songs = songs + fresh
                                page = nextPage
                                onNotice("已加载 ${songs.size} 首")
                            }
                        }
                        is KgApiResult.Failure ->
                            onNotice("加载失败 错误码 ${r.errorCode ?: r.status}")
                        null -> onNotice("加载失败，检查网络后重试")
                    }
                    loadingMore = false
                }
            }
        },
    )
}

@Composable
private fun CardPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var songs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val cardId = route.id.toLongOrNull() ?: 1L
        when (val r = runCatching {
            ContentApi.recommendedSongCard(engine.kgClientRef, cardId, route.title)
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value.songs
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "推荐歌曲加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "推荐歌曲加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = route.title,
        subtitle = route.subtitle,
        coverUrl = route.coverUrl,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "推荐歌曲",
    )
}

@Composable
private fun RankDetailPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var songs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val rankId = route.id.toLongOrNull() ?: 0L
        when (val r = runCatching {
            ContentApi.rankAudioAll(engine.kgClientRef, rankId)
        }.getOrNull()) {
            is KgApiResult.Success -> songs = r.value
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "榜单加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "榜单加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = route.title,
        subtitle = route.subtitle ?: "官方榜单 · ${songs.size} 首",
        coverUrl = route.coverUrl,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "排行榜",
        showNumbers = true,
        emphasizeTopNumbers = true,
    )
}

@Composable
private fun FmStationPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var songs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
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
                error = "电台加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "电台加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = route.title,
        subtitle = route.subtitle,
        coverUrl = route.coverUrl,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "电台",
    )
}

@Composable
private fun PersonalFmPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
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
                error = "私人 FM 加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                songs = emptyList()
                error = "私人 FM 加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    SongListScaffold(
        title = "私人 FM",
        subtitle = "根据听歌口味实时推荐",
        coverUrl = songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "电台",
        extraActionLabel = "换一批",
        onExtraAction = { reloadKey++ },
    )
}

@Composable
private fun AlbumPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var detail by remember(route.id) { mutableStateOf<ArtistAlbum?>(null) }
    var songs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val client = engine.kgClientRef
        val (detailResult, songsResult) = coroutineScope {
            val detailDeferred = async {
                runCatching { ContentApi.albumDetail(client, route.id) }.getOrNull()
            }
            val songsDeferred = async {
                runCatching { ContentApi.albumSongsAll(client, route.id) }.getOrNull()
            }
            detailDeferred.await() to songsDeferred.await()
        }
        if (detailResult is KgApiResult.Success) detail = detailResult.value
        when (songsResult) {
            is KgApiResult.Success -> songs = songsResult.value.allSongs
            is KgApiResult.Failure -> {
                songs = emptyList()
                error = "专辑加载失败 错误码 ${songsResult.errorCode ?: songsResult.status}"
            }
            null -> {
                songs = emptyList()
                error = "专辑加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    val album = detail
    val account = LocalAccount.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val subtitle = listOfNotNull(
        album?.authorName?.takeIf { it.isNotEmpty() } ?: route.subtitle,
        "${songs.size} 首".takeIf { songs.isNotEmpty() },
        totalDurationLabel(songs),
        album?.publishDate?.take(4)?.takeIf { it.isNotEmpty() },
        album?.language?.takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { route.subtitle }
    SongListScaffold(
        title = album?.name?.takeIf { it.isNotEmpty() } ?: route.title,
        subtitle = subtitle,
        coverUrl = album?.coverUrl ?: route.coverUrl,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        openRoute = openRoute,
        heroKicker = "专辑",
        showNumbers = true,
        extraActionLabel = "收藏专辑",
        onExtraAction = {
            scope.launch {
                onNotice(
                    account?.collectAlbum(
                        album?.name?.takeIf { it.isNotEmpty() } ?: route.title,
                        route.id,
                        album?.authorId ?: songs.firstOrNull()
                            ?.singers?.firstOrNull { it.id.isNotEmpty() }?.id ?: "",
                    ) ?: "登录后才能收藏专辑，点右上账号扫码登录",
                )
            }
        },
    )
}

// ---------------------------------------------------------------- 排行榜列表

@Composable
private fun RankListPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var categories by remember { mutableStateOf<List<RankCategory>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        when (val r = runCatching {
            ContentApi.rankList(engine.kgClientRef, withSong = 1)
        }.getOrNull()) {
            is KgApiResult.Success -> {
                // 两级结构（自查 C 段）：父榜作分区、子榜成卡，
                // 不再拍平去重丢层级。
                categories = r.value
            }
            is KgApiResult.Failure -> {
                categories = emptyList()
                error = "排行榜加载失败 错误码 ${r.errorCode ?: r.status}"
            }
            null -> {
                categories = emptyList()
                error = "排行榜加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            vertical = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SecondaryHeader(title = "排行榜", onBack = onBack) }
        when {
            loading -> item { LoadingState() }
            error != null -> item { ErrorState(error!!) { reloadKey++ } }
            categories.isEmpty() -> item { EmptyState("暂无榜单") }
            else -> {
                // 两级：父榜分区标题 + 子榜卡片（无子榜父榜本身成卡）
                categories.forEach { parent ->
                    val children = parent.children.ifEmpty { listOf(parent) }
                    if (parent.children.isNotEmpty()) {
                        item(key = "rank-parent-${parent.rankId}") {
                            SectionTitle(parent.rankName, showActionIcon = false)
                        }
                    }
                    items(
                        children.chunked(2),
                        key = { row -> row.joinToString("-") { "${it.rankId}" } },
                    ) { rowCategories ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            rowCategories.forEach { category ->
                                RankCategoryCard(
                                    category = category,
                                    onOpen = {
                                        openRoute(
                                            ContentRoute(
                                                kind = RouteKind.Rank,
                                                id = category.rankId.toString(),
                                                title = category.rankName,
                                                coverUrl = category.cardCoverUrl,
                                                subtitle = category
                                                    .updateFrequency
                                                    .takeIf { it.isNotEmpty() },
                                            ),
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowCategories.size == 1) {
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
private fun RankCategoryCard(
    category: RankCategory,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable { onOpen() },
        shape = RoundedCornerShape(Contract.CARD_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverImage(
                url = category.cardCoverUrl,
                contentDescription = category.rankName,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp)),
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    category.rankName,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (category.updateFrequency.isNotEmpty()) {
                    Text(
                        category.updateFrequency,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                category.topPreviews.forEachIndexed { index, preview ->
                    Text(
                        "${index + 1}. ${preview.title}" +
                            if (preview.artist.isNotEmpty()) {
                                " · ${preview.artist}"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        // 前三名名次 tertiary 强调（v14 排行榜屏）
                        color = if (index < 3) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 电台

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RadioPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
    embedded: Boolean = false,
) {
    var groups by remember { mutableStateOf<List<FmClassGroup>>(emptyList()) }
    var recommended by remember { mutableStateOf<List<FmStation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        val client = engine.kgClientRef
        val (groupsResult, recommendedResult) = coroutineScope {
            val groupsDeferred = async {
                runCatching { ContentApi.fmClassGroups(client) }.getOrNull()
            }
            val recommendedDeferred = async {
                runCatching { ContentApi.fmRecommendedStations(client) }.getOrNull()
            }
            groupsDeferred.await() to recommendedDeferred.await()
        }
        var loadedGroups = (groupsResult as? KgApiResult.Success)?.value.orEmpty()
        var loadedRecommended =
            (recommendedResult as? KgApiResult.Success)?.value.orEmpty()
        // 无封面电台补图（fm_image，music_api_rank.dart fmImages）
        val missingIds = (loadedRecommended + loadedGroups.flatMap { it.stations })
            .filter { it.artworkUrl.isNullOrEmpty() }
            .map { it.id }
            .distinct()
            .take(60)
        if (missingIds.isNotEmpty()) {
            val images = runCatching {
                (ContentApi.fmImages(client, missingIds) as? KgApiResult.Success)?.value
            }.getOrNull().orEmpty()
            if (images.isNotEmpty()) {
                fun merge(station: FmStation): FmStation {
                    val image = images[station.id] ?: return station
                    return station.copy(
                        imageUrl = image.imageUrl ?: station.imageUrl,
                        bannerUrl = image.bannerUrl ?: station.bannerUrl,
                    )
                }
                loadedRecommended = loadedRecommended.map(::merge)
                loadedGroups = loadedGroups.map { group ->
                    group.copy(stations = group.stations.map(::merge))
                }
            }
        }
        groups = loadedGroups
        recommended = loadedRecommended
        if (groups.isEmpty() && recommended.isEmpty()) {
            val failure = (groupsResult as? KgApiResult.Failure)
                ?: (recommendedResult as? KgApiResult.Failure)
            error = if (failure != null) {
                "电台加载失败 错误码 ${failure.errorCode ?: failure.status}"
            } else {
                "电台加载失败，检查网络后重试"
            }
        }
        loading = false
    }

    fun openStation(station: FmStation) {
        openRoute(
            ContentRoute(
                kind = RouteKind.FmStation,
                id = station.id,
                title = station.name,
                coverUrl = station.artworkUrl,
                subtitle = station.subtitle,
                extra = station.type.toString(),
            ),
        )
    }

    fun directPlayStation(station: FmStation) {
        scope.launch {
            onNotice("正在加载「${station.name}」…")
            when (val r = runCatching {
                ContentApi.fmSongs(engine.kgClientRef, station)
            }.getOrNull()) {
                is KgApiResult.Success -> {
                    if (r.value.isEmpty()) {
                        onNotice("「${station.name}」暂无可播放歌曲")
                    } else {
                        engine.playQueue(r.value, 0)
                        onNotice("播放「${station.name}」")
                    }
                }
                is KgApiResult.Failure ->
                    onNotice("加载失败 错误码 ${r.errorCode ?: r.status}")
                null -> onNotice("加载失败，检查网络后重试")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 发现页电台页签嵌入时不重复页头（自查 B 段四页签）
        if (!embedded) {
            item { SecondaryHeader(title = "电台", onBack = onBack) }
        }
        item {
            // 私人 FM 宽卡（v14 电台屏）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clickable {
                        openRoute(
                            ContentRoute(kind = RouteKind.PersonalFm, title = "私人 FM"),
                        )
                    },
                shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(
                    Modifier.padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "私人 FM",
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "根据听歌口味实时推荐，滑掉不喜欢的",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    // SplitButton（v14 电台屏，自查 C 段）：主「开始收听」
                    // + 侧 thumb_down。thumb_down 真实动作=本地不喜欢当前
                    // 曲并切下一首（原版核心无 FM 不喜欢写接口，不编造
                    // 服务端反馈；无播放时明示）。
                    SplitButtonLayout(
                        leadingButton = {
                            SplitButtonDefaults.LeadingButton(
                                onClick = {
                                    scope.launch {
                                        onNotice("正在为你选歌…")
                                        when (val r = runCatching {
                                            ContentApi.personalFm(
                                                engine.kgClientRef,
                                            )
                                        }.getOrNull()) {
                                            is KgApiResult.Success -> {
                                                if (r.value.isEmpty()) {
                                                    onNotice("私人 FM 暂无推荐")
                                                } else {
                                                    engine.playQueue(r.value, 0)
                                                    onNotice("开始收听私人 FM")
                                                }
                                            }
                                            is KgApiResult.Failure -> onNotice(
                                                "私人 FM 加载失败 " +
                                                    "错误码 ${r.errorCode ?: r.status}",
                                            )
                                            null -> onNotice(
                                                "私人 FM 加载失败，检查网络后重试",
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.height(
                                    Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                ),
                                shapes = SplitButtonDefaults
                                    .leadingButtonShapesFor(
                                        Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                    ),
                                contentPadding = SplitButtonDefaults
                                    .leadingButtonContentPaddingFor(
                                        Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                    ),
                            ) {
                                Icon(
                                    Symbols.Material.Rounded.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(
                                        Contract.ICON_SIZE_DP.dp,
                                    ),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "开始收听",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        },
                        trailingButton = {
                            SplitButtonDefaults.TrailingButton(
                                onClick = {
                                    val current = engine.state.value.current
                                    if (current == null) {
                                        onNotice("先开始收听，再滑掉不喜欢的")
                                    } else {
                                        onNotice("不喜欢「${current.name}」，切下一首")
                                        engine.next()
                                    }
                                },
                                modifier = Modifier.height(
                                    Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                ),
                                shapes = SplitButtonDefaults
                                    .trailingButtonShapesFor(
                                        Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                    ),
                                contentPadding = SplitButtonDefaults
                                    .trailingButtonContentPaddingFor(
                                        Contract.SPLIT_BUTTON_HEIGHT_DP.dp,
                                    ),
                            ) {
                                Icon(
                                    Symbols.Material.Rounded.Filled.ThumbDown,
                                    contentDescription = "不喜欢当前曲",
                                    modifier = Modifier.size(
                                        Contract.ICON_SIZE_DP.dp,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
        when {
            loading -> item { LoadingState() }
            error != null -> item { ErrorState(error!!) { reloadKey++ } }
            else -> {
                if (recommended.isNotEmpty()) {
                    item { SectionTitle("推荐电台") }
                    items(recommended.chunked(4)) { rowStations ->
                        StationRow(
                            stations = rowStations,
                            onOpen = ::openStation,
                            onDirectPlay = ::directPlayStation,
                        )
                    }
                }
                groups.forEach { group ->
                    item { SectionTitle(group.name) }
                    items(group.stations.chunked(4)) { rowStations ->
                        StationRow(
                            stations = rowStations,
                            onOpen = ::openStation,
                            onDirectPlay = ::directPlayStation,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationRow(
    stations: List<FmStation>,
    onOpen: (FmStation) -> Unit,
    onDirectPlay: (FmStation) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        stations.forEach { station ->
            Column(
                Modifier
                    .weight(1f)
                    .clickable { onOpen(station) },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                        .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp)),
                ) {
                    CoverImage(
                        url = station.artworkUrl,
                        contentDescription = station.name,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(Contract.CARD_PLAY_BUTTON_DP.dp)
                            .clickable { onDirectPlay(station) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Symbols.Material.Rounded.Filled.PlayArrow,
                                contentDescription = "播放${station.name}",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    station.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    station.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        repeat(4 - stations.size) { Spacer(Modifier.weight(1f)) }
    }
}

// ---------------------------------------------------------------- 艺人

@Composable
private fun ArtistPage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var detail by remember(route.id) { mutableStateOf<ArtistDetail?>(null) }
    var hotSongs by remember(route.id) { mutableStateOf<List<SongInfo>>(emptyList()) }
    var albums by remember(route.id) { mutableStateOf<List<ArtistAlbum>>(emptyList()) }
    var loading by remember(route.id) { mutableStateOf(true) }
    var error by remember(route.id) { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable(route.id) { mutableIntStateOf(0) }
    var tab by rememberSaveable(route.id) { mutableStateOf("hot") }
    var selecting by rememberSaveable(route.id) { mutableStateOf(false) }
    var selectAll by rememberSaveable(route.id) { mutableStateOf(false) }
    var selectedKeys by rememberSaveable(route.id) {
        mutableStateOf<List<String>>(emptyList())
    }
    var excludedKeys by rememberSaveable(route.id) {
        mutableStateOf<List<String>>(emptyList())
    }
    val playerState by engine.state.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val account = LocalAccount.current
    // 关注状态真数据（follow_list 同步结果）：已关注才明示；
    // 未同步/未关注不可区分，不假报。关注/取关写接口原版核心
    // 无实现、粉丝数/相似歌手无接口，登记 contract.json
    // registeredGaps（自查 B 段），不做假按钮。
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

    LaunchedEffect(route.id, reloadKey) {
        loading = true
        error = null
        val client = engine.kgClientRef
        val results = coroutineScope {
            val detailDeferred = async {
                runCatching { ContentApi.artistDetail(client, route.id) }.getOrNull()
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
            Triple(detailDeferred.await(), audiosDeferred.await(), albumsDeferred.await())
        }
        if (results.first is KgApiResult.Success) {
            detail = (results.first as KgApiResult.Success).value
        }
        when (val audios = results.second) {
            is KgApiResult.Success -> hotSongs = audios.value
            is KgApiResult.Failure -> {
                hotSongs = emptyList()
                error = "艺人加载失败 错误码 ${audios.errorCode ?: audios.status}"
            }
            null -> {
                hotSongs = emptyList()
                error = "艺人加载失败，检查网络后重试"
            }
        }
        if (results.third is KgApiResult.Success) {
            albums = (results.third as KgApiResult.Success).value
        }
        loading = false
    }

    val artist = detail
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = if (selecting) 96.dp else 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(Contract.HERO_HEIGHT_DP.dp)
                        .clip(
                            RoundedCornerShape(
                                bottomStart = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                                bottomEnd = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            ),
                        ),
                ) {
                    CoverBackdrop(url = artist?.avatarUrl ?: route.coverUrl)
                    HeroScrim()
                    Surface(
                        modifier = Modifier
                            .padding(20.dp)
                            .size(Contract.SIDE_BUTTON_DP.dp)
                            .clickable { onBack() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Symbols.Material.Rounded.Filled.ArrowBack,
                                contentDescription = "返回",
                                tint = coverTextColor(),
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 32.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "歌手",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.14.em,
                            ),
                            color = coverTextColor(0.9f),
                        )
                        Text(
                            artist?.name?.takeIf { it.isNotEmpty() } ?: route.title,
                            style = MaterialTheme.typography.headlineLargeEmphasized
                            .copy(
                                fontSize = Contract.HERO_TITLE_FONT_SP.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = coverTextColor(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(
                            "已关注".takeIf { isFollowed },
                            "${albums.size} 张专辑".takeIf { albums.isNotEmpty() },
                            "${hotSongs.size} 首热门".takeIf { hotSongs.isNotEmpty() },
                            artist?.birthday?.takeIf { it.isNotEmpty() },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodyMedium,
                                color = coverTextColor(0.92f),
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            if (hotSongs.isEmpty()) {
                                onNotice("暂无热门歌曲")
                            } else {
                                engine.playQueue(hotSongs, 0)
                                onNotice("播放热门 ${hotSongs.size} 首")
                            }
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Icon(
                            Symbols.Material.Rounded.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("播放热门", style = MaterialTheme.typography.bodyMedium)
                    }
                    FilledTonalButton(
                        onClick = {
                            if (hotSongs.isEmpty()) {
                                onNotice("暂无热门歌曲")
                            } else {
                                engine.playQueue(hotSongs.shuffled(), 0)
                                onNotice("随机播放热门")
                            }
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("随机", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    if (tab == "hot" && !selecting) {
                        TextButton(
                            onClick = {
                                val index = locateCurrentIndex(
                                    hotSongs,
                                    playerState.current?.hash,
                                )
                                if (index < 0) {
                                    onNotice("当前播放不在此列表")
                                } else {
                                    scope.launch {
                                        listState.animateScrollToItem(index + 3)
                                    }
                                }
                            },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("定位", style = MaterialTheme.typography.bodyMedium)
                        }
                        TextButton(
                            onClick = { applySelection(selection.enter()) },
                            enabled = hotSongs.isNotEmpty(),
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("多选", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (selecting) {
                        Checkbox(
                            checked = selection.allSelected(hotSongs),
                            onCheckedChange = {
                                applySelection(selection.toggleSelectAll(hotSongs))
                            },
                        )
                        Text("全选", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "已选 ${selection.count(hotSongs)} 首",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { applySelection(selection.exit()) },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("完成", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf("hot" to "热门", "albums" to "专辑").forEach { (key, label) ->
                        FilterChip(
                            selected = tab == key,
                            onClick = { tab = key },
                            label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                            leadingIcon = if (tab == key) {
                                { ChipCheckIcon() }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            when {
                loading -> item { LoadingState() }
                error != null && hotSongs.isEmpty() && albums.isEmpty() -> item {
                    ErrorState(error!!) { reloadKey++ }
                }
                tab == "albums" -> {
                    if (albums.isEmpty()) {
                        item { EmptyState("暂无专辑") }
                    } else {
                        items(albums.chunked(4)) { rowAlbums ->
                            Row(
                                Modifier.padding(horizontal = 32.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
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
                                                        subtitle = album.authorName
                                                            ?: route.title,
                                                    ),
                                                )
                                            },
                                    ) {
                                        CoverImage(
                                            url = album.coverUrl,
                                            contentDescription = album.name,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(
                                                    Contract.PLAYLIST_COVER_HEIGHT_DP.dp,
                                                )
                                                .clip(
                                                    RoundedCornerShape(
                                                        Contract
                                                            .SHAPE_LARGE_INCREASED_DP.dp,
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
                                        val subtitle = listOfNotNull(
                                            album.publishDate?.take(4)
                                                ?.takeIf { it.isNotEmpty() },
                                            album.language?.takeIf { it.isNotEmpty() },
                                        ).joinToString(" · ")
                                        if (subtitle.isNotEmpty()) {
                                            Text(
                                                subtitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme
                                                    .onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                repeat(4 - rowAlbums.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                else -> {
                    val intro = artist?.introText.orEmpty()
                    if (intro.isNotEmpty()) {
                        item {
                            Text(
                                intro,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 32.dp),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (hotSongs.isEmpty()) {
                        item { EmptyState("暂无热门歌曲") }
                    } else {
                        itemsIndexed(
                            hotSongs,
                            key = { index, song ->
                                "${SongSelectionState.keyOf(song)}_$index"
                            },
                        ) { index, song ->
                            SongRow(
                                groupIndex = index,
                                groupCount = hotSongs.size,
                                song = song,
                                isCurrent = song.hash.isNotEmpty() &&
                                    song.hash == playerState.current?.hash,
                                isPlaying = playerState.isPlaying,
                                onClick = {
                                    engine.playQueue(hotSongs, index)
                                    onNotice("播放「${song.name}」")
                                },
                                modifier = Modifier.padding(horizontal = 32.dp),
                                selecting = selecting,
                                selected = selection.isSelected(song),
                                onToggleSelect = {
                                    applySelection(selection.toggle(song))
                                },
                                onPlayNext = {
                                    engine.playNext(listOf(song))
                                    onNotice("下一首播放「${song.name}」")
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
        var addToPlaylistOpen by rememberSaveable { mutableStateOf(false) }
        if (selecting) {
            val selectedSongs = selection.selectedSongs(hotSongs)
            val account = LocalAccount.current
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 8.dp,
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            engine.playNext(selectedSongs)
                            onNotice("已加入下一首 ${selectedSongs.size} 首")
                            applySelection(selection.exit())
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("下一首", style = MaterialTheme.typography.bodyMedium)
                    }
                    FilledTonalButton(
                        onClick = { addToPlaylistOpen = true },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("加入歌单", style = MaterialTheme.typography.labelLarge)
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                onNotice(
                                    account?.favoriteSongs(selectedSongs)
                                        ?: "登录后才能收藏，点右上账号扫码登录",
                                )
                                applySelection(selection.exit())
                            }
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("收藏", style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(
                        onClick = {
                            engine.playQueue(selectedSongs, 0)
                            onNotice("播放所选 ${selectedSongs.size} 首")
                            applySelection(selection.exit())
                        },
                        enabled = selectedSongs.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("播放所选", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (addToPlaylistOpen) {
            AddToPlaylistSheet(
                songs = selection.selectedSongs(hotSongs),
                onDismiss = {
                    addToPlaylistOpen = false
                    applySelection(selection.exit())
                },
            )
        }
    }
}
