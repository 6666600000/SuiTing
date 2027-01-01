@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批5 经典半屏歌词页：右内容窗格歌词页，左播放器恒定（v14 经典歌词屏，
// 全屏已砍、无样式选择）。逐字高亮（已唱 primary、未唱 onSurface，
// .lyricpane p.cur .sung）、翻译/音译副行（.tr 15sp）、点行跳转、
// 偏移工具栏 -0.5s/重置/+0.5s（.toolbar toolbtn 48）、翻译开关与
// 字号/偏移联动批4 设置（PlayerPrefs 同一数据源）；无歌词/加载/错误
// 走共享状态同构（ContentCommon Empty/Loading/ErrorState）。
// 动效：行推进 spatial slow 弹簧 stiffness 200/damping 0.8（expressive
// 六档 slowSpatial，裁决C3；animateScrollToItem 无规格参数，经
// animateScrollToItemWithSpec 以 animateScrollBy 传规格等价落地），
// 逐字高亮线性跟随时间轴（LyricParser.sungFraction，边界字颜色羽化）；
// 当前行字号/字重 defaultSpatial 过渡。用户手动滚动后
// 暂停自动跟随，点「回到当前行」恢复（经典歌词口径，防抢滚动）。
package com.suiting.car.ui

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.FormatSize
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Remove
import io.github.hlcaptain.symbols.material.rounded.vectors.RestartAlt
import io.github.hlcaptain.symbols.material.rounded.vectors.Translate
import io.github.hlcaptain.symbols.material.rounded.vectors.Tune
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.LyricLine
import com.suiting.car.player.LyricParser
import com.suiting.car.player.LyricStatus
import com.suiting.car.player.PlayerEngine
import kotlin.math.roundToInt

