@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批1 共享件（2027-01-01 反复查证批1）：同组件一处实现全站复用，
// 旧自绘件删除不留双轨。形态出处 music-md3ex-car-design-v15.html
// 屏面 CSS（.pane/.set-card/.srow/.acct/.hero/.herobar/.splitbtn/
// .toolbtn/.btn-tonal/.btn-out/.popmenu/.mrow/.dialog）+ 批0裁决
// 全B（Hero pane内756四角28、设置卡28/c-low、按钮52 tonal大档）。
// 官方组件优先：SplitButtonLayout/Switch/Button/DropdownMenuItem
// 均为锁定 material3 1.5.0（composeBom 2026.11.01）签名，
// SplitButton 用法与 DetailPages 私人 FM 既有编译用法一致。
// 批3 按压共享件 pressScale（H5）：自绘可点面 0.94 缩放
// fastSpatial，本文件内部件已接入，全站自绘面后续同法接入。
package com.suiting.car.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.IconButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.AutoMode
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.SelectAll
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.QrCode2
import io.github.hlcaptain.symbols.material.rounded.vectors.Shuffle
import io.github.hlcaptain.symbols.material.rounded.vectors.WorkspacePremium
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.toPath
import androidx.graphics.shapes.Morph
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Matrix
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.api.AudioQuality
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- pane

/**
 * 内容窗格内边距唯一实现（v15 .pane padding:24px 32px 24px 28px）。
 * 页面根 Column 用此 modifier，LazyColumn 用 [paneContentPadding]，
 * 子项间距统一 [Contract.PANE_GAP_DP]（.pane gap:16），
 * 不许各页自填 32 全边/gap20（N6）。
 */
fun Modifier.panePadding(): Modifier = padding(
    start = Contract.PANE_PADDING_START_DP.dp,
    end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
    top = Contract.PANE_PADDING_VERTICAL_DP.dp,
    bottom = Contract.PANE_PADDING_VERTICAL_DP.dp,
)

/** LazyColumn 版 pane 内边距；页签嵌入等场景可调 top/bottom，左右恒 28/32。 */
fun paneContentPadding(
    topDp: Int = Contract.PANE_PADDING_VERTICAL_DP,
    bottomDp: Int = Contract.PANE_PADDING_VERTICAL_DP,
): PaddingValues = PaddingValues(
    start = Contract.PANE_PADDING_START_DP.dp,
    end = Contract.PANE_PADDING_HORIZONTAL_DP.dp,
    top = topDp.dp,
    bottom = bottomDp.dp,
)

// ---------------------------------------------------------------- 按压

/**
 * 按压目标缩放（批3动画 B08 纯函数）：缩量按宽度分档封顶约
 * 6dp——48dp 小钮 0.94、443dp 轮播主卡约 0.986，不再全站
 * 0.94 一刀切致大卡缩 27dp、文字随缩。宽度未知（首帧）回退
 * 小钮档 0.94。
 */
internal fun pressTargetScale(widthDp: Float): Float =
    if (widthDp <= 0f) {
        0.94f
    } else {
        1f - (6f / widthDp).coerceIn(0.01f, 0.06f)
    }

/**
 * 按压缩放共享件（批3 H5 + 动画批 B08 分档）：[interactionSource]
 * 驱动，按下按 [pressTargetScale] 分档缩、松开回弹，规格只取
 * MaterialTheme.motionScheme.fastSpatialSpec()（小件 fast 档，
 * expressive spatial fast 800/0.6），不自研弹簧。graphicsLayer
 * 阶段缩放不触 layout。自绘可点面接入法：同一 interactionSource
 * 同时传 clickable 与本 modifier。官方 Button/IconButton 不传
 * shapes 时无 pressed morph（锁定 1.5.0 实查），共享按钮件
 * 传 shapes 接入（见 ToolButton 等），不叠加本缩放。
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val density = LocalDensity.current.density
    var widthDp by remember { mutableFloatStateOf(0f) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressTargetScale(widthDp) else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "pressScale",
    )
    return onSizeChanged { widthDp = it.width / density }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/** 自绘可点面一键接入：pressScale + clickable 共用同一 interactionSource。 */
@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressScale(source).clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick)
}

