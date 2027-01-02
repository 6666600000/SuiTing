package com.suiting.car.ui.phone

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.kugou.RankCategory
import com.suiting.car.kugou.SongInfo
import com.suiting.car.ui.CardPlayButton
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.RouteKind
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight

/**
 * 手机版批2 共享件（定稿 v3 02–08 屏）：页头标题批D裁定②
 * 二级20（屏面backbar档，规格表28作废；首页问候大字保留28）、
 * tab 行官方 PrimaryTabRow（规格节：文字 15 档
 * labelLarge、选中指示条 3dp 主色官方默认）、tab 转场 slide+fade
 * 与车机发现同口径（自查 D5 登记：位移 full/8、入 defaultSpatial+
 * defaultEffects、出 fastSpatial+fastEffects，只滑不淡叠重影）。
 * 二级页（歌单/专辑/歌手详情等）批4 落地：导航栈 push/pop、
 * 二级页隐藏底栏只留迷你条（定稿全 A），入口经
 * [LocalPhoneOpenRoute] 真实跳转，批2/3 标注已清零。
 */

/**
 * 账号中枢未就绪兜底文案（批5）：游客入口已直达登录页，
 * 此文案只在 LocalAccount 缺失（理论不可达）时露出，不假报成功。
 */
internal fun phoneAccountUnavailableNotice(feature: String): String =
    "${feature}暂不可用，账号未就绪"

/**
 * 手机二级页导航入口（批4）：PhoneShell 提供 push 实现，
 * 各页/歌曲菜单经此打开详情；漏挂 Provider 当场炸，
 * 不静默变死控件（同 LocalNotice 口径）。
 */
internal val LocalPhoneOpenRoute =
    compositionLocalOf<(ContentRoute) -> Unit> {
        error("LocalPhoneOpenRoute provider missing")
    }

/** 导航栈 push（纯函数单测覆盖）：编码串入栈，同页重复打开
 * 也入栈（艺人→专辑→艺人链路），不去重。 */
internal fun phoneRoutePush(
    stack: List<String>,
    route: ContentRoute,
): List<String> = stack + route.encode()

/** 导航栈 pop（纯函数单测覆盖）：空栈原样返回。 */
internal fun phoneRoutePop(stack: List<String>): List<String> =
    if (stack.isEmpty()) stack else stack.dropLast(1)

/**
 * 二级页 SaveableState 键（批C 中12，纯函数单测）：深度+
 * 路由编码串，push/pop 两端同源生成——pop 时 PhoneShell
 * 以此键 removeState 清掉该页保存态，防 pop 后状态永驻
 * 泄漏/重进复活（多选/筛选等瞬时态另改 remember）。
 */
internal fun phoneRouteStateKey(depth: Int, encodedRoute: String): String =
    "route-$depth-$encodedRoute"

/** 底栏可见判定（定稿：二级页隐藏底栏只留迷你条）。 */
internal fun phoneBottomBarVisible(routeDepth: Int): Boolean =
    routeDepth == 0

/** 歌单详情路由（发现卡/搜索歌单/收藏歌单/游客推荐共用）。 */
internal fun playlistRoute(playlist: PlaylistSummary): ContentRoute =
    ContentRoute(
        kind = RouteKind.Playlist,
        id = playlist.id,
        title = playlist.title,
        coverUrl = playlist.coverUrl,
        subtitle = playlist.subtitle,
        extra = playlist.playCount?.toString(),
    )

/** 艺人路由（搜索/发现歌手/关注歌手共用，id 空由调用方拦）。 */
internal fun artistRoute(
    id: String,
    name: String,
    avatarUrl: String?,
): ContentRoute = ContentRoute(
    kind = RouteKind.Artist,
    id = id,
    title = name,
    coverUrl = avatarUrl,
)

/** 专辑路由（发现专辑/艺人专辑列表/收藏专辑共用）。 */
internal fun albumRoute(
    id: String,
    name: String,
    coverUrl: String?,
    subtitle: String?,
): ContentRoute = ContentRoute(
    kind = RouteKind.Album,
    id = id,
    title = name,
    coverUrl = coverUrl,
    subtitle = subtitle,
)

/** 歌曲菜单「艺人」去向：无歌手 id 返回 null（菜单项不出现，
 * 同车机 SongListScaffold 口径）。 */
