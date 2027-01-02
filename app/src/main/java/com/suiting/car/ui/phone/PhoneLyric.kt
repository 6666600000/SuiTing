@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

// 手机歌词页（批3，定稿 v3 10 屏）：复用共享 LyricPage 经典
// 歌词（当前行 30/800、其余 21、逐字高亮、翻译/字号页头入口
// 同车机），手机差异经参数关闭：无偏移工具栏（偏移只在设置
// 调）、点行不 seek、底部波浪+控制行常驻。点按歌词区回播放页
// （D-P13）：Initial pass 只观察不消费，滚动/页头/底部控制
// 不受影响。
package com.suiting.car.ui.phone

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.suiting.car.player.PlayerEngine
import com.suiting.car.player.PlayerUiState
import com.suiting.car.ui.Contract
import com.suiting.car.ui.LyricPage
import com.suiting.car.ui.WavySeekBar
import com.suiting.car.ui.formatTime
import com.suiting.car.ui.rememberPlayButtonShape
import com.suiting.car.ui.theme.LocalReducedMotion
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Pause
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipPrevious
import kotlin.math.abs

@Composable
internal fun PhoneLyricPage(
    engine: PlayerEngine,
    state: PlayerUiState,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val onBackNow by rememberUpdatedState(onBack)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .safeDrawingPadding()
            // 点按歌词区回播放页（D-P13）：Initial pass 观察
            // down/up，位移 < touchSlop 且时长 < 300ms 判点按；
            // 排除页头区（顶部约 96）与 footer 区（底部约 180），
            // 全程不 consume，歌词滚动与按钮点击不受影响。
            .pointerInput(Unit) {
                val headerExcludePx =
                    Contract.PHONE_LYRIC_HEADER_EXCLUDE_DP.dp.toPx()
                val footerExcludePx =
                    Contract.PHONE_LYRIC_FOOTER_EXCLUDE_DP.dp.toPx()
                // 「回到当前行」钮在歌词区右下（footer 上方一钮高+
                // 间隙）：该角落点按归按钮，不触发回播放页
                val followZoneExtraPx =
                    (Contract.TOUCH_TARGET_MIN_DP +
                        Contract.PANE_GAP_DP).dp.toPx()
                awaitPointerEventScope {
                    var downX = 0f
                    var downY = 0f
                    var downTimeMs = 0L
                    var tracking = false
                    while (true) {
                        val event = awaitPointerEvent(
                            PointerEventPass.Initial,
                        )
                        val change = event.changes.firstOrNull()
                            ?: continue
                        when {
                            change.pressed &&
                                !change.previousPressed -> {
                                downX = change.position.x
                                downY = change.position.y
                                downTimeMs = change.uptimeMillis
                                tracking = downY > headerExcludePx &&
                                    downY <
                                    size.height - footerExcludePx &&
                                    !(downX >
                                        size.width - footerExcludePx &&
                                        downY > size.height -
                                        footerExcludePx -
                                        followZoneExtraPx)
                            }
                            change.pressed && tracking -> {
                                if (abs(change.position.x - downX) >
                                    viewConfiguration.touchSlop ||
                                    abs(change.position.y - downY) >
                                    viewConfiguration.touchSlop
                                ) {
                                    // 已成滚动/拖动，不判点按
                                    tracking = false
                                }
                            }
                            !change.pressed && tracking -> {
                                tracking = false
                                if (change.uptimeMillis - downTimeMs <
                                    300L
                                ) {
                                    onBackNow()
                                }
                            }
                            else -> tracking = false
                        }
                    }
                }
            },
    ) {
        LyricPage(
            engine = engine,
            onBack = onBack,
            onNotice = onNotice,
            showOffsetToolbar = false,
            lineSeekEnabled = false,
            phoneLayout = true,
            footer = {
                PhoneLyricFooter(
                    engine = engine,
                    state = state,
                    onNotice = onNotice,
                )
            },
        )
    }
}

/**
 * 歌词页底部（定稿 10 屏）：波浪进度+时间+上一首/播放暂停/
 * 下一首，全部绑真实引擎状态；播放键 64 小档同播放页形变
 * 口径（D-P12），上下首 56 tonal 圆。
 */
@Composable
private fun PhoneLyricFooter(
    engine: PlayerEngine,
    state: PlayerUiState,
    onNotice: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        WavySeekBar(
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            isPlaying = state.isPlaying && !state.isBuffering,
            enabled = state.current != null,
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
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement
                .spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = {
                    if (!engine.previous()) {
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
                onClick = { engine.togglePlay() },
                modifier = Modifier
                    .size(Contract.PHONE_LYRIC_PLAY_BUTTON_DP.dp)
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
                Crossfade(
                    targetState = state.isPlaying,
                    animationSpec = MaterialTheme.motionScheme
                        .fastEffectsSpec(),
                    label = "phoneLyricPlayPauseIcon",
                ) { playing ->
                    Icon(
                        if (playing) {
                            Symbols.Material.Rounded.Filled.Pause
                        } else {
                            Symbols.Material.Rounded.Filled.PlayArrow
                        },
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    if (!engine.next()) {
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
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "点按歌词区回播放页",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
.padding(bottom = 4.dp),
        )
    }
}
