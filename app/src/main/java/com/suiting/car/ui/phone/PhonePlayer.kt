@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

// 手机播放页全版（批3，定稿 v3 09 屏）：三封面 HorizontalPager
// 跟手分页切歌（主封面 312 圆角 28、邻封面露出约 24、页间距 20、
// 邻页缩放 0.90/透明 0.55，偏差 D-P3）、收藏心/模式/播放键形变/
// 工具行与车机 PlayerPane 同口径共享件（ModeButton/ToolTile/
// WavySeekBar/rememberPlayButtonShape），工具顺序定稿
// 歌词/音质/音效/队列。播放键 primaryContainer + MaterialShapes
// morph 同步车机现形态（D-P12，定稿 primary 圆角 32 未照抄，
// 待用户终裁）。抽屉经 AdaptiveBottomSheet 手机走官方
// ModalBottomSheet（队列/音效内容与车机同一实现）。
package com.suiting.car.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.PlayMode
import com.suiting.car.player.PlayerEngine
import com.suiting.car.player.PlayerUiState
import com.suiting.car.player.QueueSource
import com.suiting.car.ui.CanvasDropdownMenu
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.EqualizerSheet
import com.suiting.car.ui.KeyHapticAction
import com.suiting.car.ui.LocalAccount
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.ModeButton
import com.suiting.car.ui.QualityMenuItems
import com.suiting.car.ui.QueueSheet
import com.suiting.car.ui.ToolTile
import com.suiting.car.ui.WavySeekBar
import com.suiting.car.ui.formatTime
import com.suiting.car.ui.keyHapticStrong
import com.suiting.car.ui.rememberPlayButtonShape
import com.suiting.car.ui.theme.LocalReducedMotion
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ExpandMore
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.Lyrics
import io.github.hlcaptain.symbols.material.rounded.vectors.Pause
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.QueueMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.Repeat
import io.github.hlcaptain.symbols.material.rounded.vectors.RepeatOne
import io.github.hlcaptain.symbols.material.rounded.vectors.Shuffle
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipPrevious
import kotlin.math.abs
import kotlinx.coroutines.launch

/** 三封面分页落位决策（纯函数单测覆盖）。 */
internal enum class PhoneCoverPagerDecision {
    Stay,
    Previous,
    Next,
    Reject,
}

/**
 * 落位页 → 切歌决策：中页 1 不动；左页 0 有上一首切上一首、
 * 无邻位拒绝（回弹中页+提示）；右页 2 同理。邻位真值用引擎
 * previousIndex/nextIndex（随机预抽/循环绕回与落位一致）。
 */
internal fun phoneCoverPagerDecision(
    settledPage: Int,
    hasPrevious: Boolean,
    hasNext: Boolean,
): PhoneCoverPagerDecision = when (settledPage) {
    0 -> if (hasPrevious) {
        PhoneCoverPagerDecision.Previous
    } else {
        PhoneCoverPagerDecision.Reject
    }
    2 -> if (hasNext) {
        PhoneCoverPagerDecision.Next
    } else {
        PhoneCoverPagerDecision.Reject
    }
    else -> PhoneCoverPagerDecision.Stay
}

/**
 * 播放页头来源文案（批D 低3，纯函数单测）：有队列来源
 * 「播放自歌单/来源名」；来源不明诚实「正在播放/专辑名」
 * （专辑空退歌手），不编造来源。
 */
internal fun phonePlayerHeaderTexts(
    source: QueueSource?,
    albumName: String,
    singer: String,
): Pair<String, String> =
    if (source != null && source.name.isNotBlank()) {
        source.kindLabel to source.name
    } else {
        "正在播放" to albumName.ifEmpty { singer }
    }

