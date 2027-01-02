@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批3 内容页共享组件。规格：v14 规格节 06/07（字阶/形状/组件官方尺寸）、
// 首页/发现/详情/搜索/二级页屏；卡片右下直达播放键 48、播放量进副标题
// （playlist.dart F 方案）、三柱 EQ 动画为已登记偏差保留。
package com.suiting.car.ui

import com.suiting.car.data.networkHintText

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.Delete
import io.github.hlcaptain.symbols.material.rounded.vectors.CloudOff
import io.github.hlcaptain.symbols.material.rounded.vectors.MoreVert
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import io.github.hlcaptain.symbols.material.rounded.vectors.Album
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.SongInfo
import kotlinx.coroutines.launch

/** 内容窗格内二级路由（只占内容窗格，左播放器与导航不动，v14 落地映射）。 */
enum class RouteKind {
    Playlist, Daily, NewSongs, Card, RankList, Rank, Radio, FmStation,
    PersonalFm, Artist, Album,
    // 手机批4：更多榜单独立二级页（车机原为 RankListPage 内
    // showAll 子态，手机导航栈 push/pop 须独立路由；车机不推
    // 此路由，ContentRoutePage 映射回 RankListPage 更多榜单态）
    RankMore,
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
                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                shapes = ButtonDefaults.shapes(),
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
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    // 批D 附录 P15：手机形态横边距24+文案居中，车机32不变
    phoneLayout: Boolean = false,
) {
    // emptywrap flex1 居中（M21）：有界父级传 fillMaxSize 真居中，
    // Lazy/滚动父级内容高居中横排，不再纵48顶置。
    Box(
        modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
    Column(
        Modifier.padding(
            vertical = Contract.STATE_PADDING_VERTICAL_DP.dp,
            horizontal = if (phoneLayout) {
                24.dp
            } else {
                Contract.STATE_PADDING_HORIZONTAL_DP.dp
            },
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            Contract.STATE_CONTENT_GAP_DP.dp,
        ),
    ) {
        icon()
        Text(
            title,
            style = MaterialTheme.typography.titleLargeEmphasized.copy(
                fontSize = Contract.STATE_TITLE_FONT_SP.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = if (phoneLayout) {
                TextAlign.Center
            } else {
                TextAlign.Start
            },
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (phoneLayout) {
                    TextAlign.Center
                } else {
                    TextAlign.Start
                },
            )
        }
        action?.invoke()
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingState(
    text: String = "正在加载…",
    modifier: Modifier = Modifier,
    phoneLayout: Boolean = false,
) {
    StateScaffold(
        phoneLayout = phoneLayout,
        modifier = modifier,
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
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    phoneLayout: Boolean = false,
    onRetry: () -> Unit,
) {
    // 错误态标题去原始串：标题只留用户语言，错误码降到副文
    val code = Regex("错误码\\s*(\\S+)").find(message)?.groupValues?.get(1)
    val cleanTitle = message
        .replace(Regex("\\s*错误码\\s*\\S+"), "")
        .trim()
        .ifEmpty { "加载失败" }
    StateScaffold(
        phoneLayout = phoneLayout,
        modifier = modifier,
        title = cleanTitle,
        subtitle = if (code != null) {
            "错误码 $code · 播放不受影响，" + networkHintText()
        } else {
            "播放不受影响，" + networkHintText()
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
            TonalLargeButton(
                label = "重新加载",
                icon = Symbols.Material.Rounded.Filled.Refresh,
                onClick = onRetry,
            )
        },
    )
}

@Composable
fun EmptyState(
    text: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    // A-23：图标分场景，未传默认 MusicNote
    icon: ImageVector = Symbols.Material.Rounded.Filled.MusicNote,
    phoneLayout: Boolean = false,
) {
    StateScaffold(
        phoneLayout = phoneLayout,
        modifier = modifier,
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
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        },
    )
}

/**
 * 下拉刷新（首页）：官方 material3 PullToRefreshBox（签名经官方 API
 * 参考核实：isRefreshing/onRefresh/modifier/state/contentAlignment/
 * indicator/enabled/threshold/content，androidx.compose.material3.
 * pulltorefresh 包）。旧自研 nestedScroll 实现的问题：轮播等非滚动区
 * 横滑的纵向分量被 onPreScroll 抢走触发刷新、松手触发只挂
 * onPreFling、0.5 阻尼使实际触发距离翻倍、指示器无回弹动画。
 * 官方实现只响应纵向下拉、松手判定与指示器动画齐全；横滑区
 * （轮播 detectHorizontalDragGestures / LazyRow）各自消费横向手势，
 * 不再被刷新抢走。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        enabled = enabled,
    ) {
        content()
    }
}

/** 二级页顶栏：返回 56 触控 + 页标题（headlineLarge 与一级页统一）。 */
@Composable
fun SecondaryHeader(
    title: String,
    onBack: () -> Unit,
) {
    // L9：pane-head gap16（v15 .pane-head），无副标题
    // （旧 subtitle 参数无调用点，已删）。
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        BackButton(onClick = onBack)
        Text(
            title,
            style = paneTitleStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 卡片直达播放钮唯一实现（批4 UI A-06：歌单卡/电台卡/推荐卡
 * 48 档 + 轮播 56 档四份自绘收口）：primaryContainer 正圆、
 * PlayArrow onPrimaryContainer，右下 padding 由调用方 modifier
 * 对齐（卡内 8 / 轮播 16）。enabled/alpha/语义清理由调用方
 * modifier 承载（轮播 small 卡常驻显隐）。
 */
@Composable
fun CardPlayButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = Contract.CARD_PLAY_BUTTON_DP,
    iconSizeDp: Int = Contract.ICON_SIZE_DP,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .pressClickable(enabled = enabled) { onClick() },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Symbols.Material.Rounded.Filled.PlayArrow,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(iconSizeDp.dp),
            )
        }
    }
}

/**
 * 封面卡唯一实现（批4 UI A-06：歌单/电台/推荐/专辑/歌手六处
 * 自绘收口）：封面高 120 圆角 largeIncreased（歌手圆形档
 * [circularCover] 居中正圆）、封面-标题间距 8、标题
 * titleMediumEmphasized+SemiBold600 单行省略（L6 口径全卡
 * 统一，旧专辑/电台卡无 SemiBold 漂移已删）、副标题
 * bodyMedium onSurfaceVariant 单行（空不占位）。
 * [coverOverlay] 放播放钮/删除钮等封面浮层。
 */
@Composable
fun CoverCard(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverHeightDp: Int = Contract.PLAYLIST_COVER_HEIGHT_DP,
    circularCover: Boolean = false,
    coverOverlay: @Composable BoxScope.() -> Unit = {},
) {
    Column(
        modifier.pressClickable { onClick() },
        horizontalAlignment = if (circularCover) {
            Alignment.CenterHorizontally
        } else {
            Alignment.Start
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverHeightDp.dp)
                .clip(
                    RoundedCornerShape(
                        Contract.SHAPE_LARGE_INCREASED_DP.dp,
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (circularCover) {
                CoverImage(
                    url = coverUrl,
                    contentDescription = title,
                    modifier = Modifier
                        .size(coverHeightDp.dp)
                        .clip(CircleShape),
                )
            } else {
                CoverImage(
                    url = coverUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            coverOverlay()
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMediumEmphasized
                .copy(fontWeight = FontWeight.SemiBold),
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
    subtitleOverride: String? = null,
    deleteLabel: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val subtitle = subtitleOverride ?: listOfNotNull(
        playlist.songCount?.takeIf { it > 0 }?.let { "${it}首" },
        playlist.subtitleWithPlayCount().takeIf { it.isNotEmpty() },
    ).joinToString(" · ")
    CoverCard(
        title = playlist.title,
        subtitle = subtitle,
        coverUrl = playlist.coverUrl,
        onClick = onOpen,
        modifier = modifier,
        coverHeightDp = coverHeightDp,
    ) {
        CardPlayButton(
            description = "播放${playlist.title}",
            onClick = onDirectPlay,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp),
        )
        // 收藏删除入口（批2 H9 登记偏差）：卡右上 more_vert 48
        // scrim 圆钮 → 菜单，旧卡下挂删除 TextButton 已删。
        if (deleteLabel != null && onDelete != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Surface(
                    modifier = Modifier
                        .size(Contract.CARD_PLAY_BUTTON_DP.dp)
                        .clip(CircleShape)
                        .pressClickable { menuOpen = true },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.scrim
                        .copy(alpha = 0.45f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Symbols.Material.Rounded.Filled.MoreVert,
                            contentDescription = "更多操作",
                            tint = coverTextColor(),
                        )
                    }
                }
                CanvasDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    CanvasMenuItem(
                        label = deleteLabel,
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

/**
 * 列表项入场/增删/重排动画（批3 H8）：animateItem 显式传
 * MotionScheme 规格——fade 走 effects 轨（alpha 不过冲）、
 * placement 走 spatial 轨（位置可过冲）；裸 animateItem() 用
 * foundation 默认 spring 非 MotionScheme，禁止。须配稳定 key
 * （items(key=...)），key 不稳定处不加、登记待改。
 * SongRow 等共享行本身不在 LazyItemScope 内，调用方在 item 内
 * 以 modifier = animatedItemModifier() 传入。
 */
@Composable
fun LazyItemScope.animatedItemModifier(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        // B17：入场不叠 fade（整页/四态淡入已承载，alpha 不相乘）；
        // placement spatial、退场 fade fastEffects 加速
        fadeInSpec = null,
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

/** 网格版（H8）：LazyVerticalGrid 稳定 key 项同规格 animateItem。 */
@Composable
fun LazyGridItemScope.animatedGridItemModifier(): Modifier {
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        // B17：入场不叠 fade（整页/四态淡入已承载，alpha 不相乘）；
        // placement spatial、退场 fade fastEffects 加速
        fadeInSpec = null,
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

/**
 * 四态键（批4包D 纯函数单测覆盖）：loading > error > empty >
 * content 优先级，同态键不变不重播 AnimatedStateContent。
 */
internal fun fourStateKey(
    loading: Boolean,
    error: Boolean,
    empty: Boolean,
): String = when {
    loading -> "loading"
    error -> "error"
    empty -> "empty"
    else -> "content"
}

/**
 * 四态过渡（H8）：loading/error/empty/content 切换走
 * AnimatedContent 淡入淡出（入 defaultEffects、出
 * fastEffects，effects 轨 alpha 不过冲），不再 when 硬弹。
 * [state] 为状态键（同态内容变化不重播），content 按键渲染。
 */
@Composable
fun AnimatedStateContent(
    state: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            // B18：退场 fast 先走、入场 default，尺寸 spatial 过渡
            // 不硬跳（SizeTransform clip=false 防内容裁切）
            (fadeIn(animationSpec = motion.defaultEffectsSpec())
                togetherWith
                fadeOut(animationSpec = motion.fastEffectsSpec()))
                .using(
                    SizeTransform(clip = false) { _, _ ->
                        motion.defaultSpatialSpec<IntSize>()
                    },
                )
        },
        label = "fourState",
    ) { current ->
        content(current)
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
    showMore: Boolean = true,
    // 批D P13 手机紧凑档：行高64/名次宽30/前三primary/副字13/
    // 菜单宽232；默认 false 车机原值72/44/tertiary/14/300不变
    phoneCompact: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var addToPlaylistOpen by remember { mutableStateOf(false) }
    val account = LocalAccount.current
    val onNotice = LocalNotice.current
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme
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
            .heightIn(
                min = if (phoneCompact) {
                    Contract.PHONE_SONG_ROW_MIN_HEIGHT_DP.dp
                } else {
                    Contract.SONG_ROW_MIN_HEIGHT_DP.dp
                },
            )
            .alpha(if (unavailable) 0.45f else 1f),
        colors = ListItemDefaults.segmentedColors(
            // 当前行容器色过渡走 effects 轨（批3 B2，颜色不过冲）
            containerColor = animateColorAsState(
                targetValue = if (isCurrent) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                // B20：主题色已在 Theme 层动画，此处状态切换用
                // fastEffects 减小双弹簧串联拖尾
                animationSpec = motion.fastEffectsSpec(),
                label = "songRowContainer",
            ).value,
        ),
        leadingContent = {
            // 间距放进显隐块内：AnimatedVisibility 塌陷后仍是
            // Row 子项，spacedBy 会留幻影间距使封面右移
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 多选 Checkbox 显隐动画（批3 B1）：横向展开走
                // spatial 轨、淡入淡出走 effects 轨，不再硬出现
                AnimatedVisibility(
                    visible = selecting,
                    // B19/B09：小件显隐统一 fastSpatial+fastEffects
                    enter = expandHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeIn(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    exit = shrinkHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onToggleSelect?.invoke() },
                            enabled = !unavailable,
                        )
                        Spacer(Modifier.width(16.dp))
                    }
                }
                if (numberLabel != null) {
                    Text(
                        numberLabel,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = animateColorAsState(
                            targetValue = if (numberEmphasis) {
                                if (phoneCompact) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = motion.fastEffectsSpec(),
                            label = "songRowNumber",
                        ).value,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(
                                if (phoneCompact) {
                                    Contract.PHONE_RANK_NUMBER_WIDTH_DP.dp
                                } else {
                                    44.dp
                                },
                            ),
                    )
                    Spacer(Modifier.width(16.dp))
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
                    style = if (phoneCompact) {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize =
                                Contract.PHONE_SONG_ROW_SUBTITLE_SP.sp,
                        )
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            null
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = isCurrent,
                    // B19/B09：小件显隐统一 fastSpatial+fastEffects
                    enter = expandHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeIn(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    exit = shrinkHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EqBars(isPlaying = isPlaying)
                        Spacer(Modifier.width(8.dp))
                    }
                }
                if (song.duration > 0) {
                    Text(
                        formatTime(song.duration.toInt()),
                        style = if (phoneCompact) {
                            MaterialTheme.typography.bodyMedium.copy(
                                fontSize =
                                    Contract.PHONE_SONG_ROW_SUBTITLE_SP.sp,
                            )
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AnimatedVisibility(
                        visible = showMore && !selecting && !unavailable,
                        enter = expandHorizontally(
                            animationSpec = motion.fastSpatialSpec(),
                        ),
                        exit = shrinkHorizontally(
                            animationSpec = motion.fastSpatialSpec(),
                        ),
                    ) {
                        Spacer(Modifier.width(8.dp))
                    }
                }
                AnimatedVisibility(
                    visible = showMore && !selecting && !unavailable,
                    // B19/B09：小件显隐统一 fastSpatial+fastEffects
                    enter = expandHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeIn(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    exit = shrinkHorizontally(
                        animationSpec = motion.fastSpatialSpec(),
                    ) + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                ) {
                    Box {
                        IconButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = IconButtonDefaults.shapes(),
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
                            widthDp = if (phoneCompact) {
                                Contract.PHONE_MENU_WIDTH_DP
                            } else {
                                Contract.MENU_WIDTH_DP
                            },
                        ) {
                            if (onPlayNext != null) {
                                CanvasMenuItem(
                                    label = "下一首播放",
                                    icon = Symbols.Material.Rounded.Filled.SkipNext,
                                    onClick = {
                                        menuOpen = false
                                        onPlayNext()
                                    },
                                )
                            }
                            CanvasMenuItem(
                                    label = "加入歌单",
                                    icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
                                    onClick = {
                                    menuOpen = false
                                    addToPlaylistOpen = true
                                },
                            )
                            CanvasMenuItem(
                                    label = "收藏到我喜欢",
                                    icon = Symbols.Material.Rounded.Filled.Favorite,
                                    onClick = {
                                    menuOpen = false
                                    scope.launch {
                                        onNotice(
                                            account?.toggleFavorite(song)
                                                ?: "登录后才能收藏",
                                        )
                                    }
                                },
                            )
                            if (onOpenArtist != null) {
                                CanvasMenuItem(
                                    label = "查看艺人",
                                    icon = Symbols.Material.Rounded.Filled.Person,
                                    onClick = {
                                        menuOpen = false
                                        onOpenArtist()
                                    },
                                )
                            }
                            if (onOpenAlbum != null) {
                                CanvasMenuItem(
                                    label = "查看专辑",
                                    icon = Symbols.Material.Rounded.Filled.Album,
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
 * Hero/轮播底部渐变罩（v15 .hero::before / .cov::after，
 * 批4 UI A-11 参数化）：scrim 角色渐变，起点按容器高比例
 * （transparent 段占比 [transparentFraction]），不再固定
 * 80dp 两屏都早起。Hero 档 alpha 0.55 / transparent 60%
 * （252 高起点 40%）；轮播 cov 档 alpha 0.28 / transparent
 * 55%（216 高起点 45%），调用方传参。
 */
@Composable
fun HeroScrim(
    modifier: Modifier = Modifier,
    bottomAlpha: Float = 0.55f,
    transparentFraction: Float = 0.60f,
) {
    val scrim = MaterialTheme.colorScheme.scrim
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Brush startY 是 px：按容器高比例换算（dp 当 px 回归禁）
        val startYPx = with(LocalDensity.current) {
            (maxHeight * (1f - transparentFraction)).toPx()
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            scrim.copy(alpha = bottomAlpha),
                        ),
                        startY = startYPx,
                    ),
                ),
        )
    }
}

/**
 * Hero 顶部渐变 scrim（批D 实机新增：手机 Hero edge-to-edge
 * 顶状态栏，白色返回图标压浅色头图看不清）。顶部 scrim
 * alpha 0.45 向下 96dp 渐隐，浅/深色头图同保白图标与状态栏
 * 白字可读；仅手机 Hero 调用，车机 Hero 不变。
 */
@Composable
fun HeroTopScrim(modifier: Modifier = Modifier) {
    val scrim = MaterialTheme.colorScheme.scrim
    Box(
        modifier
            .fillMaxWidth()
            .height(Contract.PHONE_LYRIC_HEADER_EXCLUDE_DP.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        scrim.copy(alpha = 0.45f),
                        Color.Transparent,
                    ),
                ),
            ),
    )
}

/**
 * 封面/Hero 压字色（批4 UI A-01）：恒定白色，两主题不翻转
 * （v15 .car-item/.hero color:#fff，.frame.dark 未改）。
 * 旧 inverseOnSurface 深色档为深灰，压 scrim+封面不可读；
 * 登记例外同 QR 白卡口径（contract.json registeredGaps）。
 */
fun coverTextColor(alpha: Float = 1f): Color =
    Color.White.copy(alpha = alpha)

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
                            // btngroup 文案 14/700（批2 H4/N10）
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                            text = tab,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                menuContent = { state ->
                    CanvasMenuItem(
                        label = tab,
                        selected = index == selectedIndex,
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
