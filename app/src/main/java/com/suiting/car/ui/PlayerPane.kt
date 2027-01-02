@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 左固定播放器（批2 接真）：真封面/真进度/真控制、封面横滑切歌、
// 官方 LinearWavyProgressIndicator 波浪进度（C 方案高10/线宽4/
// 波长40，gap/stop 归零为用户定版偏差登记；material3 无带
// thumb 的 wavy slider，Slider 竖线 thumb 4×24 叠加）、队列
// 底抽屉、音质档位菜单（工具行 tile）；歌词按钮开内容窗格
// 半屏页。切歌封面/标题同帧直换禁 Crossfade（重影禁令，
// 全站 Crossfade 仅状态图标八处登记 H10）。
// 规格：music-md3ex-car-design-v15.html 首页屏 + CSS（.player 384
// padding28/4/24/24、封面320 r28（NOW PLAYING 药丸已按用户
// 要求去掉）、p-title/p-prog/p-tools 宽336、controls
// mode48/side56/play80 图标40/side56/mode48 gap12 总宽336、
// p-tools 四竖排 tile 高64 圆角16 surfaceContainerLow）。
// 播放键 80 为 2027-01-01 更正（旧登记 88 为误登记偏差，
// 见 contract.json registeredGaps）。
// 偏差保留：有机 blob 背衬、三柱均衡器动画（contract.json deviations）。
package com.suiting.car.ui

import androidx.compose.foundation.gestures.animateScrollBy

import androidx.compose.ui.zIndex

import com.suiting.car.ui.theme.LocalReducedMotion

import androidx.compose.ui.semantics.setProgress

import androidx.compose.material3.WavyProgressIndicatorDefaults

import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.Lyrics
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.Checklist
import io.github.hlcaptain.symbols.material.rounded.vectors.DragHandle
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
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
import kotlin.math.abs
import kotlin.math.roundToInt
import com.suiting.car.data.PlayerPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 关键动作触觉档（批4包D L9，纯函数单测覆盖）。 */
internal enum class KeyHapticAction { Play, Skip, Favorite, Mode }

/**
 * 触觉强弱映射（L9）：播放/收藏为确认动作走强档
 * （HapticFeedbackType.LongPress），切歌/模式为轻 tick
 * （TextHandleMove）；Compose UI 官方两档，不用 Vibrator
 * 自研波形，系统触觉开关自动生效。只在动作真生效时触发
 * （无歌/已到首尾/收藏忙碌不震）。
 */
