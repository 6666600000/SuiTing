package com.suiting.car.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.DailyRecommend
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.AccountController
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.Destination
import com.suiting.car.ui.HeroScrim
import com.suiting.car.ui.SongRow
import com.suiting.car.ui.directPlayPlaylist
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.Leaderboard
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Radio
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 手机首页最小真实版（批1，定稿 01 屏）：问候+轮播 A 案
 * 316×240 露邻卡+工具行+推荐歌曲单列。数据走现有 ContentApi
 * （与车机 HomePage 同四路：每日/推荐歌单/新歌/推荐卡，
 * 单组失败不拖垮首屏）；加载逻辑批1 与车机各一份，批2 内容页
 * 施工时评估抽共享 loader（登记，不假装已共享）。
 * 推荐保持单列 = 偏差 D-P11（车机双列 6 首不照搬：手机双列
 * 每列约 176 歌名截断且丢 ⋮，自查 D1 评估，待用户终裁）。
 * 工具行去向（私人 FM/排行榜/最近页）批4 落地，批1 点击
 * 明示批次不画假页；我喜欢直达播放真实可用。
 */
private data class PhoneHomeData(
    val daily: DailyRecommend? = null,
    val playlists: List<PlaylistSummary> = emptyList(),
    val recommended: List<SongInfo> = emptyList(),
    val error: String? = null,
)