/**
 * 有机 blob↔正圆 morph 形状唯一实现（批4 M3/L2，偏差保留
 * organic blob）：[circleProgress] 0=blob（BlobBackdrop 同组
 * 相对坐标锚点/控制点）、1=正圆（四段 cubic k=0.5523 近似），
 * 逐点线性插值；播放键以 expressive spatial 弹簧驱动 progress
 * （播放态正圆、暂停态 blob），启动页恒 0 档。Shape 接口为
 * compose-ui 锁定版公开签名 createOutline(size,layoutDirection,
 * density): Outline。
 */
internal class BlobCircleShape(
    private val circleProgress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val t = circleProgress.coerceIn(0f, 1f)
        fun x(blob: Float, circle: Float) = (blob + (circle - blob) * t) * w
        fun y(blob: Float, circle: Float) = (blob + (circle - blob) * t) * h
        val path = Path().apply {
            moveTo(x(0.52f, 0.50f), y(0.02f, 0f))
            cubicTo(
                x(0.82f, 0.776f), y(0f, 0f),
                x(1.00f, 1f), y(0.24f, 0.224f),
                x(0.97f, 1f), y(0.52f, 0.50f),
            )
            cubicTo(
                x(0.94f, 1f), y(0.82f, 0.776f),
                x(0.76f, 0.776f), y(1.00f, 1f),
                x(0.46f, 0.50f), y(0.98f, 1f),
            )
            cubicTo(
                x(0.18f, 0.224f), y(0.96f, 1f),
                x(0f, 0f), y(0.78f, 0.776f),
                x(0.03f, 0f), y(0.48f, 0.50f),
            )
            cubicTo(
                x(0.06f, 0f), y(0.18f, 0.224f),
                x(0.24f, 0.224f), y(0.04f, 0f),
                x(0.52f, 0.50f), y(0.02f, 0f),
            )
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is BlobCircleShape && other.circleProgress == circleProgress

    override fun hashCode(): Int = circleProgress.hashCode()
}

/** 启动页 logo 形（与桌面图标 G A线性版同步，用户 2027-01-02 选 A）：圆角矩形 28dp。 */
internal fun splashLogoShape(): Shape = RoundedCornerShape(28.dp)

/**
 * 播放键持续形变（用户 2027-01-02 选 A，偏差登记）：官方
 * MaterialShapes 序列 9 形 Circle→Cookie9Sided→Square→Flower→Clover4Leaf→PuffyDiamond→Cookie4Sided→Sunny→Gem→Circle，每段 slowSpatial + 停留 900ms（2027-01-02 用户：太快形状太少）
 * 经 graphics-shapes Morph 逐段插值，播放中每段 slowSpatialSpec
 * 弹簧循环；暂停回 Circle 静止；减少动效恒 Circle。
 * MaterialShapes 为归一化 0..1，toPath 后按绘制尺寸缩放。
 */
internal class PlayMorphShape(
    private val morphs: List<Morph>,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val seg = progress.toInt().coerceIn(0, morphs.lastIndex)
        val frac = (progress - seg).coerceIn(0f, 1f)
        val path = morphs[seg].toPath(frac)
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is PlayMorphShape && other.progress == progress

    override fun hashCode(): Int = progress.hashCode()
}

@Composable
internal fun rememberPlayButtonShape(
    isPlaying: Boolean,
    reducedMotion: Boolean,
): Shape {
    val morphs = remember {
        val shapes = listOf(
            MaterialShapes.Circle,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Square,
            MaterialShapes.Flower,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.PuffyDiamond,
            MaterialShapes.Cookie4Sided,
            MaterialShapes.Sunny,
            MaterialShapes.Gem,
        )
        shapes.zipWithNext { a, b -> Morph(a, b) } +
            Morph(shapes.last(), shapes.first())
    }
    val progress = remember { Animatable(0f) }
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val segmentSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(isPlaying, reducedMotion) {
        if (isPlaying && !reducedMotion) {
            while (true) {
                val next = (progress.value.toInt() + 1).toFloat()
                progress.animateTo(next, segmentSpec)
                if (next >= morphs.size.toFloat()) progress.snapTo(0f)
                delay(900)
            }
        } else if (progress.value != 0f) {
            progress.animateTo(0f, settleSpec)
        }
    }
    return PlayMorphShape(morphs, progress.value)
}

// ---------------------------------------------------------------- 设置系

/** .srow .ic 四色档（ic-a/b/c/d，v15 CSS）。 */
enum class SettingsIconTone { A, B, C, D }

/**
 * 设置卡（v15 .set-card：surfaceContainerLow、圆角 extraLarge 28、
 * padding 8；分区标题卡内 h4 14/700 ls.06em primary padding 12/16/4）。
 * 旧 SettingsPage 私有 SettingsCard（16/surfaceContainer）与卡外
 * SectionLabel 已删，全站设置系/账号管理共用这一处（高2）。
 */
@Composable
fun SettingsCard(
    title: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(8.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.06.em,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 4.dp,
                    ),
                )
            }
            content()
        }
    }
}