internal fun keyHapticStrong(action: KeyHapticAction): Boolean =
    action == KeyHapticAction.Play ||
        action == KeyHapticAction.Favorite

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
    // L9 关键动作触觉（LocalHapticFeedback 官方入口）
    val haptics = LocalHapticFeedback.current
    fun keyHaptic(action: KeyHapticAction) {
        haptics.performHapticFeedback(
            if (keyHapticStrong(action)) {
                HapticFeedbackType.LongPress
            } else {
                HapticFeedbackType.TextHandleMove
            },
        )
    }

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

    // 播放器列总高（合同）：28+320+20+标题52+12+prog64
    // （wave 触控48+times16）+12+80+16+64+24 = 692 ≤ 720。
    Surface(
        modifier = Modifier.width(Contract.PLAYER_PANE_WIDTH_DP.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxSize().padding(
                start = Contract.PLAYER_PADDING_START_DP.dp,
                end = Contract.PLAYER_PADDING_END_DP.dp,
                top = Contract.PLAYER_PADDING_TOP_DP.dp,
                bottom = Contract.PLAYER_PADDING_BOTTOM_DP.dp,
            ),
        ) {
            // 邻位用引擎真实 prev/next（随机预抽/列表循环绕回），
            // 预览与落位一致；守卫身份用 entryId 不用封面 URL
            // 邻位兜底：引擎邻位未刷新（-1）但队列有相邻曲时
            // 用相邻曲预览，否则 hasNext=false 拖拽被 0.35 阻力
            // 衰减、松手不切歌，滑动动画像被改没了
            val prevIdx = state.previousIndex.takeIf { it >= 0 }
                ?: (state.currentIndex - 1)
            val nextIdx = state.nextIndex.takeIf { it >= 0 }
                ?: (state.currentIndex + 1)
            CoverWithSwipe(
                coverUrl = song?.cover().orEmpty(),
                previousCoverUrl = state.queue
                    .getOrNull(prevIdx)?.cover().orEmpty(),
                nextCoverUrl = state.queue
                    .getOrNull(nextIdx)?.cover().orEmpty(),
                fillPreviousCoverUrl = state.queue
                    .getOrNull(prevIdx - 1)?.cover().orEmpty(),
                fillNextCoverUrl = state.queue
                    .getOrNull(nextIdx + 1)?.cover().orEmpty(),
                centerEntryId = state.queueEntryIds
                    .getOrNull(state.currentIndex),
                // C-M05：预加载扩到 ±2，连滑不冷下载
                preloadUrls = (-2..2).mapNotNull { offset ->
                    state.queue.getOrNull(state.currentIndex + offset)
                        ?.cover()?.takeIf { it.isNotEmpty() }
                },
                hasPrevious = prevIdx in state.queue.indices,
                hasNext = nextIdx in state.queue.indices,
                isPlaying = state.isPlaying,
                hasSong = song != null,
                onSwipeNext = {
                    val moved = engine.next()
                    if (moved) {
                        keyHaptic(KeyHapticAction.Skip)
                    } else {
                        onNotice("已经是最后一首")
                    }
                    moved
                },
                onSwipePrevious = {
                    // 滑动强制真换曲：>3s 不回开头，封面轮转不脱节
                    val moved = engine.previousTrack()
                    if (moved) {
                        keyHaptic(KeyHapticAction.Skip)
                    } else {
                        onNotice("已经是第一首")
                    }
                    moved
                },
            )
            // .p-title：margin-top20、宽336、gap8；b24/700 + span14；
            // 喜欢键 iconbtn tonal 圆形 48（合同无歌词行，歌词在歌词页）。
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.width(Contract.PLAYER_INNER_WIDTH_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 标题切歌同帧直换（2027-01-01 用户：Crossfade
                // 新旧重影即「闪一下」，切歌路径禁淡入淡出）
                val (title, subtitle) = song?.let {
                    it.name to listOf(it.singer, it.albumName)
                        .filter { part -> part.isNotEmpty() }
                        .joinToString(" · ")
                } ?: ("随听" to Contract.SLOGAN)
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmallEmphasized
                            .copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalIconButton(
                    // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                    shapes = IconButtonDefaults.shapes(),
                    onClick = {
                        val current = song
                        if (current == null) {
                            onNotice("先选一首歌再收藏")
                        } else if (!favoriteBusy) {
                            keyHaptic(KeyHapticAction.Favorite)
                            favoriteBusy = true
                            scope.launch {
                                try {
                                    val message = account
                                        ?.toggleFavorite(current)
                                        ?: "登录后才能收藏，点右上账号扫码登录"
                                    // C-L06：回写前核当前曲未变，
                                    // 旧结果不串新歌心形
                                    if (engine.state.value.current
                                            ?.hash == current.hash
                                    ) {
                                        isFavorite = account?.likedSongs
                                            ?.any {
                                                it.hash == current.hash
                                            } ?: isFavorite
                                    }
                                    onNotice(message)
                                } finally {
                                    favoriteBusy = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    // M1+A8+B07：tint 在 Crossfade 外按外层状态
                    // 动画（分支内恒定是假动画），图标交叉淡入
                    val favoriteTint by animateColorAsState(
                        targetValue = if (isFavorite) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme
                                .onSecondaryContainer
                        },
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "favoriteTint",
                    )
                    Crossfade(
                        targetState = isFavorite,
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "favoriteIcon",
                    ) { favorite ->
                        Icon(
                            if (favorite) {
                                Symbols.Material.Rounded.Filled.Favorite
                            } else {
                                Symbols.Material.Rounded.Favorite
                            },
                            contentDescription = null,
                            tint = favoriteTint,
                        )
                    }
                }
            }
            // .p-prog：宽336、margin-top12；wave 高28 + times 12/600
            Spacer(Modifier.height(12.dp))
            WavySeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying && !state.isBuffering,
                enabled = song != null,
                onSeek = { engine.seekTo(it) },
            )
            Row(Modifier.width(Contract.PLAYER_INNER_WIDTH_DP.dp)) {
                Text(
                    formatTime((state.positionMs / 1000).toInt()),
                    style = MaterialTheme.typography.labelMedium
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "-${formatTime(((state.durationMs - state.positionMs).coerceAtLeast(0) / 1000).toInt())}",
                    style = MaterialTheme.typography.labelMedium
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // .controls：mode48(shuffle)/side56/play80(图标40)/side56/
            // mode48(repeat)，gap12，总宽336；选中 primary + 底部 4dp 圆点。
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.width(Contract.PLAYER_INNER_WIDTH_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModeButton(
                    icon = Symbols.Material.Rounded.Filled.Shuffle,
                    unselectedIcon = Symbols.Material.Rounded.Shuffle,
                    label = PlayMode.Shuffle.label,
                    selected = state.mode == PlayMode.Shuffle,
                    onClick = {
                        // C-M15：退出随机恢复进入前模式
                        engine.toggleShuffle()
                        keyHaptic(KeyHapticAction.Mode)
                        onNotice(engine.state.value.mode.label)
                    },
                )
                FilledTonalButton(
                    onClick = {
                        if (engine.previous()) {
                            keyHaptic(KeyHapticAction.Skip)
                        } else {
                            onNotice("已经是第一首")
                        }
                    },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    // B08 官方 pressed morph（静止正圆）
                    shapes = ButtonDefaults.shapes(shape = CircleShape),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipPrevious,
                        contentDescription = "上一首",
                        modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                    )
                }
                // M3：primaryContainer 底 + blob↔正圆 morph——
                // 暂停态有机 blob、播放态正圆，expressive spatial
                // 弹簧驱动 BlobCircleShape progress；图标 Crossfade
                // B21：减少动效停装饰 morph，直达终态形
                val reducedMotion = LocalReducedMotion.current
                val playMorph by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1f else 0f,
                    animationSpec = if (reducedMotion) {
                        androidx.compose.animation.core.snap()
                    } else {
                        MaterialTheme.motionScheme.defaultSpatialSpec()
                    },
                    label = "playButtonMorph",
                )
                FilledTonalButton(
                    onClick = {
                        if (song == null) {
                            onNotice("先在搜索页选一首歌")
                        } else {
                            engine.togglePlay()
                            keyHaptic(KeyHapticAction.Play)
                        }
                    },
                    modifier = Modifier.size(Contract.PLAY_BUTTON_DP.dp)
                        .semantics {
                            contentDescription = if (state.isPlaying) {
                                "暂停"
                            } else {
                                "播放"
                            }
                        },
                    shape = BlobCircleShape(circleProgress = playMorph),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme
                            .primaryContainer,
                        contentColor = MaterialTheme.colorScheme
                            .onPrimaryContainer,
                    ),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Crossfade(
                        targetState = state.isPlaying,
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "playPauseIcon",
                    ) { playing ->
                        Icon(
                            if (playing) {
                                Symbols.Material.Rounded.Filled.Pause
                            } else {
                                Symbols.Material.Rounded.Filled.PlayArrow
                            },
                            contentDescription = null,
                            modifier = Modifier.size(
                                Contract.PLAY_ICON_DP.dp,
                            ),
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (engine.next()) {
                            keyHaptic(KeyHapticAction.Skip)
                        } else {
                            onNotice("已经是最后一首")
                        }
                    },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    // B08 官方 pressed morph（静止正圆）
                    shapes = ButtonDefaults.shapes(shape = CircleShape),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipNext,
                        contentDescription = "下一首",
                        modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                    )
                }
                ModeButton(
                    icon = if (state.mode == PlayMode.RepeatOne) {
                        Symbols.Material.Rounded.Filled.RepeatOne
                    } else {
                        Symbols.Material.Rounded.Filled.Repeat
                    },
                    unselectedIcon = if (state.mode == PlayMode.RepeatOne) {
                        Symbols.Material.Rounded.RepeatOne
                    } else {
                        Symbols.Material.Rounded.Repeat
                    },
                    label = state.mode.label,
                    selected = state.mode == PlayMode.RepeatOne ||
                        state.mode == PlayMode.RepeatAll,
                    onClick = {
                        // C-M15：循环钮不丢随机历史
                        engine.toggleRepeat()
                        keyHaptic(KeyHapticAction.Mode)
                        onNotice(engine.state.value.mode.label)
                    },
                )
            }
            // .p-tools：宽336、gap8、margin-top16；四竖排 tile
            // （队列/音质/歌词/音效）高64、圆角16、surfaceContainerLow、
            // icon24 上 + label12 下，音质 label primary 色加粗。
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.width(Contract.PLAYER_INNER_WIDTH_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.QueueMusic,
                    unselectedIcon = Symbols.Material.Rounded.QueueMusic,
                    selected = showQueue,
                    label = if (state.queue.isEmpty()) {
                        "队列"
                    } else {
                        "队列 ${state.queue.size}"
                    },
                    modifier = Modifier.weight(1f),
                    onClick = { showQueue = true },
                )
                Box(Modifier.weight(1f)) {
                    val qualityShort = (state.actualQuality ?: state.quality)
                        .label.removeSuffix("音质")
                    ToolTile(
                        icon = Symbols.Material.Rounded.Filled.HighQuality,
                        unselectedIcon = Symbols.Material.Rounded
                            .HighQuality,
                        selected = qualityMenu,
                        label = if (state.qualityAuto) {
                            if (state.actualQuality == null) {
                                "自动"
                            } else {
                                "自动·$qualityShort"
                            }
                        } else {
                            qualityShort
                        },
                        labelPrimary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { qualityMenu = true },
                    )
                    CanvasDropdownMenu(
                        expanded = qualityMenu,
                        onDismissRequest = { qualityMenu = false },
                    ) {
                        QualityMenuItems(
                            current = state.quality,
                            auto = state.qualityAuto,
                            onSelectAuto = {
                                qualityMenu = false
                                engine.setQualityAuto(true)
                                onNotice("音质已设为自动，重新取流中")
                            },
                            onSelect = { quality ->
                                qualityMenu = false
                                engine.setQuality(quality)
                                onNotice("音质已设为${quality.label}，重新取流中")
                            },
                        )
                    }
                }
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.Lyrics,
                    unselectedIcon = Symbols.Material.Rounded.Lyrics,
                    label = "歌词",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (song == null) onNotice("先选一首歌再看歌词") else onOpenLyrics()
                    },
                )
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.GraphicEq,
                    unselectedIcon = Symbols.Material.Rounded.GraphicEq,
                    selected = showEqualizer,
                    label = "音效",
                    modifier = Modifier.weight(1f),
                    onClick = { showEqualizer = true },
                )
            }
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

