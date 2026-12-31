// 批3 内容页共享组件。规格：v14 规格节 06/07（字阶/形状/组件官方尺寸）、
// 首页/发现/详情/搜索/二级页屏；卡片右下直达播放键 48、播放量进副标题
// （playlist.dart F 方案）、三柱 EQ 动画为已登记偏差保留。
package com.suiting.car.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import kotlin.math.min
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 内容窗格内二级路由（只占内容窗格，左播放器与导航不动，v14 落地映射）。 */
enum class RouteKind {
    Playlist, Daily, NewSongs, Card, RankList, Rank, Radio, FmStation,
    PersonalFm, Artist, Album,
    // 批4 资料库二级页
    CollectedPlaylists, CollectedAlbums, Cloud, Recent, Follows, Account,
}

data class ContentRoute(
    val kind: RouteKind,
    val id: String = "",
    val title: String = "",
    val coverUrl: String? = null,
    val subtitle: String? = null,
    val extra: String? = null,
) {
    /** S-16 状态保持：路由栈编码为字符串列表 rememberSaveable。 */
    fun encode(): String = listOf(
        kind.name, id, title, coverUrl ?: "", subtitle ?: "", extra ?: "",
    ).joinToString(SEP) { java.net.URLEncoder.encode(it, "UTF-8") }

    companion object {
        private const val SEP = "|"

        fun decode(raw: String): ContentRoute? {
            val parts = raw.split(SEP).map {
                runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            if (parts.size < 6) return null
            val kind = RouteKind.entries.firstOrNull { it.name == parts[0] } ?: return null
            return ContentRoute(
                kind = kind,
                id = parts[1],
                title = parts[2],
                coverUrl = parts[3].ifEmpty { null },
                subtitle = parts[4].ifEmpty { null },
                extra = parts[5].ifEmpty { null },
            )
        }
    }
}

@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    showActionIcon: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                if (showActionIcon) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(actionLabel)
            }
        }
    }
}

/**
 * 空/加载/错误状态同构（v14 状态屏：只占内容窗格，图标盒 72 extraLarge
 * + 标题 20 + 副文 14 + tonal 重试 52）。全页/二级页/弹窗/歌词页共用
 * 这一套，不许各页自创状态形态（批5 全量审计）。
 */
@Composable
private fun StateScaffold(
    title: String,
    subtitle: String?,
    icon: @Composable () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon()
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        action?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingState(text: String = "正在加载…") {
    StateScaffold(
        title = text,
        subtitle = null,
        icon = {
            Surface(
                modifier = Modifier.size(Contract.STATE_ICON_BOX_DP.dp),
                shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    LoadingIndicator(modifier = Modifier.size(36.dp))
                }
            }
        },
    )
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    StateScaffold(
        title = message,
        subtitle = "播放不受影响，检查网络后重试",
        icon = {
            Surface(
                modifier = Modifier.size(Contract.STATE_ICON_BOX_DP.dp),
                shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        },
        action = {
            FilledTonalButton(
                onClick = onRetry,
                modifier = Modifier.height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
            ) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("重新加载")
            }
        },
    )
}

