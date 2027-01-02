@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 画布内 overlay 宿主（自查 C 段）：弹窗/底抽屉锚定 1280×720 画布，
// 不再贴物理屏（手机竖屏 letterbox 时不落黑边区）。ModalBottomSheet/
// AlertDialog 是物理屏窗口，改为画布内 scrim + 居中弹窗（宽 440、
// 圆角 extraLarge 28）/ 底部抽屉（宽 SHEET_WIDTH_DP 680、顶圆角 28、
// 拖拽柄），形态对 v14 .dialog/.sheet/.scrim 稿面。菜单统一
// CanvasDropdownMenu（宽 300、圆角 medium 12）+ CanvasMenuItem
// （行高 MENU_ROW_HEIGHT_DP 48）绑定合同，不靠官方默认值漂移。
// 搜索框统一 CanvasSearchBar：官方 SearchBar + SearchBarDefaults.InputField
// （锁定 material3 1.5.0 签名：SearchBar(state,inputField,...)、
// InputField(textFieldState,searchBarState,onSearch,...)，类文件核实），
// 高 SEARCH_BAR_HEIGHT_DP 56、full 圆角为官方默认形态。
// 批3 overlay 动画地基（H1/H2/N1）：退场保留 entry 播完再 remove、
// scrim alpha effects 轨、弹窗 scale spatial、抽屉全高升起+柄区
// 48dp 真拖拽下拉关闭、paneTitle/遍历组/焦点出口隔离。
package com.suiting.car.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Clear
import io.github.hlcaptain.symbols.material.rounded.vectors.Mic
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

enum class CanvasOverlayKind { Dialog, Sheet }

/**
 * overlay 条目（批3 H1）：[visible] 与调用方挂载状态镜像——调用方
 * 卸载时宿主先置 false 播退场，播完才 remove，不再直接消失。
 * content/onDismiss/paneTitle 随调用方重组更新（upsert 原地刷新，
 * 不换对象，退场状态不被重组冲掉）。
 */
class CanvasOverlayEntry(
    val id: Int,
    val kind: CanvasOverlayKind,
    paneTitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    var paneTitle by mutableStateOf(paneTitle)
    var onDismiss: () -> Unit = onDismiss
    var content by mutableStateOf(content)
    var visible by mutableStateOf(true)
}

/** overlay 栈：后开的在上层（弹窗可叠在抽屉上）。 */
class CanvasOverlayHostState {
    var entries by mutableStateOf<List<CanvasOverlayEntry>>(emptyList())
        private set

    fun upsert(entry: CanvasOverlayEntry) {
        val existing = entries.firstOrNull { it.id == entry.id }
        if (existing == null) {
            entries = entries + entry
        } else {
            existing.paneTitle = entry.paneTitle
            existing.onDismiss = entry.onDismiss
            existing.content = entry.content
            // 调用方仍挂载即应可见（退场只由卸载触发，见 beginExit）
            existing.visible = true
        }
    }

    /** 调用方卸载：保留条目播退场，[CanvasOverlayHost] 播完后 remove。 */
    fun beginExit(id: Int) {
        entries.firstOrNull { it.id == id }?.visible = false
    }

    fun remove(id: Int) {
        entries = entries.filterNot { it.id == id }
    }
}

/** 返回键目标：最上层可见条目；全在退场时 null（拦截但 no-op）。 */
internal fun topVisibleOverlay(
    entries: List<CanvasOverlayEntry>,
): CanvasOverlayEntry? = entries.lastOrNull { it.visible }

/** 退场完成判定：不可见且 transition idle 且 current/target 皆 false。 */
internal fun overlayExitFinished(
    visible: Boolean,
    transitionIdle: Boolean,
    transitionCurrent: Boolean,
    transitionTarget: Boolean,
): Boolean =
    !visible && transitionIdle && !transitionCurrent && !transitionTarget

/**
 * 抽屉柄松手判定（B12 对官方）：锁定 Compose 1.5.0
 * BottomSheet PositionalThreshold=56dp、VelocityThreshold=
 * 125dp/s（jar 实查）；下拉过 56dp 或下甩过 125dp/s 关闭。
 * [sheetHeightPx] 保留参数供调用方/单测口径，不再按比例。
 */