@Composable
fun LyricPage(
    engine: PlayerEngine,
    onBack: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val state by engine.state.collectAsState()
    val context = LocalContext.current
    val prefs = remember { PlayerPrefs(context) }
    var translationOn by remember { mutableStateOf(prefs.lyricTranslation) }
    var fontScale by remember { mutableStateOf(prefs.lyricFontScale) }
    var tuneMenu by remember { mutableStateOf(false) }
    val song = state.current
    val lines = state.lyricLines
    // 逐字高亮位置插值：引擎 ticker 250ms 一跳，歌词页本地 50ms
    // 插值推进（播放中按墙钟补齐，暂停/跳转以引擎位置为准）。
    var interpolatedMs by remember(song?.hash) { mutableLongStateOf(state.positionMs) }
    LaunchedEffect(state.positionMs, state.isPlaying, song?.hash) {
        interpolatedMs = state.positionMs
        if (state.isPlaying) {
            val basePosition = state.positionMs
            val baseTime = System.currentTimeMillis()
            // B16：帧同步推进，不再 50ms 轮询 20fps
            while (true) {
                withFrameNanos { }
                interpolatedMs = basePosition +
                    (System.currentTimeMillis() - baseTime)
            }
        }
    }
    val adjustedPosition = interpolatedMs + state.lyricOffsetMs
    val currentIndex = LyricParser.indexAt(lines, adjustedPosition)
    val listState = rememberLazyListState()
    val motion = MaterialTheme.motionScheme
    var followCurrent by remember(song?.hash) { mutableStateOf(true) }
    val stopFollowing by rememberUpdatedState({ followCurrent = false })
    var programmaticScroll by remember { mutableStateOf(false) }

    // 行推进：当前行保持在窗格中部。根因修复：旧实现用
    // isScrollInProgress+当前行不在可视区判定手动滚动，中途打开歌词页
    // 程序动画途中当前行必然不在可视区，跟随被误关且动画随之取消，
    // 歌词停在顶部不再滚动。现程序滚动打标记，手动拖动靠指针观察。
    LaunchedEffect(currentIndex, followCurrent, lines.size) {
        if (followCurrent && currentIndex >= 0 && lines.isNotEmpty()) {
            programmaticScroll = true
            try {
                // 整窗格行推进 slowSpatial（expressive 200/0.8）
                listState.animateScrollToItemWithSpec(
                    index = (currentIndex - 2).coerceAtLeast(0),
                    animationSpec = motion.defaultSpatialSpec(),
                )
            } finally {
                programmaticScroll = false
            }
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !programmaticScroll) {
            followCurrent = false
        }
    }

    Column(
        Modifier.fillMaxSize().panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        // 页头 .pane-head：返回 tonal large 56 + 歌名 24/歌手 + 翻译/调节
        Row(
            Modifier.fillMaxWidth().heightIn(min = Contract.PANE_HEAD_MIN_HEIGHT_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TonalLargeIconButton(onClick = onBack, description = "返回") {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song?.name ?: "歌词",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song?.let {
                        listOf(it.singer, it.albumName)
                            .filter { part -> part.isNotEmpty() }
                            .joinToString(" — ")
                    } ?: "未播放",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TonalLargeIconButton(
                onClick = {
                    translationOn = !translationOn
                    prefs.lyricTranslation = translationOn
                    onNotice("歌词翻译${if (translationOn) "已开" else "已关"}")
                },
                description = "翻译开关",
                selected = translationOn,
            ) {
                // M1+A8：开实心/关描边 Crossfade；容器恒 tonal（M20）
                Crossfade(
                    targetState = translationOn,
                    animationSpec = MaterialTheme.motionScheme
                        .fastEffectsSpec(),
                    label = "translateIcon",
                ) { on ->
                    Icon(
                        if (on) {
                            Symbols.Material.Rounded.Filled.Translate
                        } else {
                            Symbols.Material.Rounded.Translate
                        },
                        contentDescription = "翻译开关",
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Box {
                TonalLargeIconButton(
                    onClick = { tuneMenu = true },
                    description = "歌词字号",
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.Tune,
                        contentDescription = "歌词字号",
                        modifier = Modifier.size(28.dp),
                    )
                }
                CanvasDropdownMenu(
                    expanded = tuneMenu,
                    onDismissRequest = { tuneMenu = false },
                ) {
                    listOf(0.7f, 0.85f, 1.0f, 1.15f, 1.3f, 1.5f)
                        .forEach { scale ->
                            CanvasMenuItem(
                                label = "字号 ${(scale * 100).toInt()}%",
                                icon = Symbols.Material.Rounded.Filled
                                    .FormatSize,
                                unselectedIcon = Symbols.Material.Rounded
                                    .FormatSize,
                                selected = scale == fontScale,
                                onClick = {
                                    tuneMenu = false
                                    fontScale = scale
                                    prefs.lyricFontScale = scale
                                    onNotice(
                                        "歌词字号 ${(scale * 100).toInt()}%",
                                    )
                                },
                            )
                        }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            // 四态残留补（批4包D）：无歌/加载/错误/纯音乐/歌词淡入淡出
            AnimatedStateContent(
                state = when {
                    song == null -> "noSong"
                    state.lyricStatus == LyricStatus.Loading &&
                        lines.isEmpty() -> "loading"
                    state.lyricStatus == LyricStatus.Error &&
                        lines.isEmpty() -> "error"
                    lines.isEmpty() -> "empty"
                    else -> "content"
                },
                modifier = Modifier.fillMaxSize(),
            ) { lyricState ->
            when (lyricState) {
                "noSong" -> EmptyState(
                    text = "还没有播放歌曲",
                    subtitle = "在首页或搜索选一首歌，这里显示歌词",
                    modifier = Modifier.fillMaxSize(),
                )
                "loading" ->
                    LoadingState("正在加载歌词…", Modifier.fillMaxSize())
                "error" ->
                    ErrorState(
                        message = state.lyricError?.let { "歌词加载失败：$it" }
                            ?: "歌词加载失败",
                        modifier = Modifier.fillMaxSize(),
                        onRetry = { engine.retryLyric() },
                    )
                "empty" -> EmptyState(
                    text = "纯音乐，请欣赏",
                    subtitle = "这首歌没有歌词",
                    modifier = Modifier.fillMaxSize(),
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                        .padding(horizontal = Contract.LYRIC_PANE_PADDING_DP.dp)
                        .pointerInput(song?.hash) {
                            // 观察用户纵向拖动（Initial pass 不消费，
                            // 列表滚动不受影响）：拖过触摸阈值即暂停跟随。
                            awaitPointerEventScope {
                                var downY = 0f
                                var tracking = false
                                while (true) {
                                    val event = awaitPointerEvent(
                                        PointerEventPass.Initial,
                                    )
                                    val change = event.changes.firstOrNull()
                                        ?: continue
                                    when {
                                        change.pressed && !change.previousPressed -> {
                                            downY = change.position.y
                                            tracking = true
                                        }
                                        change.pressed && tracking -> {
                                            if (kotlin.math.abs(
                                                    change.position.y - downY,
                                                ) > viewConfiguration.touchSlop
                                            ) {
                                                stopFollowing()
                                                tracking = false
                                            }
                                        }
                                        else -> tracking = false
                                    }
                                }
                            }
                        },
                    contentPadding = PaddingValues(vertical = 160.dp),
                    verticalArrangement = Arrangement.spacedBy(
                        Contract.LYRIC_LINE_GAP_DP.dp,
                    ),
                ) {
                    itemsIndexed(lines, key = { index, line -> "$index-${line.timeMs}" }) {
                        index, line ->
                        LyricRow(
                            line = line,
                            isCurrent = index == currentIndex,
                            isNear = kotlin.math.abs(index - currentIndex) == 1,
                            adjustedPosition = adjustedPosition,
                            nextTimeMs = lines.getOrNull(index + 1)?.timeMs,
                            fontScale = fontScale,
                            translationOn = translationOn,
                            onClick = {
                                // 点行跳转：seek 到行起点（偏移已含在显示位置，
                                // 跳转目标减偏移使高亮落在该行）
                                engine.seekTo(
                                    (line.timeMs - state.lyricOffsetMs)
                                        .coerceAtLeast(0),
                                )
                                followCurrent = true
                            },
                        )
                    }
                }
            }
            }
            // B1：「回到当前行」scale spatial + fade effects 显隐
            androidx.compose.animation.AnimatedVisibility(
                visible = !followCurrent && lines.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomEnd),
                // B23：fade 显隐，不 scale 从点长出
                enter = fadeIn(
                    animationSpec = motion.defaultEffectsSpec(),
                ),
                exit = fadeOut(
                    animationSpec = motion.fastEffectsSpec(),
                ),
            ) {
                FilledTonalButton(
                    // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        // B05：只置 followCurrent 由 effect 单路
                        // 滚动（旧版双路同目标互斥顿一下）
                        followCurrent = true
                    },
                    modifier = Modifier
                        .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("回到当前行", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // 偏移工具栏 .toolbar：-0.5s / 重置 / +0.5s（toolbtn 48，居中）
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = Contract.TOOLBAR_MIN_HEIGHT_DP.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // N11：首钮固定文案 -0.5s（旧版带当前偏移值、宽度
            // 随值跳）；当前偏移独立固定宽文本居中显示
            ToolButton(
                icon = Symbols.Material.Rounded.Filled.Remove,
                label = "-0.5s",
                onClick = {
                    engine.setLyricOffsetMs(
                        state.lyricOffsetMs - Contract.LYRIC_OFFSET_STEP_MS,
                    )
                    onNotice(
                        "歌词偏移 " +
                            formatOffset(engine.state.value.lyricOffsetMs),
                    )
                },
            )
            Text(
                "偏移 ${formatOffset(state.lyricOffsetMs)}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(96.dp),
            )
            ToolButton(
                icon = Symbols.Material.Rounded.Filled.RestartAlt,
                label = "重置",
                onClick = {
                    engine.setLyricOffsetMs(0L)
                    onNotice("歌词偏移已重置")
                },
            )
            Spacer(Modifier.width(8.dp))
            ToolButton(
                icon = Symbols.Material.Rounded.Filled.Add,
                label = "+0.5s",
                onClick = {
                    engine.setLyricOffsetMs(
                        state.lyricOffsetMs + Contract.LYRIC_OFFSET_STEP_MS,
                    )
                    onNotice(
                        "歌词偏移 " +
                            formatOffset(engine.state.value.lyricOffsetMs),
                    )
                },
            )
        }
    }
}

private fun formatOffset(offsetMs: Long): String =
    "%+.1fs".format(offsetMs / 1000f)

@Composable
private fun TonalLargeIconButton(
    onClick: () -> Unit,
    description: String,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.size(Contract.ICON_BUTTON_LARGE_DP.dp)
            .semantics { this.selected = selected }
            .clip(CircleShape)
            .pressClickable { onClick() },
        shape = CircleShape,
        // M20：翻译钮恒 tonal（secondaryContainer），选中靠
        // 图标实心/描边 + selected 语义，不切 primaryContainer
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun LyricRow(
    line: LyricLine,
    isCurrent: Boolean,
    isNear: Boolean,
    adjustedPosition: Long,
    nextTimeMs: Long?,
    fontScale: Float,
    translationOn: Boolean,
    onClick: () -> Unit,
) {
    // alpha 走 effects 轨（无过冲）：歌词行推进取 slowEffects
    // （官方 expressive 800/1.0）；旧版误用 spatialSlow 会过冲，自查 B 段纠轨。
    val targetAlpha = when {
        isCurrent -> 1f
        isNear -> 0.75f
        else -> 0.5f
    }
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "lyricAlpha",
    )
    // 当前行字号 21→30 / 字重 600→800 走 defaultSpatial 过渡，
    // 不硬跳致整列重排（字重中间值依赖可变字体，非可变时按档取近）
    val animatedBaseSize by animateFloatAsState(
        targetValue = if (isCurrent) {
            Contract.LYRIC_CURRENT_FONT_SP.toFloat()
        } else {
            Contract.LYRIC_LINE_FONT_SP.toFloat()
        },
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "lyricFontSize",
    )
    val animatedWeight by animateFloatAsState(
        targetValue = if (isCurrent) 800f else 600f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "lyricFontWeight",
    )
    val sungColor = MaterialTheme.colorScheme.primary
    // N11：远行单层 alpha——文字恒 onSurface，只靠行 alpha
    // 分层（旧版 onSurfaceVariant + alpha 双重压暗）
    val unsungColor = MaterialTheme.colorScheme.onSurface
    // remember 键含颜色：深浅切换不滞留旧色；非当前行不随
    // adjustedPosition 每 50ms 重建 annotated
    val annotated = if (!isCurrent) {
        remember(line) { buildAnnotatedString { append(line.text) } }
    } else {
        remember(
            line, adjustedPosition, nextTimeMs, sungColor, unsungColor,
        ) {
            // 逐字羽化：已唱字符数为小数，边界字按小数部分在
            // 未唱→已唱色间插值，不整字跳色
            val sungFloat = LyricParser.sungFraction(
                line, adjustedPosition, nextTimeMs,
            ) * line.text.length
            val wholeChars = sungFloat.toInt()
                .coerceIn(0, line.text.length)
            val boundaryFraction = (sungFloat - wholeChars)
                .coerceIn(0f, 1f)
            buildAnnotatedString {
                if (wholeChars > 0) {
                    withStyle(SpanStyle(color = sungColor)) {
                        append(line.text.substring(0, wholeChars))
                    }
                }
                if (wholeChars < line.text.length) {
                    if (boundaryFraction > 0f) {
                        withStyle(
                            SpanStyle(
                                color = lerp(
                                    unsungColor,
                                    sungColor,
                                    boundaryFraction,
                                ),
                            ),
                        ) {
                            append(line.text[wholeChars].toString())
                        }
                        if (wholeChars + 1 < line.text.length) {
                            withStyle(SpanStyle(color = unsungColor)) {
                                append(
                                    line.text.substring(wholeChars + 1),
                                )
                            }
                        }
                    } else {
                        withStyle(SpanStyle(color = unsungColor)) {
                            append(line.text.substring(wholeChars))
                        }
                    }
                }
            }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .heightIn(min = Contract.TOUCH_TARGET_MIN_DP.dp)
            .alpha(alpha)
            // H5 残留：歌词行 pressClickable + 圆角 clip
            .clip(RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp))
            .pressClickable { onClick() },
        // M20：行距恒 LYRIC_LINE_GAP_DP(6) 由列表 spacedBy 定，
        // 行内不再加 vertical padding 叠加成 18
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            style = MaterialTheme.typography.bodyMedium,
            text = annotated,
            fontSize = (animatedBaseSize * fontScale).sp,
            lineHeight = (animatedBaseSize * fontScale * 1.5f).sp,
            fontWeight = FontWeight(
                animatedWeight.roundToInt().coerceIn(100, 1000),
            ),
            color = unsungColor,
        )
        // N11：翻译/音译只当前行显示，非当前行不占高不重排
        val subLine = when {
            !translationOn || !isCurrent -> null
            !line.translation.isNullOrEmpty() -> line.translation
            !line.romanization.isNullOrEmpty() -> line.romanization
            else -> null
        }
        // B16：翻译副行展开+淡入，不硬 pop 推挤下行
        AnimatedVisibility(
            visible = subLine != null,
            enter = androidx.compose.animation.expandVertically(
                animationSpec = MaterialTheme.motionScheme
                    .defaultSpatialSpec(),
            ) + fadeIn(
                animationSpec = MaterialTheme.motionScheme
                    .defaultEffectsSpec(),
            ),
            exit = androidx.compose.animation.shrinkVertically(
                animationSpec = MaterialTheme.motionScheme
                    .fastSpatialSpec(),
            ) + fadeOut(
                animationSpec = MaterialTheme.motionScheme
                    .fastEffectsSpec(),
            ),
        ) {
            Text(
                style = MaterialTheme.typography.bodyMedium,
                text = subLine ?: "",
                fontSize = (Contract.LYRIC_TRANSLATION_FONT_SP * fontScale).sp,
                lineHeight = (Contract.LYRIC_TRANSLATION_FONT_SP * fontScale * 1.5f).sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 带 MotionScheme 规格滚到目标行：锁定版 foundation 的
 * LazyListState.animateScrollToItem(index, scrollOffset) 无
 * animationSpec 参数（走 foundation 默认规格），故以
 * animateScrollBy(value, animationSpec) 等价落地，落点与
 * animateScrollToItem(index, 0) 一致（目标行顶对齐含 contentPadding）。
 * 目标在可视区：按可见行 offset 差精确算距离；不在可视区（远跳）：
 * 先瞬时落到目标邻近（官方 animateScrollToItem 远跳同为先跳近再滚），
 * 等一帧布局后量测再弹簧滚入；落点校验偏差再修正一次。
 */
internal suspend fun LazyListState.animateScrollToItemWithSpec(
    index: Int,
    animationSpec: AnimationSpec<Float>,
) {
    if (index < 0) return
    val total = layoutInfo.totalItemsCount
    if (total == 0) {
        // 尚未布局（歌词刚加载首帧）：瞬时落位保定位，不丢初入滚动
        scrollToItem(index)
        return
    }
    val targetIndex = index.coerceAtMost(total - 1)
    if (layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
        val visible = layoutInfo.visibleItemsInfo
        val firstVisible = visible.firstOrNull()?.index
        if (firstVisible == null) {
            scrollToItem(targetIndex)
            return
        }
        if (targetIndex > firstVisible) {
            // 向下远跳：落到目标上方 3 行，目标进入可视区
            scrollToItem((targetIndex - 3).coerceAtLeast(0))
        } else {
            // 向上远跳：落到目标下方 3 行并下推约 4 行高，
            // 使目标行进入可视区上部再向上滚入
            val pitch = if (visible.size > 1) {
                (visible.last().offset - visible.first().offset).toFloat() /
                    (visible.size - 1)
            } else {
                visible.first().size.toFloat()
            }
            val approach = (targetIndex + 3).coerceAtMost(total - 1)
            scrollToItem(
                approach,
                -((approach - targetIndex + 1) * pitch).roundToInt(),
            )
        }
        withFrameNanos { }
    }
    scrollBySpecTo(targetIndex, animationSpec)
    // 落点校验：估算/过冲偏差时同规格修正，仍不可见则瞬时落位；
    // 目标已是首行但 offset 残留多为列表界钳制，不重复动画
    if (firstVisibleItemIndex != targetIndex ||
        firstVisibleItemScrollOffset > 8
    ) {
        if (layoutInfo.visibleItemsInfo.any { it.index == targetIndex }) {
            scrollBySpecTo(targetIndex, animationSpec)
        } else {
            scrollToItem(targetIndex)
        }
    }
}

/** 目标行可见时按 offset 差滚到顶对齐（与坐标系原点无关的距离公式）。 */
private suspend fun LazyListState.scrollBySpecTo(
    targetIndex: Int,
    animationSpec: AnimationSpec<Float>,
) {
    val visible = layoutInfo.visibleItemsInfo
    val first = visible.firstOrNull { it.index == firstVisibleItemIndex }
        ?: visible.firstOrNull() ?: return
    val target = visible.firstOrNull { it.index == targetIndex } ?: return
    val delta = (target.offset - first.offset).toFloat() -
        firstVisibleItemScrollOffset
    if (delta != 0f) animateScrollBy(delta, animationSpec)
}
