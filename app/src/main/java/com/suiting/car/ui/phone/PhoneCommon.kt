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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.suiting.car.kugou.PlaylistSummary
import com.suiting.car.ui.CardPlayButton
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight

/**
 * 手机版批2 共享件（定稿 v3 02–08 屏）：页头 headlineMedium 28
 * （官方字阶）、tab 行官方 PrimaryTabRow（规格节：文字 15 档
 * labelLarge、选中指示条 3dp 主色官方默认）、tab 转场 slide+fade
 * 与车机发现同口径（自查 D5 登记：位移 full/8、入 defaultSpatial+
 * defaultEffects、出 fastSpatial+fastEffects，只滑不淡叠重影）。
 * 二级页（歌单/专辑/歌手详情等）批4 落地：批2 点击明示批次，
 * 不画假跳转；能直达播放的走真实播放。
 */

/** 批4 二级页标注文案（纯函数单测覆盖，界面明示不假跳转）。 */
internal fun batch4Notice(feature: String): String =
    "「$feature」详情页批4施工中"

/** 批5 登录标注文案。 */
internal fun batch5LoginNotice(feature: String): String =
    "${feature}需登录，登录页批5施工中"

/** 歌单方形封面边长：2 列等分（边距 16×2+列隙 12），400 设计宽=178。 */
internal fun phonePlaylistCoverDp(containerWidthDp: Float): Float =
    ((containerWidthDp - Contract.PHONE_PAGE_MARGIN_DP * 2 -
        Contract.PHONE_GRID_GAP_DP) / 2f)
        .coerceAtMost(Contract.PHONE_PLAYLIST_COVER_DP.toFloat())
        .coerceAtLeast(0f)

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
                style = MaterialTheme.typography.headlineMedium,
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
 * 点卡去向由调用方决定（批2 标注/批4 详情），播放键真实直达。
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
 * AlertDialog）：圆角 28、内边距 24、宽 min(440, 屏宽-32)。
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
                .widthIn(max = Contract.DIALOG_WIDTH_DP.dp),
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
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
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
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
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

/** 手机节标题（titleMedium 16/700，与首页推荐歌曲同档）。 */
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
            style = MaterialTheme.typography.titleMedium,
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