/**
 * 设置行（v15 .srow：min-height 64、padding 8/16、圆角 large 16、
 * ic 48×48 圆角 16 四色档、标题 16/600、副 14 onSurfaceVariant、
 * val 14/700 onSurfaceVariant + chevron）。trailing 槽给
 * Switch/ButtonGroup/按钮等合同屏面尾件；无 trailing 时按
 * value/showChevron 渲染 val 形态（N12，不许裸文字尾件）。
 */
@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTone: SettingsIconTone = SettingsIconTone.A,
    value: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    avatarUrl: String? = null,
    // 批D 中5：手机设置行最小高57，默认64车机不变
    minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP,
) {
    val scheme = MaterialTheme.colorScheme
    val (iconContainer, iconContent) = when (iconTone) {
        SettingsIconTone.A -> scheme.secondaryContainer to
            scheme.onSecondaryContainer
        SettingsIconTone.B -> scheme.tertiaryContainer to
            scheme.onTertiaryContainer
        SettingsIconTone.C -> scheme.errorContainer to
            scheme.onErrorContainer
        SettingsIconTone.D -> scheme.surfaceContainerHighest to
            scheme.onSurface
    }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeightDp.dp)
            // N12：value 恒为当前状态语义（stateDescription），
            // 不作动作词（查看/调整已删，动作靠 chevron+点击）
            .then(
                if (!value.isNullOrEmpty()) {
                    Modifier.semantics { stateDescription = value }
                } else {
                    Modifier
                },
            )
            .then(
                if (onClick != null) {
                    Modifier.pressScale(interactionSource)
                } else {
                    Modifier
                },
            )
            .clip(RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                    ) { onClick() }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!avatarUrl.isNullOrEmpty()) {
            CoverImage(
                url = avatarUrl,
                contentDescription = "头像",
                modifier = Modifier
                    .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                    .clip(CircleShape),
            )
        } else {
            Surface(
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                color = iconContainer,
                contentColor = iconContent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium
                    .copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when {
            trailing != null -> trailing()
            value != null || showChevron -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!value.isNullOrEmpty()) {
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium
                            .copy(fontWeight = FontWeight.Bold),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (showChevron) {
                    Icon(
                        Symbols.Material.Rounded.Filled.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
            }
        }
    }
}

/** 设置开关行：SettingsRow + 官方 Switch（52×32 默认档，viaDefault 登记）。 */
@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    iconTone: SettingsIconTone = SettingsIconTone.A,
    minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP,
) {
    SettingsRow(
        minHeightDp = minHeightDp,
        icon = icon,
        title = title,
        subtitle = subtitle,
        iconTone = iconTone,
        trailing = {
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        },
    )
}

/** 设置导航行：SettingsRow + val 14/700 + chevron（N12）。 */
@Composable
fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String? = null,
    onClick: () -> Unit,
    iconTone: SettingsIconTone = SettingsIconTone.A,
    minHeightDp: Int = Contract.SETTINGS_ROW_MIN_HEIGHT_DP,
) {
    SettingsRow(
        minHeightDp = minHeightDp,
        icon = icon,
        title = title,
        subtitle = subtitle,
        iconTone = iconTone,
        value = value,
        showChevron = true,
        onClick = onClick,
    )
}

// ---------------------------------------------------------------- 账号卡

/**
 * 账号卡（v15 .acct：surfaceContainerLow、圆角 28、padding 20/24、
 * ava 64 tertiaryContainer 首字 24/800、名 22/700 + vip tertiary tonal 短徽章（A 短版登记偏差）
 * 高 24 圆角 8 图标 14（不超昵称行高 28）、副 14、尾 btn-out 48）。有真实头像 URL 时
 * 头像图替首字（同 64 正圆）；资料库/账号管理共用（M11），
 * 旧两处自绘账号卡已删。
 */
