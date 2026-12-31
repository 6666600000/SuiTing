// 批3 首页/发现。规格：v14 首页屏（轮播 Hero 216 + 形状快捷 + 推荐歌曲）、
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    var data by remember { mutableStateOf(HomeData()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val playerState by engine.state.collectAsState()

    LaunchedEffect(refreshKey) {
        if (refreshKey == 0) loading = true else refreshing = true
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
        data = loaded
        loading = false
        refreshing = false
    }

    PullRefreshBox(
        listState = listState,
        refreshing = refreshing,
        onRefresh = { refreshKey++ },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
                vertical = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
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
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            greetingForHour(java.util.Calendar.getInstance()
                                .get(java.util.Calendar.HOUR_OF_DAY)),
                            style = MaterialTheme.typography
                                .headlineLargeEmphasized,
                        )
                        Text(
                            "$accountLabel · ${Contract.SLOGAN}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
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
                            Contract.TOUCH_TARGET_MIN_DP.dp,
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
                    ErrorState(data.error!!) { refreshKey++ }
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
                    if (data.playlists.isNotEmpty()) {
                        item { SectionTitle("推荐歌单") }
                        items(data.playlists.take(12).chunked(4)) { rowPlaylists ->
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
                                    )
                                }
                                repeat(4 - rowPlaylists.size) {
                                    Spacer(Modifier.weight(1f))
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
                        items(data.topSongs.take(6).chunked(2)) { rowSongs ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowSongs.forEach { song ->
                                    SongRow(
                                        song = song,
                                        isCurrent = song.hash.isNotEmpty() &&
                                            song.hash == playerState.current?.hash,
                                        isPlaying = playerState.isPlaying,
                                        onClick = {
                                            val pool = data.topSongs
                                            val index = pool.indexOfFirst {
                                                it.hash == song.hash
                                            }
                                            if (index >= 0) {
                                                engine.playQueue(pool, index)
                                                onNotice("播放「${song.name}」")
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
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
                                if (rowSongs.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (data.cards.isNotEmpty()) {
                        item {
                            SectionTitle(
                                "推荐歌曲",
                                actionLabel = "换一批",
                                onAction = { refreshKey++ },
                            )
                        }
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
    val coverUrl: String?,
    val playlist: PlaylistSummary?,
)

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
                    coverUrl = playlist.coverUrl,
                    playlist = playlist,
                ),
            )
        }
    }
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    LaunchedEffect(items.size) {
        while (true) {
            delay(5000)
            if (items.size > 1 && !pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage(
                    (pagerState.currentPage + 1) % items.size,
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(Contract.CAROUSEL_HEIGHT_DP.dp),
            pageSpacing = 12.dp,
        ) { page ->
            val item = items[page]
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp))
                    .clickable {
                        if (item.playlist == null) onOpenDaily()
                        else onOpenPlaylist(item.playlist)
                    },
            ) {
                CoverBackdrop(url = item.coverUrl)
                HeroScrim()
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = coverTextColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = coverTextColor(0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .size(Contract.SIDE_BUTTON_DP.dp)
                        .clickable {
                            if (item.playlist == null) onPlayDaily()
                            else onDirectPlay(item.playlist)
                        },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Symbols.Material.Rounded.Filled.PlayArrow,
                            contentDescription = "播放${item.title}",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            items.indices.forEach { index ->
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (index == pagerState.currentPage) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (index == pagerState.currentPage) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ),
                )
            }
        }
    }
}

private data class QuickEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/**
 * 首页快捷入口（v14 合同四项，自查 C 段）：我喜欢 favorite /
 * 私人 FM radio 无限播放（直达 PersonalFm）/ 排行榜 leaderboard
 * 飙升榜更新 / 最近播放 history 继续上次。我喜欢已登录打开 liked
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
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.PersonalFm, title = "私人 FM"),
            )
        },
        QuickEntry(
            "排行榜",
            "飙升榜更新",
            Symbols.Material.Rounded.Filled.Leaderboard,
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.RankList, title = "排行榜"),
            )
        },
        QuickEntry(
            "最近播放",
            "继续上次",
            Symbols.Material.Rounded.Filled.History,
        ) {
            openRoute(
                ContentRoute(kind = RouteKind.Recent, title = "最近播放"),
            )
        },
    )
    // 有机 blob 形状（已登记偏差保留）：四种不对称圆角轮换
    val blobShapes = listOf(
        RoundedCornerShape(topStart = 24.dp, topEnd = 8.dp, bottomEnd = 24.dp, bottomStart = 8.dp),
        RoundedCornerShape(topStart = 8.dp, topEnd = 24.dp, bottomEnd = 8.dp, bottomStart = 24.dp),
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 8.dp, bottomStart = 8.dp),
        RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomEnd = 24.dp, bottomStart = 24.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        entries.forEachIndexed { index, entry ->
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
                            .clip(blobShapes[index % blobShapes.size])
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            entry.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                        )
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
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
    var tagGroups by remember { mutableStateOf<List<PlaylistTagGroup>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }
    // 专辑/歌手发现（top_album / singer_list 真接口，首次进页签才拉）
    var albums by remember { mutableStateOf<List<ArtistAlbum>>(emptyList()) }
    var albumsLoaded by remember { mutableStateOf(false) }
    var albumsLoading by remember { mutableStateOf(false) }
    var albumsError by remember { mutableStateOf<String?>(null) }
    var singers by remember { mutableStateOf<List<SearchArtistResult>>(emptyList()) }
    var singersLoaded by remember { mutableStateOf(false) }
    var singersLoading by remember { mutableStateOf(false) }
    var singersError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        val client = engine.kgClientRef
        val groupsResult = runCatching {
            ContentApi.playlistTagGroups(client.http)
        }.getOrNull()
        if (groupsResult is KgApiResult.Success) {
            tagGroups = groupsResult.value
        }
    }

    LaunchedEffect(selectedTagId, reloadKey) {
        loading = true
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
            is KgApiResult.Success -> playlists = result.value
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
                is KgApiResult.Success -> albums = r.value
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
            albumsLoading = false
        }
        if (selectedTab == 2 && !singersLoaded) {
            singersLoading = true
            singersError = null
            when (val r = runCatching {
                ContentApi.singerList(client)
            }.getOrNull()) {
                is KgApiResult.Success -> singers = r.value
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
            singersLoading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = 32.dp, end = 32.dp, top = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "发现",
                    style = MaterialTheme.typography.headlineLargeEmphasized,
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
        contentPadding = PaddingValues(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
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
                items(playlists.drop(1).chunked(4)) { rowPlaylists ->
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
                            )
                        }
                        repeat(4 - rowPlaylists.size) { Spacer(Modifier.weight(1f)) }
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
        contentPadding = PaddingValues(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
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
                                            Contract.SHAPE_LARGE_DP.dp,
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
        contentPadding = PaddingValues(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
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

@Composable
private fun FeaturedWideCard(
    playlist: PlaylistSummary,
    tagName: String,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp))
            .clickable { onOpen() },
    ) {
        CoverBackdrop(url = playlist.coverUrl)
        HeroScrim()
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "$tagName · 精选",
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = coverTextColor(0.9f),
            )
            Text(
                playlist.title,
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = coverTextColor(),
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
                    color = coverTextColor(0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