internal fun sheetDragShouldClose(
    dragOffsetPx: Float,
    sheetHeightPx: Float,
    velocityPxPerSec: Float,
    density: Float = 1f,
): Boolean =
    dragOffsetPx > 56f * density ||
        velocityPxPerSec > 125f * density

/** 抽屉上拖阻力（官方 BoundaryDampening 口径）：负位移衰减。 */
internal fun sheetDragDisplayOffset(rawPx: Float): Float =
    if (rawPx < 0f) rawPx * 0.3f else rawPx

val LocalCanvasOverlay = compositionLocalOf<CanvasOverlayHostState?> { null }

private var nextOverlayId = 1

@Composable
private fun RegisterCanvasOverlay(
    kind: CanvasOverlayKind,
    paneTitle: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val host = LocalCanvasOverlay.current
    val id = remember { nextOverlayId++ }
    if (host == null) {
        // 无宿主（预览/测试）时就地渲染，不丢内容
        content()
        return
    }
    SideEffect {
        host.upsert(CanvasOverlayEntry(id, kind, paneTitle, onDismiss, content))
    }
    DisposableEffect(host, id) {
        // 批3 H1：卸载不直接 remove，宿主保留条目播完退场再移除
        onDispose { host.beginExit(id) }
    }
}

/** 画布内底抽屉：scrim 覆盖整画布，抽屉贴画布底居中（宽 680）。 */
@Composable
fun CanvasBottomSheet(
    onDismiss: () -> Unit,
    paneTitle: String = "底部抽屉",
    content: @Composable () -> Unit,
) {
    RegisterCanvasOverlay(CanvasOverlayKind.Sheet, paneTitle, onDismiss, content)
}

/**
 * 自适应底抽屉宿主（手机批3）：车机画布宿主在场走画布内抽屉
 * （宽 680 锚定画布，车机路径原样）；无画布宿主（手机壳）
 * 走官方 ModalBottomSheet（定稿 12/17/18 屏：拖拽柄 32×4、
 * 顶圆角 28 官方形态）。内容同一实现双端共用，不分叉。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveBottomSheet(
    onDismiss: () -> Unit,
    paneTitle: String = "底部抽屉",
    content: @Composable () -> Unit,
) {
    if (LocalCanvasOverlay.current != null) {
        CanvasBottomSheet(onDismiss, paneTitle, content)
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            shape = RoundedCornerShape(
                topStart = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                topEnd = Contract.SHAPE_EXTRA_LARGE_DP.dp,
            ),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        end = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        bottom = Contract.PHONE_PAGE_MARGIN_DP.dp,
                    ),
            ) { content() }
        }
    }
}

/** 画布内居中弹窗：宽 DIALOG_WIDTH_DP 440、圆角 extraLarge 28。 */
@Composable
fun CanvasAlertDialog(
    onDismiss: () -> Unit,
    paneTitle: String = "对话框",
    content: @Composable () -> Unit,
) {
    RegisterCanvasOverlay(CanvasOverlayKind.Dialog, paneTitle, onDismiss, content)
}

/** Shell 画布根部渲染 overlay 栈（必须在 1280×720 画布 Box 内）。 */
@Composable
fun CanvasOverlayHost(state: CanvasOverlayHostState) {
    // 模态返回键：有可见 overlay 时返回只关最上层，不穿透到页面返回
    // （本宿主后于 Shell BackHandler 注册，dispatcher 先派发到这里）。
    // 退场中仍拦截返回但无可见条目时 no-op（已在关闭路上）。
    BackHandler(enabled = state.entries.isNotEmpty()) {
        topVisibleOverlay(state.entries)?.onDismiss()
    }
    state.entries.forEach { entry ->
        key(entry.id) {
            OverlayEntry(entry) { state.remove(entry.id) }
        }
    }
}