@Composable
internal fun PhoneHomePage(
    engine: PlayerEngine,
    account: AccountController,
    onNotice: (String) -> Unit,
    onOpenDestination: (Destination) -> Unit,
) {
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }
    var data by remember { mutableStateOf(PhoneHomeData()) }
    var loading by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val playerState by engine.state.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(refreshKey) {
        if (data.daily == null && data.playlists.isEmpty()) {
            loading = true
        }
        val client = engine.kgClientRef
        val loaded = coroutineScope {
            val dailyDeferred = async {
                runCatching { ContentApi.dailyRecommend(client) }
                    .getOrNull()
            }
            val playlistsDeferred = async {
                runCatching {
                    ContentApi.recommendedPlaylists(client)
                }.getOrNull()
            }
            val topSongsDeferred = async {
                runCatching { ContentApi.topSongs(client) }.getOrNull()
            }
            val cardsDeferred = async {
                runCatching { ContentApi.recommendedSongCards(client) }
                    .getOrDefault(emptyList())
            }
            val daily =
                (dailyDeferred.await() as? KgApiResult.Success)?.value
            val playlists =
                (playlistsDeferred.await() as? KgApiResult.Success)
                    ?.value ?: emptyList()
            val topSongs =
                (topSongsDeferred.await() as? KgApiResult.Success)
                    ?.value ?: emptyList()
            val cards = cardsDeferred.await()
            val recommended = cards
                .flatMap { it.songs }
                .distinctBy { it.hash.ifEmpty { it.name } }
                .ifEmpty { topSongs }
                .take(6)
            val allEmpty = daily == null && playlists.isEmpty() &&
                recommended.isEmpty()
            PhoneHomeData(
                daily = daily,
                playlists = playlists,
                recommended = recommended,
                error = if (allEmpty) {
                    "首页加载失败，检查网络后重试"
                } else {
                    null
                },
            )
        }
        val hasContent = data.daily != null ||
            data.playlists.isNotEmpty() || data.recommended.isNotEmpty()
        if (loaded.error != null && hasContent) {
            onNotice("刷新失败，已保留当前内容")
        } else {
            data = loaded
        }
        loading = false
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            vertical = 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        phoneGreeting(
                            java.util.Calendar.getInstance()
                                .get(java.util.Calendar.HOUR_OF_DAY),
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "继续上次的夜航电台",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { onOpenDestination(Destination.Library) },
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    val avatar = account.avatarUrl
                    if (!avatar.isNullOrEmpty()) {
                        CoverImage(
                            url = avatar,
                            contentDescription = "账号头像",
                            modifier = Modifier
                                .size(Contract.ICON_BUTTON_LARGE_DP.dp)
                                .clip(CircleShape),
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
            loading -> item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(Contract.PHONE_CAROUSEL_HEIGHT_DP.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            data.error != null -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        data.error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { refreshKey++ }) {
                        Text("重试")
                    }
                }
            }
            else -> {
                item {
                    PhoneHomeCarousel(
                        data = data,
                        onPlayDaily = {
                            val songs = data.daily?.songs.orEmpty()
                            if (songs.isEmpty()) {
                                onNotice("每日推荐暂无可播放歌曲")
                            } else {
                                engine.playQueue(songs, 0)
                                onNotice(
                                    "正在加载每日推荐 ${songs.size} 首",
                                )
                            }
                        },
                        onPlayPlaylist = { playlist ->
                            scope.launch {
                                directPlayPlaylist(
                                    engine,
                                    playlist,
                                    false,
                                    onNotice,
                                )
                            }
                        },
                    )
                }
                item {
                    PhoneToolRow(
                        likedCount = account.likedPlaylist
                            ?.songCount?.toInt(),
                        onLiked = {
                            val liked = account.likedPlaylist
                            if (!account.isLoggedIn) {
                                onNotice("登录后可用，登录页批5施工中")
                            } else if (liked == null) {
                                onNotice("我喜欢歌单同步中，稍后再试")
                            } else {
                                scope.launch {
                                    directPlayPlaylist(
                                        engine,
                                        liked,
                                        false,
                                        onNotice,
                                    )
                                }
                            }
                        },
                        onNotice = onNotice,
                    )
                }
                if (data.recommended.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "推荐歌曲",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { refreshKey++ }) {
                                Text("换一批")
                            }
                        }
                    }
                    // D-P11 单列 6 首（车机双列不照搬，待终裁）
                    item {
                        Column(
                            verticalArrangement = Arrangement
                                .spacedBy(2.dp),
                        ) {
                            data.recommended.forEachIndexed { index, song ->
                                SongRow(
                                    song = song,
                                    isCurrent = song.hash.isNotEmpty() &&
                                        song.hash ==
                                        playerState.current?.hash,
                                    isPlaying = playerState.isPlaying,
                                    groupIndex = index,
                                    groupCount = data.recommended.size,
                                    onClick = {
                                        engine.playQueue(
                                            data.recommended,
                                            index,
                                        )
                                        onNotice(
                                            "正在加载「${song.name}」",
                                        )
                                    },
                                    onPlayNext = {
                                        if (engine.playNext(
                                                listOf(song),
                                            ) > 0
                                        ) {
                                            onNotice(
                                                "下一首播放「${song.name}」",
                                            )
                                        } else {
                                            onNotice("这首歌暂不可播放")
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

private fun phoneGreeting(hour: Int): String = when (hour) {
    in 5..8 -> "早上好"
    in 9..11 -> "上午好"
    in 12..13 -> "中午好"
    in 14..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

private data class PhoneCarouselItem(
    val label: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String?,
    val playlist: PlaylistSummary?,
)

/**
 * 轮播 A 案（D-P2/D-P10）：主卡 316×240 圆角 28、邻卡露出约
 * 40、指示点 7/选中 20。窄于 400 的窗口主卡按可用宽收缩
 * （边距 16+间隙 12+露出 40+边距 16），不溢出。
 */
@Composable
private fun PhoneHomeCarousel(
    data: PhoneHomeData,
    onPlayDaily: () -> Unit,
    onPlayPlaylist: (PlaylistSummary) -> Unit,
) {
    val items = remember(data) {
        buildList {
            data.daily?.let { daily ->
                add(
                    PhoneCarouselItem(
                        label = "每日推荐",
                        title = daily.title,
                        subtitle = daily.subtitle
                            ?: "${daily.songs.size} 首 · 为你更新",
                        coverUrl = daily.coverUrl,
                        playlist = null,
                    ),
                )
            }
            data.playlists.take(4).forEach { playlist ->
                add(
                    PhoneCarouselItem(
                        label = "精选歌单",
                        title = playlist.title,
                        subtitle = listOfNotNull(
                            playlist.creatorName,
                            playlist.songCount?.let { "$it 首" },
                        ).joinToString(" · "),
                        coverUrl = playlist.coverUrl,
                        playlist = playlist,
                    ),
                )
            }
        }
    }
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { items.size })
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = minOf(
                Contract.PHONE_CAROUSEL_WIDTH_DP.dp,
                maxWidth - Contract.PHONE_CAROUSEL_PEEK_DP.dp -
                    Contract.PHONE_PAGE_MARGIN_DP.dp - 12.dp,
            )
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                pageSpacing = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Contract.PHONE_CAROUSEL_HEIGHT_DP.dp),
            ) { page ->
                val item = items[page]
                Box(
                    Modifier
                        .width(cardWidth)
                        .height(Contract.PHONE_CAROUSEL_HEIGHT_DP.dp)
                        .clip(
                            RoundedCornerShape(
                                Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            ),
                        )
                        .clickable {
                            val playlist = item.playlist
                            if (playlist == null) {
                                onPlayDaily()
                            } else {
                                onPlayPlaylist(playlist)
                            }
                        },
                ) {
                    CoverImage(
                        url = item.coverUrl,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                    HeroScrim(
                        bottomAlpha = 0.55f,
                        transparentFraction = 0.55f,
                    )
                    Text(
                        item.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp),
                    )
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .fillMaxWidth(),
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.subtitle.isNotEmpty()) {
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .size(Contract.CARD_PLAY_BUTTON_DP.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Symbols.Material.Rounded.Filled.PlayArrow,
                                contentDescription = "播放",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }
        if (items.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                items.forEachIndexed { index, _ ->
                    val selected = index == pagerState.currentPage
                    Box(
                        Modifier
                            .padding(horizontal = 2.dp)
                            .height(Contract.PHONE_CAROUSEL_DOT_DP.dp)
                            .width(if (selected) 20.dp else Contract.PHONE_CAROUSEL_DOT_DP.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHighest
                                },
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneToolRow(
    likedCount: Int?,
    onLiked: () -> Unit,
    onNotice: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.Favorite,
            label = "我喜欢",
            subtitle = likedCount?.let { "$it 首" } ?: "登录后同步",
            modifier = Modifier.weight(1f),
            onClick = onLiked,
        )
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.Radio,
            label = "私人 FM",
            subtitle = "无限播放",
            modifier = Modifier.weight(1f),
            onClick = { onNotice("私人 FM 批4施工中") },
        )
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.Leaderboard,
            label = "排行榜",
            subtitle = "飙升榜",
            modifier = Modifier.weight(1f),
            onClick = { onNotice("排行榜批4施工中") },
        )
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.History,
            label = "最近",
            subtitle = "继续上次",
            modifier = Modifier.weight(1f),
            onClick = { onNotice("最近播放批4施工中") },
        )
    }
}

@Composable
private fun PhoneToolTile(
    icon: ImageVector,
    label: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
            )
            .clickable { onClick() },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
    ) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(Contract.LIBRARY_TILE_ICON_DP.dp)
                    .clip(
                        RoundedCornerShape(
                            Contract.SHAPE_LARGE_DP.dp,
                        ),
                    )
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