@Composable
fun AccountCard(
    name: String,
    subtitle: String,
    avatarUrl: String? = null,
    vipLabel: String? = null,
    actionLabel: String? = null,
    actionPrimary: Boolean = false,
    onAction: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!avatarUrl.isNullOrEmpty()) {
                CoverImage(
                    url = avatarUrl,
                    contentDescription = "头像",
                    modifier = Modifier
                        .size(Contract.ACCOUNT_AVATAR_DP.dp)
                        .clip(CircleShape),
                )
            } else {
                Surface(
                    modifier = Modifier.size(Contract.ACCOUNT_AVATAR_DP.dp),
                    shape = CircleShape,
                    color = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            name.take(1).ifEmpty { "客" },
                            style = MaterialTheme.typography.headlineSmall
                                .copy(fontWeight = FontWeight.ExtraBold),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleLargeEmphasized
                            .copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!vipLabel.isNullOrEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(
                                Contract.SHAPE_SMALL_DP.dp,
                            ),
                            // B 镂空：浅橙底 + tertiary 橙描边橙字
                            // （同热搜色系，跟随种子色）。字/图标必须用
                            // tertiary 深橙：onTertiaryContainer 是配饱和
                            // 容器底的浅色，叠 alpha 浅底会洗成灰 tan
                            // （0.7.79 实机与 B 图不符根因）。
                            color = scheme.tertiaryContainer
                                .copy(alpha = 0.18f),
                            contentColor = scheme.tertiary,
                            border = BorderStroke(
                                1.5.dp,
                                scheme.tertiary,
                            ),
                        ) {
                            Row(
                                Modifier
                                    .height(24.dp)
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .WorkspacePremium,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    vipLabel,
                                    style = MaterialTheme.typography
                                        .labelMedium
                                        .copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionLabel != null && onAction != null) {
                if (actionPrimary) {
                    // M12 游客 acct splitbtn：主钮文案 + qr_code_2
                    // 侧钮（v15 游客屏 .splitbtn），两钮同走登录
                    SplitScanButton(
                        label = actionLabel,
                        onClick = onAction,
                    )
                } else {
                    OutlinedButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = onAction,
                        modifier = Modifier.height(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Text(
                            actionLabel,
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 按钮族

/**
 * toolbtn（v15 .toolbtn：高 48、padding 0/20、全圆、surfaceContainerHigh
 * 底 onSurface 字、图标 20、文案 14/700；sel 档 secondaryContainer）。
 * herobar 定位/排序/多选/全选与歌词偏移工具栏共用，旧 TextButton/
 * FilledTonalButton 自绘形态已删。
 */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    // M1：未选描边变体（FILL=0 普通 getter），传了才切；
    // 选中恒 [icon] 实心。O3：selected 语义随状态上报。
    unselectedIcon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    // B24：容器/文字色 effects 轨过渡，不再硬切（图标 Crossfade 同轨）
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            scheme.secondaryContainer
        } else {
            scheme.surfaceContainerHigh
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "toolButtonContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            scheme.onSecondaryContainer
        } else {
            scheme.onSurface
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "toolButtonContent",
    )
    Button(
        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
        shapes = ButtonDefaults.shapes(),
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .height(Contract.TOUCH_TARGET_MIN_DP.dp)
            .semantics { this.selected = selected },
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            // disabled 容器恒全底色：默认 onSurface 12% 压在
            // hero 图上近透明，数据到齐 enabled 翻转时跳灰
            // （0.7.69 多选入场透明实证）；只淡内容表禁用。
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor.copy(alpha = 0.38f),
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        // A8：状态图标 Crossfade（描边↔实心）
        Crossfade(
            targetState = selected,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "toolButtonIcon",
        ) { isSelected ->
            Icon(
                if (isSelected) icon else unselectedIcon ?: icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge
                .copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

/**
 * tonal 大档按钮（裁决 C9：高 52，.btn-tonal 内联 52 屏面——
 * 多选三钮/新建歌单/错误重试）。图标 24、文案 14/700。
 */
@Composable
fun TonalLargeButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
        shapes = ButtonDefaults.shapes(),
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.filledTonalButtonColors(
            disabledContainerColor = MaterialTheme.colorScheme
                .secondaryContainer,
            disabledContentColor = MaterialTheme.colorScheme
                .onSecondaryContainer.copy(alpha = 0.38f),
        ),
        modifier = modifier.height(Contract.TONAL_LARGE_BUTTON_HEIGHT_DP.dp),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge
                .copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}


/**
 * 多选工具栏共享件（A-22）：三 tonal52（下一首播放/加入歌单/收藏）
 * + Spacer + 全选 ToolButton，唯一实现。SongListScaffold
 * PaneHead/Hero 两态与艺人页三处共用，旧三份复制已删。
 * 须在 Row/HeroBar 的 RowScope 内调用。
 */
@Composable
fun RowScope.SelectionToolbarContent(
    hasSelection: Boolean,
    allSelected: Boolean,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onFavorite: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    TonalLargeButton(
        label = "下一首播放",
        icon = Symbols.Material.Rounded.Filled.SkipNext,
        enabled = hasSelection,
        onClick = onPlayNext,
    )
    TonalLargeButton(
        label = "加入歌单",
        icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
        enabled = hasSelection,
        onClick = onAddToPlaylist,
    )
    TonalLargeButton(
        label = "收藏",
        icon = Symbols.Material.Rounded.Filled.Favorite,
        enabled = hasSelection,
        onClick = onFavorite,
    )
    Spacer(Modifier.weight(1f))
    ToolButton(
        icon = Symbols.Material.Rounded.Filled.SelectAll,
        unselectedIcon = Symbols.Material.Rounded.SelectAll,
        label = if (allSelected) "取消全选" else "全选",
        selected = allSelected,
        onClick = onToggleSelectAll,
    )
}

/**
 * herobar tonal 56 钮（.btn-tonal height:56px 屏面：艺人已关注、
 * 收藏/加载更多/换一批/清空等 extraAction 文字档）。
 */
@Composable
fun HeroTonalButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    FilledTonalButton(
        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
        shapes = ButtonDefaults.shapes(),
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.filledTonalButtonColors(
            disabledContainerColor = MaterialTheme.colorScheme
                .secondaryContainer,
            disabledContentColor = MaterialTheme.colorScheme
                .onSecondaryContainer.copy(alpha = 0.38f),
        ),
        modifier = Modifier.height(Contract.SPLIT_BUTTON_HEIGHT_DP.dp),
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge
                .copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

/** herobar likebtn（.iconbtn.tonal.large：56 tonal 图标钮，
 * 图标 28 large 档，批4 UI A-03 旧 24 小一号已改）。 */
@Composable
fun HeroIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
        shapes = IconButtonDefaults.shapes(),
        onClick = onClick,
        modifier = Modifier.size(Contract.ICON_BUTTON_LARGE_DP.dp),
    ) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
        )
    }
}

/**
 * tonal 大档图标钮唯一实现（批4 UI A-07：返回五处手写 +
 * 歌词页私有 Surface 自绘 + 首页账号钮收口）：官方
 * FilledTonalIconButton 56 + pressed morph，图标 28 由
 * 内容槽承载（翻译钮 Crossfade 实心/描边保留）。
 * [selected] 语义随状态上报（O3，翻译钮恒 tonal 不切色）。
 */
@Composable
fun TonalLargeIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    FilledTonalIconButton(
        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
        shapes = IconButtonDefaults.shapes(),
        onClick = onClick,
        modifier = modifier
            .size(Contract.ICON_BUTTON_LARGE_DP.dp)
            .semantics { this.selected = selected },
    ) {
        content()
    }
}

/**
 * 返回钮唯一实现（批4 UI A-07）：56 tonal + 图标 28，
 * 二级页头/排行榜/云盘/登录/歌词页共用；多选态传
 * Close 图标 + 退出多选描述。
 */
@Composable
fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Symbols.Material.Rounded.Filled.ArrowBack,
    description: String = "返回",
) {
    TonalLargeIconButton(onClick = onClick, modifier = modifier) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
        )
    }
}

