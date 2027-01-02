@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批4 资料库。规格：v14 资料库屏（账号卡+VIP、预览磁贴 112、磁贴图标盒 48、
// 圆角 largeIncreased）、云盘屏（容量副标题、定位/多选）、收藏列表屏
// （网格、新建 tonal）、游客模式屏（无登录门、账号功能引导登录）。
// 数据：LibraryApi 账号歌单分组（我喜欢/自建/收藏歌单/收藏专辑）、云盘、
// 关注歌手；最近播放本机记录（LibraryStore）。
package com.suiting.car.ui

import com.suiting.car.data.networkHintText

import com.suiting.car.data.loadFailureText

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Sync
import io.github.hlcaptain.symbols.material.rounded.vectors.RestartAlt
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import io.github.hlcaptain.symbols.material.rounded.vectors.Logout
import io.github.hlcaptain.symbols.material.rounded.vectors.Cloud
import io.github.hlcaptain.symbols.material.rounded.vectors.Delete
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.LibraryMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.PersonSearch
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.suiting.car.data.LibraryStore
import com.suiting.car.kugou.CloudDriveResult
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.LibraryApi
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.launch

@Composable
fun LibraryPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onOpenLogin: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    val scope = rememberCoroutineScope()
    var recentCount by remember { mutableIntStateOf(store.recentCount()) }

    LaunchedEffect(account?.isLoggedIn) {
        recentCount = store.recentCount()
        if (account != null && account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    // 我喜欢磁贴预览封面取曲目封面：歌单本身 coverUrl 常为空，
    // 只用它磁贴只剩 +N（2027-01-02 实机）。进资料库确保曲目
    // 缓存加载（已有缓存 ensure 直接返回，不重复请求）。
    LaunchedEffect(account?.isLoggedIn, account?.likedPlaylist?.id) {
        if (account != null && account.isLoggedIn &&
            account.likedPlaylist != null
        ) {
            account.ensureLikedSongs()
        }
    }

    fun guestGate(feature: String) {
        // 游客磁贴直达登录（自查 C 段，不只弹提示）
        onNotice("${feature}需登录后同步")
        onOpenLogin()
    }
    val isGuest = account == null || !account.isLoggedIn
    var guestPlaylists by remember {
        mutableStateOf<List<com.suiting.car.kugou.PlaylistSummary>>(emptyList())
    }
    var guestLoading by remember { mutableStateOf(false) }
    LaunchedEffect(isGuest) {
        if (isGuest && guestPlaylists.isEmpty()) {
            guestLoading = true
            val r = runCatching {
                com.suiting.car.kugou.api.ContentApi
                    .recommendedPlaylists(engine.kgClientRef)
            }.getOrNull()
            if (r is com.suiting.car.kugou.api.KgApiResult.Success) {
                guestPlaylists = r.value
            }
            guestLoading = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        // N9：资料库无 pane-head，首元素即 acct（合同资料库/
        // 游客屏）；同步钮移账号管理页「立即同步」
        // 账号卡共享件（M11：acct c-low/28/ava64/vip tertiary tonal短徽章/btn-out48）
        AccountCard(
            name = account?.displayName ?: "游客模式",
            subtitle = when {
                account == null || !account.isLoggedIn ->
                    "推荐与歌单可直接听，收藏/云盘需登录"
                account.loading -> "正在同步歌单与收藏…"
                account.syncState == SyncState.Ok -> "歌单与收藏已同步"
                account.syncState == SyncState.Partial ->
                    "部分同步失败（${account.syncFailedParts.joinToString("、")}）"
                account.syncState == SyncState.Failed ->
                    account.error ?: loadFailureText("同步")
                else -> "尚未同步，进入资料库时同步"
            } + (account?.vip?.expiryDate?.let { " · VIP至$it" } ?: ""),
            avatarUrl = account?.avatarUrl,
            vipLabel = if (account != null && account.isLoggedIn) {
                account.vip?.badgeLabel ?: if (account.loading) "VIP 状态同步中" else "VIP 状态未同步"
            } else {
                null
            },
            actionLabel = if (account != null && account.isLoggedIn) {
                "账号管理"
            } else {
                "扫码登录"
            },
            actionPrimary = account == null || !account.isLoggedIn,
            onAction = {
                if (account != null && account.isLoggedIn) {
                    openRoute(ContentRoute(RouteKind.Account))
                } else {
                    onOpenLogin()
                }
            },
        )

        // ptile 磁贴 2 列×2（批2 H3）：我喜欢/收藏歌单/收藏专辑/最近播放
        val groups = account?.groups
        val liked = groups?.liked
        val likedCovers = account?.likedSongs.orEmpty()
            .map { it.image }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(3)
            .ifEmpty { listOfNotNull(liked?.coverUrl) }
        val createdCount = groups?.created?.size ?: 0
        val collectedCount = groups?.collectedPlaylists?.size ?: 0
        val albumCount = groups?.collectedAlbums?.size ?: 0
        val tiles: List<TileSpec> = listOf(
            TileSpec(
                title = "我喜欢",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    liked?.songCount != null -> "${liked.songCount} 首"
                    else -> "收藏的歌曲"
                },
                icon = Symbols.Material.Rounded.Filled.Favorite,
                shape = QuickShape.C,
                previewCovers = likedCovers,
                previewExtra = liked?.songCount?.let {
                    (it - likedCovers.size).coerceAtLeast(0)
                },
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("我喜欢")
                    } else if (liked != null) {
                        openRoute(
                            ContentRoute(
                                kind = RouteKind.Playlist,
                                id = liked.id,
                                title = liked.title,
                                coverUrl = liked.coverUrl,
                            ),
                        )
                    } else {
                        onNotice("未找到「我喜欢」歌单，在账号管理点立即同步重试")
                    }
                },
            ),
            TileSpec(
                title = "收藏歌单",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    else -> "${createdCount + collectedCount} 个"
                },
                icon = Symbols.Material.Rounded.Filled.QueueMusic,
                shape = QuickShape.A,
                previewCovers = (groups?.created.orEmpty() +
                    groups?.collectedPlaylists.orEmpty())
                    .mapNotNull { it.coverUrl }.take(3),
                previewExtra = (createdCount + collectedCount - 3)
                    .coerceAtLeast(0).toLong().takeIf { it > 0 },
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("收藏歌单")
                    } else {
                        openRoute(ContentRoute(RouteKind.CollectedPlaylists))
                    }
                },
            ),
            TileSpec(
                title = "收藏专辑",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    else -> "$albumCount 张"
                },
                icon = Symbols.Material.Rounded.Filled.LibraryMusic,
                shape = QuickShape.B,
                previewCovers = groups?.collectedAlbums.orEmpty()
                    .mapNotNull { it.coverUrl }.take(3),
                previewExtra = (albumCount - 3).coerceAtLeast(0)
                    .toLong().takeIf { it > 0 },
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("收藏专辑")
                    } else {
                        openRoute(ContentRoute(RouteKind.CollectedAlbums))
                    }
                },
            ),
            TileSpec(
                title = "最近播放",
                subtitle = if (recentCount > 0) {
                    "$recentCount 首 · 本机记录"
                } else {
                    "本机记录"
                },
                icon = Symbols.Material.Rounded.Filled.History,
                shape = QuickShape.D,
                previewCovers = store.recentPlayed(3).map { it.image }
                    .filter { it.isNotEmpty() },
                previewExtra = null,
                previewMoreLabel = if (recentCount > 0) "全部" else null,
                onClick = { openRoute(ContentRoute(RouteKind.Recent)) },
            ),
        )
        if (isGuest) {
            // M12 游客构图（v15 游客屏）：acct + quick 2列
            // （我喜欢/云盘）+ 游客也能听 3列140，不挂
            // 登录态 ptile 磁贴组
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickEntryCard(
                    title = "我喜欢",
                    subtitle = "登录后同步",
                    icon = Symbols.Material.Rounded.Filled.Favorite,
                    shape = QuickShape.C,
                    onClick = { guestGate("我喜欢") },
                    modifier = Modifier.weight(1f),
                )
                QuickEntryCard(
                    title = "云盘",
                    subtitle = "登录后可用",
                    icon = Symbols.Material.Rounded.Filled.Cloud,
                    shape = QuickShape.B,
                    onClick = { guestGate("云盘") },
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
        tiles.chunked(2).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { tile ->
                    LibraryTile(tile, Modifier.weight(1f))
                }
                repeat(2 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // 云盘/关注歌手降 quick 2 列（批2 H3，QuickEntryCard 共享件）
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickEntryCard(
                title = "云盘",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后可用"
                    account.cloudCount != null ->
                        "${account.cloudCount} 首 · " +
                            formatBytes(account.cloudInfo?.usedBytes)
                    else -> "云端歌曲"
                },
                icon = Symbols.Material.Rounded.Filled.Cloud,
                shape = QuickShape.B,
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("云盘")
                    } else {
                        openRoute(ContentRoute(RouteKind.Cloud))
                    }
                },
                modifier = Modifier.weight(1f),
            )
            QuickEntryCard(
                title = "关注歌手",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    else -> "${account.follows.size} 位"
                },
                icon = Symbols.Material.Rounded.Filled.PersonSearch,
                shape = QuickShape.A,
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("关注歌手")
                    } else {
                        openRoute(ContentRoute(RouteKind.Follows))
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
        }
        // 游客整屏（v15 游客屏）：游客也能听推荐歌单真数据
        if (isGuest) {
            SectionTitle("游客也能听", showActionIcon = false)
            // 四态残留补（批4包D）：游客推荐加载/空/内容淡入淡出
            AnimatedStateContent(
                state = fourStateKey(
                    loading = guestLoading,
                    error = false,
                    empty = guestPlaylists.isEmpty(),
                ),
            ) { guestState ->
            when (guestState) {
                "loading" -> LoadingState("正在准备推荐歌单…")
                "empty" ->
                    EmptyState("暂无推荐歌单", subtitle = networkHintText())
                else -> Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    guestPlaylists.take(9).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { playlist ->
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
                                    .RADIO_GUEST_COVER_HEIGHT_DP,
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    }
                }
            }
            }
        }
    }
}

