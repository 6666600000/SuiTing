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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.AccountController
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.HeroScrim
import com.suiting.car.ui.HomeLoadResult
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.homePartialFailureNotice
import com.suiting.car.ui.loadHomeContent
import com.suiting.car.ui.mergeHomeRefresh
import com.suiting.car.ui.recommendedPoolOf
import com.suiting.car.player.QueueSource
import com.suiting.car.ui.SongRow
import com.suiting.car.ui.directPlayPlaylist
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.Leaderboard
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Radio
import kotlinx.coroutines.launch

/**
 * 手机首页最小真实版（批1，定稿 01 屏）：问候+轮播 A 案
 * 316×240 露邻卡+工具行+推荐歌曲单列。数据走现有 ContentApi
 * （与车机 HomePage 共用 HomeLoader 四路：每日/推荐歌单/新歌/
 * 推荐卡，单组失败不拖垮首屏，批2 已抽共享）。
 * 推荐保持单列 = 偏差 D-P11（车机双列 6 首不照搬：手机双列
 * 每列约 176 歌名截断且丢 ⋮，自查 D1 评估，待用户终裁）。
 * 批4：工具行私人 FM/排行榜/最近进二级页，轮播点卡进
 * 每日推荐/歌单详情（播放键直达），推荐歌曲菜单艺人/专辑
 * 进详情，新歌速递节查看全部进新歌页；我喜欢点进详情。
 */