@Composable
fun EmptyState(text: String, subtitle: String? = null) {
    StateScaffold(
        title = text,
        subtitle = subtitle,
        icon = {
            Surface(
                modifier = Modifier.size(Contract.STATE_ICON_BOX_DP.dp),
                shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        },
    )
}

/**
 * 下拉刷新（首页）：列表顶部下拉超过阈值触发，指示器随拉动距离出现。
 * 官方 PullToRefreshBox 在锁定 material3 版本的签名未经本地编译验证，
 * 这里用 foundation nestedScroll 实现同一交互，不猜 API。
 */
@Composable
fun PullRefreshBox(
    listState: LazyListState,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var pullPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val thresholdPx = with(density) { 72.dp.toPx() }
    val currentRefreshing by rememberUpdatedState(refreshing)
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val connection = remember(listState) {
        object : NestedScrollConnection {
            private fun atTop(): Boolean =
                listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentRefreshing) return Offset.Zero
                if (available.y > 0 && atTop()) {
                    pullPx += available.y * 0.5f
                    return Offset(0f, available.y)
                }
                if (available.y < 0 && pullPx > 0f) {
                    val consumed = min(pullPx, -available.y)
                    pullPx -= consumed
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (currentRefreshing) return Offset.Zero
                if (available.y > 0 && atTop()) {
                    pullPx += available.y * 0.5f
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullPx > thresholdPx && !currentRefreshing) {
                    currentOnRefresh()
                }
                pullPx = 0f
                return Velocity.Zero
            }
        }
    }
    Box(modifier.nestedScroll(connection)) {
        content()
        if (pullPx > 0f || refreshing) {
            val progress = (pullPx / thresholdPx).coerceIn(0f, 1f)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        IntOffset(
                            0,
                            (min(pullPx, thresholdPx) * 0.6f).roundToInt(),
                        )
                    }
                    .size(Contract.TOUCH_TARGET_MIN_DP.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        CircularProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 二级页顶栏：返回 56 触控 + 页标题（headlineLarge 与一级页统一）。 */
@Composable
fun SecondaryHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
        ) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 歌单卡（v14 .plcard：封面高 120、圆角 largeIncreased、右下直达播放键 48）。
 * 点卡进详情，点播放键直达播放（拉曲目整队播），播放量拼进副标题。
 */
@Composable
fun PlaylistCard(
    playlist: PlaylistSummary,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp)),
        ) {
            CoverImage(
                url = playlist.coverUrl,
                contentDescription = playlist.title,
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
                        Icons.Filled.PlayArrow,
                        contentDescription = "播放${playlist.title}",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = listOfNotNull(
            playlist.songCount?.takeIf { it > 0 }?.let { "${it}首" },
            playlist.subtitleWithPlayCount().takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        if (subtitle.isNotEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 歌曲行（v14 .songcard：min-height 72、thumb 48、圆角 large）。
 * 当前播放行显示三柱 EQ 动画（已登记偏差）；无 hash 置灰不可播。
 */
@Composable
fun SongRow(
    song: SongInfo,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    numberLabel: String? = null,
    numberEmphasis: Boolean = false,
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }
    val account = LocalAccount.current
    val onNotice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val unavailable = song.hash.isEmpty()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(Contract.SONG_ROW_MIN_HEIGHT_DP.dp)
            .clickable { if (selecting) onToggleSelect?.invoke() else onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .alpha(if (unavailable) 0.45f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (selecting) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelect?.invoke() },
                    enabled = !unavailable,
                )
            }
            if (numberLabel != null) {
                Text(
                    numberLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (numberEmphasis) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.width(44.dp),
                )
            }
            CoverImage(
                url = song.image.takeIf { it.isNotEmpty() },
                contentDescription = null,
                modifier = Modifier
                    .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                    .clip(RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    song.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = listOf(song.singer, song.albumName)
                    .filter { it.isNotEmpty() }
                    .joinToString(" · ")
                    .ifEmpty { if (unavailable) "暂不可播放" else "" }
                if (subtitle.isNotEmpty()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isCurrent) {
                EqBars(isPlaying = isPlaying)
            }
            if (song.duration > 0) {
                Text(
                    formatTime(song.duration.toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!selecting && !unavailable) {
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        if (onPlayNext != null) {
                            DropdownMenuItem(
                                text = { Text("下一首播放") },
                                onClick = {
                                    menuOpen = false
                                    onPlayNext()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("加入歌单") },
                            onClick = {
                                menuOpen = false
                                addToPlaylistOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("收藏到我喜欢") },
                            onClick = {
                                menuOpen = false
                                scope.launch {
                                    onNotice(
                                        account?.toggleFavorite(song)
                                            ?: "登录后才能收藏，点右上账号扫码登录",
                                    )
                                }
                            },
                        )
                        if (onOpenArtist != null) {
                            DropdownMenuItem(
                                text = { Text("查看艺人") },
                                onClick = {
                                    menuOpen = false
                                    onOpenArtist()
                                },
                            )
                        }
                        if (onOpenAlbum != null) {
                            DropdownMenuItem(
                                text = { Text("查看专辑") },
                                onClick = {
                                    menuOpen = false
                                    onOpenAlbum()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (addToPlaylistOpen) {
        AddToPlaylistSheet(
            songs = listOf(song),
            onDismiss = { addToPlaylistOpen = false },
        )
    }
}

/** Hero 底部渐变罩（v14 .hero::before：底部深色渐变保证白字可读）。 */
@Composable
fun HeroScrim(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x8C080C18)),
                    startY = 80f,
                ),
            ),
    )
}

/** 选中态对勾（FilterChip leadingIcon，官方形态）。 */
@Composable
fun ChipCheckIcon() {
    Icon(
        Icons.Filled.Check,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
    )
}

/**
 * 官方 connected ButtonGroup 页签（自查 B 段发现四页签）：
 * ButtonGroup + ToggleButton 连接组，S 档高
 * Contract.BUTTON_GROUP_HEIGHT_DP（40，官方 Expressive 档，
 * 低于 48 触控属官方档本身取舍，与 Neo 同口径登记），
 * 间隙 ConnectedSpaceBetween（2dp 官方值）、等宽撑满、
 * connected shapes（外侧全圆/内侧小圆角，选中全胶囊）、
 * 选中/未选走 ToggleButton 官方默认色，不带勾。
 * 签名出处：锁定 composeBom 2026.11.01 / material3 1.5.0，
 * 与 OneBoxNeo OfficialConnectedToggleGroup 同 BOM 已编译用法一致。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectedTabGroup(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    ButtonGroup(
        overflowIndicator = { menuState ->
            ButtonGroupDefaults.OverflowIndicator(menuState)
        },
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(
            ButtonGroupDefaults.ConnectedSpaceBetween,
        ),
    ) {
        tabs.forEachIndexed { index, tab ->
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = index == selectedIndex,
                        onCheckedChange = { checked ->
                            if (checked) onSelect(index)
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = ToggleButtonDefaults.contentPaddingFor(
                            Contract.BUTTON_GROUP_HEIGHT_DP.dp,
                        ),
                        shapes = when {
                            tabs.size == 1 ->
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            index == 0 ->
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            index == tabs.lastIndex ->
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else ->
                                ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        icon = null,
                    ) {
                        Text(
                            text = tab,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                menuContent = { state ->
                    DropdownMenuItem(
                        text = { Text(tab, maxLines = 1) },
                        onClick = {
                            onSelect(index)
                            state.dismiss()
                        },
                    )
                },
            )
        }
    }
}