private data class TileSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val shape: QuickShape,
    val previewCovers: List<String>,
    val previewExtra: Long?,
    val previewMoreLabel: String? = null,
    val onClick: () -> Unit,
)

/**
 * ptile 磁贴（v15 .ptile，批2 H3）：高140=16+44+12+52+16、圆角20、
 * ic44 四形状四色 + 标题16/700 副13 同行（ph），prev 3×52 圆角8
 * gap8 + more52 surfaceContainerHigh（+N/全部）。
 */
@Composable
private fun LibraryTile(tile: TileSpec, modifier: Modifier = Modifier) {
    val (iconShape, container, onContainer) = quickShapeStyle(tile.shape)
    Surface(
        modifier = modifier
            .heightIn(min = Contract.LIBRARY_TILE_MIN_HEIGHT_DP.dp)
            .pressClickable { tile.onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(Contract.LIBRARY_TILE_ICON_DP.dp)
                        .clip(iconShape)
                        .background(container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tile.icon,
                        contentDescription = null,
                        tint = onContainer,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tile.title,
                        style = MaterialTheme.typography.titleMedium
                            .copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        tile.subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = Contract
                                .LIBRARY_TILE_SUBTITLE_FONT_SP.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tile.previewCovers.take(3).forEach { cover ->
                    CoverImage(
                        url = cover,
                        contentDescription = null,
                        modifier = Modifier
                            .size(Contract.LIBRARY_TILE_PREVIEW_DP.dp)
                            .clip(
                                RoundedCornerShape(
                                    Contract.SHAPE_SMALL_DP.dp,
                                ),
                            ),
                    )
                }
                val moreLabel = tile.previewMoreLabel
                    ?: tile.previewExtra?.takeIf { it > 0 }?.let { "+$it" }
                if (moreLabel != null) {
                    Surface(
                        modifier = Modifier.size(
                            Contract.LIBRARY_TILE_PREVIEW_DP.dp,
                        ),
                        shape = RoundedCornerShape(
                            Contract.SHAPE_SMALL_DP.dp,
                        ),
                        color = MaterialTheme.colorScheme
                            .surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                moreLabel,
                                style = MaterialTheme.typography.labelMedium
                                    .copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 二级页

@Composable
fun LibraryRoutePage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    when (route.kind) {
        RouteKind.CollectedPlaylists ->
            CollectedPlaylistsPage(engine, onNotice, onBack, openRoute)
        RouteKind.CollectedAlbums ->
            CollectedAlbumsPage(onNotice, onBack, openRoute)
        RouteKind.Cloud -> CloudPage(engine, onNotice, onBack, openRoute)
        RouteKind.Recent -> RecentPage(engine, onNotice, onBack, openRoute)
        RouteKind.Follows -> FollowsPage(onNotice, onBack, openRoute)
        RouteKind.Account -> AccountPage(engine, onNotice, onBack, openRoute)
        else -> EmptyState("未知页面")
    }
}

@Composable
private fun CollectedPlaylistsPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }

    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    val created = account?.groups?.created.orEmpty()
    val collected = account?.groups?.collectedPlaylists.orEmpty()

    Column(
        Modifier.fillMaxSize().panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SecondaryHeader(
                    title = "收藏歌单",
                    onBack = onBack,
                )
            }
            TonalLargeButton(
                label = "新建歌单",
                icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
                onClick = { creating = true },
            )
        }
        AnimatedStateContent(
            state = when {
                account == null || !account.isLoggedIn -> "guest"
                account.loading && created.isEmpty() &&
                    collected.isEmpty() -> "loading"
                account.error != null && created.isEmpty() &&
                    collected.isEmpty() -> "error"
                created.isEmpty() && collected.isEmpty() &&
                    !account.prefs.syncPlaylists -> "syncOff"
                created.isEmpty() && collected.isEmpty() -> "empty"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { current ->
        when (current) {
            "guest" ->
                EmptyState("登录后同步收藏歌单", modifier = Modifier.fillMaxSize(), icon = Symbols.Material.Rounded.Filled.Favorite)
            "loading" ->
                LoadingState("正在同步歌单…", Modifier.fillMaxSize())
            "error" ->
                ErrorState(account?.error ?: "同步失败", Modifier.fillMaxSize()) {
                    scope.launch { account?.refreshAll(manual = true) }
                }
            "syncOff" ->
                EmptyState(
                    "自动同步已关闭",
                    "开启「同步歌单与收藏」或在账号管理点立即同步",
                    Modifier.fillMaxSize(),
                )
            "empty" ->
                EmptyState("暂无歌单，点右上新建", modifier = Modifier.fillMaxSize(), icon = Symbols.Material.Rounded.Filled.QueueMusic)
            else -> {
                // 单网格合并自建+收藏（批2 H9）：3 列封面150，
                // 副标题区分自建/已收藏，删 secrow 两段。
                val merged = created.map { it to true } +
                    collected.map { it to false }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(
                        Contract.PANE_GAP_DP.dp,
                    ),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    items(
                        merged.chunked(3),
                        key = { row ->
                            row.joinToString("-") { (playlist, created) ->
                                playlist.id.ifEmpty { playlist.title } +
                                    if (created) "-c" else "-s"
                            }
                        },
                    ) { rowPlaylists ->
                        Row(
                            modifier = animatedItemModifier(),
                            horizontalArrangement =
                                Arrangement.spacedBy(16.dp),
                        ) {
                            rowPlaylists.forEach { (playlist, isCreated) ->
                                PlaylistCard(
                                    playlist = playlist,
                                    onOpen = {
                                        openRoute(
                                            ContentRoute(
                                                kind = RouteKind.Playlist,
                                                id = playlist.id,
                                                title = playlist.title,
                                                coverUrl = playlist.coverUrl,
                                                subtitle = playlist.subtitle,
                                            ),
                                        )
                                    },
                                    onDirectPlay = {
                                        scope.launch {
                                            directPlayPlaylist(
                                                engine, playlist, false,
                                                onNotice,
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    coverHeightDp = Contract
                                        .COLLECTED_COVER_HEIGHT_DP,
                                    subtitleOverride = listOfNotNull(
                                        playlist.songCount
                                            ?.takeIf { it > 0 }
                                            ?.let { "${it}首" },
                                        if (isCreated) "自建" else "已收藏",
                                    ).joinToString(" · "),
                                    deleteLabel = if (
                                        playlist.canDeleteOrUncollect
                                    ) {
                                        if (playlist.isCreatedPlaylist) {
                                            "删除"
                                        } else {
                                            "取消收藏"
                                        }
                                    } else {
                                        null
                                    },
                                    onDelete = if (
                                        playlist.canDeleteOrUncollect
                                    ) {
                                        { deleting = playlist }
                                    } else {
                                        null
                                    },
                                )
                            }
                            repeat(3 - rowPlaylists.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        }
    }
    if (creating) {
        CreatePlaylistDialog(
            onDismiss = { creating = false },
            onCreate = { name ->
                creating = false
                scope.launch {
                    onNotice(account?.createPlaylist(name) ?: "登录后才能新建歌单")
                }
            },
        )
    }
    deleting?.let { playlist ->
        ConfirmDialog(
            icon = Symbols.Material.Rounded.Filled.Delete,
            title = if (playlist.isCreatedPlaylist) "删除歌单？" else "取消收藏？",
            text = "「${playlist.title}」将从账号中移除。",
            confirmLabel = if (playlist.isCreatedPlaylist) "删除" else "取消收藏",
            onConfirm = {
                deleting = null
                scope.launch {
                    onNotice(account?.deletePlaylist(playlist) ?: "登录后才能管理歌单")
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun CollectedAlbumsPage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }
    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    val albums = account?.groups?.collectedAlbums.orEmpty()
    Column(
        Modifier.fillMaxSize().panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        SecondaryHeader(
            title = "收藏专辑",
            onBack = onBack,
        )
        AnimatedStateContent(
            state = when {
                account == null || !account.isLoggedIn -> "guest"
                account.loading && albums.isEmpty() -> "loading"
                account.error != null && albums.isEmpty() -> "error"
                albums.isEmpty() &&
                    !account.prefs.syncPlaylists -> "syncOff"
                albums.isEmpty() -> "empty"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { current ->
        when (current) {
            "guest" ->
                EmptyState("登录后同步收藏专辑", modifier = Modifier.fillMaxSize())
            "loading" ->
                LoadingState("正在同步…", Modifier.fillMaxSize())
            "error" ->
                ErrorState(account?.error ?: "同步失败", Modifier.fillMaxSize()) {
                    scope.launch { account?.refreshAll(manual = true) }
                }
            "syncOff" -> EmptyState(
                "自动同步已关闭",
                "开启「同步歌单与收藏」或在账号管理点立即同步",
                Modifier.fillMaxSize(),
            )
            "empty" ->
                EmptyState("暂无收藏专辑", modifier = Modifier.fillMaxSize())
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(albums, key = { it.id }) { album ->
                    PlaylistCard(
                        modifier = animatedGridItemModifier(),
                        playlist = album,
                        onOpen = {
                            val albumId = album.albumId
                            if (albumId.isNullOrEmpty()) {
                                onNotice("该专辑缺少 id，无法打开")
                            } else {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Album,
                                        id = albumId,
                                        title = album.title,
                                        coverUrl = album.coverUrl,
                                        subtitle = album.creatorName,
                                    ),
                                )
                            }
                        },
                        onDirectPlay = {
                            val albumId = album.albumId
                            if (albumId.isNullOrEmpty()) {
                                onNotice("该专辑缺少 id，无法播放")
                            } else {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Album,
                                        id = albumId,
                                        title = album.title,
                                        coverUrl = album.coverUrl,
                                        subtitle = album.creatorName,
                                    ),
                                )
                            }
                        },
                        coverHeightDp = Contract.COLLECTED_COVER_HEIGHT_DP,
                        subtitleOverride = listOfNotNull(
                            album.songCount?.takeIf { it > 0 }
                                ?.let { "${it}首" },
                            "已收藏",
                        ).joinToString(" · "),
                        deleteLabel = "取消收藏",
                        onDelete = { deleting = album },
                    )
                }
            }
        }
        }
    }
    deleting?.let { album ->
        ConfirmDialog(
            icon = Symbols.Material.Rounded.Filled.Delete,
            title = "取消收藏？",
            text = "专辑「${album.title}」将从收藏中移除。",
            confirmLabel = "取消收藏",
            onConfirm = {
                deleting = null
                scope.launch {
                    onNotice(account?.deletePlaylist(album) ?: "登录后才能管理收藏")
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun CloudPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    var result by remember { mutableStateOf<CloudDriveResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        if (account == null || !account.isLoggedIn) {
            error = "登录后可用云盘"
            loading = false
            return@LaunchedEffect
        }
        when (val r = runCatching {
            LibraryApi.userCloudAll(engine.kgClientRef)
        }.getOrNull()) {
            is KgApiResult.Success -> result = r.value
            is KgApiResult.Failure ->
                error = "云盘加载失败 错误码 ${r.errorCode ?: r.status}"
            null -> error = loadFailureText("云盘加载")
        }
        loading = false
    }

    val songs = result?.songs.orEmpty().map { it.song }
    val info = result?.info
    SongListScaffold(
        title = "云盘",
        subtitle = when {
            info?.totalCount != null ->
                "共 ${info.totalCount} 首 · 已用 ${formatBytes(info.usedBytes)}" +
                    (info.maxBytes?.let { " / ${formatBytes(it)}" } ?: "")
            songs.isNotEmpty() -> "共 ${songs.size} 首"
            else -> "云端歌曲"
        },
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
        heroKicker = "云盘",
        showFilter = true,
        headerMode = SongListHeaderMode.PaneHead,
        filterPlaceholder = "搜索",
    )
}

@Composable
private fun RecentPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { songs = store.recentPlayed(100) }

    Box(Modifier.fillMaxSize()) {
        SongListScaffold(
            title = "最近播放",
            subtitle = "本机记录 · ${songs.size} 首",
            coverUrl = songs.firstOrNull()?.image?.takeIf { it.isNotEmpty() },
            kind = SongListKind.OrderedOnly,
            songs = songs,
            loading = false,
            error = null,
            onRetry = { songs = store.recentPlayed(100) },
            onBack = onBack,
            engine = engine,
            onNotice = onNotice,
            openRoute = openRoute,
            heroKicker = "最近播放",
            extraActionLabel = if (songs.isNotEmpty()) "清空" else null,
            onExtraAction = if (songs.isNotEmpty()) {
                { clearing = true }
            } else {
                null
            },
        )
    }
    if (clearing) {
        ConfirmDialog(
            icon = Symbols.Material.Rounded.Filled.RestartAlt,
            title = "清空最近播放？",
            text = "本机播放记录将被清空，不影响账号收藏。",
            confirmLabel = "清空",
            onConfirm = {
                clearing = false
                store.clearRecent()
                songs = emptyList()
                onNotice("最近播放已清空")
            },
            onDismiss = { clearing = false },
        )
    }
}

@Composable
private fun FollowsPage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn && account.follows.isEmpty()) {
            account.refreshAll()
        }
    }
    val follows = account?.follows.orEmpty()
    Column(
        Modifier.fillMaxSize().panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        SecondaryHeader(
            title = "关注歌手",
            onBack = onBack,
        )
        AnimatedStateContent(
            state = when {
                account == null || !account.isLoggedIn -> "guest"
                account.loading && follows.isEmpty() -> "loading"
                // 批B 中8：关注路失败呈错误可重试，不假空
                (account.followsError != null ||
                    account.error != null) && follows.isEmpty() -> "error"
                follows.isEmpty() &&
                    !account.prefs.syncPlaylists -> "syncOff"
                follows.isEmpty() -> "empty"
                else -> "content"
            },
            modifier = Modifier.weight(1f),
        ) { current ->
        when (current) {
            "guest" ->
                EmptyState("登录后同步关注歌手", modifier = Modifier.fillMaxSize(), icon = Symbols.Material.Rounded.Filled.Person)
            "loading" ->
                LoadingState("正在同步…", Modifier.fillMaxSize())
            "error" ->
                ErrorState(
                    account?.followsError ?: account?.error ?: "同步失败",
                    Modifier.fillMaxSize(),
                ) {
                    scope.launch { account?.refreshAll(manual = true) }
                }
            "syncOff" -> EmptyState(
                "自动同步已关闭",
                "开启「同步歌单与收藏」或在账号管理点立即同步",
                Modifier.fillMaxSize(),
            )
            "empty" ->
                EmptyState("暂无关注歌手", modifier = Modifier.fillMaxSize(), icon = Symbols.Material.Rounded.Filled.Person)
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(follows, key = { it.id.ifEmpty { it.name } }) { artist ->
                    Surface(
                        modifier = animatedGridItemModifier()
                            .pressClickable {
                            if (artist.id.isEmpty()) {
                                onNotice("该歌手缺少 id，无法打开")
                            } else {
                                openRoute(
                                    ContentRoute(
                                        kind = RouteKind.Artist,
                                        id = artist.id,
                                        title = artist.name,
                                        coverUrl = artist.avatarUrl,
                                    ),
                                )
                            }
                        },
                        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CoverImage(
                                url = artist.avatarUrl,
                                contentDescription = artist.name,
                                modifier = Modifier.size(96.dp).clip(CircleShape),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                artist.name,
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AccountPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    val account = LocalAccount.current
    val onOpenLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()
    var loggingOut by rememberSaveable { mutableStateOf(false) }
    var syncEnabled by remember {
        mutableStateOf(account?.prefs?.syncPlaylists ?: true)
    }

    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn) account.refreshAll()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        SecondaryHeader(title = "账号管理", onBack = onBack)
        // acct + 独立 set-card 两段构图（M11，旧合并单卡已删）
        AccountCard(
            name = account?.displayName ?: "游客模式",
            subtitle = (if (account != null && account.isLoggedIn) {
                "酷狗账号已登录"
            } else {
                "游客模式，推荐与歌单可直接听"
            }) + (account?.vip?.expiryDate?.let { " · VIP至$it" } ?: ""),
            avatarUrl = account?.avatarUrl,
            vipLabel = if (account != null && account.isLoggedIn) {
                account.vip?.badgeLabel ?: if (account.loading) "VIP 状态同步中" else "VIP 状态未同步"
            } else {
                null
            },
        )
        SettingsCard {
            if (account != null && account.isLoggedIn) {
                SettingsSwitchRow(
                    icon = Symbols.Material.Rounded.Filled.Sync,
                    title = "同步歌单与收藏",
                    subtitle = if (!syncEnabled) {
                        "已关闭自动同步，下方立即同步仍可手动同步"
                    } else {
                        account.lastSyncMs?.let {
                            "上次同步 ${java.text.SimpleDateFormat("HH:mm").format(it)}"
                        } ?: "进入资料库时同步"
                    },
                    checked = syncEnabled,
                    onCheckedChange = {
                        syncEnabled = it
                        account.prefs.syncPlaylists = it
                        onNotice("同步歌单与收藏${if (it) "已开" else "已关"}")
                        if (it) {
                            scope.launch {
                                account.refreshAll(manual = true)
                            }
                        }
                    },
                )
                // N9：资料库页头同步钮移入账号管理
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Refresh,
                    title = "立即同步",
                    subtitle = "手动同步歌单、收藏与关注",
                    trailing = {
                        OutlinedButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                scope.launch {
                                    when (account.refreshAll(manual = true)) {
                                        SyncState.Ok ->
                                            onNotice("歌单与收藏已同步")
                                        SyncState.Partial -> onNotice(
                                            "部分同步失败（" +
                                                account.syncFailedParts
                                                    .joinToString("、") + "）",
                                        )
                                        else -> onNotice(
                                            account.error
                                                ?: loadFailureText("同步"),
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                "同步",
                                style = MaterialTheme.typography
                                    .labelLarge,
                            )
                        }
                    },
                )
                SettingsNavRow(
                    icon = Symbols.Material.Rounded.Filled.Cloud,
                    title = "云盘",
                    subtitle = account.cloudCount?.let {
                        "$it 首 · ${formatBytes(account.cloudInfo?.usedBytes)}"
                    } ?: "云端歌曲",
                    onClick = { openRoute(ContentRoute(RouteKind.Cloud)) },
                )
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Logout,
                    title = "退出登录",
                    subtitle = "退出后进入游客模式",
                    trailing = {
                        OutlinedButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = { loggingOut = true },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                "退出",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                )
            } else {
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Person,
                    title = "扫码登录",
                    subtitle = "同步歌单、收藏与云盘",
                    trailing = {
                        Button(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = onOpenLogin,
                            modifier = Modifier.height(
                                Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                            ),
                        ) {
                            Text(
                                "登录",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                )
            }
        }
    }
    if (loggingOut) {
        ConfirmDialog(
            icon = Symbols.Material.Rounded.Filled.Logout,
            title = "退出登录？",
            text = "退出后进入游客模式，歌单与收藏不再同步，当前播放不受影响。",
            confirmLabel = "退出登录",
            onConfirm = {
                loggingOut = false
                account?.logout()
                onNotice("已退出登录，进入游客模式")
                onBack()
            },
            onDismiss = { loggingOut = false },
        )
    }
}