/**
 * SplitButton 播放钮（v15 .splitbtn：高 56、主钮图标 24 + 文案 16/700、
 * 侧钮 shuffle；官方 SplitButtonLayout + SplitButtonDefaults 56 档
 * shapes/contentPadding）。详情/艺人/专辑 herobar、发现 feat、
 * 私人 FM 共用，旧 Button+随机文字 tonal 双钮已删（高1/M22）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SplitPlayButton(
    label: String,
    onPlay: () -> Unit,
    onTrailing: () -> Unit,
    trailingIcon: ImageVector = Symbols.Material.Rounded.Filled.Shuffle,
    trailingDescription: String = "随机播放",
    enabled: Boolean = true,
) {
    val height = Contract.SPLIT_BUTTON_HEIGHT_DP.dp
    SplitButtonLayout(
        // 官方 spacing 2dp（用户 2027-01-02 恢复官方间隙）
        spacing = 2.dp,
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = onPlay,
                enabled = enabled,
                modifier = Modifier.height(height),
                shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                contentPadding = SplitButtonDefaults
                    .leadingButtonContentPaddingFor(height),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        },
        trailingButton = {
            SplitButtonDefaults.TrailingButton(
                onClick = onTrailing,
                enabled = enabled,
                modifier = Modifier.height(height),
                shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                contentPadding = SplitButtonDefaults
                    .trailingButtonContentPaddingFor(height),
            ) {
                Icon(
                    trailingIcon,
                    contentDescription = trailingDescription,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        },
    )
}


/**
 * 扫码 SplitButton（v15 游客屏 .splitbtn：高56、主钮文案
 * 16/700、侧钮 qr_code_2；官方 SplitButtonLayout 56 档）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SplitScanButton(
    label: String,
    onClick: () -> Unit,
) {
    val height = Contract.SPLIT_BUTTON_HEIGHT_DP.dp
    SplitButtonLayout(
        // 官方 spacing 2dp（用户 2027-01-02 恢复官方间隙）
        spacing = 2.dp,
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = onClick,
                modifier = Modifier.height(height),
                shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                contentPadding = SplitButtonDefaults
                    .leadingButtonContentPaddingFor(height),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
        },
        trailingButton = {
            SplitButtonDefaults.TrailingButton(
                onClick = onClick,
                modifier = Modifier.height(height),
                shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                contentPadding = SplitButtonDefaults
                    .trailingButtonContentPaddingFor(height),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.QrCode2,
                    contentDescription = "扫码登录",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        },
    )
}

// ---------------------------------------------------------------- 快捷卡/精选卡

/** quick/ptile 图标四形状四色档（v15 sh-a/b/c/d，官方 MaterialShapes 映射登记）。 */
enum class QuickShape { A, B, C, D }

