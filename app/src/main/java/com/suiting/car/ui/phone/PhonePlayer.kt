package com.suiting.car.ui.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.player.PlayerEngine
import com.suiting.car.player.PlayerUiState
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.WavySeekBar
import com.suiting.car.ui.formatTime
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ExpandMore
import io.github.hlcaptain.symbols.material.rounded.vectors.Pause
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipPrevious

/**
 * 手机播放页骨架（批1，定稿 09 屏）：真实封面 312 圆角 28
 * （D-P3）/歌名歌手/波浪进度（与车机共享 WavySeekBar）/
 * 播放控制（播放键 80、上下首 56 tonal，车机合同原样）。
 * 三封面分页、收藏、工具行（歌词/音质/音效/队列）批3 落地，
 * 批1 不画假控件，缺口登记回报。
 */
@Composable
fun PhonePlayerPage(
    engine: PlayerEngine,
    state: PlayerUiState,
    onClose: () -> Unit,
) {
    val song = state.current ?: return
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .safeDrawingPadding()
            .padding(horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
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
                Text(
                    "正在播放",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    song.albumName.ifEmpty { song.singer },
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
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            CoverImage(
                url = song.image.takeIf { it.isNotEmpty() },
                contentDescription = song.name,
                modifier = Modifier
                    .size(Contract.PHONE_PLAYER_COVER_DP.dp)
                    .clip(
                        RoundedCornerShape(
                            Contract.SHAPE_EXTRA_LARGE_DP.dp,
                        ),
                    ),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            song.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOf(song.singer, song.albumName)
                .filter { it.isNotEmpty() }
                .joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        WavySeekBar(
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            isPlaying = state.isPlaying && !state.isBuffering,
            enabled = true,
            onSeek = { engine.seekTo(it) },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(
                formatTime((state.positionMs / 1000).toInt()),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "-${formatTime(((state.durationMs - state.positionMs).coerceAtLeast(0) / 1000).toInt())}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(
                    Contract.ICON_BUTTON_LARGE_DP.dp,
                ),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                onClick = { engine.previous() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipPrevious,
                        contentDescription = "上一首",
                        tint = MaterialTheme.colorScheme
                            .onSecondaryContainer,
                        modifier = Modifier.size(
                            Contract.ICON_SIZE_LARGE_DP.dp,
                        ),
                    )
                }
            }
            Spacer(Modifier.size(24.dp))
            Surface(
                modifier = Modifier.size(Contract.PLAY_BUTTON_DP.dp),
                shape = RoundedCornerShape(
                    Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
                ),
                color = MaterialTheme.colorScheme.primary,
                onClick = { engine.togglePlay() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (state.isPlaying) {
                            Symbols.Material.Rounded.Filled.Pause
                        } else {
                            Symbols.Material.Rounded.Filled.PlayArrow
                        },
                        contentDescription = if (state.isPlaying) {
                            "暂停"
                        } else {
                            "播放"
                        },
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(Contract.PLAY_ICON_DP.dp),
                    )
                }
            }
            Spacer(Modifier.size(24.dp))
            Surface(
                modifier = Modifier.size(
                    Contract.ICON_BUTTON_LARGE_DP.dp,
                ),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                onClick = { engine.next() },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipNext,
                        contentDescription = "下一首",
                        tint = MaterialTheme.colorScheme
                            .onSecondaryContainer,
                        modifier = Modifier.size(
                            Contract.ICON_SIZE_LARGE_DP.dp,
                        ),
                    )
                }
            }
        }
    }
}
