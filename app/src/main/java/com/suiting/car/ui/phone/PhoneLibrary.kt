package com.suiting.car.ui.phone

import com.suiting.car.data.networkHintText

import com.suiting.car.data.loadFailureText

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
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
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.api.ContentApi
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.AccountController
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.ErrorState
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.LoadingState
import com.suiting.car.ui.SyncState
import com.suiting.car.ui.animatedItemModifier
import com.suiting.car.ui.directPlayPlaylist
import com.suiting.car.ui.formatBytes
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.AccountCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight
import io.github.hlcaptain.symbols.material.rounded.vectors.Cloud
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.History
import io.github.hlcaptain.symbols.material.rounded.vectors.LibraryMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.PersonSearch
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import kotlinx.coroutines.launch

/**
 * 手机资料库（批2，定稿 06/07 屏）：账号行、我喜欢/收藏歌单/
 * 收藏专辑/最近播放磁贴（真实计数，磁贴最小高 96 D-P4）、
 * 云盘行、关注歌手行。游客态：登录钮/我喜欢直达登录页
 * （批5，定稿 07）、游客也能听推荐歌单（真实数据直达播放）。
 * 批4：磁贴/行/账号/游客卡全部接二级页路由（游客进页内
 * guest 态带登录钮）；我喜欢点进歌单详情（播放全部在详情）。
 */
internal fun phoneLibraryTileSubtitle(
    isGuest: Boolean,
    loggedInSubtitle: String,
): String = if (isGuest) "登录后可用" else loggedInSubtitle

