@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import com.suiting.car.data.loadFailureText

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.suiting.car.ui.AnimatedStateContent
import com.suiting.car.ui.CanvasDropdownMenu
import com.suiting.car.ui.CanvasMenuItem
import com.suiting.car.ui.ChipCheckIcon
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.EmptyState
import com.suiting.car.ui.ErrorState
import com.suiting.car.ui.LoadingState
import com.suiting.car.ui.LocalAccount
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.SettingsCard
import com.suiting.car.ui.SettingsNavRow
import com.suiting.car.ui.SettingsRow
import com.suiting.car.ui.SettingsSwitchRow
import com.suiting.car.ui.SongListKind
import com.suiting.car.ui.SyncState
import com.suiting.car.ui.animatedItemModifier
import com.suiting.car.ui.directPlayPlaylist
import com.suiting.car.ui.formatBytes
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.Album
import io.github.hlcaptain.symbols.material.rounded.vectors.Cloud
import io.github.hlcaptain.symbols.material.rounded.vectors.Delete
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.Logout
import io.github.hlcaptain.symbols.material.rounded.vectors.MoreVert
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import io.github.hlcaptain.symbols.material.rounded.vectors.RestartAlt
import io.github.hlcaptain.symbols.material.rounded.vectors.Sync
import kotlinx.coroutines.launch

/**
 * 手机版批4 资料库二级页（定稿 16/19 屏 + 22 模板标注云盘/
 * 最近 + 自查 M1/M2 收藏专辑/关注歌手）：数据与五态口径同车机
 * LibraryRoutePage（guest/loading/error/syncOff/empty/content），
 * 形态按手机定稿：收藏歌单 tab 全部/自建/收藏 + 行列表 +
 * 新建居中弹窗（PhoneCenterDialog，画布弹窗手机无宿主不复用）；
 * 游客态带登录钮直达登录页（批5）。
 */
@Composable
internal fun PhoneLibraryRoutePage(
    route: ContentRoute,
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    when (route.kind) {
        RouteKind.CollectedPlaylists ->
            PhoneCollectedPlaylistsPage(engine, onNotice, onBack)
        RouteKind.CollectedAlbums ->
            PhoneCollectedAlbumsPage(onNotice, onBack)
        RouteKind.Cloud -> PhoneCloudPage(engine, onNotice, onBack)
        RouteKind.Recent -> PhoneRecentPage(engine, onNotice, onBack)
        RouteKind.Follows -> PhoneFollowsPage(onNotice, onBack)
        RouteKind.Account -> PhoneAccountPage(onNotice, onBack)
        else -> EmptyState("未知页面", phoneLayout = true)
    }
}

/** 资料库二级页五态键（同车机口径，纯函数单测覆盖）。 */
internal fun phoneLibraryStateKey(
    isGuest: Boolean,
    loading: Boolean,
    hasError: Boolean,
    syncEnabled: Boolean,
    isEmpty: Boolean,
): String = when {
    isGuest -> "guest"
    loading && isEmpty -> "loading"
    hasError && isEmpty -> "error"
    isEmpty && !syncEnabled -> "syncOff"
    isEmpty -> "empty"
    else -> "content"
}

@Composable
private fun PhoneLibraryStateContent(
    state: String,
    guestText: String,
    emptyText: String,
    errorText: String?,
    onRetry: () -> Unit,
    guestIcon: androidx.compose.ui.graphics.vector.ImageVector =
        Symbols.Material.Rounded.Filled.Favorite,
    content: @Composable () -> Unit,
) {
    AnimatedStateContent(
        state = state,
        modifier = Modifier.fillMaxSize(),
    ) { current ->
        when (current) {
            "guest" -> PhoneGuestState(
                text = guestText,
                icon = guestIcon,
            )
            "loading" -> LoadingState(
                phoneLayout = true,
                "正在同步…",
                Modifier.fillMaxSize(),
            )
            "error" -> ErrorState(
                errorText ?: "同步失败",
                Modifier.fillMaxSize(),
                phoneLayout = true,
                onRetry = onRetry,
            )
            "syncOff" -> EmptyState(
                "自动同步已关闭",
                "开启「同步歌单与收藏」或在账号管理点立即同步",
                Modifier.fillMaxSize(),
                phoneLayout = true,
            )
            "empty" -> EmptyState(
                emptyText,
                phoneLayout = true,
                modifier = Modifier.fillMaxSize(),
            )
            else -> content()
        }
    }
}