internal fun songArtistRoute(song: SongInfo): ContentRoute? =
    song.singers.firstOrNull { it.id.isNotEmpty() }?.let { artist ->
        artistRoute(
            artist.id,
            artist.name,
            artist.singerPic.takeIf { it.isNotEmpty() },
        )
    }

/** 歌曲菜单「专辑」去向：专辑 id 空/0 返回 null（同车机口径）。 */
internal fun songAlbumRoute(song: SongInfo): ContentRoute? =
    song.albumId.takeIf { it.isNotEmpty() && it != "0" }?.let { albumId ->
        albumRoute(
            albumId,
            song.albumName,
            song.image.takeIf { it.isNotEmpty() },
            song.singer,
        )
    }

/**
 * 排行榜三榜挑选（纯函数单测覆盖，同车机 RankListPage 口径）：
 * 叶子榜按榜名含飙升/热歌/新歌匹配、兜底补前 3，不硬编码 rankId。
 */
internal fun phoneFeaturedRanks(
    categories: List<RankCategory>,
): List<RankCategory> {
    val leaves = categories.flatMap { parent ->
        parent.children.ifEmpty { listOf(parent) }
    }
    val matched = listOf("飙升", "热歌", "新歌").mapNotNull { keyword ->
        leaves.firstOrNull { it.rankName.contains(keyword) }
    }.distinctBy { it.rankId }
    return (matched + leaves.filter { leaf ->
        matched.none { it.rankId == leaf.rankId }
    }).take(3)
}

/** 收藏歌单 tab（19 屏：全部/自建/收藏）。 */
internal enum class PhoneCollectedTab(val label: String) {
    All("全部"),
    Created("自建"),
    Collected("收藏"),
}

/** 收藏歌单 tab 过滤（纯函数单测覆盖）：返回 (歌单, 是否自建)。 */
internal fun phoneCollectedFilter(
    tab: PhoneCollectedTab,
    created: List<PlaylistSummary>,
    collected: List<PlaylistSummary>,
): List<Pair<PlaylistSummary, Boolean>> = when (tab) {
    PhoneCollectedTab.All ->
        created.map { it to true } + collected.map { it to false }
    PhoneCollectedTab.Created -> created.map { it to true }
    PhoneCollectedTab.Collected -> collected.map { it to false }
}

/** 歌单方形封面边长：2 列等分（边距 16×2+列隙 12），400 设计宽=178。 */
internal fun phonePlaylistCoverDp(containerWidthDp: Float): Float =
    ((containerWidthDp - Contract.PHONE_PAGE_MARGIN_DP * 2 -
        Contract.PHONE_GRID_GAP_DP) / 2f)
        .coerceAtMost(Contract.PHONE_PLAYLIST_COVER_DP.toFloat())
        .coerceAtLeast(0f)

/**
 * 标题档判定（批D 中4，纯函数单测）：二级页/一级页头统一20，
 * 首页问候大字保留 headlineMedium 28 不在此档。
 */
internal fun phonePageTitleFontSp(): Int =
    Contract.PHONE_SECONDARY_TITLE_SP

