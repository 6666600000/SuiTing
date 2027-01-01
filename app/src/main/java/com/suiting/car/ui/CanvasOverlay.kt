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
package com.suiting.car.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.dialog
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
import kotlinx.coroutines.flow.distinctUntilChanged

enum class CanvasOverlayKind { Dialog, Sheet }

class CanvasOverlayEntry(
    val id: Int,
    val kind: CanvasOverlayKind,
    val onDismiss: () -> Unit,
    val content: @Composable () -> Unit,
)

/** overlay 栈：后开的在上层（弹窗可叠在抽屉上）。 */
class CanvasOverlayHostState {
    var entries by mutableStateOf<List<CanvasOverlayEntry>>(emptyList())
        private set

    fun upsert(entry: CanvasOverlayEntry) {
        entries = entries.filterNot { it.id == entry.id } + entry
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
    SideEffect { host.upsert(CanvasOverlayEntry(id, kind, onDismiss, content)) }
    DisposableEffect(host, id) {
        onDispose { host.remove(id) }
    }
}

/** 画布内底抽屉：scrim 覆盖整画布，抽屉贴画布底居中（宽 680）。 */
@Composable
fun CanvasBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    RegisterCanvasOverlay(CanvasOverlayKind.Sheet, onDismiss, content)
}

/** 画布内居中弹窗：宽 DIALOG_WIDTH_DP 440、圆角 extraLarge 28。 */
@Composable
fun CanvasAlertDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    RegisterCanvasOverlay(CanvasOverlayKind.Dialog, onDismiss, content)
}

/** Shell 画布根部渲染 overlay 栈（必须在 1280×720 画布 Box 内）。 */
@Composable
fun CanvasOverlayHost(state: CanvasOverlayHostState) {
    val motion = MaterialTheme.motionScheme
    // 模态返回键：有 overlay 时返回只关最上层，不穿透到页面返回
    // （本宿主后于 Shell BackHandler 注册，dispatcher 先派发到这里）。
    BackHandler(enabled = state.entries.isNotEmpty()) {
        state.entries.lastOrNull()?.onDismiss()
    }
    state.entries.forEach { entry ->
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { entry.onDismiss() },
            )
            when (entry.kind) {
                CanvasOverlayKind.Sheet -> {
                    AnimatedVisibility(
                        visible = true,
                        enter = slideInVertically(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) { it / 3 } + fadeIn(
                            animationSpec = motion.defaultEffectsSpec(),
                        ),
                        exit = slideOutVertically(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) { it / 3 } + fadeOut(
                            animationSpec = motion.fastEffectsSpec(),
                        ),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(Contract.SHEET_WIDTH_DP.dp)
                                .heightIn(max = Contract.CANVAS_HEIGHT_DP.dp - 32.dp)
                                .semantics { dialog() }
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
                                Box(
                                    Modifier
                                        .padding(top = 12.dp)
                                        .align(Alignment.CenterHorizontally)
                                        .size(
                                            width = Contract
                                                .TOUCH_TARGET_MIN_DP.dp,
                                            height = 5.dp,
                                        )
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(
                                            MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                )
                                entry.content()
                            }
                        }
                    }
                }
                CanvasOverlayKind.Dialog -> {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(animationSpec = motion.defaultEffectsSpec()),
                        exit = fadeOut(animationSpec = motion.fastEffectsSpec()),
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(Contract.DIALOG_WIDTH_DP.dp)
                                .semantics { dialog() }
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