/** 四形状图标盒配色唯一实现：形状 + container/onContainer 角色。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun quickShapeStyle(
    shape: QuickShape,
): Triple<androidx.compose.ui.graphics.Shape, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val scheme = MaterialTheme.colorScheme
    return when (shape) {
        QuickShape.A -> Triple(
            MaterialShapes.Cookie4Sided.toShape(),
            scheme.secondaryContainer,
            scheme.onSecondaryContainer,
        )
        QuickShape.B -> Triple(
            MaterialShapes.Clover4Leaf.toShape(),
            scheme.tertiaryContainer,
            scheme.onTertiaryContainer,
        )
        QuickShape.C -> Triple(
            MaterialShapes.Heart.toShape(),
            scheme.errorContainer,
            scheme.onErrorContainer,
        )
        QuickShape.D -> Triple(
            MaterialShapes.PuffyDiamond.toShape(),
            scheme.surfaceContainerHighest,
            scheme.onSurface,
        )
    }
}

/**
 * 快捷入口卡（v15 .quick：min72、padding12/14、圆角20、ic48 四形状、
 * b15/700、span13）。首页 quickrow 与资料库云盘/关注歌手共用（批2 H3），
 * 旧 HomeDiscover 私有 QuickEntry 渲染已删。
 */
@Composable
fun QuickEntryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    shape: QuickShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (iconShape, container, onContainer) = quickShapeStyle(shape)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .heightIn(min = Contract.SONG_ROW_MIN_HEIGHT_DP.dp)
            .pressScale(interactionSource)
            .clip(
                RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
            ) { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                    .clip(iconShape)
                    .background(container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Column {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMediumEmphasized
                        .copy(
                            fontSize = Contract.QUICK_TITLE_FONT_SP.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = Contract.QUICK_SUBTITLE_FONT_SP.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 精选横卡（v15 .feat：surfaceContainerLow、圆角28、padding20、gap20；
 * 封面120 圆角16；标签12/700 ls.12em tertiary、标题22/800、副14）。
 * 发现编辑精选与电台私人 FM 共用（批2 H5），旧 FeaturedWideCard 与
 * FM primaryContainer 纵排宽卡已删。trailing 槽放 SplitPlayButton。
 */
@Composable
fun FeatCard(
    coverUrl: String?,
    label: String,
    title: String,
    subtitle: String?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource)
            .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
            ) { onOpen() },
        shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(
                url = coverUrl,
                contentDescription = title,
                modifier = Modifier
                    .size(Contract.PLAYLIST_COVER_HEIGHT_DP.dp)
                    .clip(RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp)),
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.12.em,
                    ),
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleLargeEmphasized
                        .copy(fontWeight = FontWeight.ExtraBold),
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
            trailing()
        }
    }
}

// ---------------------------------------------------------------- Hero

