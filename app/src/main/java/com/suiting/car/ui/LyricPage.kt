// 批5 经典半屏歌词页：右内容窗格歌词页，左播放器恒定（v14 经典歌词屏，
// 全屏已砍、无样式选择）。逐字高亮（已唱 primary、未唱 onSurface，
// .lyricpane p.cur .sung）、翻译/音译副行（.tr 15sp）、点行跳转、
// 偏移工具栏 -0.5s/重置/+0.5s（.toolbar toolbtn 48）、翻译开关与
// 字号/偏移联动批4 设置（PlayerPrefs 同一数据源）；无歌词/加载/错误
// 走共享状态同构（ContentCommon Empty/Loading/ErrorState）。
// 动效：行推进 spatial slow 弹簧 stiffness 200/damping 0.8（v15 expressive，裁决C3），
// 逐字高亮线性跟随时间轴（LyricParser.sungFraction）；用户手动滚动后
// 暂停自动跟随，点「回到当前行」恢复（经典歌词口径，防抢滚动）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Remove
import io.github.hlcaptain.symbols.material.rounded.vectors.RestartAlt
import io.github.hlcaptain.symbols.material.rounded.vectors.Translate
import io.github.hlcaptain.symbols.material.rounded.vectors.Tune
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.LyricLine
import com.suiting.car.player.LyricParser
import com.suiting.car.player.LyricStatus
import com.suiting.car.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
            while (true) {
                delay(50)
                interpolatedMs = basePosition +
                    (System.currentTimeMillis() - baseTime)
            }
        }
    }
    val adjustedPosition = interpolatedMs + state.lyricOffsetMs
    val currentIndex = LyricParser.indexAt(lines, adjustedPosition)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var followCurrent by remember(song?.hash) { mutableStateOf(true) }
    var programmaticScroll by remember { mutableStateOf(false) }

    // 行推进：当前行保持在窗格中部。根因修复：旧实现用
    // isScrollInProgress+当前行不在可视区判定手动滚动，中途打开歌词页
    // 程序动画途中当前行必然不在可视区，跟随被误关且动画随之取消，
    // 歌词停在顶部不再滚动。现程序滚动打标记，手动拖动靠指针观察。
    LaunchedEffect(currentIndex, followCurrent, lines.size) {
        if (followCurrent && currentIndex >= 0 && lines.isNotEmpty()) {
            programmaticScroll = true
            try {
                listState.animateScrollToItem(
                    index = (currentIndex - 2).coerceAtLeast(0),
                    scrollOffset = 0,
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
        Modifier.fillMaxSize().padding(start = 28.dp, end = 32.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
                Icon(
                    Symbols.Material.Rounded.Filled.Translate,
                    contentDescription = "翻译开关",
                    modifier = Modifier.size(28.dp),
                )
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
                CanvasDropdownMenu(expanded = tuneMenu, onDismissRequest = { tuneMenu = false }) {
                    listOf(0.7f, 0.85f, 1.0f, 1.15f, 1.3f, 1.5f).forEach { scale ->
                        CanvasDropdownMenuItem(
                            text = {
                                Text(
                                    style = MaterialTheme.typography.labelLarge,
                                    text = "字号 ${(scale * 100).toInt()}%" +
                                        if (scale == fontScale) "（当前）" else "",
                                )
                            },
                            onClick = {
                                tuneMenu = false
                                fontScale = scale
                                prefs.lyricFontScale = scale
                                onNotice("歌词字号 ${(scale * 100).toInt()}%")
                            },
                            modifier = Modifier.height(Contract.MENU_ROW_HEIGHT_DP.dp),
                        )
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                song == null -> EmptyState(
                    text = "还没有播放歌曲",
                    subtitle = "在首页或搜索选一首歌，这里显示歌词",
                )
                state.lyricStatus == LyricStatus.Loading && lines.isEmpty() ->
                    LoadingState("正在加载歌词…")
                state.lyricStatus == LyricStatus.Error && lines.isEmpty() ->
                    ErrorState(
                        message = state.lyricError?.let { "歌词加载失败：$it" }
                            ?: "歌词加载失败",
                        onRetry = { engine.retryLyric() },
                    )
                lines.isEmpty() -> EmptyState(
                    text = "纯音乐，请欣赏",
                    subtitle = "这首歌没有歌词",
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
                                                followCurrent = false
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
            if (!followCurrent && lines.isNotEmpty()) {
                FilledTonalButton(
                    onClick = {
                        followCurrent = true
                        scope.launch {
                            if (currentIndex >= 0) {
                                listState.animateScrollToItem(
                                    (currentIndex - 2).coerceAtLeast(0),
                                )
                            }
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomEnd)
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
            FilledTonalButton(
                onClick = {
                    engine.setLyricOffsetMs(
                        state.lyricOffsetMs - Contract.LYRIC_OFFSET_STEP_MS,
                    )
                    onNotice("歌词偏移 ${formatOffset(engine.state.value.lyricOffsetMs)}")
                },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(Symbols.Material.Rounded.Filled.Remove, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("歌词偏移 ${formatOffset(state.lyricOffsetMs)}", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    engine.setLyricOffsetMs(0L)
                    onNotice("歌词偏移已重置")
                },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("重置", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    engine.setLyricOffsetMs(
                        state.lyricOffsetMs + Contract.LYRIC_OFFSET_STEP_MS,
                    )
                    onNotice("歌词偏移 ${formatOffset(engine.state.value.lyricOffsetMs)}")
                },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(Symbols.Material.Rounded.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("+0.5s", style = MaterialTheme.typography.bodyMedium)
            }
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
            .clickable { onClick() },
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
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
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "lyricAlpha",
    )
    val baseSize = if (isCurrent) {
        Contract.LYRIC_CURRENT_FONT_SP
    } else {
        Contract.LYRIC_LINE_FONT_SP
    }
    val sungColor = MaterialTheme.colorScheme.primary
    val unsungColor = if (isCurrent) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val annotated = remember(line, isCurrent, adjustedPosition, nextTimeMs) {
        if (!isCurrent) {
            buildAnnotatedString { append(line.text) }
        } else {
            val sungChars = LyricParser.sungCharCount(
                line, adjustedPosition, nextTimeMs,
            )
            buildAnnotatedString {
                withStyle(SpanStyle(color = sungColor)) {
                    append(line.text.substring(0, sungChars))
                }
                withStyle(SpanStyle(color = unsungColor)) {
                    append(line.text.substring(sungChars))
                }
            }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .alpha(alpha)
            .clickable { onClick() }
            .padding(vertical = 6.dp),
    ) {
        Text(
            style = MaterialTheme.typography.bodyMedium,
            text = annotated,
            fontSize = (baseSize * fontScale).sp,
            lineHeight = (baseSize * fontScale * 1.5f).sp,
            fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = unsungColor,
        )
        val subLine = when {
            !translationOn -> null
            !line.translation.isNullOrEmpty() -> line.translation
            !line.romanization.isNullOrEmpty() -> line.romanization
            else -> null
        }
        if (subLine != null) {
            Text(
                style = MaterialTheme.typography.bodyMedium,
                text = subLine,
                fontSize = (Contract.LYRIC_TRANSLATION_FONT_SP * fontScale).sp,
                lineHeight = (Contract.LYRIC_TRANSLATION_FONT_SP * fontScale * 1.5f).sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