/**
 * 单条 overlay（批3 H1/H2/N1）：入场/退场由 [MutableTransitionState]
 * 驱动，退场播完（idle 且 current/target 皆 false）才回调移除；
 * scrim alpha 走 effects 轨（入 default、退 fast，合同动效表
 * 「退场遮罩 effects fast」）；弹窗补 scale spatial、抽屉全高升起；
 * 遍历组 + 焦点出口 Cancel 做模态隔离（背景无障碍树隔离需
 * Shell 侧配合，见批3回报残留项）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun OverlayEntry(
    entry: CanvasOverlayEntry,
    onExitFinished: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val transition = remember { MutableTransitionState(false) }
    LaunchedEffect(entry.visible) { transition.targetState = entry.visible }
    LaunchedEffect(entry.id) {
        snapshotFlow {
            overlayExitFinished(
                visible = entry.visible,
                transitionIdle = transition.isIdle,
                transitionCurrent = transition.currentState,
                transitionTarget = transition.targetState,
            )
        }.collect { finished -> if (finished) onExitFinished() }
    }
    // O1 overlay 打开首焦点：入场即把焦点请求到 overlay 容器
    // （FocusRequester.requestFocus + focusable，Compose UI 官方
    // 焦点 API），键盘/读屏遍历从 overlay 内开始、不落在被遮
    // 背景；exit=Cancel 隔离保留。容器获焦不弹 IME（非文本框），
    // 关闭后焦点回落为系统默认（登记残留，不自创恢复栈）。
    val firstFocusRequester = remember { FocusRequester() }
    LaunchedEffect(entry.visible) {
        if (entry.visible) {
            // 等一帧：AnimatedVisibility 入场内容首帧后才挂载，
            // 焦点节点未挂载时 requestFocus 会抛异常被吞掉
            withFrameNanos { }
            runCatching { firstFocusRequester.requestFocus() }
        }
    }
    // B12：scrim 不透明度官方 32%（m3 elevation 页）；拖拽关闭
    // 过程按位移比例同步变淡（下方乘 dragFactor，不等退场）
    val scrimAlpha by animateFloatAsState(
        targetValue = if (entry.visible) 0.32f else 0f,
        animationSpec = if (entry.visible) {
            motion.defaultEffectsSpec()
        } else {
            motion.fastEffectsSpec()
        },
        label = "overlayScrim",
    )
    // 抽屉柄拖拽状态（批3 H2）：跟手直跟，松手 spatial 落位/关闭
    val scope = rememberCoroutineScope()
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }
    // pointerInput 捕获审计：同 id entry 更新 visible/onDismiss 走最新值；
    // motion/density 同样走最新（主题动效切换不拿旧规格 settle）
    val entryNow by rememberUpdatedState(entry)
    val motionNow by rememberUpdatedState(motion)
    val densityNow by rememberUpdatedState(LocalDensity.current.density)
    fun settleDrag(targetPx: Float, velocityPxPerSec: Float, after: () -> Unit = {}) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = dragOffsetPx,
                targetValue = targetPx,
                initialVelocity = velocityPxPerSec,
                animationSpec = motionNow.defaultSpatialSpec(),
                // B12：settle 不钳负值切过冲（上拖回弹可过冲）
            ) { value, _ -> dragOffsetPx = value }
            after()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
            .focusProperties { exit = { FocusRequester.Cancel } },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    MaterialTheme.colorScheme.scrim.copy(
                        alpha = scrimAlpha * if (
                            entry.kind == CanvasOverlayKind.Sheet &&
                            sheetHeightPx > 0f
                        ) {
                            1f - (dragOffsetPx / sheetHeightPx)
                                .coerceIn(0f, 1f)
                        } else {
                            1f
                        },
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    // 退场中只吞点击不重复触发关闭，防穿透下层误触
                    if (entry.visible) entry.onDismiss()
                },
        )
        when (entry.kind) {
            CanvasOverlayKind.Sheet -> {
                AnimatedVisibility(
                    visibleState = transition,
                    // B04/B12：bottom sheet 不叠 fade（Transitions
                    // 明文）；拖拽已落位屏外时 exit=None 单段退场，
                    // 不再二次整高 slideOut 空等约 500ms
                    enter = slideInVertically(
                        animationSpec = motion.defaultSpatialSpec(),
                    ) { it },
                    exit = if (
                        sheetHeightPx > 0f &&
                        dragOffsetPx >= sheetHeightPx
                    ) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) { it }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Surface(
                        modifier = Modifier
                            .width(Contract.SHEET_WIDTH_DP.dp)
                            .focusRequester(firstFocusRequester)
                            .focusable()
                            .heightIn(max = Contract.CANVAS_HEIGHT_DP.dp - 32.dp)
                            .onSizeChanged {
                                sheetHeightPx = it.height.toFloat()
                            }
                            .graphicsLayer {
                                translationY =
                                    sheetDragDisplayOffset(dragOffsetPx)
                            }
                            .semantics { dialog() }
                            .semantics { paneTitle = entry.paneTitle }
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null,
                            ) { /* 拦截空白点击，不穿透 scrim/下层 */ },
                        shape = RoundedCornerShape(
                            topStart = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            topEnd = Contract.SHAPE_EXTRA_LARGE_DP.dp,
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column {
                            // 柄区（批3 H2）：顶部 48dp 可交互区（官方
                            // bottom-sheet 无障碍口径），真下拉跟手关闭、
                            // 点按关闭，role=button；旧纯装饰柄已删。
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(Contract.TOUCH_TARGET_MIN_DP.dp)
                                    .semantics {
                                        role = Role.Button
                                        contentDescription = "下拉关闭"
                                    }
                                    .clickable(
                                        interactionSource = remember {
                                            MutableInteractionSource()
                                        },
                                        indication = null,
                                    ) {
                                        if (entry.visible) entry.onDismiss()
                                    }
                                    .pointerInput(entry.id) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                settleJob?.cancel()
                                                velocityTracker.resetTracking()
                                            },
                                            onDragEnd = {
                                                val velocity = velocityTracker
                                                    .calculateVelocity().y
                                                val shouldClose =
                                                    sheetDragShouldClose(
                                                        dragOffsetPx,
                                                        sheetHeightPx,
                                                        velocity,
                                                        densityNow,
                                                    )
                                                if (shouldClose &&
                                                    entryNow.visible
                                                ) {
                                                    settleDrag(
                                                        targetPx = sheetHeightPx
                                                            .coerceAtLeast(
                                                                dragOffsetPx,
                                                            ),
                                                        velocityPxPerSec =
                                                            velocity,
                                                    ) { entryNow.onDismiss() }
                                                } else {
                                                    settleDrag(0f, velocity)
                                                }
                                            },
                                            onDragCancel = {
                                                settleDrag(0f, 0f)
                                            },
                                        ) { change, dragAmount ->
                                            if (entryNow.visible) {
                                                change.consume()
                                                velocityTracker.addPosition(
                                                    change.uptimeMillis,
                                                    change.position,
                                                )
                                                // 上拖保留原始负位移，
                                                // 显示层衰减（阻力感）
                                                dragOffsetPx += dragAmount
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                // B12 官方柄：32×4dp onSurfaceVariant
                                // （锁定 Compose 1.5.0 jar 实查），
                                // 48dp 柄区触控不变
                                Box(
                                    Modifier
                                        .size(width = 32.dp, height = 4.dp)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(
                                            MaterialTheme.colorScheme
                                                .onSurfaceVariant,
                                        ),
                                )
                            }
                            // N16 抽屉内边距统一（v15 .sheet
                            // padding:16px 28px 28px）：横28/底28 由
                            // 宿主统一给，调用方不再自带 padding；
                            // 顶部 16 由柄区承载（柄区高48触控、
                            // 柄5居中，柄下距≈21，登记包C）。
                            Box(
                                Modifier.padding(
                                    start = 28.dp,
                                    end = 28.dp,
                                    bottom = 28.dp,
                                ),
                            ) {
                                entry.content()
                            }
                        }
                    }
                }
            }
            CanvasOverlayKind.Dialog -> {
                AnimatedVisibility(
                    visibleState = transition,
                    // B13：dialog 短 fade（Transitions：Android 避
                    // scale/z）；入出同 fastEffects 与 scrim 同步，
                    // 层次不断裂
                    enter = fadeIn(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    exit = fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Surface(
                        modifier = Modifier
                            .width(Contract.DIALOG_WIDTH_DP.dp)
                            .focusRequester(firstFocusRequester)
                            .focusable()
                            .semantics { dialog() }
                            .semantics { paneTitle = entry.paneTitle }
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null,
                            ) { /* 拦截空白点击，不穿透 scrim/下层 */ },
                        shape = RoundedCornerShape(
                            Contract.SHAPE_EXTRA_LARGE_DP.dp,
                        ),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        entry.content()
                    }
                }
            }
        }
    }
}