/**
 * 详情 Hero（裁决 C6：pane 内宽 756 = 816−28−32、四角 28；
 * 高 252/220/200 三档；back 56 scrim 45% 图标 28 于 20,20；
 * ht left32 bottom28，kicker 12/700 ls.14em、标题 40/800 单行、
 * 副 14）。歌单/艺人/专辑/云盘等详情共用，旧通栏仅下两角
 * 自绘 Hero 已删（高1）。
 */
@Composable
fun HeroHeader(
    coverUrl: String?,
    kicker: String?,
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    heightDp: Int = Contract.HERO_HEIGHT_DP,
    backIcon: ImageVector = Symbols.Material.Rounded.Filled.ArrowBack,
    backDescription: String = "返回",
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp)),
    ) {
        CoverBackdrop(url = coverUrl, modifier = Modifier.fillMaxSize())
        HeroScrim()
        val backInteractionSource = remember { MutableInteractionSource() }
        Surface(
            modifier = Modifier
                .padding(20.dp)
                .size(Contract.SIDE_BUTTON_DP.dp)
                .pressScale(backInteractionSource)
                .clip(CircleShape)
                .clickable(
                    interactionSource = backInteractionSource,
                    indication = LocalIndication.current,
                ) { onBack() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    backIcon,
                    contentDescription = backDescription,
                    tint = coverTextColor(),
                    modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 32.dp, end = 32.dp, bottom = 28.dp), // ht bottom28 终稿④
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!kicker.isNullOrEmpty()) {
                Text(
                    kicker,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.14.em,
                    ),
                    color = coverTextColor(0.9f),
                    maxLines = 1,
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineLargeEmphasized
                    .copy(
                        fontSize = Contract.HERO_TITLE_FONT_SP.sp,
                        // A-24：行高 46=40x1.15（v15 .hero .ht h3）
                        lineHeight = Contract
                            .HERO_TITLE_LINE_HEIGHT_SP.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                color = coverTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = coverTextColor(0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * herobar（v15 .herobar：无底、margin-top:-28、padding 0/24、gap 12）。
 * pane gap 16 与 -28 叠加净重叠 Hero 底 12；布局高 = 内容高−28，
 * 视觉上移 28，按钮底距列表 pane gap16 紧接。布局高再减会让
 * 按钮下半截溢出 item 被列表底盖住（0.7.67 −44 实机裁切）。须紧跟 [HeroHeader] 之后、
 * 父级间距为 [Contract.PANE_GAP_DP]。
 */
@Composable
fun HeroBar(
    contentHeightDp: Int = Contract.SPLIT_BUTTON_HEIGHT_DP,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height((contentHeightDp - 28).dp)
            .zIndex(1f),
    ) {
        Row(
            Modifier
                .offset(y = (-28).dp)
                // Box 布局高只有内容高−28，不加 requiredHeight
                // 会把 Row 子项约束压扁到 28dp（0.7.68 实机
                // split/toolbtn/收藏钮全扁）；requiredHeight
                // 让 Row 按内容高测量、溢出 Box 显示。
                .requiredHeight(contentHeightDp.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

// ---------------------------------------------------------------- 菜单行

/**
 * 菜单行唯一实现（v15 .popmenu/.mrow：行高 48、行图标 24、
 * 文案 16/600、当前项 check 右端 primary；M6/M16/L8/N17）。
 * 旧 CanvasDropdownMenuItem（labelLarge 14、无图标、check 位置
 * 各异）已删；菜单容器见 CanvasDropdownMenu（宽 300 圆角 12）。
 */
@Composable
fun CanvasMenuItem(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    // M1：未选描边变体，选中 [icon] 实心（可达处传参）
    unselectedIcon: ImageVector? = null,
) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium
                    .copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
        modifier = Modifier
            .height(Contract.MENU_ROW_HEIGHT_DP.dp)
            .semantics { this.selected = selected },
        leadingIcon = when {
            leadingContent != null -> leadingContent
            icon != null -> {
                {
                    Crossfade(
                        targetState = if (selected) {
                            icon
                        } else {
                            unselectedIcon ?: icon
                        },
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "menuItemIcon",
                    ) { vector ->
                        Icon(
                            vector,
                            contentDescription = null,
                            modifier = Modifier.size(
                                Contract.ICON_SIZE_DP.dp,
                            ),
                        )
                    }
                }
            }
            else -> null
        },
        trailingIcon = {
            // B24：check 展开+淡入出现，不硬 pop 推挤文案
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(
                    animationSpec = MaterialTheme.motionScheme
                        .fastSpatialSpec(),
                ) + fadeIn(
                    animationSpec = MaterialTheme.motionScheme
                        .fastEffectsSpec(),
                ),
                exit = shrinkHorizontally(
                    animationSpec = MaterialTheme.motionScheme
                        .fastSpatialSpec(),
                ) + fadeOut(
                    animationSpec = MaterialTheme.motionScheme
                        .fastEffectsSpec(),
                ),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.Check,
                    contentDescription = "当前项",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        },
        enabled = enabled,
    )
}

/**
 * 音质菜单项（v15 音质选择菜单屏：顺序 无损/高品质 320k/标准 128k/
 * 自动（无损优先逐档降，自查批B H2 真实口径：引擎自动档
 * qualityStartFor 从无损起步、取流失败 nextLower 逐档降，
 * 全仓无网络判定，旧假口径已删，车机/手机共用
 * 本菜单同步变化），行图标 high_quality/graphic_eq/music_note/
 * auto_mode，当前档 check 右端）。播放器与设置共用（M6/N17），
 * 旧两处自绘顺序/文案已删。
 */
@Composable
fun QualityMenuItems(
    current: AudioQuality,
    auto: Boolean,
    onSelectAuto: () -> Unit,
    onSelect: (AudioQuality) -> Unit,
) {
    // M1：选中实心/未选描边成对传参
    val tiers = listOf(
        listOf(
            Symbols.Material.Rounded.Filled.HighQuality,
            Symbols.Material.Rounded.HighQuality,
        ),
        listOf(
            Symbols.Material.Rounded.Filled.GraphicEq,
            Symbols.Material.Rounded.GraphicEq,
        ),
        listOf(
            Symbols.Material.Rounded.Filled.MusicNote,
            Symbols.Material.Rounded.MusicNote,
        ),
    )
    val tierMeta = listOf(
        AudioQuality.Lossless to "无损",
        AudioQuality.High to "高品质 320k",
        AudioQuality.Standard to "标准 128k",
    )
    tierMeta.forEachIndexed { index, (quality, label) ->
        CanvasMenuItem(
            label = label,
            icon = tiers[index][0],
            unselectedIcon = tiers[index][1],
            selected = !auto && quality == current,
            onClick = { onSelect(quality) },
        )
    }
    CanvasMenuItem(
        label = "自动（无损优先逐档降）",
        icon = Symbols.Material.Rounded.Filled.AutoMode,
        unselectedIcon = Symbols.Material.Rounded.AutoMode,
        selected = auto,
        onClick = onSelectAuto,
    )
}

// ---------------------------------------------------------------- 弹窗

/**
 * 弹窗共享件（v15 安全确认弹窗屏 + .dialog 语义钩子：宽 440 圆角 28
 * 由 CanvasAlertDialog 宿主定，dic 图标 24、标题 22、正文 14、
 * 动作 btn-out 取消 + primary 继续各高 48 文案 14/700）。
 * 确认/新建歌单/手机号登录/更新/更新日志共用（M17/O2），
 * 旧各弹窗自绘标题+TextButton+Button 尾行已删。
 */
@Composable
fun CanvasDialogScaffold(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit,
    dismissLabel: String? = "取消",
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    CanvasAlertDialog(onDismiss = onDismiss, paneTitle = title) {
        Column(
            Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
            Text(
                title,
                // A-18：22sp 标题统一 +Bold700
                style = MaterialTheme.typography.titleLargeEmphasized
                    .copy(fontWeight = FontWeight.Bold),
            )
            content?.invoke()
            if (dismissLabel != null || confirmLabel != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (dismissLabel != null) {
                        OutlinedButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = onDismiss,
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                dismissLabel,
                                style = MaterialTheme.typography.labelLarge
                                    .copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                    if (confirmLabel != null && onConfirm != null) {
                        if (dismissLabel != null) {
                            Spacer(Modifier.width(8.dp))
                        }
                        Button(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                confirmLabel,
                                style = MaterialTheme.typography.labelLarge
                                    .copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 通用确认弹窗（安全确认/登出/清理/删除共用，M17）。
 * icon 按场景传（安全 play_circle、删除 delete、退出 logout…），
 * 默认 play_circle 对 v15 安全确认屏。
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String = "取消",
    icon: ImageVector = Symbols.Material.Rounded.Filled.PlayCircle,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    CanvasDialogScaffold(
        icon = icon,
        title = title,
        onDismiss = onDismiss,
        dismissLabel = dismissLabel,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