@Composable
internal fun PhoneHomePage(
    engine: PlayerEngine,
    account: AccountController,
    onNotice: (String) -> Unit,
) {
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }
    var data by remember { mutableStateOf(HomeLoadResult()) }
    var loading by remember { mutableStateOf(true) }
    // 批B 中2 换一批：推荐全池轮换窗口偏移（单列 6 首 D-P11
    // 含 6 首登记）；refreshing 指示+连点守卫，偏移在刷新完成
    // 后推进（同返同池也真换一批，旧 take(6) 确定性不变已删）
    var recommendOffset by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var pendingRotation by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val playerState by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current

    // 批5：登录/退出后首页重载（每日推荐等账号相关内容刷新）
    // 批B 首页部分失败：失败分区保留旧数据+明示，不静默变空；
    // 全失败有旧内容整表保留（mergeHomeRefresh 双端同口径）
    LaunchedEffect(refreshKey, account.isLoggedIn) {
        if (!data.hasContent) loading = true
        val loaded = loadHomeContent(engine.kgClientRef)
        val hadContent = data.hasContent
        data = mergeHomeRefresh(data, loaded)
        // 全空进错误态已明示，不再叠部分失败通知
        if (data.hasContent) {
            homePartialFailureNotice(
                loaded.failedSections,
                retainedOld = hadContent,
            )?.let { onNotice(it) }
        }
        if (pendingRotation) {
            pendingRotation = false
            val poolSize = recommendedPoolOf(
                data.cards,
                data.topSongs,
            ).size
            if (poolSize <= PHONE_RECOMMENDED_WINDOW) {
                onNotice("推荐歌曲就这些了")
            } else {
                recommendOffset = phoneNextRotationOffset(
                    recommendOffset,
                    PHONE_RECOMMENDED_WINDOW,
                    poolSize,
                )
            }
        }
        loading = false
        refreshing = false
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
                        phoneGreetingSubtitle(
                            playerState.current?.name,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                            openRoute(ContentRoute(RouteKind.Account))
                        },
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
                                .size(Contract.PHONE_TILE_ICON_DP.dp)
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
                // 批D 附录 P15：首页加载骨架屏（轮播+行占位，
                // surfaceContainer 色块，无假数据文案）
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(
                                Contract.PHONE_CAROUSEL_HEIGHT_DP.dp,
                            )
                            .clip(
                                RoundedCornerShape(
                                    Contract.SHAPE_EXTRA_LARGE_DP.dp,
                                ),
                            )
                            .background(
                                MaterialTheme.colorScheme
                                    .surfaceContainerHigh,
                            ),
                    )
                    repeat(3) {
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(
                                        Contract.PHONE_MINI_COVER_DP.dp,
                                    )
                                    .clip(
                                        RoundedCornerShape(
                                            Contract.SHAPE_MEDIUM_DP.dp,
                                        ),
                                    )
                                    .background(
                                        MaterialTheme.colorScheme
                                            .surfaceContainerHigh,
                                    ),
                            )
                            Column(
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.6f)
                                        .height(16.dp)
                                        .clip(CircleShape)
                                        .background(
                                            MaterialTheme.colorScheme
                                                .surfaceContainerHigh,
                                        ),
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.4f)
                                        .height(12.dp)
                                        .clip(CircleShape)
                                        .background(
                                            MaterialTheme.colorScheme
                                                .surfaceContainer,
                                        ),
                                )
                            }
                        }
                    }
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
                        onOpenDaily = {
                            openRoute(
                                ContentRoute(
                                    kind = RouteKind.Daily,
                                    title = data.daily?.title
                                        ?: "每日推荐",
                                    subtitle = data.daily?.subtitle,
                                    coverUrl = data.daily?.coverUrl,
                                ),
                            )
                        },
                        onOpenPlaylist = { playlist ->
                            openRoute(playlistRoute(playlist))
                        },
                        onPlayDaily = {
                            val songs = data.daily?.songs.orEmpty()
                            if (songs.isEmpty()) {
                                onNotice("每日推荐暂无可播放歌曲")
                            } else {
                                engine.playQueue(
                                    songs, 0,
                                    source = QueueSource(
                                        "播放自歌单",
                                        data.daily?.title
                                            ?: "每日推荐",
                                    ),
                                )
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
                                openLogin()
                            } else if (liked == null) {
                                onNotice("我喜欢歌单同步中，稍后再试")
                            } else {
                                openRoute(playlistRoute(liked))
                            }
                        },
                        onOpenRoute = openRoute,
                    )
                }
                val recommendedSongs = phoneRotatedWindow(
                    recommendedPoolOf(data.cards, data.topSongs),
                    recommendOffset,
                    PHONE_RECOMMENDED_WINDOW,
                )
                if (recommendedSongs.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "推荐歌曲",
                                style = MaterialTheme.typography
                                    .titleMedium.copy(
                                        fontSize = Contract
                                            .PHONE_SECTION_TITLE_SP.sp,
                                    ),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    // 连点守卫：刷新中忽略，
                                    // 不取消在途请求重发
                                    if (!loading && !refreshing) {
                                        refreshing = true
                                        pendingRotation = true
                                        refreshKey++
                                    }
                                },
                                enabled = !refreshing,
                            ) {
                                if (refreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("换一批")
                            }
                            val firstCard = data.cards.firstOrNull()
                            if (firstCard != null) {
                                IconButton(
                                    onClick = {
                                        openRoute(
                                            ContentRoute(
                                                kind = RouteKind.Card,
                                                id = firstCard.cardId
                                                    .toString(),
                                                title = firstCard.title,
                                                coverUrl =
                                                    firstCard.coverUrl,
                                                subtitle =
                                                    firstCard.description
                                                        ?: firstCard
                                                            .songSummary,
                                            ),
                                        )
                                    },
                                    modifier = Modifier.size(
                                        Contract.TOUCH_TARGET_MIN_DP.dp,
                                    ),
                                ) {
                                    Icon(
                                        Symbols.Material.Rounded.Filled
                                            .ChevronRight,
                                        contentDescription =
                                            "查看推荐歌曲卡",
                                        modifier = Modifier.size(
                                            Contract.ICON_SIZE_DP.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    // D-P11 单列 6 首（车机双列不照搬，待终裁）
                    item {
                        Column(
                            verticalArrangement = Arrangement
                                .spacedBy(2.dp),
                        ) {
                            recommendedSongs.forEachIndexed { index, song ->
                                SongRow(
                                    phoneCompact = true,
                                    song = song,
                                    isCurrent = song.hash.isNotEmpty() &&
                                        song.hash ==
                                        playerState.current?.hash,
                                    isPlaying = playerState.isPlaying,
                                    groupIndex = index,
                                    groupCount = recommendedSongs.size,
                                    onClick = {
                                        engine.playQueue(
                                            recommendedSongs,
                                            index,
                                            source = QueueSource(
                                                "播放自",
                                                "推荐歌曲",
                                            ),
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
                                    onOpenArtist = songArtistRoute(song)
                                        ?.let { route ->
                                            { openRoute(route) }
                                        },
                                    onOpenAlbum = songAlbumRoute(song)
                                        ?.let { route ->
                                            { openRoute(route) }
                                        },
                                )
                            }
                        }
                    }
                }
                if (data.topSongs.isNotEmpty()) {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "新歌速递",
                                style = MaterialTheme.typography
                                    .titleMedium.copy(
                                        fontSize = Contract
                                            .PHONE_SECTION_TITLE_SP.sp,
                                    ),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    openRoute(
                                        ContentRoute(
                                            kind = RouteKind.NewSongs,
                                            title = "新歌速递",
                                        ),
                                    )
                                },
                            ) {
                                Text("查看全部")
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(
                                        Contract.PHONE_TOOL_ICON_DP.dp,
                                    ),
                                )
                            }
                        }
                    }
                    item {
                        // 批D 低1：新歌速递横向 mini-card 横滑
                        LazyRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(
                                data.topSongs.take(8),
                                key = { index, song ->
                                    song.hash.ifEmpty {
                                        "new-$index"
                                    } + "-" + index
                                },
                            ) { index, song ->
                                val isCurrent =
                                    song.hash.isNotEmpty() &&
                                        song.hash ==
                                        playerState.current?.hash
                                Surface(
                                    modifier = Modifier
                                        .width(
                                            Contract
                                                .PHONE_NEW_SONG_CARD_WIDTH_DP
                                                .dp,
                                        )
                                        .clip(
                                            RoundedCornerShape(
                                                Contract
                                                    .SHAPE_LARGE_INCREASED_DP
                                                    .dp,
                                            ),
                                        )
                                        .clickable {
                                            engine.playQueue(
                                                data.topSongs, index,
                                                source = QueueSource(
                                                    "播放自",
                                                    "新歌速递",
                                                ),
                                            )
                                            onNotice(
                                                "正在加载" +
                                                    "「${song.name}」",
                                            )
                                        },
                                    shape = RoundedCornerShape(
                                        Contract
                                            .SHAPE_LARGE_INCREASED_DP.dp,
                                    ),
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme
                                            .secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme
                                            .surfaceContainerLow
                                    },
                                ) {
                                    Row(
                                        Modifier.padding(12.dp),
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                    ) {
                                        CoverImage(
                                            url = song.image
                                                .takeIf {
                                                    it.isNotEmpty()
                                                },
                                            contentDescription =
                                                song.name,
                                            modifier = Modifier
                                                .size(
                                                    Contract
                                                        .PHONE_COLLECTED_COVER_DP
                                                        .dp,
                                                )
                                                .clip(
                                                    RoundedCornerShape(
                                                        Contract
                                                            .SHAPE_MEDIUM_DP
                                                            .dp,
                                                    ),
                                                ),
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                song.name,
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
                                            Text(
                                                song.singer,
                                                style = MaterialTheme
                                                    .typography
                                                    .bodyMedium.copy(
                                                        fontSize =
                                                            Contract
                                                                .PHONE_SONG_ROW_SUBTITLE_SP
                                                                .sp,
                                                    ),
                                                color = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis,
                                            )
                                        }
                                        Icon(
                                            Symbols.Material.Rounded
                                                .Filled.PlayArrow,
                                            contentDescription =
                                                "播放${song.name}",
                                            tint = MaterialTheme
                                                .colorScheme.primary,
                                            modifier = Modifier.size(
                                                Contract.ICON_SIZE_DP.dp,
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
}

/** 推荐单列窗口大小（D-P11 单列含 6 首登记，批B 低11）。 */
internal const val PHONE_RECOMMENDED_WINDOW = 6

/**
 * 换一批轮换窗口（批B 中2，纯函数单测）：从全池偏移处取
 * size 首、尾部绕回头部；池不大于窗口时整池返回（无可换）；
 * 偏移越界按池长取模归一（刷新后池变小不越界）。
 */
internal fun <T> phoneRotatedWindow(
    pool: List<T>,
    offset: Int,
    size: Int,
): List<T> {
    if (pool.isEmpty() || size <= 0) return emptyList()
    if (pool.size <= size) return pool
    val start = ((offset % pool.size) + pool.size) % pool.size
    return List(size) { pool[(start + it) % pool.size] }
}

/**
 * 下一轮换偏移（纯函数单测）：推进一个窗口、池尾绕回；
 * 池不大于窗口时恒 0（换一批无新内容，页面明示就这些了）。
 */
internal fun phoneNextRotationOffset(
    offset: Int,
    windowSize: Int,
    poolSize: Int,
): Int = if (poolSize <= windowSize) {
    0
} else {
    (offset + windowSize) % poolSize
}

/**
 * 轮播几何（批D H1，纯函数单测）：入参为已扣页面边距的
 * 内容宽；主卡=min(316, 内容宽-露邻40-页间距12)。
 * 400 设计宽内容368→316，露邻=368-316-12=40。
 */
internal fun phoneCarouselCardWidthDp(
    contentWidthDp: Float,
): Float = minOf(
    Contract.PHONE_CAROUSEL_WIDTH_DP.toFloat(),
    contentWidthDp - Contract.PHONE_CAROUSEL_PEEK_DP - 12f,
).coerceAtLeast(0f)

/** 邻卡露出量（纯函数单测）：内容宽-主卡-页间距12。 */
internal fun phoneCarouselPeekDp(contentWidthDp: Float): Float =
    contentWidthDp - phoneCarouselCardWidthDp(contentWidthDp) - 12f

/** 问候副题真口径（批D 附录）：有当前曲报上次听到，无则通用。 */
internal fun phoneGreetingSubtitle(currentSongName: String?): String =
    if (currentSongName.isNullOrEmpty()) {
        "今天想听点什么"
    } else {
        "上次听到《$currentSongName》· 继续播放"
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
    data: HomeLoadResult,
    onOpenDaily: () -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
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
            // 批D H1：父级已扣页面边距16×2，此处只扣露邻40
            // +页间距12，不再双扣边距（400宽→316/露邻40）
            val cardWidth = phoneCarouselCardWidthDp(
                maxWidth.value,
            ).dp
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
                                onOpenDaily()
                            } else {
                                onOpenPlaylist(playlist)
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
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.scrim
                            .copy(alpha = 0.35f),
                        contentColor = Color.White,
                    ) {
                        Text(
                            item.label,
                            style = MaterialTheme.typography
                                .labelMedium
                                .copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(
                                horizontal = 10.dp,
                                vertical = 4.dp,
                            ),
                        )
                    }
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
                            .size(Contract.PHONE_CAROUSEL_PLAY_BUTTON_DP.dp)
                            .clip(CircleShape)
                            .clickable {
                                val playlist = item.playlist
                                if (playlist == null) {
                                    onPlayDaily()
                                } else {
                                    onPlayPlaylist(playlist)
                                }
                            },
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
    onOpenRoute: (ContentRoute) -> Unit,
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
            onClick = {
                onOpenRoute(
                    ContentRoute(
                        kind = RouteKind.PersonalFm,
                        title = "私人 FM",
                    ),
                )
            },
        )
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.Leaderboard,
            label = "排行榜",
            subtitle = "飙升榜",
            modifier = Modifier.weight(1f),
            onClick = {
                onOpenRoute(
                    ContentRoute(
                        kind = RouteKind.RankList,
                        title = "排行榜",
                    ),
                )
            },
        )
        PhoneToolTile(
            icon = Symbols.Material.Rounded.Filled.History,
            label = "最近",
            subtitle = "继续上次",
            modifier = Modifier.weight(1f),
            onClick = {
                onOpenRoute(ContentRoute(RouteKind.Recent))
            },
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
                RoundedCornerShape(
                    Contract.SHAPE_LARGE_INCREASED_DP.dp,
                ),
            )
            .clickable { onClick() },
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(
            Contract.SHAPE_LARGE_INCREASED_DP.dp,
        ),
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