@Composable
internal fun PhoneLibraryPage(
    engine: PlayerEngine,
    account: AccountController,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val store = remember { LibraryStore(context) }
    val scope = rememberCoroutineScope()
    var recentCount by remember { mutableIntStateOf(store.recentCount()) }
    val isGuest = !account.isLoggedIn
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current

    LaunchedEffect(account.isLoggedIn) {
        recentCount = store.recentCount()
        if (account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    LaunchedEffect(account.isLoggedIn, account.likedPlaylist?.id) {
        if (account.isLoggedIn && account.likedPlaylist != null) {
            account.ensureLikedSongs()
        }
    }

    var creating by remember { mutableStateOf(false) }
    var guestPlaylists by remember {
        mutableStateOf<List<PlaylistSummary>>(emptyList())
    }
    var guestLoading by remember { mutableStateOf(false) }
    var guestReloadKey by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(isGuest, guestReloadKey) {
        if (isGuest && guestPlaylists.isEmpty()) {
            guestLoading = true
            val r = runCatching {
                ContentApi.recommendedPlaylists(engine.kgClientRef)
            }.getOrNull()
            if (r is KgApiResult.Success) guestPlaylists = r.value
            guestLoading = false
        }
    }

    val groups = account.groups
    val liked = groups.liked
    val createdCount = groups.created.size
    val collectedCount = groups.collectedPlaylists.size
    val albumCount = groups.collectedAlbums.size

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val coverDp = phonePlaylistCoverDp(maxWidth.value)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                PhonePageHeader(
                    title = "资料库",
                    trailing = if (isGuest) {
                        null
                    } else {
                        {
                            // 批D 低2：登录态右上 + 新建 tonal 圆钮
                            FilledTonalIconButton(
                                shapes = IconButtonDefaults.shapes(),
                                onClick = { creating = true },
                                modifier = Modifier.size(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Icon(
                                    Symbols.Material.Rounded.Filled.Add,
                                    contentDescription = "新建歌单",
                                    modifier = Modifier.size(
                                        Contract.ICON_SIZE_DP.dp,
                                    ),
                                )
                            }
                        }
                    },
                )
            }
            item {
                // 账号行（定稿 06/07）：头像/昵称/VIP 副标题/chevron
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            ),
                        )
                        .clickable {
                            openRoute(ContentRoute(RouteKind.Account))
                        },
                    shape = RoundedCornerShape(
                        Contract.SHAPE_EXTRA_LARGE_DP.dp,
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        Modifier.padding(
                            horizontal = 16.dp,
                            vertical = 16.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val avatar = account.avatarUrl
                        if (!avatar.isNullOrEmpty()) {
                            CoverImage(
                                url = avatar,
                                contentDescription = "账号头像",
                                modifier = Modifier
                                    .size(Contract.PHONE_LIBRARY_AVATAR_DP.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Icon(
                                Symbols.Material.Rounded.Filled
                                    .AccountCircle,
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
                                when {
                                    isGuest ->
                                        "登录后同步歌单、收藏与云盘"
                                    account.loading ->
                                        "正在同步歌单与收藏…"
                                    account.syncState == SyncState.Ok ->
                                        listOfNotNull(
                                            account.vip?.displayLabel,
                                            "歌单与收藏已同步",
                                        ).joinToString(" · ")
                                    account.syncState ==
                                        SyncState.Partial ->
                                        "部分同步失败（" +
                                            account.syncFailedParts
                                                .joinToString("、") + "）"
                                    account.syncState == SyncState.Failed ->
                                        account.error
                                            ?: loadFailureText("同步")
                                    else -> "尚未同步，进入资料库时同步"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isGuest) {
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
                        } else {
                            Icon(
                                Symbols.Material.Rounded.Filled
                                    .ChevronRight,
                                contentDescription = "账号管理",
                                tint = MaterialTheme.colorScheme
                                    .onSurfaceVariant,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        Contract.PHONE_GRID_GAP_DP.dp,
                    ),
                ) {
                    PhoneLibraryTile(
                        icon = Symbols.Material.Rounded.Filled.Favorite,
                        title = "我喜欢",
                        subtitle = phoneLibraryTileSubtitle(
                            isGuest,
                            liked?.songCount?.let { "$it 首" }
                                ?: "收藏的歌曲",
                        ),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when {
                                isGuest -> openLogin()
                                liked == null -> onNotice(
                                    "我喜欢歌单同步中，稍后再试",
                                )
                                else -> openRoute(playlistRoute(liked))
                            }
                        },
                    )
                    PhoneLibraryTile(
                        icon = Symbols.Material.Rounded.Filled.QueueMusic,
                        title = "收藏歌单",
                        subtitle = phoneLibraryTileSubtitle(
                            isGuest,
                            "自建 $createdCount · 收藏 $collectedCount",
                        ),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            openRoute(
                                ContentRoute(
                                    RouteKind.CollectedPlaylists,
                                ),
                            )
                        },
                    )
                }
            }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(
                        Contract.PHONE_GRID_GAP_DP.dp,
                    ),
                ) {
                    PhoneLibraryTile(
                        icon = Symbols.Material.Rounded.Filled.LibraryMusic,
                        title = "收藏专辑",
                        subtitle = phoneLibraryTileSubtitle(
                            isGuest,
                            "$albumCount 张",
                        ),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            openRoute(
                                ContentRoute(RouteKind.CollectedAlbums),
                            )
                        },
                    )
                    PhoneLibraryTile(
                        icon = Symbols.Material.Rounded.Filled.History,
                        title = "最近播放",
                        subtitle = if (recentCount > 0) {
                            "$recentCount 首 · 本机记录"
                        } else {
                            "本机记录"
                        },
                        modifier = Modifier.weight(1f),
                        onClick = {
                            openRoute(ContentRoute(RouteKind.Recent))
                        },
                    )
                }
            }
            item {
                PhoneLibraryRow(
                    icon = Symbols.Material.Rounded.Filled.Cloud,
                    title = "云盘",
                    subtitle = phoneLibraryTileSubtitle(
                        isGuest,
                        account.cloudCount?.let {
                            "已用 ${formatBytes(account.cloudInfo?.usedBytes)}" +
                                " · $it 首云端歌曲"
                        } ?: "云端歌曲",
                    ),
                    onClick = {
                        openRoute(ContentRoute(RouteKind.Cloud))
                    },
                )
            }
            item {
                PhoneLibraryRow(
                    icon = Symbols.Material.Rounded.Filled.PersonSearch,
                    title = "关注歌手",
                    subtitle = phoneLibraryTileSubtitle(
                        isGuest,
                        "${account.follows.size} 位",
                    ),
                    onClick = {
                        openRoute(ContentRoute(RouteKind.Follows))
                    },
                )
            }
            if (isGuest) {
                item { PhoneSectionTitle("游客也能听") }
                when {
                    guestLoading -> item(key = "phone-guest-loading") {
                        LoadingState(
                            "正在准备推荐歌单…",
                            phoneLayout = true,
                            modifier = animatedItemModifier(),
                        )
                    }
                    guestPlaylists.isEmpty() ->
                        item(key = "phone-guest-empty") {
                            // 错误/离线态可重试真实（批5 29 屏）
                            ErrorState(
                                "暂无推荐歌单，" + networkHintText(),
                                animatedItemModifier(),
                                phoneLayout = true,
                            ) { guestReloadKey++ }
                        }
                    else -> items(
                        guestPlaylists.take(6).chunked(2),
                        key = { row ->
                            row.joinToString("-") {
                                it.id.ifEmpty { it.title }
                            }
                        },
                    ) { rowPlaylists ->
                        Row(
                            modifier = animatedItemModifier(),
                            horizontalArrangement = Arrangement.spacedBy(
                                Contract.PHONE_GRID_GAP_DP.dp,
                            ),
                        ) {
                            rowPlaylists.forEach { playlist ->
                                PhonePlaylistCard(
                                    playlist = playlist,
                                    coverDp = coverDp,
                                    onOpen = {
                                        openRoute(playlistRoute(playlist))
                                    },
                                    onDirectPlay = {
                                        scope.launch {
                                            directPlayPlaylist(
                                                engine, playlist,
                                                false, onNotice,
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(2 - rowPlaylists.size) {
                                Spacer(Modifier.weight(1f))
                            }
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
                    onNotice(account.createPlaylist(name))
                }
            },
        )
    }
}

/** 资料库磁贴（批D 高100）：图标盒40+标题+真实计数副标题。 */
@Composable
private fun PhoneLibraryTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .heightIn(
                min = Contract.PHONE_LIBRARY_TILE_MIN_HEIGHT_DP.dp,
            )
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Box(
                Modifier
                    .size(Contract.PHONE_TILE_ICON_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                    )
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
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

/** 云盘/关注歌手行：图标盒+标题/副标题+chevron。 */
@Composable
private fun PhoneLibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .size(Contract.LIBRARY_TILE_ICON_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                    )
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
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
            Icon(
                Symbols.Material.Rounded.Filled.ChevronRight,
                contentDescription = "打开$title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
        }
    }
}
