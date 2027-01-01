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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.focusProperties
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
        state.entries.lastOrNull { it.visible }?.onDismiss()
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
            !entry.visible && transition.isIdle &&
                !transition.currentState && !transition.targetState
        }.collect { finished -> if (finished) onExitFinished() }
    }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (entry.visible) 0.42f else 0f,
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
    fun settleDrag(targetPx: Float, velocityPxPerSec: Float, after: () -> Unit = {}) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = dragOffsetPx,
                targetValue = targetPx,
                initialVelocity = velocityPxPerSec,
                animationSpec = motion.defaultSpatialSpec(),
            ) { value, _ -> dragOffsetPx = value.coerceAtLeast(0f) }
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
                    MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha),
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
                    enter = slideInVertically(
                        animationSpec = motion.defaultSpatialSpec(),
                    ) { it } + fadeIn(
                        animationSpec = motion.defaultEffectsSpec(),
                    ),
                    exit = slideOutVertically(
                        animationSpec = motion.defaultSpatialSpec(),
                    ) { it } + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Surface(
                        modifier = Modifier
                            .width(Contract.SHEET_WIDTH_DP.dp)
                            .heightIn(max = Contract.CANVAS_HEIGHT_DP.dp - 32.dp)
                            .onSizeChanged {
                                sheetHeightPx = it.height.toFloat()
                            }
                            .graphicsLayer { translationY = dragOffsetPx }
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
                                                    dragOffsetPx >
                                                        sheetHeightPx * 0.3f ||
                                                        velocity > 1200f
                                                if (shouldClose &&
                                                    entry.visible
                                                ) {
                                                    settleDrag(
                                                        targetPx = sheetHeightPx
                                                            .coerceAtLeast(
                                                                dragOffsetPx,
                                                            ),
                                                        velocityPxPerSec =
                                                            velocity,
                                                    ) { entry.onDismiss() }
                                                } else {
                                                    settleDrag(0f, velocity)
                                                }
                                            },
                                            onDragCancel = {
                                                settleDrag(0f, 0f)
                                            },
                                        ) { change, dragAmount ->
                                            if (entry.visible) {
                                                change.consume()
                                                velocityTracker.addPosition(
                                                    change.uptimeMillis,
                                                    change.position,
                                                )
                                                dragOffsetPx = (
                                                    dragOffsetPx + dragAmount
                                                    ).coerceAtLeast(0f)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(
                                            width = Contract
                                                .TOUCH_TARGET_MIN_DP.dp,
                                            height = 5.dp,
                                        )
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(
                                            MaterialTheme.colorScheme
                                                .outlineVariant,
                                        ),
                                )
                            }
                            entry.content()
                        }
                    }
                }
            }
            CanvasOverlayKind.Dialog -> {
                AnimatedVisibility(
                    visibleState = transition,
                    enter = fadeIn(
                        animationSpec = motion.defaultEffectsSpec(),
                    ) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = motion.defaultSpatialSpec(),
                    ),
                    exit = fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ) + scaleOut(
                        targetScale = 0.92f,
                        animationSpec = motion.defaultSpatialSpec(),
                    ),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Surface(
                        modifier = Modifier
                            .width(Contract.DIALOG_WIDTH_DP.dp)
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
    content: @Composable () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.width(Contract.MENU_WIDTH_DP.dp),
        shape = RoundedCornerShape(Contract.MENU_CORNER_DP.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        content = { content() },
    )
}

/**
 * 官方 SearchBar（高 56、full 圆角）：搜索页/详情内搜/设置搜索共用。
 * 外部 value 与 TextFieldState 双向同步（历史/联想点选回填）。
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
) {
    val searchBarState = rememberSearchBarState()
    val textFieldState = rememberTextFieldState(value)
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
                trailingIcon = if (onVoiceClick != null || value.isNotEmpty()) {
                    {
                        Row {
                            if (onVoiceClick != null) {
                                IconButton(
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
                            if (value.isNotEmpty()) {
                                IconButton(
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
                    }
                } else {
                    null
                },
            )
        },
        modifier = modifier.height(Contract.SEARCH_BAR_HEIGHT_DP.dp),
    )
}

/** 全站唯一加载指示实现：官方 LoadingIndicator（Expressive morph）。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CanvasLoadingIndicator(modifier: Modifier = Modifier) {
    LoadingIndicator(modifier = modifier)
}