@Composable
internal fun PhonePlayerPage(
    engine: PlayerEngine,
    state: PlayerUiState,
    prefs: PlayerPrefs,
    onNotice: (String) -> Unit,
    onClose: () -> Unit,
) {
    val song = state.current ?: return
    // 批C 中12：歌词子态瞬时 remember，关播放页重开不复活
    var showLyric by remember { mutableStateOf(false) }
    // 返回键先关歌词页回播放页，再由壳层关播放页（D-P13）
    BackHandler(enabled = showLyric) { showLyric = false }
    if (showLyric) {
        PhoneLyricPage(
            engine = engine,
            state = state,
            onNotice = onNotice,
            onBack = { showLyric = false },
        )
        return
    }

    val account = LocalAccount.current
    val openLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()
    var isFavorite by remember(song.hash) { mutableStateOf(false) }
    var favoriteBusy by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }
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

    // 收藏状态以账号「我喜欢」为真值（同车机 PlayerPane 口径）
    LaunchedEffect(song.hash, account?.isLoggedIn, account?.likedSongs) {
        isFavorite = if (account != null && account.isLoggedIn) {
            account.likedSongs.any { it.hash == song.hash } ||
                account.isFavorite(song)
        } else {
            false
        }
    }
    // 播放错误由 PhoneShell 常驻层唯一消费（批B 中1 上提），
    // 本页不再自消费防双弹

    // 邻位用引擎真实 prev/next（随机预抽/列表循环绕回），
    // 引擎邻位未刷新（-1）但队列有相邻曲时兜底相邻曲，
    // 与车机封面预览同口径，预览与落位一致。
    val prevIdx = state.previousIndex.takeIf { it >= 0 }
        ?: (state.currentIndex - 1)
    val nextIdx = state.nextIndex.takeIf { it >= 0 }
        ?: (state.currentIndex + 1)
    val hasPrevious = prevIdx in state.queue.indices
    val hasNext = nextIdx in state.queue.indices
    val coverSongs = listOf(
        state.queue.getOrNull(prevIdx),
        song,
        state.queue.getOrNull(nextIdx),
    )
    val currentEntryId = state.queueEntryIds
        .getOrNull(state.currentIndex)

    val pagerState = rememberPagerState(
        initialPage = 1,
        pageCount = { 3 },
    )
    val hasPreviousNow by rememberUpdatedState(hasPrevious)
    val hasNextNow by rememberUpdatedState(hasNext)
    // 落位切歌：settledPage 只在滚动停稳后变化，决策纯函数判定；
    // 切歌成功后 currentEntryId 变化触发下方复位中页，不重复触发
    // （复位后 settledPage=1 决策 Stay）；失败/无邻位回弹+提示。
    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        when (
            phoneCoverPagerDecision(
                settled,
                hasPreviousNow,
                hasNextNow,
            )
        ) {
            PhoneCoverPagerDecision.Previous -> {
                if (engine.previousTrack()) {
                    keyHaptic(KeyHapticAction.Skip)
                } else {
                    onNotice("已经是第一首")
                    pagerState.animateScrollToPage(1)
                }
            }
            PhoneCoverPagerDecision.Next -> {
                if (engine.next()) {
                    keyHaptic(KeyHapticAction.Skip)
                } else {
                    onNotice("已经是最后一首")
                    pagerState.animateScrollToPage(1)
                }
            }
            PhoneCoverPagerDecision.Reject -> {
                onNotice(
                    if (settled == 0) "已经是第一首" else "已经是最后一首",
                )
                pagerState.animateScrollToPage(1)
            }
            PhoneCoverPagerDecision.Stay -> Unit
        }
    }
    // 当前曲变化（分页切歌/按钮/自动下一首/队列点播）且不在
    // 滚动时瞬时复位中页：新当前封面本就在中页，落位页与中页
    // 同图，复位不闪；滚动中不抢手势，落位决策接管。
    LaunchedEffect(currentEntryId) {
        if (currentEntryId != null &&
            !pagerState.isScrollInProgress &&
            pagerState.currentPage != 1
        ) {
            pagerState.scrollToPage(1)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .safeDrawingPadding()
            .padding(bottom = Contract.PHONE_PAGE_MARGIN_DP.dp),
    ) {
        // 页头（定稿 .player-bar 高 56）：收起 + 播放自歌单/来源名
        // （批D 低3，来源不明诚实回正在播放/专辑名）
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(
                    Contract.TOUCH_TARGET_MIN_DP.dp,
                ),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ExpandMore,
                    contentDescription = "收起播放页",
                    modifier = Modifier.size(
                        Contract.ICON_SIZE_LARGE_DP.dp,
                    ),
                )
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val (headerKicker, headerTitle) =
                    phonePlayerHeaderTexts(
                        state.queueSource,
                        song.albumName,
                        song.singer,
                    )
                Text(
                    headerKicker,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    headerTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(
                Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        // 三封面分页（D-P3）：400 设计宽主封面 312 居中、
        // contentPadding 横 (24+20)=44、邻封面露出 24；
        // 窄屏封面等比收缩保露出量与居中，不溢出裁切。
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val sidePadding =
                (Contract.PHONE_PLAYER_COVER_PEEK_DP +
                    Contract.PHONE_PLAYER_COVER_SPACING_DP).dp
            val coverSize = minOf(
                Contract.PHONE_PLAYER_COVER_DP.dp,
                maxWidth - sidePadding * 2,
            ).coerceAtLeast(0.dp)
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(coverSize),
                pageSpacing =
                    Contract.PHONE_PLAYER_COVER_SPACING_DP.dp,
                contentPadding = PaddingValues(
                    horizontal = sidePadding,
                ),
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverSize),
            ) { page ->
                val coverSong = coverSongs.getOrNull(page)
                CoverImage(
                    url = coverSong?.cover()
                        ?.takeIf { it.isNotEmpty() },
                    contentDescription = coverSong?.name,
                    modifier = Modifier
                        .size(coverSize)
                        .graphicsLayer {
                            // 邻页缩放 0.90/透明 0.55（定稿
                            // .cov-neighbor），跟手连续插值
                            val offset = abs(
                                (pagerState.currentPage - page) +
                                    pagerState
                                        .currentPageOffsetFraction,
                            ).coerceIn(0f, 1f)
                            val scale = 1f - 0.10f * offset
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.45f * offset
                        }
                        .clip(
                            RoundedCornerShape(
                                Contract.SHAPE_EXTRA_LARGE_DP.dp,
                            ),
                        ),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
            ),
        ) {
            // 歌名/歌手 + 收藏心（同车机 .p-title 口径）
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song.name,
                        style = MaterialTheme.typography
                            .headlineSmallEmphasized
                            .copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOf(song.singer, song.albumName)
                            .filter { it.isNotEmpty() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalIconButton(
                    shapes = IconButtonDefaults.shapes(),
                    onClick = {
                        if (account == null || !account.isLoggedIn) {
                            // 游客收藏直达登录页（批5）
                            openLogin()
                        } else if (!favoriteBusy) {
                            keyHaptic(KeyHapticAction.Favorite)
                            favoriteBusy = true
                            scope.launch {
                                try {
                                    val message = account
                                        ?.toggleFavorite(song)
                                        ?: "登录后才能收藏"
                                    // 回写前核当前曲未变，
                                    // 旧结果不串新歌心形（同车机）
                                    if (engine.state.value.current
                                            ?.hash == song.hash
                                    ) {
                                        isFavorite = account?.likedSongs
                                            ?.any {
                                                it.hash == song.hash
                                            } ?: isFavorite
                                    }
                                    onNotice(message)
                                } finally {
                                    favoriteBusy = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    val favoriteTint by animateColorAsState(
                        targetValue = if (isFavorite) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme
                                .onSecondaryContainer
                        },
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "phoneFavoriteTint",
                    )
                    Crossfade(
                        targetState = isFavorite,
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "phoneFavoriteIcon",
                    ) { favorite ->
                        Icon(
                            if (favorite) {
                                Symbols.Material.Rounded
                                    .Filled.Favorite
                            } else {
                                Symbols.Material.Rounded.Favorite
                            },
                            contentDescription = if (favorite) {
                                "取消收藏"
                            } else {
                                "收藏"
                            },
                            tint = favoriteTint,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            WavySeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                isPlaying = state.isPlaying && !state.isBuffering,
                enabled = true,
                onSeek = { engine.seekTo(it) },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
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
            if (state.isBuffering) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "缓冲中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            // 控制行（定稿 .controls space-between）：模式 48/
            // 上下首 56 tonal 圆/播放 80 形变（D-P12）
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ModeButton(
                    icon = Symbols.Material.Rounded.Filled.Shuffle,
                    unselectedIcon = Symbols.Material.Rounded.Shuffle,
                    label = PlayMode.Shuffle.label,
                    selected = state.mode == PlayMode.Shuffle,
                    onClick = {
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
                    shapes = ButtonDefaults.shapes(shape = CircleShape),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipPrevious,
                        contentDescription = "上一首",
                        modifier = Modifier.size(
                            Contract.ICON_SIZE_LARGE_DP.dp,
                        ),
                    )
                }
                val reducedMotion = LocalReducedMotion.current
                val playShape = rememberPlayButtonShape(
                    isPlaying = state.isPlaying,
                    reducedMotion = reducedMotion,
                )
                FilledTonalButton(
                    onClick = {
                        engine.togglePlay()
                        keyHaptic(KeyHapticAction.Play)
                    },
                    modifier = Modifier
                        .size(Contract.PLAY_BUTTON_DP.dp)
                        .semantics {
                            contentDescription = if (state.isPlaying) {
                                "暂停"
                            } else {
                                "播放"
                            }
                        },
                    shape = playShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme
                            .primaryContainer,
                        contentColor = MaterialTheme.colorScheme
                            .onPrimaryContainer,
                    ),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(
                                Contract.PLAY_ICON_DP.dp,
                            ),
                            strokeWidth = 3.dp,
                        )
                    } else Crossfade(
                        targetState = state.isPlaying,
                        animationSpec = MaterialTheme.motionScheme
                            .fastEffectsSpec(),
                        label = "phonePlayPauseIcon",
                    ) { playing ->
                        Icon(
                            if (playing) {
                                Symbols.Material.Rounded.Filled.Pause
                            } else {
                                Symbols.Material.Rounded
                                    .Filled.PlayArrow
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
                    shapes = ButtonDefaults.shapes(shape = CircleShape),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipNext,
                        contentDescription = "下一首",
                        modifier = Modifier.size(
                            Contract.ICON_SIZE_LARGE_DP.dp,
                        ),
                    )
                }
                ModeButton(
                    icon = if (state.mode == PlayMode.RepeatOne) {
                        Symbols.Material.Rounded.Filled.RepeatOne
                    } else {
                        Symbols.Material.Rounded.Filled.Repeat
                    },
                    unselectedIcon =
                        if (state.mode == PlayMode.RepeatOne) {
                            Symbols.Material.Rounded.RepeatOne
                        } else {
                            Symbols.Material.Rounded.Repeat
                        },
                    label = state.mode.label,
                    selected = state.mode == PlayMode.RepeatOne ||
                        state.mode == PlayMode.RepeatAll,
                    onClick = {
                        engine.toggleRepeat()
                        keyHaptic(KeyHapticAction.Mode)
                        onNotice(engine.state.value.mode.label)
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            // 工具行定稿顺序：歌词/音质/音效/队列（车机为
            // 队列/音质/歌词/音效，手机按定稿 09 屏）
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.Lyrics,
                    unselectedIcon = Symbols.Material.Rounded.Lyrics,
                    label = "歌词",
                    modifier = Modifier.weight(1f),
                    onClick = { showLyric = true },
                )
                Box(Modifier.weight(1f)) {
                    val qualityShort =
                        (state.actualQuality ?: state.quality)
                            .label.removeSuffix("音质")
                    ToolTile(
                        icon = Symbols.Material.Rounded
                            .Filled.HighQuality,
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
                        widthDp = Contract.PHONE_MENU_WIDTH_DP,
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
                                onNotice(
                                    "音质已设为${quality.label}，重新取流中",
                                )
                            },
                        )
                    }
                }
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.GraphicEq,
                    unselectedIcon =
                        Symbols.Material.Rounded.GraphicEq,
                    selected = showEqualizer,
                    label = "音效",
                    modifier = Modifier.weight(1f),
                    onClick = { showEqualizer = true },
                )
                ToolTile(
                    icon = Symbols.Material.Rounded.Filled.QueueMusic,
                    unselectedIcon =
                        Symbols.Material.Rounded.QueueMusic,
                    selected = showQueue,
                    label = if (state.queue.isEmpty()) {
                        "队列"
                    } else {
                        "队列 ${state.queue.size}"
                    },
                    modifier = Modifier.weight(1f),
                    onClick = { showQueue = true },
                )
            }
        }
    }

    if (showQueue) {
        QueueSheet(
            engine = engine,
            onNotice = onNotice,
            onDismiss = { showQueue = false },
            phoneLayout = true,
        )
    }
    if (showEqualizer) {
        EqualizerSheet(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onDismiss = { showEqualizer = false },
            compactTrackHeightDp = Contract.PHONE_EQ_TRACK_HEIGHT_DP,
        )
    }
}