/**
 * 游客态（批5，29 状态拼屏口径）：空态件 + 登录钮直达
 * 登录页，不再只有文案标注。云盘/收藏类二级页共用。
 */
@Composable
internal fun PhoneGuestState(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector =
        Symbols.Material.Rounded.Filled.Favorite,
) {
    val openLogin = LocalOpenLogin.current
    Box(Modifier.fillMaxSize()) {
        EmptyState(
            text,
            phoneLayout = true,
            subtitle = "登录后同步歌单、收藏与云盘",
            modifier = Modifier.fillMaxSize(),
            icon = icon,
        )
        Button(
            shapes = ButtonDefaults.shapes(),
            onClick = openLogin,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 24.dp,
                )
                .fillMaxWidth()
                .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
        ) {
            Text(
                "登录酷狗账号",
                style = MaterialTheme.typography.labelLarge
                    .copy(fontWeight = FontWeight.Bold),
            )
        }
    }
}

// ---------------------------------------------------------------- 收藏歌单 19

@Composable
private fun PhoneCollectedPlaylistsPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current
    var tabName by rememberSaveable {
        mutableStateOf(PhoneCollectedTab.All.name)
    }
    val tab = PhoneCollectedTab.entries
        .firstOrNull { it.name == tabName } ?: PhoneCollectedTab.All
    // 批C 中12：弹窗瞬时态 remember，pop/重进不复活
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }

    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn &&
            account.playlists.isEmpty()
        ) {
            account.refreshAll()
        }
    }
    val created = account?.groups?.created.orEmpty()
    val collected = account?.groups?.collectedPlaylists.orEmpty()
    val shown = phoneCollectedFilter(tab, created, collected)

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
            Box(Modifier.weight(1f)) {
                PhonePageHeader(
                    title = "收藏歌单",
                    subtitle = "自建 ${created.size} · " +
                        "收藏 ${collected.size}",
                    onBack = onBack,
                )
            }
            IconButton(
                onClick = {
                    if (account == null || !account.isLoggedIn) {
                        openLogin()
                    } else {
                        creating = true
                    }
                },
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.Add,
                    contentDescription = "新建歌单",
                    modifier = Modifier.size(
                        Contract.ICON_SIZE_LARGE_DP.dp,
                    ),
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhoneCollectedTab.entries.forEach { entry ->
                val selected = entry == tab
                FilterChip(
                    selected = selected,
                    onClick = { tabName = entry.name },
                    label = {
                        Text(
                            entry.label,
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    },
                    leadingIcon = {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = selected,
                            enter = androidx.compose.animation
                                .expandHorizontally(
                                    animationSpec = MaterialTheme
                                        .motionScheme
                                        .defaultSpatialSpec(),
                                ) + androidx.compose.animation.fadeIn(
                                animationSpec = MaterialTheme
                                    .motionScheme.defaultEffectsSpec(),
                            ),
                            exit = androidx.compose.animation
                                .shrinkHorizontally(
                                    animationSpec = MaterialTheme
                                        .motionScheme.fastSpatialSpec(),
                                ) + androidx.compose.animation.fadeOut(
                                animationSpec = MaterialTheme
                                    .motionScheme.fastEffectsSpec(),
                            ),
                        ) {
                            ChipCheckIcon()
                        }
                    },
                )
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PhoneLibraryStateContent(
                state = phoneLibraryStateKey(
                    isGuest = account == null || !account.isLoggedIn,
                    loading = account?.loading == true,
                    hasError = account?.error != null,
                    syncEnabled = account?.prefs?.syncPlaylists ?: true,
                    isEmpty = created.isEmpty() && collected.isEmpty(),
                ),
                guestText = "登录后同步收藏歌单",
                emptyText = "暂无歌单，点右上新建",
                errorText = account?.error,
                onRetry = {
                    scope.launch { account?.refreshAll(manual = true) }
                },
                guestIcon = Symbols.Material.Rounded.Filled.QueueMusic,
            ) {
                if (shown.isEmpty()) {
                    EmptyState(
                        when (tab) {
                            PhoneCollectedTab.Created -> "暂无自建歌单"
                            PhoneCollectedTab.Collected ->
                                "暂无收藏歌单"
                            PhoneCollectedTab.All -> "暂无歌单"
                        },
                        phoneLayout = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal =
                                Contract.PHONE_PAGE_MARGIN_DP.dp,
                            vertical = 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            shown,
                            key = { (playlist, isCreated) ->
                                playlist.id.ifEmpty { playlist.title } +
                                    if (isCreated) "-c" else "-s"
                            },
                        ) { (playlist, isCreated) ->
                            PhoneCollectedPlaylistRow(
                                playlist = playlist,
                                isCreated = isCreated,
                                onOpen = {
                                    openRoute(playlistRoute(playlist))
                                },
                                onDirectPlay = {
                                    scope.launch {
                                        directPlayPlaylist(
                                            engine, playlist, false,
                                            onNotice,
                                        )
                                    }
                                },
                                onDelete = if (
                                    playlist.canDeleteOrUncollect
                                ) {
                                    { deleting = playlist }
                                } else {
                                    null
                                },
                                modifier = animatedItemModifier(),
                            )
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        PhoneCreatePlaylistDialog(
            onDismiss = { creating = false },
            onCreate = { name ->
                creating = false
                scope.launch {
                    onNotice(
                        account?.createPlaylist(name)
                            ?: phoneAccountUnavailableNotice("新建歌单"),
                    )
                }
            },
        )
    }
    deleting?.let { playlist ->
        PhoneCenterDialog(
            title = if (playlist.isCreatedPlaylist) {
                "删除歌单？"
            } else {
                "取消收藏？"
            },
            onDismiss = { deleting = null },
            confirmLabel = if (playlist.isCreatedPlaylist) {
                "删除"
            } else {
                "取消收藏"
            },
            onConfirm = {
                deleting = null
                scope.launch {
                    onNotice(
                        account?.deletePlaylist(playlist)
                            ?: phoneAccountUnavailableNotice("管理歌单"),
                    )
                }
            },
            content = {
                Text(
                    "「${playlist.title}」将从账号中移除。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}

@Composable
private fun PhoneCollectedPlaylistRow(
    playlist: PlaylistSummary,
    isCreated: Boolean,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            )
            .clickable { onOpen() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverImage(
                url = playlist.coverUrl,
                contentDescription = playlist.title,
                modifier = Modifier
                    .size(Contract.PHONE_COLLECTED_COVER_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    ),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        if (isCreated) "自建" else "收藏",
                        playlist.songCount?.takeIf { it > 0 }
                            ?.let { "$it 首" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDirectPlay,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.PlayArrow,
                    contentDescription = "播放${playlist.title}",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            if (onDelete != null) {
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Icon(
                            Symbols.Material.Rounded.Filled.MoreVert,
                            contentDescription = "更多操作",
                            modifier = Modifier.size(
                                Contract.ICON_SIZE_DP.dp,
                            ),
                        )
                    }
                    CanvasDropdownMenu(
                        widthDp = Contract.PHONE_MENU_WIDTH_DP,
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        CanvasMenuItem(
                            label = if (playlist.isCreatedPlaylist) {
                                "删除歌单"
                            } else {
                                "取消收藏"
                            },
                            icon = Symbols.Material.Rounded.Filled.Delete,
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 新建歌单居中弹窗（19 屏）：合同派生形态，真实创建。 */
@Composable
internal fun PhoneCreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    PhoneCenterDialog(
        title = "新建歌单",
        onDismiss = onDismiss,
        confirmLabel = "新建",
        onConfirm = {
            if (name.isNotBlank()) onCreate(name.trim())
        },
        content = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = {
                    Text(
                        "歌单名",
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
    )
}

// ---------------------------------------------------------------- 收藏专辑（自查 M1）

@Composable
private fun PhoneCollectedAlbumsPage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    var deleting by remember { mutableStateOf<PlaylistSummary?>(null) }
    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn &&
            account.playlists.isEmpty()
        ) {
            account.refreshAll()
        }
    }
    val albums = account?.groups?.collectedAlbums.orEmpty()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        ) {
            PhonePageHeader(
                title = "收藏专辑",
                subtitle = "${albums.size} 张",
                onBack = onBack,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PhoneLibraryStateContent(
                state = phoneLibraryStateKey(
                    isGuest = account == null || !account.isLoggedIn,
                    loading = account?.loading == true,
                    hasError = account?.error != null,
                    syncEnabled = account?.prefs?.syncPlaylists ?: true,
                    isEmpty = albums.isEmpty(),
                ),
                guestText = "登录后同步收藏专辑",
                emptyText = "暂无收藏专辑",
                errorText = account?.error,
                onRetry = {
                    scope.launch { account?.refreshAll(manual = true) }
                },
                guestIcon = Symbols.Material.Rounded.Filled.Album,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 12.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(albums, key = { it.id }) { album ->
                        PhoneCollectedAlbumRow(
                            album = album,
                            onOpen = {
                                val albumId = album.albumId
                                if (albumId.isNullOrEmpty()) {
                                    onNotice("该专辑缺少 id，无法打开")
                                } else {
                                    openRoute(
                                        albumRoute(
                                            albumId,
                                            album.title,
                                            album.coverUrl,
                                            album.creatorName,
                                        ),
                                    )
                                }
                            },
                            onDelete = { deleting = album },
                            modifier = animatedItemModifier(),
                        )
                    }
                }
            }
        }
    }
    deleting?.let { album ->
        PhoneCenterDialog(
            title = "取消收藏？",
            onDismiss = { deleting = null },
            confirmLabel = "取消收藏",
            onConfirm = {
                deleting = null
                scope.launch {
                    onNotice(
                        account?.deletePlaylist(album)
                            ?: phoneAccountUnavailableNotice("管理收藏"),
                    )
                }
            },
            content = {
                Text(
                    "专辑「${album.title}」将从收藏中移除。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}

@Composable
private fun PhoneCollectedAlbumRow(
    album: PlaylistSummary,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            )
            .clickable { onOpen() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverImage(
                url = album.coverUrl,
                contentDescription = album.title,
                modifier = Modifier
                    .size(Contract.PHONE_COLLECTED_COVER_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    ),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    album.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        album.creatorName?.takeIf { it.isNotEmpty() },
                        album.songCount?.takeIf { it > 0 }
                            ?.let { "$it 首" },
                        "已收藏",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.MoreVert,
                        contentDescription = "更多操作",
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
                CanvasDropdownMenu(
                    widthDp = Contract.PHONE_MENU_WIDTH_DP,
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    CanvasMenuItem(
                        label = "取消收藏",
                        icon = Symbols.Material.Rounded.Filled.Delete,
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 关注歌手（自查 M2）

@Composable
private fun PhoneFollowsPage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn &&
            account.follows.isEmpty()
        ) {
            account.refreshAll()
        }
    }
    val follows = account?.follows.orEmpty()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        ) {
            PhonePageHeader(
                title = "关注歌手",
                subtitle = "${follows.size} 位",
                onBack = onBack,
            )
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            PhoneLibraryStateContent(
                state = phoneLibraryStateKey(
                    isGuest = account == null || !account.isLoggedIn,
                    loading = account?.loading == true,
                    // 批B 中8：关注路失败呈错误可重试，不假空
                    hasError = account?.followsError != null ||
                        account?.error != null,
                    syncEnabled = account?.prefs?.syncPlaylists ?: true,
                    isEmpty = follows.isEmpty(),
                ),
                guestText = "登录后同步关注歌手",
                emptyText = "暂无关注歌手",
                errorText = account?.followsError ?: account?.error,
                onRetry = {
                    scope.launch { account?.refreshAll(manual = true) }
                },
                guestIcon = Symbols.Material.Rounded.Filled.Person,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        vertical = 12.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        follows,
                        key = { it.id.ifEmpty { it.name } },
                    ) { artist ->
                        PhoneArtistRow(
                            name = artist.name,
                            subtitle = "已关注",
                            avatarUrl = artist.avatarUrl,
                            onClick = {
                                if (artist.id.isEmpty()) {
                                    onNotice("该歌手缺少 id，无法打开")
                                } else {
                                    openRoute(
                                        artistRoute(
                                            artist.id,
                                            artist.name,
                                            artist.avatarUrl,
                                        ),
                                    )
                                }
                            },
                            modifier = animatedItemModifier(),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 云盘 / 最近（22 模板）

@Composable
private fun PhoneCloudPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    var result by remember { mutableStateOf<CloudDriveResult?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by rememberSaveable { mutableIntStateOf(0) }

    val isGuest = account == null || !account.isLoggedIn
    LaunchedEffect(reloadKey, isGuest) {
        loading = true
        error = null
        if (isGuest) {
            loading = false
            return@LaunchedEffect
        }
        when (val r = runCatching {
            LibraryApi.userCloudAll(engine.kgClientRef)
        }.getOrNull()) {
            is KgApiResult.Success -> result = r.value
            is KgApiResult.Failure ->
                error = "云盘加载失败 错误码 " +
                    "${r.errorCode ?: r.status}"
            null -> error = loadFailureText("云盘加载")
        }
        loading = false
    }

    val songs = result?.songs.orEmpty().map { it.song }
    val info = result?.info
    if (isGuest) {
        // 游客云盘：真游客态+登录钮（批5），不报假错误重试
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier.padding(
                    horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    vertical = 12.dp,
                ),
            ) {
                PhonePageHeader(title = "云盘", onBack = onBack)
            }
            PhoneGuestState(
                text = "登录后查看云盘",
                icon = Symbols.Material.Rounded.Filled.Cloud,
            )
        }
        return
    }
    // 模板差异：容量副标题 + 定位/多选（Plain 头，无头图）
    PhoneSongListScaffold(
        title = "云盘",
        subtitle = when {
            info?.totalCount != null ->
                "共 ${info.totalCount} 首 · 已用 " +
                    formatBytes(info.usedBytes) +
                    (info.maxBytes?.let {
                        " / ${formatBytes(it)}"
                    } ?: "")
            songs.isNotEmpty() -> "共 ${songs.size} 首"
            else -> "云端歌曲"
        },
        coverUrl = null,
        kicker = null,
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = loading,
        error = error,
        onRetry = { reloadKey++ },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        showFilter = true,
        headerMode = PhoneListHeaderMode.Plain,
        emptyText = "云盘暂无歌曲",
    )
}

@Composable
private fun PhoneRecentPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    var songs by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { songs = store.recentPlayed(100) }

    // 模板差异：清空入口 + 确认弹窗
    PhoneSongListScaffold(
        title = "最近播放",
        subtitle = "本机记录 · ${songs.size} 首",
        coverUrl = songs.firstOrNull()?.image
            ?.takeIf { it.isNotEmpty() },
        kicker = "最近播放",
        kind = SongListKind.OrderedOnly,
        songs = songs,
        loading = false,
        error = null,
        onRetry = { songs = store.recentPlayed(100) },
        onBack = onBack,
        engine = engine,
        onNotice = onNotice,
        extraLabel = if (songs.isNotEmpty()) "清空" else null,
        extraIcon = Symbols.Material.Rounded.Filled.RestartAlt,
        onExtra = if (songs.isNotEmpty()) {
            { clearing = true }
        } else {
            null
        },
        emptyText = "暂无播放记录",
    )
    if (clearing) {
        PhoneCenterDialog(
            title = "清空最近播放？",
            onDismiss = { clearing = false },
            confirmLabel = "清空",
            onConfirm = {
                clearing = false
                store.clearRecent()
                songs = emptyList()
                onNotice("最近播放已清空")
            },
            content = {
                Text(
                    "本机播放记录将被清空，不影响账号收藏。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}

// ---------------------------------------------------------------- 账号 16

@Composable
private fun PhoneAccountPage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val account = LocalAccount.current
    val scope = rememberCoroutineScope()
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current
    var loggingOut by remember { mutableStateOf(false) }
    var syncEnabled by remember {
        mutableStateOf(account?.prefs?.syncPlaylists ?: true)
    }
    val isGuest = account == null || !account.isLoggedIn

    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn) {
            account.refreshAll()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PhonePageHeader(title = "账号管理", onBack = onBack)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(
                Contract.SHAPE_EXTRA_LARGE_DP.dp,
            ),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val avatar = account?.avatarUrl
                    if (!avatar.isNullOrEmpty()) {
                        CoverImage(
                            url = avatar,
                            contentDescription = "账号头像",
                            modifier = Modifier
                                .size(Contract.ACCOUNT_AVATAR_DP.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Icon(
                            Symbols.Material.Rounded.Filled.Person,
                            contentDescription = "账号头像",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(
                                Contract.ACCOUNT_AVATAR_DP.dp,
                            ),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isGuest) {
                                "游客模式"
                            } else {
                                account.displayName
                            },
                            style = MaterialTheme.typography
                                .titleLargeEmphasized
                                .copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (isGuest) {
                                "游客也能听，登录后同步歌单与收藏"
                            } else {
                                listOfNotNull(
                                    account.vip?.displayLabel,
                                    account.vip?.expiryDate
                                        ?.let { "$it 到期" },
                                ).joinToString(" · ")
                                    .ifEmpty { "酷狗账号已登录" }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!isGuest) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.SpaceEvenly,
                    ) {
                        PhoneAccountStat(
                            value = "${account.groups.created.size +
                                account.groups
                                    .collectedPlaylists.size}",
                            label = "歌单",
                        )
                        PhoneAccountStat(
                            value = "${account.groups
                                .collectedAlbums.size}",
                            label = "收藏专辑",
                        )
                        PhoneAccountStat(
                            value = "${account.follows.size}",
                            label = "关注",
                        )
                    }
                }
            }
        }
        if (isGuest) {
            SettingsCard(title = "账号") {
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Person,
                    title = "登录酷狗账号",
                    subtitle = "同步歌单、收藏与云盘",
                    trailing = {
                        Button(
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                openLogin()
                            },
                            modifier = Modifier.height(
                                Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                            ),
                        ) {
                            Text(
                                "登录",
                                style = MaterialTheme.typography
                                    .labelLarge
                                    .copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    },
                )
            }
        } else {
            SettingsCard(title = "同步") {
                SettingsSwitchRow(
                    icon = Symbols.Material.Rounded.Filled.Sync,
                    title = "VIP 与资料同步",
                    subtitle = when {
                        !syncEnabled ->
                            "已关闭自动同步，下方立即同步仍可手动同步"
                        account.loading -> "正在同步…"
                        account.syncState == SyncState.Partial ->
                            "部分同步失败（" +
                                account.syncFailedParts
                                    .joinToString("、") + "）"
                        account.syncState == SyncState.Failed ->
                            account.error ?: loadFailureText("同步")
                        else -> account.lastSyncMs?.let {
                            "已开 · 上次同步 " +
                                java.text.SimpleDateFormat("HH:mm")
                                    .format(it)
                        } ?: "已开 · 进入资料库时同步"
                    },
                    checked = syncEnabled,
                    onCheckedChange = {
                        syncEnabled = it
                        account.prefs.syncPlaylists = it
                        onNotice(
                            "同步歌单与收藏${if (it) "已开" else "已关"}",
                        )
                        if (it) {
                            scope.launch {
                                account.refreshAll(manual = true)
                            }
                        }
                    },
                )
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Refresh,
                    title = "立即同步",
                    subtitle = "同步歌单、收藏与 VIP 状态",
                    trailing = {
                        OutlinedButton(
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                scope.launch {
                                    when (
                                        account.refreshAll(manual = true)
                                    ) {
                                        SyncState.Ok ->
                                            onNotice("歌单与收藏已同步")
                                        SyncState.Partial -> onNotice(
                                            "部分同步失败（" +
                                                account.syncFailedParts
                                                    .joinToString("、") +
                                                "）",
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
            }
            SettingsCard(title = "账号") {
                SettingsNavRow(
                    icon = Symbols.Material.Rounded.Filled.Cloud,
                    title = "云盘",
                    subtitle = account.cloudCount?.let {
                        "已用 ${formatBytes(account.cloudInfo?.usedBytes)}" +
                            " · $it 首"
                    } ?: "云端歌曲",
                    onClick = {
                        openRoute(ContentRoute(RouteKind.Cloud))
                    },
                )
                SettingsRow(
                    icon = Symbols.Material.Rounded.Filled.Logout,
                    title = "退出登录",
                    subtitle = "退出后回到游客模式",
                    trailing = {
                        OutlinedButton(
                            shapes = ButtonDefaults.shapes(),
                            onClick = { loggingOut = true },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                "退出",
                                style = MaterialTheme.typography
                                    .labelLarge,
                            )
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (loggingOut) {
        PhoneCenterDialog(
            title = "退出登录？",
            onDismiss = { loggingOut = false },
            confirmLabel = "退出登录",
            onConfirm = {
                loggingOut = false
                account?.logout()
                onNotice("已退出登录，进入游客模式")
                onBack()
            },
            content = {
                Text(
                    "退出后进入游客模式，歌单与收藏不再同步，" +
                        "当前播放不受影响。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
    }
}

@Composable
private fun PhoneAccountStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLargeEmphasized
                .copy(fontWeight = FontWeight.Bold),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
