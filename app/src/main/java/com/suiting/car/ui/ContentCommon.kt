// 批3 内容页共享组件。规格：v14 规格节 06/07（字阶/形状/组件官方尺寸）、
// 首页/发现/详情/搜索/二级页屏；卡片右下直达播放键 48、播放量进副标题
// （playlist.dart F 方案）、三柱 EQ 动画为已登记偏差保留。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.CloudOff
import io.github.hlcaptain.symbols.material.rounded.vectors.MoreVert
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * pane-head 标题字阶（v14 各主屏内联 font-size:32px;font-weight:800）：
 * headlineLargeEmphasized 32 + ExtraBold，全站一级/二级页头共用，
 * 不许各页自选字阶（2027-01-01 首页量测同类审计）。
 */
@Composable
fun paneTitleStyle(): TextStyle =
    MaterialTheme.typography.headlineLargeEmphasized.copy(
        fontSize = Contract.PANE_TITLE_FONT_SP.sp,
        fontWeight = FontWeight.ExtraBold,
    )

/**
 * .secrow：min-height48、h3 22/700、more 14/700 primary +
 * refresh 图标 20 在文字后（v14 首页「换一批」形态）。
 */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    showActionIcon: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Contract.TOUCH_TARGET_MIN_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLargeEmphasized
                .copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                contentPadding = androidx.compose.foundation.layout
                    .PaddingValues(horizontal = 8.dp),
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.bodyMedium
                        .copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                if (showActionIcon) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Symbols.Material.Rounded.Filled.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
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
            style = MaterialTheme.typography.titleLargeEmphasized,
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
                    CanvasLoadingIndicator(modifier = Modifier.size(36.dp))
                }
            }
        },
    )
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    // 错误态标题去原始串：标题只留用户语言，错误码降到副文
    val code = Regex("错误码\\s*(\\S+)").find(message)?.groupValues?.get(1)
    val cleanTitle = message
        .replace(Regex("\\s*错误码\\s*\\S+"), "")
        .trim()
        .ifEmpty { "加载失败" }
    StateScaffold(
        title = cleanTitle,
        subtitle = if (code != null) {
            "错误码 $code · 播放不受影响，检查网络后重试"
        } else {
            "播放不受影响，检查网络后重试"
        },
        icon = {
            Surface(
                modifier = Modifier.size(Contract.STATE_ICON_BOX_DP.dp),
                shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Symbols.Material.Rounded.Filled.CloudOff,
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
                    Symbols.Material.Rounded.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("重新加载", style = MaterialTheme.typography.labelLarge)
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
                        Symbols.Material.Rounded.Filled.MusicNote,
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
                shadowElevation = 3.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    // 加载单实现：官方 LoadingIndicator（下拉进度以出现/缩放表达）
                    Box(
                        Modifier.size(
                            if (refreshing) 24.dp else (12 + 12 * progress).dp,
                        ),
                    ) {
                        CanvasLoadingIndicator(Modifier.fillMaxSize())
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
        FilledTonalIconButton(
            onClick = onBack,
            modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
        ) {
            Icon(
                Symbols.Material.Rounded.Filled.ArrowBack,
                contentDescription = "返回",
                modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = paneTitleStyle(),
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
    coverHeightDp: Int = Contract.PLAYLIST_COVER_HEIGHT_DP,
) {
    Column(modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverHeightDp.dp)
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
                        Symbols.Material.Rounded.Filled.PlayArrow,
                        contentDescription = "播放${playlist.title}",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.title,
            style = MaterialTheme.typography.titleMediumEmphasized,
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
 * 歌曲行（自查 C 段）：官方 SegmentedListItem 两行 72、thumb 48、
 * 段落圆角组外 large 16 内 medium 12（ListItemDefaults.segmentedShapes
 * 按组内 index/count，行间 SegmentedGap 2dp 由列表 spacedBy(2.dp) 对齐）。
 * 当前播放行 secondaryContainer + 三柱 EQ（已登记偏差）；无 hash 置灰。
 * 签名出处：锁定 material3 1.5.0 类文件 SegmentedListItem(onClick,shapes,
 * leadingContent,trailingContent,supportingContent,colors,content) 与
 * ListItemDefaults.segmentedShapes(index,count)/segmentedColors 核实。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    groupIndex: Int = 0,
    groupCount: Int = 1,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }
    val account = LocalAccount.current
    val onNotice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val unavailable = song.hash.isEmpty()
    val subtitle = listOf(song.singer, song.albumName)
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
        .ifEmpty { if (unavailable) "暂不可播放" else "" }
    SegmentedListItem(
        onClick = { if (selecting) onToggleSelect?.invoke() else onClick() },
        shapes = ListItemDefaults.segmentedShapes(
            index = groupIndex.coerceIn(0, (groupCount - 1).coerceAtLeast(0)),
            count = groupCount.coerceAtLeast(1),
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Contract.SONG_ROW_MIN_HEIGHT_DP.dp)
            .alpha(if (unavailable) 0.45f else 1f),
        colors = ListItemDefaults.segmentedColors(
            containerColor = if (isCurrent) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        leadingContent = {
            Row(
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
                        style = MaterialTheme.typography.titleLargeEmphasized,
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
            }
        },
        supportingContent = if (subtitle.isNotEmpty()) {
            {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
        trailingContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                            modifier = Modifier.size(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Icon(
                                Symbols.Material.Rounded.Filled.MoreVert,
                                contentDescription = "更多操作",
                            )
                        }
                        CanvasDropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            if (onPlayNext != null) {
                                CanvasDropdownMenuItem(
                                    text = {
                                        Text(
                                            "下一首播放",
                                            style = MaterialTheme.typography
                                                .labelLarge,
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onPlayNext()
                                    },
                                )
                            }
                            CanvasDropdownMenuItem(
                                text = {
                                    Text(
                                        "加入歌单",
                                        style = MaterialTheme.typography
                                            .labelLarge,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    addToPlaylistOpen = true
                                },
                            )
                            CanvasDropdownMenuItem(
                                text = {
                                    Text(
                                        "收藏到我喜欢",
                                        style = MaterialTheme.typography
                                            .labelLarge,
                                    )
                                },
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
                                CanvasDropdownMenuItem(
                                    text = {
                                        Text(
                                            "查看艺人",
                                            style = MaterialTheme.typography
                                                .labelLarge,
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onOpenArtist()
                                    },
                                )
                            }
                            if (onOpenAlbum != null) {
                                CanvasDropdownMenuItem(
                                    text = {
                                        Text(
                                            "查看专辑",
                                            style = MaterialTheme.typography
                                                .labelLarge,
                                        )
                                    },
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
        },
    ) {
        Text(
            song.name,
            // .grow .tt b 16/600（播放行同字阶，靠容器色+EQ 区分）
            style = MaterialTheme.typography.titleMediumEmphasized
                .copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (addToPlaylistOpen) {
        AddToPlaylistSheet(
            songs = listOf(song),
            onDismiss = { addToPlaylistOpen = false },
        )
    }
}

/**
 * Hero 底部渐变罩（v14 .hero::before）：scrim 角色渐变（自查 C 段
 * 手填色改角色）；封面压字用 inverseOnSurface，登记封面压字例外。
 */
@Composable
fun HeroScrim(modifier: Modifier = Modifier) {
    val scrim = MaterialTheme.colorScheme.scrim
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        scrim.copy(alpha = 0.55f),
                    ),
                    startY = 80f,
                ),
            ),
    )
}

/** 封面/Hero 压字色（scrim 前景，登记例外见 HeroScrim）。 */
@Composable
fun coverTextColor(alpha: Float = 1f): Color =
    MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = alpha)

/** 选中态对勾（FilterChip leadingIcon，官方形态）。 */
@Composable
fun ChipCheckIcon() {
    Icon(
        Symbols.Material.Rounded.Filled.Check,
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
                            style = MaterialTheme.typography.bodyMedium,
                            text = tab,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                menuContent = { state ->
                    CanvasDropdownMenuItem(
                        text = { Text(tab, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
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