@Composable
internal fun PhonePageHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = phonePageTitleFontSp().sp,
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/** 官方 PrimaryTabRow 四/多页签（定稿规格节 tab 行）。 */
@Composable
internal fun PhoneTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    PrimaryTabRow(selectedTabIndex = selectedIndex) {
        tabs.forEachIndexed { index, tab ->
            Tab(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                text = {
                    Text(
                        tab,
                        style = MaterialTheme.typography.labelLarge
                            .copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

/** tab 内容 slide+fade 转场（与车机 discoverTab 同规格，D5 登记）。 */
@Composable
internal fun PhoneTabContent(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = selectedIndex,
        transitionSpec = {
            val forward = targetState > initialState
            val enter = slideInHorizontally(
                animationSpec = motion.defaultSpatialSpec(),
            ) { full -> if (forward) full / 8 else -full / 8 } +
                fadeIn(animationSpec = motion.defaultEffectsSpec())
            val exit = slideOutHorizontally(
                animationSpec = motion.fastSpatialSpec(),
            ) { full -> if (forward) -full / 8 else full / 8 } +
                fadeOut(animationSpec = motion.fastEffectsSpec())
            enter togetherWith exit
        },
        modifier = modifier,
        label = "phoneTab",
    ) { tab -> content(tab) }
}

/**
 * 手机歌单卡：方形封面（容器等分，设计宽 178×178 圆角 20）+
 * 标题在封面下 + 右下直达播放键 44（D-P4/D-P10）。
 * 点卡去向由调用方决定（批4 详情路由），播放键真实直达。
 */
@Composable
internal fun PhonePlaylistCard(
    playlist: PlaylistSummary,
    coverDp: Float,
    onOpen: () -> Unit,
    onDirectPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverDp.dp)
                .clip(
                    RoundedCornerShape(
                        Contract.SHAPE_LARGE_INCREASED_DP.dp,
                    ),
                ),
        ) {
            CoverImage(
                url = playlist.coverUrl,
                contentDescription = playlist.title,
                modifier = Modifier.fillMaxSize(),
            )
            CardPlayButton(
                description = "播放${playlist.title}",
                onClick = onDirectPlay,
                sizeDp = Contract.PHONE_CARD_PLAY_BUTTON_DP,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            playlist.title,
            style = MaterialTheme.typography.titleMediumEmphasized
                .copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val subtitle = listOfNotNull(
            playlist.songCount?.takeIf { it > 0 }?.let { "$it 首" },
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

/** 歌手行（搜索歌手结果/发现歌手）：圆头像 56+名+chevron。 */
@Composable
internal fun PhoneArtistRow(
    name: String,
    subtitle: String?,
    avatarUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverImage(
                url = avatarUrl,
                contentDescription = name,
                modifier = Modifier
                    .size(Contract.PHONE_ARTIST_AVATAR_DP.dp)
                    .clip(CircleShape),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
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
            Icon(
                Symbols.Material.Rounded.Filled.ChevronRight,
                contentDescription = "打开$name",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
        }
    }
}

/**
 * 手机居中弹窗（合同派生形态，用户拍板居中，不称官方
 * AlertDialog）：圆角 28、内边距 24、宽336（批D附录P11，
 * 窄屏 min(336, 屏宽-32)）、按钮高44。
 * 车机 CanvasOverlay 宿主手机不存在，故手机自有 Dialog 宿主。
 */
@Composable
internal fun PhoneCenterDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissLabel: String? = "取消",
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = Contract.PHONE_DIALOG_WIDTH_DP.dp),
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLargeEmphasized
                        .copy(fontWeight = FontWeight.Bold),
                )
                content?.invoke()
                if (dismissLabel != null || confirmLabel != null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (dismissLabel != null) {
                            OutlinedButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = onDismiss,
                                modifier = Modifier.height(
                                    Contract.PHONE_DIALOG_BUTTON_HEIGHT_DP.dp,
                                ),
                            ) {
                                Text(
                                    dismissLabel,
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                            }
                        }
                        if (confirmLabel != null && onConfirm != null) {
                            Spacer(
                                Modifier.size(
                                    width = 8.dp,
                                    height = 8.dp,
                                ),
                            )
                            Button(
                                shapes = ButtonDefaults.shapes(),
                                onClick = onConfirm,
                                modifier = Modifier.height(
                                    Contract.PHONE_DIALOG_BUTTON_HEIGHT_DP.dp,
                                ),
                            ) {
                                Text(
                                    confirmLabel,
                                    style = MaterialTheme.typography
                                        .labelLarge
                                        .copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 手机节标题（批D 附录 19/700）。 */
@Composable
internal fun PhoneSectionTitle(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = Contract.PHONE_SECTION_TITLE_SP.sp,
            ),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onAction() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(
                        horizontal = 12.dp,
                        vertical = 6.dp,
                    ),
                )
            }
        }
    }
}

/**
 * 搜索结果行模板（批D 附录 P12）：歌单/专辑结果行式
 * （封面56圆角12+标题/副标题+尾件），替网格卡。
 */
@Composable
internal fun PhoneMediaRow(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverImage(
                url = coverUrl,
                contentDescription = title,
                modifier = Modifier
                    .size(Contract.PHONE_COLLECTED_COVER_DP.dp)
                    .clip(
                        RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    ),
            )
            Column(Modifier.weight(1f)) {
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
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize =
                                Contract.PHONE_SONG_ROW_SUBTITLE_SP.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailing?.invoke()
        }
    }
}