/**
 * 统一菜单容器（v15 .popmenu：宽 300、圆角 medium 12、底
 * surfaceContainer）。行形态唯一实现见 SharedComponents
 * CanvasMenuItem（M6/M16），旧 CanvasDropdownMenuItem 已删。
 */
@Composable
fun CanvasDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    // 批D 附录：手机歌曲菜单宽232，默认300车机不变
    widthDp: Int = Contract.MENU_WIDTH_DP,
    content: @Composable () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.width(widthDp.dp),
        shape = RoundedCornerShape(Contract.MENU_CORNER_DP.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        content = { content() },
    )
}

/**
 * 官方 SearchBar（高 56、full 圆角）：搜索页/详情内搜/设置搜索共用。
 * 外部 value 与 TextFieldState 双向同步（历史/联想点选回填）。
 * [autoFocus] 仅搜索页传 true（批4包D O1）：进入搜索页即
 * FocusRequester.requestFocus 落输入框并弹 IME；详情内搜/
 * 设置搜索不抢焦点（默认 false）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onVoiceClick: (() -> Unit)? = null,
    autoFocus: Boolean = false,
    // 批D 中5：手机设置搜索框高48，默认56车机/搜索页不变
    heightDp: Int = Contract.SEARCH_BAR_HEIGHT_DP,
) {
    val searchBarState = rememberSearchBarState()
    val textFieldState = rememberTextFieldState(value)
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { text -> onValueChange(text) }
    }
    LaunchedEffect(value) {
        if (textFieldState.text.toString() != value) {
            textFieldState.setTextAndPlaceCursorAtEnd(value)
        }
    }
    SearchBar(
        state = searchBarState,
        inputField = {
            SearchBarDefaults.InputField(
                textFieldState = textFieldState,
                searchBarState = searchBarState,
                onSearch = onSearch,
                placeholder = {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                leadingIcon = {
                    Icon(
                        Symbols.Material.Rounded.Filled.Search,
                        contentDescription = null,
                    )
                },
                // 批2 H7：传 onVoiceClick 时内置 mic48 + close48 并列
                // （搜索页语音收回框内）；不传参形态与旧版一致
                // （详情内搜/设置搜索只有 close）。
                // B24：trailing 常驻（空时宽 0），clear 展开动画才有入场
                trailingIcon = {
                        Row {
                            if (onVoiceClick != null) {
                                IconButton(
                                    // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                                    shapes = IconButtonDefaults.shapes(),
                                    onClick = onVoiceClick,
                                    modifier = Modifier.size(
                                        Contract.TOUCH_TARGET_MIN_DP.dp,
                                    ),
                                ) {
                                    Icon(
                                        Symbols.Material.Rounded.Filled.Mic,
                                        contentDescription = "语音搜索",
                                    )
                                }
                            }
                            // B24：clear 展开+淡入，mic 不跳位 48dp
                            AnimatedVisibility(
                                visible = value.isNotEmpty(),
                                enter = expandHorizontally(
                                    animationSpec = MaterialTheme
                                        .motionScheme.fastSpatialSpec(),
                                ) + fadeIn(
                                    animationSpec = MaterialTheme
                                        .motionScheme.fastEffectsSpec(),
                                ),
                                exit = shrinkHorizontally(
                                    animationSpec = MaterialTheme
                                        .motionScheme.fastSpatialSpec(),
                                ) + fadeOut(
                                    animationSpec = MaterialTheme
                                        .motionScheme.fastEffectsSpec(),
                                ),
                            ) {
                                IconButton(
                                    shapes = IconButtonDefaults.shapes(),
                                    onClick = {
                                        textFieldState
                                            .setTextAndPlaceCursorAtEnd("")
                                        onValueChange("")
                                    },
                                    modifier = Modifier.size(
                                        Contract.TOUCH_TARGET_MIN_DP.dp,
                                    ),
                                ) {
                                    Icon(
                                        Symbols.Material.Rounded.Filled.Clear,
                                        contentDescription = "清空",
                                    )
                                }
                            }
                        }
                },
            )
        },
        modifier = modifier
            .height(heightDp.dp)
            .focusRequester(focusRequester),
    )
}

/** 全站唯一加载指示实现：官方 LoadingIndicator（Expressive morph）。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CanvasLoadingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier = modifier)
}
