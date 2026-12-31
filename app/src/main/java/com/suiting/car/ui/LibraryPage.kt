// 批4 资料库。规格：v14 资料库屏（账号卡+VIP、预览磁贴 112、磁贴图标盒 48、
// 圆角 largeIncreased）、云盘屏（容量副标题、定位/多选）、收藏列表屏
// （网格、新建 tonal）、游客模式屏（无登录门、账号功能引导登录）。
// 数据：LibraryApi 账号歌单分组（我喜欢/自建/收藏歌单/收藏专辑）、云盘、
// 关注歌手；最近播放本机记录（LibraryStore）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.Cloud
import io.github.hlcaptain.symbols.material.rounded.vectors.Delete
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.LibraryMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.PersonSearch
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            start = Contract.PANE_PADDING_START_DP.dp,
            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            top = 24.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "资料库",
                style = paneTitleStyle(),
                modifier = Modifier.weight(1f),
            )
            if (account != null && account.isLoggedIn) {
                IconButton(
                    onClick = {
                        scope.launch {
                            account.refreshAll(manual = true)
                            recentCount = store.recentCount()
                            onNotice(account.error ?: "歌单与收藏已同步")
                        }
                    },
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(Symbols.Material.Rounded.Filled.Refresh, contentDescription = "同步")
                }
            }
        }

        // 账号卡（头像/昵称/VIP/同步状态/账号管理）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val avatar = account?.profile?.avatarUrl
                    ?: account?.prefs?.accountAvatarUrl
                if (account != null && account.isLoggedIn && !avatar.isNullOrEmpty()) {
                    CoverImage(
                        url = avatar,
                        contentDescription = "头像",
                        modifier = Modifier.size(64.dp).clip(CircleShape),
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Symbols.Material.Rounded.Filled.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            account?.displayName ?: "游客模式",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (account != null && account.isLoggedIn) {
                            Spacer(Modifier.width(12.dp))
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    account.vip?.displayLabel ?: "VIP 状态同步中",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = 10.dp,
                                        vertical = 4.dp,
                                    ),
                                )
                            }
                        }
                    }
                    Text(
                        when {
                            account == null || !account.isLoggedIn ->
                                "推荐与歌单可直接听，收藏/云盘需登录"
                            account.error != null -> account.error!!
                            account.loading -> "正在同步歌单与收藏…"
                            else -> "歌单与收藏已同步"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (account != null && account.isLoggedIn) {
                    OutlinedButton(
                        onClick = { openRoute(ContentRoute(RouteKind.Account)) },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("账号管理", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onOpenLogin,
                        modifier = Modifier.height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                    ) {
                        Text("扫码登录", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 预览磁贴（3 列，min-height 112）
        val groups = account?.groups
        val liked = groups?.liked
        val tiles: List<TileSpec> = listOf(
            TileSpec(
                title = "我喜欢",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    liked?.songCount != null -> "${liked.songCount} 首"
                    else -> "收藏的歌曲"
                },
                icon = Symbols.Material.Rounded.Filled.Favorite,
                previewCovers = listOfNotNull(liked?.coverUrl),
                previewExtra = liked?.songCount?.let { (it - 1).coerceAtLeast(0) },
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
                        onNotice("未找到「我喜欢」歌单，点右上同步重试")
                    }
                },
            ),
            TileSpec(
                title = "收藏歌单",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    else -> "${(groups?.created?.size ?: 0) + (groups?.collectedPlaylists?.size ?: 0)} 个"
                },
                icon = Symbols.Material.Rounded.Filled.QueueMusic,
                previewCovers = (groups?.created.orEmpty() +
                    groups?.collectedPlaylists.orEmpty())
                    .mapNotNull { it.coverUrl }.take(3),
                previewExtra = null,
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
                    else -> "${groups?.collectedAlbums?.size ?: 0} 张"
                },
                icon = Symbols.Material.Rounded.Filled.LibraryMusic,
                previewCovers = groups?.collectedAlbums.orEmpty()
                    .mapNotNull { it.coverUrl }.take(3),
                previewExtra = null,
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
                subtitle = if (recentCount > 0) "$recentCount 首 · 本机记录" else "本机记录",
                icon = Symbols.Material.Rounded.Filled.History,
                previewCovers = store.recentPlayed(3).map { it.image }
                    .filter { it.isNotEmpty() },
                previewExtra = null,
                onClick = { openRoute(ContentRoute(RouteKind.Recent)) },
            ),
            TileSpec(
                title = "云盘",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后可用"
                    account.cloudCount != null ->
                        "${account.cloudCount} 首 · ${formatBytes(account.cloudInfo?.usedBytes)}"
                    else -> "云端歌曲"
                },
                icon = Symbols.Material.Rounded.Filled.Cloud,
                previewCovers = emptyList(),
                previewExtra = null,
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("云盘")
                    } else {
                        openRoute(ContentRoute(RouteKind.Cloud))
                    }
                },
            ),
            TileSpec(
                title = "关注歌手",
                subtitle = when {
                    account == null || !account.isLoggedIn -> "登录后同步"
                    else -> "${account.follows.size} 位"
                },
                icon = Symbols.Material.Rounded.Filled.PersonSearch,
                previewCovers = account?.follows.orEmpty()
                    .mapNotNull { it.avatarUrl }.take(3),
                previewExtra = null,
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        guestGate("关注歌手")
                    } else {
                        openRoute(ContentRoute(RouteKind.Follows))
                    }
                },
            ),
        )
        tiles.chunked(3).forEach { rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { tile ->
                    LibraryTile(tile, Modifier.weight(1f))
                }
                repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // 游客整屏（v14 游客屏，自查 C 段）：游客也能听推荐歌单真数据
        if (isGuest) {
            SectionTitle("游客也能听", showActionIcon = false)
            when {
                guestLoading -> LoadingState("正在准备推荐歌单…")
                guestPlaylists.isEmpty() ->
                    EmptyState("暂无推荐歌单", subtitle = "检查网络后重试")
                else -> guestPlaylists.take(8).chunked(4).forEach { row ->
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
                            )
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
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
    val previewCovers: List<String>,
    val previewExtra: Long?,
    val onClick: () -> Unit,
)

@Composable
private fun LibraryTile(tile: TileSpec, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .height(Contract.LIBRARY_TILE_MIN_HEIGHT_DP.dp)
            .clickable { tile.onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(Contract.LIBRARY_TILE_ICON_DP.dp),
                    shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            tile.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // 内容预览：封面叠放 + 余量
                Row {
                    tile.previewCovers.take(3).forEach { cover ->
                        CoverImage(
                            url = cover,
                            contentDescription = null,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(Contract.SHAPE_SMALL_DP.dp)),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    if (tile.previewExtra != null && tile.previewExtra > 0) {
                        Text(
                            "+${tile.previewExtra}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                tile.title,
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Text(
                tile.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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

    Column(Modifier.fillMaxSize().padding(32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SecondaryHeader(
                    title = "收藏歌单",
                    subtitle = "自建 ${created.size} · 收藏 ${collected.size}",
                    onBack = onBack,
                )
            }
            FilledTonalButton(
                onClick = { creating = true },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(Symbols.Material.Rounded.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("新建歌单", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(20.dp))
        when {
            account == null || !account.isLoggedIn ->
                EmptyState("登录后同步收藏歌单")
            account.loading && created.isEmpty() && collected.isEmpty() ->
                LoadingState("正在同步歌单…")
            account.error != null && created.isEmpty() && collected.isEmpty() ->
                ErrorState(account.error!!) {
                    scope.launch { account.refreshAll(manual = true) }
                }
            created.isEmpty() && collected.isEmpty() &&
                !account.prefs.syncPlaylists ->
                EmptyState(
                    "自动同步已关闭",
                    "开启「同步歌单与收藏」或在资料库点同步键手动同步",
                )
            created.isEmpty() && collected.isEmpty() ->
                EmptyState("暂无歌单，点右上新建")
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                if (created.isNotEmpty()) {
                    item {
                        SectionTitle("我创建的歌单", showActionIcon = false)
                    }
                    item {
                        PlaylistGrid(
                            playlists = created,
                            engine = engine,
                            onNotice = onNotice,
                            openRoute = openRoute,
                            onDelete = { deleting = it },
                        )
                    }
                }
                if (collected.isNotEmpty()) {
                    item {
                        SectionTitle("我收藏的歌单", showActionIcon = false)
                    }
                    item {
                        PlaylistGrid(
                            playlists = collected,
                            engine = engine,
                            onNotice = onNotice,
                            openRoute = openRoute,
                            onDelete = { deleting = it },
                        )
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
private fun PlaylistGrid(
    playlists: List<PlaylistSummary>,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    openRoute: (ContentRoute) -> Unit,
    onDelete: (PlaylistSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 收藏列表屏网格（4 列同发现/推荐口径）
    val rows = playlists.chunked(4)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { rowPlaylists ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                rowPlaylists.forEach { playlist ->
                    Column(Modifier.weight(1f)) {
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
                                    directPlayPlaylist(engine, playlist, false, onNotice)
                                }
                            },
                        )
                        if (playlist.canDeleteOrUncollect) {
                            TextButton(
                                onClick = { onDelete(playlist) },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Icon(
                                    Symbols.Material.Rounded.Filled.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (playlist.isCreatedPlaylist) "删除" else "取消收藏",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
                repeat(4 - rowPlaylists.size) { Spacer(Modifier.weight(1f)) }
            }
        }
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
    Column(Modifier.fillMaxSize().padding(32.dp)) {
        SecondaryHeader(
            title = "收藏专辑",
            subtitle = "${albums.size} 张",
            onBack = onBack,
        )
        Spacer(Modifier.height(20.dp))
        when {
            account == null || !account.isLoggedIn -> EmptyState("登录后同步收藏专辑")
            account.loading && albums.isEmpty() -> LoadingState("正在同步…")
            account.error != null && albums.isEmpty() ->
                ErrorState(account.error!!) {
                    scope.launch { account.refreshAll(manual = true) }
                }
            albums.isEmpty() && !account.prefs.syncPlaylists -> EmptyState(
                "自动同步已关闭",
                "开启「同步歌单与收藏」或在资料库点同步键手动同步",
            )
            albums.isEmpty() -> EmptyState("暂无收藏专辑")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(albums, key = { it.id }) { album ->
                    Column {
                        PlaylistCard(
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
                        )
                        TextButton(
                            onClick = { deleting = album },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("取消收藏", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
    deleting?.let { album ->
        ConfirmDialog(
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
            null -> error = "云盘加载失败，检查网络后重试"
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
    Column(Modifier.fillMaxSize().padding(32.dp)) {
        SecondaryHeader(
            title = "关注歌手",
            subtitle = "${follows.size} 位",
            onBack = onBack,
        )
        Spacer(Modifier.height(20.dp))
        when {
            account == null || !account.isLoggedIn -> EmptyState("登录后同步关注歌手")
            account.loading && follows.isEmpty() -> LoadingState("正在同步…")
            account.error != null && follows.isEmpty() ->
                ErrorState(account.error!!) {
                    scope.launch { account.refreshAll(manual = true) }
                }
            follows.isEmpty() && !account.prefs.syncPlaylists -> EmptyState(
                "自动同步已关闭",
                "开启「同步歌单与收藏」或在资料库点同步键手动同步",
            )
            follows.isEmpty() -> EmptyState("暂无关注歌手")
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(follows, key = { it.id.ifEmpty { it.name } }) { artist ->
                    Surface(
                        modifier = Modifier.clickable {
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
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            start = Contract.PANE_PADDING_START_DP.dp,
            end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
            top = 24.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        SecondaryHeader(title = "账号管理", onBack = onBack)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ListItem(
                    headlineContent = {
                        Text(
                            account?.displayName ?: "游客模式",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    supportingContent = {
                        Text(
                            style = MaterialTheme.typography.bodyMedium,
                            text = if (account != null && account.isLoggedIn) {
                                "酷狗账号已登录 · ${account.vip?.displayLabel ?: "VIP 同步中"}"
                            } else {
                                "游客模式，推荐与歌单可直接听"
                            },
                        )
                    },
                    leadingContent = {
                        val avatar = account?.profile?.avatarUrl
                            ?: account?.prefs?.accountAvatarUrl
                        if (!avatar.isNullOrEmpty() &&
                            account != null && account.isLoggedIn
                        ) {
                            CoverImage(
                                url = avatar,
                                contentDescription = "头像",
                                modifier = Modifier.size(56.dp).clip(CircleShape),
                            )
                        } else {
                            Icon(
                                Symbols.Material.Rounded.Filled.Person,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    },
                )
                if (account != null && account.isLoggedIn) {
                    SettingsSwitchRow(
                        title = "同步歌单与收藏",
                        subtitle = if (!syncEnabled) {
                            "已关闭自动同步，资料库同步键仍可手动同步"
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
                            if (it) scope.launch { account.refreshAll(manual = true) }
                        },
                    )
                    SettingsNavRow(
                        title = "云盘",
                        subtitle = account.cloudCount?.let {
                            "$it 首 · ${formatBytes(account.cloudInfo?.usedBytes)}"
                        } ?: "云端歌曲",
                        value = "查看",
                        onClick = { openRoute(ContentRoute(RouteKind.Cloud)) },
                    )
                    ListItem(
                        headlineContent = {
                            Text("退出登录", style = MaterialTheme.typography.titleMedium)
                        },
                        supportingContent = { Text("退出后进入游客模式", style = MaterialTheme.typography.titleMedium) },
                        trailingContent = {
                            FilledTonalButton(
                                onClick = { loggingOut = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text("退出", style = MaterialTheme.typography.labelLarge)
                            }
                        },
                    )
                } else {
                    ListItem(
                        headlineContent = {
                            Text("扫码登录", style = MaterialTheme.typography.titleMedium)
                        },
                        supportingContent = { Text("同步歌单、收藏与云盘", style = MaterialTheme.typography.titleMedium) },
                        trailingContent = {
                            Button(
                                onClick = onOpenLogin,
                                modifier = Modifier.height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                            ) {
                                Text("登录", style = MaterialTheme.typography.labelLarge)
                            }
                        },
                    )
                }
            }
        }
    }
    if (loggingOut) {
        ConfirmDialog(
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