/**
 * .controls .mode：48 圆、icon24；选中 primary + 底部 4dp 圆点
 * （bottom:4）。批4 M1 未选描边/选中实心 Crossfade、O3 toggleable
 * 选中语义（Role.Switch 读屏报开关态）、A8 tint 动画 + 圆点
 * scale/fade 显隐（spatial/effects 分轨）。
 */
@Composable
private fun ModeButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    unselectedIcon: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    val motion = MaterialTheme.motionScheme
    Box(
        Modifier
            .size(Contract.MODE_BUTTON_DP.dp)
            .pressScale(source)
            .toggleable(
                interactionSource = source,
                indication = LocalIndication.current,
                value = selected,
                role = Role.Switch,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        // B07：tint 外层动画，分支内不假动画
        val modeTint by animateColorAsState(
            targetValue = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = motion.fastEffectsSpec(),
            label = "modeTint",
        )
        Crossfade(
            targetState = selected,
            animationSpec = motion.fastEffectsSpec(),
            label = "modeIcon",
        ) { isSelected ->
            Icon(
                if (isSelected) icon else unselectedIcon ?: icon,
                contentDescription = null,
                tint = modeTint,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
        }
        AnimatedVisibility(
            visible = selected,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp),
            // B23：显式 initial/targetScale，不从 0 点长出
            enter = scaleIn(
                initialScale = 0.5f,
                animationSpec = motion.fastSpatialSpec(),
            ) + fadeIn(animationSpec = motion.fastEffectsSpec()),
            exit = scaleOut(
                targetScale = 0.5f,
                animationSpec = motion.fastSpatialSpec(),
            ) + fadeOut(animationSpec = motion.fastEffectsSpec()),
        ) {
            Surface(
                modifier = Modifier.size(4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
            ) {}
        }
    }
}

/**
 * .p-tools .tool：竖排 tile 高64、圆角16、surfaceContainerLow、
 * icon24+label12。批4 O3 selected 语义（队列/音质菜单/音效
 * 打开态）、M1 未选描边/选中实心 Crossfade、选中容器色
 * secondaryContainer 与 toolbtn sel 档同口径。
 */
@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    labelPrimary: Boolean = false,
    selected: Boolean = false,
    unselectedIcon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    Surface(
        modifier = modifier
            .height(Contract.TOOL_TILE_MIN_HEIGHT_DP.dp)
            .semantics { this.selected = selected }
            .pressClickable { onClick() },
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
        color = animateColorAsState(
            targetValue = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            animationSpec = motion.fastEffectsSpec(),
            label = "toolTileContainer",
        ).value,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // B07：tint 外层动画
            val toolTint by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                animationSpec = motion.fastEffectsSpec(),
                label = "toolTileTint",
            )
            Crossfade(
                targetState = selected,
                animationSpec = motion.fastEffectsSpec(),
                label = "toolTileIcon",
            ) { isSelected ->
                Icon(
                    if (isSelected) icon else unselectedIcon ?: icon,
                    contentDescription = null,
                    tint = toolTint,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = Contract.TOOL_LABEL_FONT_SP.sp,
                    fontWeight = if (labelPrimary) {
                        FontWeight.Bold
                    } else {
                        FontWeight.SemiBold
                    },
                ),
                color = if (labelPrimary) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 封面分页决策：拖过 72dp 或甩速过 350dp/s 切歌（旧过半页
 * 168dp 太难滑，用户实机反馈），否则回弹（纯函数单测）。 */
internal fun coverPagerDecision(
    dragDp: Float,
    velocityDpPerSec: Float = 0f,
): Int = when {
    // B15：甩速优先于位移（反向 fling 不被 OR 逻辑无视）；
    // 72dp 阈值为用户实机反馈登记取舍（官方 Pager 50% 太难滑）
    velocityDpPerSec < -350f -> 1
    velocityDpPerSec > 350f -> -1
    dragDp < -72f -> 1
    dragDp > 72f -> -1
    else -> 0
}

/**
 * 封面拖拽阻力（B15 纯函数）：无下一首/上一首方向整页拖出
 * 空白改为衰减跟手（0.35），有邻位方向直跟并钳一页。
 */
internal fun coverPagerDragOffset(
    rawPx: Float,
    pagePx: Float,
    hasNext: Boolean,
    hasPrevious: Boolean,
): Float {
    val damped = when {
        rawPx < 0f && !hasNext -> rawPx * 0.35f
        rawPx > 0f && !hasPrevious -> rawPx * 0.35f
        else -> rawPx
    }
    return damped.coerceIn(-pagePx, pagePx)
}

/** 落位同帧轮转三封面：与 offset 归零同帧，画面像素不变防闪。 */
internal fun coverPagerRotate(
    urls: Triple<String, String, String>,
    decision: Int,
    fillNext: String = "",
    fillPrevious: String = "",
): Triple<String, String, String> = when (decision) {
    // 外侧槽位用 ±2 封面填充：守卫期连滑滑入真封面不露占位
    1 -> Triple(urls.second, urls.third, fillNext)
    -1 -> Triple(fillPrevious, urls.first, urls.second)
    else -> urls
}

/**
 * 落位完成判定（纯函数单测）：弹簧越过目标页即完成同帧轮转，
 * 不等弹簧收尾——旧版钳制过冲段画面冻结约 0.31s（批3引入，
 * slowSpatial 仿真量测）即用户报「卡住」；回弹近零完成。
 */
internal fun coverPagerSettleDone(
    valuePx: Float,
    targetPx: Float,
    epsilonPx: Float,
): Boolean = when {
    targetPx < 0f -> valuePx <= targetPx + epsilonPx
    targetPx > 0f -> valuePx >= targetPx - epsilonPx
    else -> kotlin.math.abs(valuePx) <= epsilonPx
}

/**
 * 落位守卫：身份用 queueEntryId 世代号不用封面 URL——同专辑
 * 连播中心 URL 相同、空封面 URL 为空时旧守卫压邻位满 1s；
 * entryId 一变（真换曲）立即释放权威三元组，切歌无响应
 * 1s 超时兜底。
 */
internal data class CoverPagerGuard(
    val rotated: Triple<String, String, String>,
    val staleEntryId: Long?,
)

internal fun coverPagerEffectiveUrls(
    guard: CoverPagerGuard?,
    latest: Triple<String, String, String>,
    latestEntryId: Long?,
): Triple<String, String, String> =
    if (guard != null && latestEntryId == guard.staleEntryId) {
        guard.rotated
    } else {
        latest
    }

/** 三封面槽位：上一首 -1 页、当前 0、下一首 +1 页，整行同 offset。 */
internal fun coverPagerSlotDp(page: Int, dragDp: Float, pageDp: Float): Float =
    page * pageDp + dragDp

/**
 * 封面横滑切歌 B 横向分页（用户选 b）：上一首/当前/下一首三封面
 * 并排整行跟手，320 方形框内裁切不溢出窗格；松手过半切歌、
 * 不过半回弹，落位走 defaultSpatial 弹簧带释放速度。blob 背衬
 * 标题同帧直换（NOW PLAYING 药丸 2027-01-01 用户要求去掉）。
 * 随机模式邻位按队列序预置（实际下一首由引擎随机决定，登记）。
 */
@Composable
private fun CoverWithSwipe(
    coverUrl: String,
    previousCoverUrl: String,
    nextCoverUrl: String,
    fillPreviousCoverUrl: String = "",
    fillNextCoverUrl: String = "",
    centerEntryId: Long?,
    preloadUrls: List<String> = emptyList(),
    hasPrevious: Boolean,
    hasNext: Boolean,
    isPlaying: Boolean,
    hasSong: Boolean,
    onSwipeNext: () -> Boolean,
    onSwipePrevious: () -> Boolean,
) {
    var offsetPx by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val velocityTracker = remember { VelocityTracker() }
    val scope = rememberCoroutineScope()
    // pointerInput 捕获审计（N2）：手势闭包只读 rememberUpdatedState
    // 最新值，hasNext/hasPrevious/density/页宽/entryId 不冻结首帧
    val motion by rememberUpdatedState(MaterialTheme.motionScheme)
    val swipeNext by rememberUpdatedState(onSwipeNext)
    val swipePrevious by rememberUpdatedState(onSwipePrevious)
    val hasNextNow by rememberUpdatedState(hasNext)
    val hasPreviousNow by rememberUpdatedState(hasPrevious)
    val entryIdNow by rememberUpdatedState(centerEntryId)
    val densityNow by rememberUpdatedState(LocalDensity.current)
    val density = LocalDensity.current
    val pagePx = with(density) { (Contract.COVER_SIZE_DP + 16).dp.toPx() }
    val pagePxNow by rememberUpdatedState(pagePx)
    var dragStartEntryId by remember { mutableStateOf<Long?>(null) }
    // 本地三封面：落位先轮转再归零再切歌，同帧像素不变；
    // 引擎状态随后到达时以权威三元组同步（中心不变不闪）。
    // 直接派生：非落位时封面与标题同帧读参数，不经
    // LaunchedEffect 中转（旧写法慢一帧标题封面错位）；
    // 落位轮转结果作守卫，引擎旧三元组不回退中心。
    var coverGuard by remember {
        mutableStateOf<CoverPagerGuard?>(null)
    }
    var settling by remember { mutableStateOf(false) }
    // B15：落位动画可被新拖拽抓取接管（旧版 settling 期间吞手势）
    var settleJob by remember {
        mutableStateOf<kotlinx.coroutines.Job?>(null)
    }
    val displayUrlsState = rememberUpdatedState(
        coverPagerEffectiveUrls(
            coverGuard,
            Triple(previousCoverUrl, coverUrl, nextCoverUrl),
            centerEntryId,
        ),
    )
    val displayUrls = displayUrlsState.value
    // 守卫释放：entryId 已变（切歌落地）即清，不留残留压
    // 后续切歌；切歌无响应时 1s 超时兜底清，封面回权威值
    LaunchedEffect(coverGuard, centerEntryId) {
        val guard = coverGuard ?: return@LaunchedEffect
        if (centerEntryId != guard.staleEntryId) {
            coverGuard = null
        } else {
            delay(1000)
            if (coverGuard == guard) coverGuard = null
        }
    }
    // 邻位预加载：上下首并行进统一缓存（旧版串行+独立缓存，
    // 下一首被上一首堵住、列表已加载图也复用不到）
    LaunchedEffect(previousCoverUrl, nextCoverUrl, preloadUrls) {
        (listOf(previousCoverUrl, nextCoverUrl) + preloadUrls)
            .filter { it.isNotEmpty() }
            .distinct()
            .forEach { url -> launch { CoverLoader.load(url) } }
    }
    val arts = listOf(
        rememberCoverArt(displayUrls.first),
        rememberCoverArt(displayUrls.second),
        rememberCoverArt(displayUrls.third),
    )
    // fill 封面走最新值（轮转填充用）
    val fillNextNow by rememberUpdatedState(fillNextCoverUrl)
    val fillPreviousNow by rememberUpdatedState(fillPreviousCoverUrl)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.pointerInput(hasSong) {
            if (!hasSong) return@pointerInput
            // 自定义手势：touch slop 位移全额计入 dragX，封面与
            // 手指 1:1（detectHorizontalDragGestures 吞 slop，
            // 封面恒落后手指一段，跟手感差）
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(
                        down.uptimeMillis, down.position,
                    )
                    var overSlop = 0f
                    val slopChange =
                        awaitHorizontalTouchSlopOrCancellation(
                            down.id, down.type,
                        ) { change, over ->
                            overSlop = over
                            change.consume()
                        }
                    if (slopChange == null) continue
                    // 抓取接管：取消落位弹簧，以当前 offset 为起点
                    settleJob?.cancel()
                    settling = false
                    dragStartEntryId = entryIdNow
                    dragX = offsetPx + overSlop
                    offsetPx = coverPagerDragOffset(
                        rawPx = dragX,
                        pagePx = pagePxNow,
                        hasNext = hasNextNow,
                        hasPrevious = hasPreviousNow,
                    )
                    velocityTracker.addPosition(
                        slopChange.uptimeMillis, slopChange.position,
                    )
                    val completed = drag(slopChange.id) { change ->
                        velocityTracker.addPosition(
                            change.uptimeMillis, change.position,
                        )
                        dragX += change.positionChange().x
                        offsetPx = coverPagerDragOffset(
                            rawPx = dragX,
                            pagePx = pagePxNow,
                            hasNext = hasNextNow,
                            hasPrevious = hasPreviousNow,
                        )
                        change.consume()
                    }
                    val velocity = if (completed) {
                        velocityTracker.calculateVelocity().x
                    } else {
                        0f
                    }
                    val decision = if (completed) {
                        coverPagerDecision(
                            offsetPx / densityNow.density,
                            velocity / densityNow.density,
                        )
                    } else {
                        0
                    }
                    val trackChangedMidDrag =
                        entryIdNow != dragStartEntryId
                    val target = when {
                        trackChangedMidDrag -> 0f
                        decision == 1 && hasNextNow -> -pagePxNow
                        decision == -1 && hasPreviousNow -> pagePxNow
                        else -> 0f
                    }
                    dragX = 0f
                    settling = true
                    settleJob = scope.launch {
                        try {
                            val anim = Animatable(offsetPx)
                            val epsilon = pagePxNow * 0.01f
                            var crossed = false
                            // 越过目标页即停同帧轮转：不等弹簧收尾，
                            // 无钳制冻结段（批3卡住根因）
                            try {
                                anim.animateTo(
                                    targetValue = target,
                                    animationSpec =
                                        motion.slowSpatialSpec(),
                                    initialVelocity = velocity.coerceIn(
                                        -pagePxNow * 2.5f,
                                        pagePxNow * 2.5f,
                                    ),
                                ) {
                                    offsetPx = value
                                    if (coverPagerSettleDone(
                                            value, target, epsilon,
                                        )
                                    ) {
                                        crossed = true
                                        offsetPx = target
                                        settleJob?.cancel()
                                    }
                                }
                            } catch (e: kotlinx.coroutines
                                .CancellationException
                            ) {
                                // 抓取接管取消：不轮转不切歌；
                                // 越页自停：继续同帧轮转
                                if (!crossed) throw e
                            }
                            if (target != 0f &&
                                entryIdNow == dragStartEntryId
                            ) {
                                coverGuard = CoverPagerGuard(
                                    rotated = coverPagerRotate(
                                        displayUrlsState.value, decision,
                                        fillNext = fillNextNow,
                                        fillPrevious = fillPreviousNow,
                                    ),
                                    staleEntryId = entryIdNow,
                                )
                                offsetPx = 0f
                                val moved = if (decision == 1) {
                                    swipeNext()
                                } else {
                                    swipePrevious()
                                }
                                if (!moved) coverGuard = null
                            } else {
                                offsetPx = 0f
                            }
                        } finally {
                            settling = false
                        }
                    }
                }
            }
        },
    ) {
        Box(
            Modifier
                .size(Contract.COVER_SIZE_DP.dp)
                .clip(RoundedCornerShape(Contract.COVER_CORNER_DP.dp)),
        ) {
            BlobBackdrop(Modifier.fillMaxSize())
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(Contract.COVER_CORNER_DP.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(Modifier.fillMaxSize()) {
                    // 三封面整行：槽位 -320/0/+320 + 同一 offset，
                    // 框内裁切，滑动时露出上一首/下一首封面。
                    arts.forEachIndexed { index, art ->
                        val page = index - 1
                        // offset 必须在 background/clip 之前：顺序反了
                        // 灰底/裁切画在未偏移的中心位，下一首灰底
                        // 盖住当前封面（实机整块灰空白根因）
                        Box(
                            Modifier
                                // graphicsLayer 只重绘不逐帧 layout
                                .graphicsLayer {
                                    translationX =
                                        page * pagePx + offsetPx
                                }
                                .size(Contract.COVER_SIZE_DP.dp)
                                .background(
                                    MaterialTheme.colorScheme
                                        .surfaceContainerHigh,
                                )
                                .clip(
                                    RoundedCornerShape(
                                        Contract.COVER_CORNER_DP.dp,
                                    ),
                                ),
                        ) {
                            val coverBitmap = art.bitmap
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap,
                                    // B32：仅中心槽进语义树，邻位不重复
                                    contentDescription = if (page == 0) {
                                        "专辑封面"
                                    } else {
                                        null
                                    },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (page != 0) {
                                // C-M05/L08：邻位占位同中心品牌面
                                // （无 EqBars 防双动画），滑入不换形
                                Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            "随听",
                                            style = MaterialTheme.typography
                                                .headlineLargeEmphasized,
                                            color = MaterialTheme.colorScheme
                                                .onPrimaryContainer,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            Contract.SLOGAN,
                                            style = MaterialTheme.typography
                                                .bodyMedium,
                                            color = MaterialTheme.colorScheme
                                                .onPrimaryContainer,
                                        )
                                    }
                                }
                            } else if (page == 0) {
                                Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment =
                                            Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            "随听",
                                            style = MaterialTheme.typography
                                                .headlineLargeEmphasized,
                                            color = MaterialTheme.colorScheme
                                                .onPrimaryContainer,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            Contract.SLOGAN,
                                            style = MaterialTheme.typography
                                                .bodyMedium,
                                            color = MaterialTheme.colorScheme
                                                .onPrimaryContainer,
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        EqBars(isPlaying = isPlaying)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 封面图状态：url 与 bitmap 同体。 */
private data class CoverArt(val url: String, val bitmap: ImageBitmap?)

/**
 * 封面图状态走全站统一 CoverLoader（单缓存+在途去重+超时重试，
 * 见 CoverImage.kt 深查注释）；url 已换而新图未就绪不显旧图防残影，
 * 缓存命中同步显图。
 */
@Composable
private fun rememberCoverArt(url: String): CoverArt {
    var art by remember {
        mutableStateOf(CoverArt(url, CoverLoader.peek(url)))
    }
    val shown = if (art.url == url) {
        art
    } else {
        CoverArt(url, CoverLoader.peek(url))
    }
    LaunchedEffect(url) {
        art = CoverArt(url, CoverLoader.load(url))
    }
    return shown
}

/**
 * 波浪进度 C 方案（2027-01-01 用户选）：官方波浪高10/线宽4/
 * 波长40，gap/stop 归零（用户反馈定版偏差，官方间隙透白段）
 * + Slider 竖线 thumb 4×24（用户定版）；material3 无带
 * thumb wavy slider，两官方形态拼合，登记 contract.json。
 * 触控区 48 高（合同 touch target），波浪容器 44 居中。
 * 进度本地 50ms 插值（引擎 ticker 250ms 一跳，参照歌词页口径，
 * thumb 不阶梯跳）；tap/drag 单一指针侦测（过 touchSlop 为拖动、
 * 未过为点按，松手 seek）；thumb 竖条恒 4 宽（用户定版）；
 * progressBarRangeInfo 语义供读屏。
 */
@Composable
private fun WavySeekBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    // C-M07：松手保持目标位至引擎位置跟上，不回跳旧插值一帧
    var seekHoldFraction by remember { mutableStateOf<Float?>(null) }
    // 本地插值：播放中按墙钟补齐 ticker 间隔，暂停/跳转以引擎位置为准
    var interpolatedMs by remember { mutableLongStateOf(positionMs) }
    // B29：帧同步插值（withFrameNanos），不再 50ms 阶梯 20fps
    LaunchedEffect(positionMs, isPlaying) {
        interpolatedMs = positionMs
        if (isPlaying) {
            val basePosition = positionMs
            val baseTime = System.currentTimeMillis()
            while (true) {
                androidx.compose.runtime.withFrameNanos { }
                interpolatedMs = basePosition +
                    (System.currentTimeMillis() - baseTime)
            }
        }
    }
    // pointerInput 捕获审计：duration 变化不重启手势，
    // enabled/duration/onSeek 走最新值，取消也复位 dragFraction
    val enabledNow by rememberUpdatedState(enabled)
    val durationNow by rememberUpdatedState(durationMs)
    val onSeekNow by rememberUpdatedState(onSeek)
    LaunchedEffect(positionMs, durationMs) {
        val hold = seekHoldFraction
        if (hold != null && durationMs > 0 &&
            kotlin.math.abs(positionMs - hold * durationMs) < 750L
        ) {
            seekHoldFraction = null
        }
    }
    val fraction = dragFraction ?: seekHoldFraction
        ?: if (durationMs > 0) {
            (interpolatedMs.toFloat() / durationMs).coerceIn(0f, 1f)
        } else {
            0f
        }
    // 竖条拖动保持 4 宽（用户定版，取消按压变 2）
    val density = LocalDensity.current
    val thumbWidthPx = with(density) {
        Contract.WAVE_THUMB_WIDTH_DP.dp.toPx()
    }
    Box(
        modifier = Modifier
            .width(Contract.PLAYER_INNER_WIDTH_DP.dp)
            .height(Contract.TOUCH_TARGET_MIN_DP.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                contentDescription = "播放进度"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = fraction,
                    range = 0f..1f,
                )
                // B29：读屏可调进度（setProgress 语义动作）
                setProgress { target ->
                    if (enabled && durationMs > 0) {
                        onSeek(
                            (target.coerceIn(0f, 1f) * durationMs)
                                .toLong(),
                        )
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!enabledNow || durationNow <= 0) continue
                        var dragged = false
                        var lastX = down.position.x
                        try {
                            val completed = drag(down.id) { change ->
                                if (!dragged &&
                                    abs(change.position.x - down.position.x) >
                                    viewConfiguration.touchSlop
                                ) {
                                    dragged = true
                                }
                                if (dragged) {
                                    change.consume()
                                    lastX = change.position.x
                                    dragFraction = (lastX / widthPx)
                                        .coerceIn(0f, 1f)
                                }
                            }
                            if (completed && enabledNow &&
                                durationNow > 0
                            ) {
                                val targetX = if (dragged) {
                                    lastX
                                } else {
                                    down.position.x
                                }
                                seekHoldFraction =
                                    (targetX / widthPx)
                                        .coerceIn(0f, 1f)
                                onSeekNow(
                                    (targetX / widthPx * durationNow)
                                        .toLong()
                                        .coerceIn(0, durationNow),
                                )
                            }
                        } finally {
                            dragFraction = null
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Contract.WAVE_CONTAINER_HEIGHT_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            LinearWavyProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Contract.WAVE_SVG_HEIGHT_DP.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
                // C 方案官方默认：高10/线宽4/波长40，不传
                // stroke/trackStroke/amplitude 覆盖；近 0%/100%
                // 振幅压平为官方默认行为，用户拍板不改。
                // gapSize/stopSize 归零（登记偏差）：官方默认
                // 间隙 4dp 透出底色成白段、末端 stop 点 4dp，
                // 用户反馈「一半有白色背景一半没有」，归零后
                // 波浪与未播轨连续衔接竖条。
                gapSize = 0.dp,
                stopSize = 0.dp,
                // B29/N5：暂停/减少动效振幅归零停装饰 morph，
                // 播放时官方 indicatorAmplitude（端点压平保留）
                amplitude = if (
                    isPlaying && !LocalReducedMotion.current
                ) {
                    WavyProgressIndicatorDefaults.indicatorAmplitude
                } else {
                    { 0f }
                },
            )
            // Slider thumb 竖线 4×24（用户定版），无白色光环背景，
            // 波浪轨道在竖条后连续通过，拖动保持 4 宽
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        IntOffset(
                            (fraction * widthPx - thumbWidthPx / 2).roundToInt(),
                            0,
                        )
                    }
                    .size(
                        width = Contract.WAVE_THUMB_WIDTH_DP.dp,
                        height = Contract.WAVE_THUMB_HEIGHT_DP.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.size(
                        width = Contract.WAVE_THUMB_WIDTH_DP.dp,
                        height = Contract.WAVE_THUMB_HEIGHT_DP.dp,
                    ),
                    shape = RoundedCornerShape(percent = 50),
                    color = MaterialTheme.colorScheme.primary,
                ) {}
            }
        }
    }
}

/**
 * 队列拖拽目标格（B06 纯函数）：半行阈值四舍五入，
 * 拖过 37dp 即换一格（旧版向零截断须拖满 74dp）。
 */
internal fun queueDragTargetDelta(
    dragOffsetPx: Float,
    rowPitchPx: Float,
): Int = if (rowPitchPx <= 0f) {
    0
} else {
    kotlin.math.round(dragOffsetPx / rowPitchPx).toInt()
}

/** 队列邻行让位（B06 纯函数）：from 与 target 之间的行反向让一格。 */
internal fun queueNeighborShiftPx(
    index: Int,
    fromIndex: Int,
    targetIndex: Int,
    rowPitchPx: Float,
    dragging: Boolean,
): Float {
    if (!dragging || fromIndex < 0 || targetIndex == fromIndex) {
        return 0f
    }
    return when {
        targetIndex > fromIndex &&
            index in (fromIndex + 1)..targetIndex -> -rowPitchPx
        targetIndex < fromIndex &&
            index in targetIndex until fromIndex -> rowPitchPx
        else -> 0f
    }
}

/**
 * 队列底抽屉（v15 队列屏，M7/Q4/N16/B1/B2/H8）：qhead 标题+副
 * 同行 + 多选 toolbtn（无返回箭头/定位钮，打开自动定位当前曲，
 * 关闭走柄/遮罩/返回键）；qrow thumb48 leading、drag_handle
 * trailing（当前行 EqBars）、行高72分段圆角；内边距宿主统一
 * 横28/底28（.sheet 16/28/28）；当前行容器色 effects 轨动画；
 * 行 animateItem（稳定 entry key）；多选底栏显隐动画。
 * 当前曲不可选、批量下一首/移除、点曲播放不关抽屉、拖柄重排。
 */
@Composable
private fun QueueSheet(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by engine.state.collectAsState()
    val listState = rememberLazyListState()
    val motion = MaterialTheme.motionScheme
    var selecting by remember { mutableStateOf(false) }
    // C-M18：多选以 entryId 为身份，自动切歌/重排后不串位
    var selectedEntryIds by remember {
        mutableStateOf<Set<Long>>(emptySet())
    }
    // B06 整行拖拽：被拖 entry/起始下标/位移上提到列表层，
    // 邻行按目标位让位、整行跟手+抬升
    var draggingEntryId by remember { mutableStateOf<Long?>(null) }
    var dragFromIndex by remember { mutableStateOf(-1) }
    var queueDragOffsetY by remember { mutableFloatStateOf(0f) }
    val queueScope = rememberCoroutineScope()

    // 打开时定位到当前曲
    LaunchedEffect(Unit) {
        if (state.currentIndex > 0) {
            listState.scrollToItem((state.currentIndex - 2).coerceAtLeast(0))
        }
    }

    CanvasBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            // qhead：标题 + 副同行 + 多选 toolbtn 右置
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "播放队列",
                    // A-18：22sp 标题统一 +Bold700
                    style = MaterialTheme.typography.titleLargeEmphasized
                        .copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    if (state.queue.isEmpty()) {
                        "空"
                    } else {
                        "${state.queue.size} 首 · ${state.mode.label}" +
                            if (selecting) {
                                " · 已选 ${selectedEntryIds.size} 首"
                            } else {
                                ""
                            }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (state.queue.isNotEmpty()) {
                    ToolButton(
                        icon = Symbols.Material.Rounded.Filled.Checklist,
                        unselectedIcon = Symbols.Material.Rounded.Checklist,
                        label = if (selecting) "完成" else "多选",
                        selected = selecting,
                        onClick = {
                            selecting = !selecting
                            selectedEntryIds = emptySet()
                        },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // 四态残留补（批4包D）：队列空/内容走 AnimatedStateContent
            AnimatedStateContent(
                state = if (state.queue.isEmpty()) "empty" else "content",
            ) { queueState ->
            if (queueState == "empty") {
                EmptyState(text = "队列是空的", subtitle = "点任意歌曲开始播放", icon = Symbols.Material.Rounded.Filled.QueueMusic)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.height(420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(
                        state.queue,
                        key = { index, song ->
                            queueEntryKey(
                                song,
                                state.queueEntryIds.getOrElse(index) {
                                    -(index + 1).toLong()
                                },
                            )
                        },
                    ) { index, song ->
                        val current = index == state.currentIndex
                        val entryId = state.queueEntryIds
                            .getOrElse(index) { -(index + 1).toLong() }
                        val selected = entryId in selectedEntryIds
                        var dragOffsetY by remember(entryId) {
                            mutableFloatStateOf(0f)
                        }
                        val indexNow by rememberUpdatedState(index)
                        val lastIndexNow by rememberUpdatedState(
                            state.queue.lastIndex,
                        )
                        val onNoticeNow by rememberUpdatedState(onNotice)
                        val density = LocalDensity.current
                        val rowHeightPx = with(density) { 74.dp.toPx() }
                        val rowHeightNow by rememberUpdatedState(rowHeightPx)
                        // B06：整行位移（被拖行跟手，邻行让位一格）
                        val rowPitchPx = rowHeightPx
                        val dragTargetIndex = if (
                            draggingEntryId != null && dragFromIndex >= 0
                        ) {
                            (dragFromIndex + queueDragTargetDelta(
                                queueDragOffsetY,
                                rowPitchPx,
                            )).coerceIn(0, state.queue.lastIndex)
                        } else {
                            dragFromIndex
                        }
                        val neighborShiftPx = queueNeighborShiftPx(
                            index = index,
                            fromIndex = dragFromIndex,
                            targetIndex = dragTargetIndex,
                            rowPitchPx = rowPitchPx,
                            dragging = draggingEntryId != null &&
                                draggingEntryId != entryId,
                        )
                        val neighborShiftAnimated by
                            androidx.compose.animation.core
                                .animateFloatAsState(
                                    targetValue = neighborShiftPx,
                                    animationSpec = motion
                                        .defaultSpatialSpec(),
                                    label = "queueNeighborShift",
                                )
                        val isDraggedRow = draggingEntryId == entryId
                        Surface(
                            modifier = animatedItemModifier()
                                .fillMaxWidth()
                                .zIndex(if (isDraggedRow) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDraggedRow) {
                                        queueDragOffsetY
                                    } else {
                                        neighborShiftAnimated
                                    }
                                    // 拖拽抬升（官方 dragged +4 层）
                                    shadowElevation = if (isDraggedRow) {
                                        12f
                                    } else {
                                        0f
                                    }
                                }
                                .pressClickable {
                                    if (selecting) {
                                        if (current) {
                                            onNotice("当前曲不可选")
                                        } else {
                                            selectedEntryIds =
                                                if (selected) {
                                                    selectedEntryIds -
                                                        entryId
                                                } else {
                                                    selectedEntryIds +
                                                        entryId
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
                            // B2：当前行容器色 effects 轨过渡不硬切
                            color = animateColorAsState(
                                targetValue = if (current) {
                                    MaterialTheme.colorScheme
                                        .secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .surfaceContainerLow
                                },
                                animationSpec = motion.fastEffectsSpec(),
                                label = "queueRowContainer",
                            ).value,
                        ) {
                            ListItem(
                                // M7：ListItem 容器透明，行色由
                                // Surface 承载（旧默认 surface
                                // 矩形压住圆角/行色）
                                colors = ListItemDefaults.colors(
                                    containerColor = Color.Transparent,
                                ),
                                headlineContent = {
                                    Text(
                                        text = song.name,
                                        style = if (current) {
                                            MaterialTheme.typography
                                                .titleMediumEmphasized
                                        } else {
                                            MaterialTheme.typography
                                                .titleMedium
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        style = MaterialTheme.typography
                                            .bodyMedium,
                                        text = if (current) {
                                            "${song.singer} · 当前曲"
                                        } else {
                                            song.singer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                leadingContent = {
                                    Row(
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                    ) {
                                        // B1：多选 Checkbox 横向展开
                                        AnimatedVisibility(
                                            visible = selecting,
                                            enter = expandHorizontally(
                                                animationSpec = motion
                                                    .fastSpatialSpec(),
                                            ) + fadeIn(
                                                animationSpec = motion
                                                    .fastEffectsSpec(),
                                            ),
                                            exit = shrinkHorizontally(
                                                animationSpec = motion
                                                    .fastSpatialSpec(),
                                            ) + fadeOut(
                                                animationSpec = motion
                                                    .fastEffectsSpec(),
                                            ),
                                        ) {
                                            Row(
                                                verticalAlignment =
                                                    Alignment.CenterVertically,
                                            ) {
                                                Checkbox(
                                                    checked = selected,
                                                    onCheckedChange = {
                                                        if (current) {
                                                            onNotice(
                                                                "当前曲不可选",
                                                            )
                                                        } else {
                                                            selectedEntryIds =
                                                                if (selected) {
                                                                    selectedEntryIds -
                                                                        entryId
                                                                } else {
                                                                    selectedEntryIds +
                                                                        entryId
                                                                }
                                                        }
                                                    },
                                                    enabled = !current,
                                                )
                                                Spacer(
                                                    Modifier.width(16.dp),
                                                )
                                            }
                                        }
                                        // qrow thumb48 leading
                                        CoverImage(
                                            // C-M04：队列封面同 cover()
                                            // 400 口径，不用原始 image
                                            url = song.cover()
                                                .takeIf { it.isNotEmpty() },
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(
                                                    Contract
                                                        .TOUCH_TARGET_MIN_DP.dp,
                                                )
                                                .clip(
                                                    RoundedCornerShape(
                                                        Contract
                                                            .SHAPE_MEDIUM_DP.dp,
                                                    ),
                                                ),
                                        )
                                    }
                                },
                                trailingContent = {
                                    if (current) {
                                        EqBars(isPlaying = state.isPlaying)
                                    } else if (!selecting) {
                                        // drag_handle trailing：纵向
                                        // 拖动按行高74dp换算目标位，
                                        // 松手落位重排
                                        Box(
                                            Modifier
                                                .size(
                                                    Contract
                                                        .TOUCH_TARGET_MIN_DP.dp,
                                                )
                                                .pointerInput(entryId) {
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            draggingEntryId =
                                                                entryId
                                                            dragFromIndex =
                                                                indexNow
                                                            queueDragOffsetY =
                                                                0f
                                                        },
                                                        onDragEnd = {
                                                            val from =
                                                                dragFromIndex
                                                            val target = (
                                                                from +
                                                                    queueDragTargetDelta(
                                                                        queueDragOffsetY,
                                                                        rowHeightNow,
                                                                    )
                                                                ).coerceIn(
                                                                    0,
                                                                    lastIndexNow,
                                                                )
                                                            draggingEntryId =
                                                                null
                                                            dragFromIndex = -1
                                                            queueDragOffsetY =
                                                                0f
                                                            dragOffsetY = 0f
                                                            if (target != from &&
                                                                from >= 0
                                                            ) {
                                                                engine
                                                                    .moveQueueItem(
                                                                        from,
                                                                        target,
                                                                    )
                                                                onNoticeNow(
                                                                    "已移动到第" +
                                                                        "${target + 1}首",
                                                                )
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            draggingEntryId =
                                                                null
                                                            dragFromIndex = -1
                                                            queueDragOffsetY =
                                                                0f
                                                            dragOffsetY = 0f
                                                        },
                                                    ) { change, amount ->
                                                        change.consume()
                                                        // 边界钳制：不拖出
                                                        // 队列首尾之外
                                                        val maxUp =
                                                            -dragFromIndex *
                                                                rowHeightNow
                                                        val maxDown = (
                                                            lastIndexNow -
                                                                dragFromIndex
                                                            ) * rowHeightNow
                                                        queueDragOffsetY = (
                                                            queueDragOffsetY +
                                                                amount
                                                            ).coerceIn(
                                                                maxUp,
                                                                maxDown,
                                                            )
                                                        dragOffsetY =
                                                            queueDragOffsetY
                                                        // 边缘自滚：拖到
                                                        // 视口边缘时列表
                                                        // 跟随滚动
                                                        val viewport =
                                                            listState
                                                                .layoutInfo
                                                        val item =
                                                            viewport
                                                                .visibleItemsInfo
                                                                .firstOrNull {
                                                                    it.index ==
                                                                        dragFromIndex
                                                                }
                                                        if (item != null) {
                                                            val center =
                                                                item.offset +
                                                                    queueDragOffsetY
                                                            val edge =
                                                                rowHeightNow
                                                            val scrollBy =
                                                                when {
                                                                    center <
                                                                        edge ->
                                                                        -edge / 4
                                                                    center >
                                                                        viewport.viewportEndOffset -
                                                                        edge ->
                                                                        edge / 4
                                                                    else -> 0f
                                                                }
                                                            if (scrollBy != 0f) {
                                                                queueScope.launch {
                                                                    listState
                                                                        .animateScrollBy(
                                                                            scrollBy,
                                                                            motion.fastSpatialSpec(),
                                                                        )
                                                                }
                                                            }
                                                        }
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
                                },
                            )
                        }
                    }
                }
                // B1：多选底栏纵向展开+淡入，不再硬出现
                AnimatedVisibility(
                    visible = selecting,
                    enter = expandVertically(
                        animationSpec = motion.defaultSpatialSpec(),
                    ) + fadeIn(
                        animationSpec = motion.defaultEffectsSpec(),
                    ),
                    exit = shrinkVertically(
                        animationSpec = motion.defaultSpatialSpec(),
                    ) + fadeOut(
                        animationSpec = motion.fastEffectsSpec(),
                    ),
                ) {
                    Column {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp),
                        ) {
                            FilledTonalButton(
                                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                                shapes = ButtonDefaults.shapes(),
                                onClick = {
                                    val moved =
                                        engine.moveQueueToNext(
                                            selectedQueueIndices(
                                                state.queueEntryIds,
                                                selectedEntryIds,
                                            ),
                                        )
                                    onNotice(
                                        if (moved > 0) {
                                            "已移到下一首 $moved 首"
                                        } else {
                                            "所选歌曲无法移动"
                                        },
                                    )
                                    selectedEntryIds = emptySet()
                                    selecting = false
                                },
                                enabled = selectedEntryIds.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                            ) {
                                Text(
                                    "下一首",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            Button(
                                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                                shapes = ButtonDefaults.shapes(),
                                onClick = {
                                    val removed = engine
                                        .removeQueueIndices(
                                            selectedQueueIndices(
                                                state.queueEntryIds,
                                                selectedEntryIds,
                                            ),
                                        )
                                    onNotice("已从队列移除 $removed 首")
                                    selectedEntryIds = emptySet()
                                    selecting = false
                                },
                                enabled = selectedEntryIds.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(Contract.TOUCH_TARGET_MIN_DP.dp),
                            ) {
                                Text(
                                    "移除",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/** 多选 entryId 集映射当前下标（单测覆盖）：已消失条目自动剔除。 */
internal fun selectedQueueIndices(
    queueEntryIds: List<Long>,
    selectedEntryIds: Set<Long>,
): Set<Int> = queueEntryIds.indices
    .filter { queueEntryIds[it] in selectedEntryIds }
    .toSet()

internal fun formatTime(totalSec: Int): String {
    val sec = totalSec.coerceAtLeast(0)
    // C-L03：满 1 小时进位 h:mm:ss，不显 75:00
    return if (sec >= 3600) {
        "${sec / 3600}:" +
            "${((sec % 3600) / 60).toString().padStart(2, '0')}:" +
            (sec % 60).toString().padStart(2, '0')
    } else {
        "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }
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
