// 左固定播放器（批2 接真）：真封面/真进度/真控制、封面横滑切歌、
// 官方 LinearWavyProgressIndicator 波浪进度（S-18，轨高 6dp 在设计合同
// 5–8 档内）、队列底抽屉、音质档位菜单；歌词按钮开内容窗格半屏页。
// 规格：music-md3ex-car-design-v14.html 规格节 07/08（封面切歌 spatial
// default 横滑跟手松手落位；波浪已播 primary、未播 secondaryContainer）。
// 偏差保留：有机 blob 背衬、三柱均衡器动画（contract.json deviations）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Lyrics
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.DragHandle
import io.github.hlcaptain.symbols.material.rounded.vectors.Check
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.player.LyricParser
import com.suiting.car.player.PlayMode
import com.suiting.car.player.PlayerEngine
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Pause
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Repeat
import io.github.hlcaptain.symbols.material.rounded.vectors.RepeatOne
import io.github.hlcaptain.symbols.material.rounded.vectors.Shuffle
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipPrevious
import kotlin.math.roundToInt
import com.suiting.car.data.PlayerPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlayerPane(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onOpenLyrics: () -> Unit,
) {
    val state by engine.state.collectAsState()
    val song = state.current
    val account = LocalAccount.current
    val context = LocalContext.current
    val prefs = remember { PlayerPrefs(context) }
    val scope = rememberCoroutineScope()
    var isFavorite by remember(song?.hash) { mutableStateOf(false) }
    var favoriteBusy by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }

    // 收藏状态以账号「我喜欢」为真值（批4 同步，批2 本地态转真）
    LaunchedEffect(song?.hash, account?.isLoggedIn, account?.likedSongs) {
        isFavorite = if (song != null && account != null && account.isLoggedIn) {
            account.likedSongs.any { it.hash == song.hash } ||
                account.isFavorite(song)
        } else {
            false
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            onNotice(it)
            engine.clearError()
        }
    }

    Surface(
        modifier = Modifier.width(Contract.PLAYER_PANE_WIDTH_DP.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxSize().padding(
                start = Contract.PLAYER_PADDING_START_DP.dp,
                end = Contract.PLAYER_PADDING_END_DP.dp,
                top = Contract.PLAYER_PADDING_TOP_DP.dp,
                bottom = Contract.PLAYER_PADDING_BOTTOM_DP.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CoverWithSwipe(
                coverUrl = song?.cover().orEmpty(),
                isPlaying = state.isPlaying,
                hasSong = song != null,
                onSwipeNext = { if (!engine.next()) onNotice("已经是最后一首") },
                onSwipePrevious = { if (!engine.previous()) onNotice("已经是第一首") },
            )
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song?.name ?: "随听",
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song?.let { "${it.singer} · ${it.albumName}" } ?: Contract.SLOGAN,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        val current = song
                        if (current == null) {
                            onNotice("先选一首歌再收藏")
                        } else if (!favoriteBusy) {
                            favoriteBusy = true
                            scope.launch {
                                val message = account?.toggleFavorite(current)
                                    ?: "登录后才能收藏，点右上账号扫码登录"
                                isFavorite = account?.likedSongs
                                    ?.any { it.hash == current.hash } ?: isFavorite
                                onNotice(message)
                                favoriteBusy = false
                            }
                        }
                    },
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        if (isFavorite) Symbols.Material.Rounded.Filled.Favorite else Symbols.Material.Rounded.Filled.Favorite,
                        contentDescription = "收藏",
                        tint = if (isFavorite) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // 当前歌词行（准时行；经典半屏歌词页见 LyricPage）
            val currentLine = LyricParser.lineAt(
                state.lyricLines,
                state.positionMs + state.lyricOffsetMs,
            )
            Text(
                currentLine?.takeIf { it.isNotEmpty() } ?: " ",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize *
                        prefs.lyricFontScale,
                ),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            WavySeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                enabled = song != null,
                onSeek = { engine.seekTo(it) },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime((state.positionMs / 1000).toInt()), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    "-${formatTime(((state.durationMs - state.positionMs).coerceAtLeast(0) / 1000).toInt())}",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                IconButton(
                    onClick = {
                        engine.cycleMode()
                        onNotice(engine.state.value.mode.label)
                    },
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        when (state.mode) {
                            PlayMode.Sequence -> Symbols.Material.Rounded.Filled.Repeat
                            PlayMode.Shuffle -> Symbols.Material.Rounded.Filled.Shuffle
                            PlayMode.RepeatOne -> Symbols.Material.Rounded.Filled.RepeatOne
                        },
                        contentDescription = state.mode.label,
                        tint = if (state.mode == PlayMode.Sequence) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
                FilledTonalButton(
                    onClick = { if (!engine.previous()) onNotice("已经是第一首") },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipPrevious,
                        contentDescription = "上一首",
                        modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                    )
                }
                Button(
                    onClick = {
                        if (song == null) onNotice("先在搜索页选一首歌") else engine.togglePlay()
                    },
                    modifier = Modifier.size(Contract.PLAY_BUTTON_DP.dp),
                    shape = CircleShape,
                    // 清 contentPadding（自查 C 段：44 图标不被默认内边距挤压）
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        if (state.isPlaying) {
                            Symbols.Material.Rounded.Filled.Pause
                        } else {
                            Symbols.Material.Rounded.Filled.PlayArrow
                        },
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(44.dp),
                    )
                }
                FilledTonalButton(
                    onClick = { if (!engine.next()) onNotice("已经是最后一首") },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipNext,
                        contentDescription = "下一首",
                        modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                    )
                }
                Box {
                    TextButton(
                        onClick = { qualityMenu = true },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Icon(
                            Symbols.Material.Rounded.Filled.HighQuality,
                            contentDescription = null,
                            modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (state.qualityAuto) {
                                "自动·${state.actualQuality?.badge ?: "…"}"
                            } else {
                                state.actualQuality?.badge ?: state.quality.badge
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    CanvasDropdownMenu(expanded = qualityMenu, onDismissRequest = { qualityMenu = false }) {
                        // 自动档 + 当前档勾选（自查 C 段）
                        CanvasDropdownMenuItem(
                            text = { Text("自动（无损优先）", style = MaterialTheme.typography.labelLarge) },
                            leadingIcon = if (state.qualityAuto) {
                                {
                                    Icon(
                                        Symbols.Material.Rounded.Filled.Check,
                                        contentDescription = "当前档",
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                qualityMenu = false
                                engine.setQualityAuto(true)
                                onNotice("音质切到自动（无损优先逐档降）")
                            },
                        )
                        AudioQuality.entries.forEach { quality ->
                            CanvasDropdownMenuItem(
                                text = { Text("${quality.label} ${quality.badge}", style = MaterialTheme.typography.labelLarge) },
                                leadingIcon = if (
                                    !state.qualityAuto &&
                                    quality == state.quality
                                ) {
                                    {
                                        Icon(
                                            Symbols.Material.Rounded.Filled.Check,
                                            contentDescription = "当前档",
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    qualityMenu = false
                                    engine.setQuality(quality)
                                    onNotice("音质切到${quality.label}")
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = { showQueue = true },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(Symbols.Material.Rounded.Filled.QueueMusic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("队列 ${state.queue.size}", style = MaterialTheme.typography.labelLarge)
                }
                FilledTonalButton(
                    onClick = {
                        if (song == null) onNotice("先选一首歌再看歌词") else onOpenLyrics()
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.Lyrics,
                        contentDescription = null,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("歌词", style = MaterialTheme.typography.labelLarge)
                }
                FilledTonalButton(
                    onClick = { showEqualizer = true },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("音效", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    song == null -> "搜索选歌开始播放 · ${Contract.SLOGAN}"
                    state.isBuffering -> "缓冲中…"
                    else -> "${state.mode.label} · ${if (state.qualityAuto) "自动" else state.quality.label}" +
                        (state.actualQuality?.let { "（实际${it.label}）" } ?: "")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showQueue) {
        QueueSheet(
            engine = engine,
            onNotice = onNotice,
            onDismiss = { showQueue = false },
        )
    }
    if (showEqualizer) {
        EqualizerSheet(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onDismiss = { showEqualizer = false },
        )
    }
}

/** 封面横滑切歌：跟手位移，松手过阈值切歌、未过弹簧回位（spatial default 近似）。 */
@Composable
private fun CoverWithSwipe(
    coverUrl: String,
    isPlaying: Boolean,
    hasSong: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    // 位移走 spatial 轨：封面跟手/回位取 defaultSpatial
    // （官方 expressive 380/0.8），自查 B 段纠轨。
    val animatedX by animateFloatAsState(
        targetValue = dragX,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "coverSwipe",
    )
    val bitmap = rememberCoverBitmap(coverUrl)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.pointerInput(hasSong) {
            if (!hasSong) return@pointerInput
            detectHorizontalDragGestures(
                onDragEnd = {
                    val threshold = 64.dp.toPx()
                    when {
                        dragX < -threshold -> onSwipeNext()
                        dragX > threshold -> onSwipePrevious()
                    }
                    dragX = 0f
                },
                onDragCancel = { dragX = 0f },
            ) { _, dragAmount ->
                dragX = (dragX + dragAmount).coerceIn(-160.dp.toPx(), 160.dp.toPx())
            }
        },
    ) {
        BlobBackdrop(Modifier.size(Contract.COVER_SIZE_DP.dp))
        Surface(
            modifier = Modifier
                .size(Contract.COVER_SIZE_DP.dp)
                .offset { IntOffset(animatedX.roundToInt(), 0) },
            shape = RoundedCornerShape(Contract.COVER_CORNER_DP.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "专辑封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "随听",
                            style = MaterialTheme.typography.headlineLargeEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            Contract.SLOGAN,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(16.dp))
                        EqBars(isPlaying = isPlaying)
                    }
                }
            }
        }
    }
}

/** 封面位图加载（无图库依赖，IO 线程解码；失败回退品牌面）。 */
@Composable
private fun rememberCoverBitmap(url: String): ImageBitmap? {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    java.net.URL(url).openStream().use { input ->
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    return bitmap
}

/** 官方波浪进度 + 点按/拖动 seek。轨高 6dp（合同 5–8 档内）。 */
@Composable
private fun WavySeekBar(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction
        ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val density = LocalDensity.current
    val strokePx = with(density) { Contract.WAVY_TRACK_HEIGHT_DP.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Contract.TOUCH_TARGET_MIN_DP.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0) return@pointerInput
                detectTapGestures { offset ->
                    onSeek((offset.x / widthPx * durationMs).toLong().coerceIn(0, durationMs))
                }
            }
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeek((it * durationMs).toLong()) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        LinearWavyProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(12.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.secondaryContainer,
            stroke = Stroke(width = strokePx),
            trackStroke = Stroke(width = strokePx),
        )
    }
}

/**
 * 队列底抽屉（v14 队列屏 + 空队列屏，画布内 overlay 圆角 28、宽 680）：
 * 定位+多选无排序（队列顺序是信息）、当前曲不可选、批量下一首/移除、
 * 点曲播放不关抽屉、左上返回箭头关闭；拖拽柄拖动重排（自查 C 段，
 * 多选模式隐藏拖拽柄，当前曲可拖不打断播放）。
 */
@Composable
private fun QueueSheet(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by engine.state.collectAsState()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selecting by remember { mutableStateOf(false) }
    var selectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }

    // 打开时定位到当前曲
    LaunchedEffect(Unit) {
        if (state.currentIndex > 0) {
            listState.scrollToItem((state.currentIndex - 2).coerceAtLeast(0))
        }
    }

    CanvasBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(Symbols.Material.Rounded.Filled.ArrowBack, contentDescription = "关闭队列")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "播放队列",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Text(
                        if (state.queue.isEmpty()) {
                            "空"
                        } else {
                            "${state.queue.size} 首 · ${state.mode.label}" +
                                if (selecting) " · 已选 ${selectedIndices.size} 首" else ""
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.queue.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            if (state.currentIndex < 0) {
                                onNotice("当前没有播放歌曲")
                            } else {
                                scope.launch {
                                    listState.animateScrollToItem(
                                        (state.currentIndex - 2).coerceAtLeast(0),
                                    )
                                }
                            }
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("定位", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(
                        onClick = {
                            selecting = !selecting
                            selectedIndices = emptySet()
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text(if (selecting) "完成" else "多选", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (state.queue.isEmpty()) {
                EmptyState(text = "队列是空的", subtitle = "点任意歌曲开始播放")
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(
                        state.queue,
                        key = { index, song -> "${song.hash}_$index" },
                    ) { index, song ->
                        val current = index == state.currentIndex
                        val selected = index in selectedIndices
                        var dragOffsetY by remember(index, song.hash) {
                            mutableFloatStateOf(0f)
                        }
                        val density = LocalDensity.current
                        val rowHeightPx = with(density) { 74.dp.toPx() }
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (selecting) {
                                    if (current) {
                                        onNotice("当前曲不可选")
                                    } else {
                                        selectedIndices = if (selected) {
                                            selectedIndices - index
                                        } else {
                                            selectedIndices + index
                                        }
                                    }
                                } else {
                                    // 点曲播放不关抽屉（KuPlay 口径）
                                    engine.playAt(index)
                                }
                            },
                            shape = RoundedCornerShape(
                                topStart = if (index == 0) {
                                    Contract.SHAPE_LARGE_DP.dp
                                } else {
                                    Contract.SHAPE_MEDIUM_DP.dp
                                },
                                topEnd = if (index == 0) {
                                    Contract.SHAPE_LARGE_DP.dp
                                } else {
                                    Contract.SHAPE_MEDIUM_DP.dp
                                },
                                bottomStart = if (
                                    index == state.queue.lastIndex
                                ) {
                                    Contract.SHAPE_LARGE_DP.dp
                                } else {
                                    Contract.SHAPE_MEDIUM_DP.dp
                                },
                                bottomEnd = if (
                                    index == state.queue.lastIndex
                                ) {
                                    Contract.SHAPE_LARGE_DP.dp
                                } else {
                                    Contract.SHAPE_MEDIUM_DP.dp
                                },
                            ),
                            color = if (current) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        ) {
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = song.name,
                                        style = if (current) {
                                            MaterialTheme.typography
                                                .titleMediumEmphasized
                                        } else {
                                            MaterialTheme.typography.titleMedium
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        style = MaterialTheme.typography.bodyMedium,
                                        text = if (current) {
                                            "${song.singer} · 当前曲"
                                        } else {
                                            song.singer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingContent = if (!selecting) {
                                    {
                                        // 拖拽柄（自查 C 段）：纵向拖动按行高
                                        // 74dp 换算目标位，松手落位重排。
                                        Box(
                                            Modifier
                                                .size(
                                                    Contract
                                                        .TOUCH_TARGET_MIN_DP.dp,
                                                )
                                                .offset {
                                                    IntOffset(
                                                        0,
                                                        dragOffsetY.roundToInt(),
                                                    )
                                                }
                                                .pointerInput(index) {
                                                    detectVerticalDragGestures(
                                                        onDragEnd = {
                                                            val delta = (
                                                                dragOffsetY /
                                                                    rowHeightPx
                                                                ).toInt()
                                                            val target = (
                                                                index + delta
                                                                ).coerceIn(
                                                                    0,
                                                                    state.queue
                                                                        .lastIndex,
                                                                )
                                                            dragOffsetY = 0f
                                                            if (target != index) {
                                                                engine
                                                                    .moveQueueItem(
                                                                        index,
                                                                        target,
                                                                    )
                                                                onNotice(
                                                                    "已移动到第" +
                                                                        "${target + 1}首",
                                                                )
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            dragOffsetY = 0f
                                                        },
                                                    ) { change, amount ->
                                                        change.consume()
                                                        dragOffsetY += amount
                                                    }
                                                },
                                            contentAlignment =
                                                Alignment.Center,
                                        ) {
                                            Icon(
                                                Symbols.Material.Rounded
                                                    .Filled.DragHandle,
                                                contentDescription = "拖动重排",
                                                tint = MaterialTheme
                                                    .colorScheme
                                                    .onSurfaceVariant,
                                            )
                                        }
                                    }
                                } else {
                                    {
                                        Checkbox(
                                            checked = selected,
                                            onCheckedChange = {
                                                if (current) {
                                                    onNotice("当前曲不可选")
                                                } else {
                                                    selectedIndices = if (selected) {
                                                        selectedIndices - index
                                                    } else {
                                                        selectedIndices + index
                                                    }
                                                }
                                            },
                                            enabled = !current,
                                        )
                                    }
                                } else {
                                    null
                                },
                                trailingContent = {
                                    if (current) {
                                        EqBars(isPlaying = state.isPlaying)
                                    } else {
                                        Text(formatTime(song.duration.toInt()), style = MaterialTheme.typography.bodyMedium)
                                    }
                                },
                            )
                        }
                    }
                }
                if (selecting) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(
                            onClick = {
                                engine.moveQueueToNext(selectedIndices)
                                onNotice("已移到下一首 ${selectedIndices.size} 首")
                                selectedIndices = emptySet()
                                selecting = false
                            },
                            enabled = selectedIndices.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("下一首", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                val removed =
                                    engine.removeQueueIndices(selectedIndices)
                                onNotice("已从队列移除 $removed 首")
                                selectedIndices = emptySet()
                                selecting = false
                            },
                            enabled = selectedIndices.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("移除", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

internal fun formatTime(totalSec: Int): String {
    val sec = totalSec.coerceAtLeast(0)
    return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
}

/** 偏差保留：有机 blob 形状（contract.json deviations）。 */
@Composable
private fun BlobBackdrop(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.tertiaryContainer
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.52f, h * 0.02f)
            cubicTo(w * 0.82f, h * 0.00f, w * 1.00f, h * 0.24f, w * 0.97f, h * 0.52f)
            cubicTo(w * 0.94f, h * 0.82f, w * 0.76f, h * 1.00f, w * 0.46f, h * 0.98f)
            cubicTo(w * 0.18f, h * 0.96f, w * 0.00f, h * 0.78f, w * 0.03f, h * 0.48f)
            cubicTo(w * 0.06f, h * 0.18f, w * 0.24f, h * 0.04f, w * 0.52f, h * 0.02f)
            close()
        }
        drawPath(path, color)
        drawCircle(color, radius = w * 0.05f, center = Offset(w * 0.94f, h * 0.10f))
    }
}
