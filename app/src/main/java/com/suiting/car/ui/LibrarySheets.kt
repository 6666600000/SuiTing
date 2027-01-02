@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批4 弹窗/底抽屉共享件。规格：v14 加入歌单屏（底抽屉选择列表、新建歌单）、
// 安全确认弹窗屏（AlertDialog 居中圆角 28）、规格07 菜单圆角 12 行高 48、
// 弹窗/底抽屉圆角 28。游客点账号功能 toast 引导登录（无登录门）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import io.github.hlcaptain.symbols.material.rounded.vectors.PlaylistAdd
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.SongInfo
import kotlinx.coroutines.launch

/**
 * 加入歌单底抽屉（单曲/多选共用）：我喜欢 + 自建歌单列表（可编辑曲目的），
 * 顶部新建歌单；游客显示引导登录。选中即加入并关闭，toast 结果。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    songs: List<SongInfo>,
    onDismiss: () -> Unit,
) {
    val account = LocalAccount.current
    val onNotice = LocalNotice.current
    val onOpenLogin = LocalOpenLogin.current
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (account != null && account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshPlaylists()
        }
    }

    // 画布内 overlay 底抽屉（自查 C 段：锚定 1280×720 画布，不贴物理屏）
    AdaptiveBottomSheet(onDismiss = onDismiss, paneTitle = "加入歌单") {
        // M18/Q4/N16：内边距宿主统一横28/底28；qhead 标题+
        // 新建 btn-tonal(48) 同行，副标题在标题下
        Column(Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "加入歌单",
                        // A-18：22sp 标题统一 +Bold700
                        style = MaterialTheme.typography
                            .titleLargeEmphasized
                            .copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        if (songs.size == 1) {
                            "「${songs.first().name}」"
                        } else {
                            "已选 ${songs.size} 首"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme
                            .onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (account != null && account.isLoggedIn && !creating) {
                    FilledTonalButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = { creating = true },
                        modifier = Modifier.height(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Icon(
                            Symbols.Material.Rounded.Filled.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(
                                Contract.ICON_SIZE_DP.dp,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "新建歌单",
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            when {
                account == null || !account.isLoggedIn -> {
                    Text(
                        "登录后可同步歌单与收藏，游客可直接听推荐与歌单",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            onDismiss()
                            onOpenLogin()
                        },
                        modifier = Modifier.height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                    ) {
                        Text("扫码登录", style = MaterialTheme.typography.labelLarge)
                    }
                }
                creating -> {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("歌单名", style = MaterialTheme.typography.labelLarge) },
                        singleLine = true,
                        shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = { creating = false },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("取消", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                if (busy) return@Button
                                busy = true
                                scope.launch {
                                    onNotice(account.createPlaylist(newName))
                                    busy = false
                                    creating = false
                                    newName = ""
                                }
                            },
                            enabled = newName.isNotBlank() && !busy,
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("新建", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                else -> {
                    val editable = account.playlists.filter { it.canEditTracks }
                    if (editable.isEmpty()) {
                        AnimatedStateContent(
                            state = when {
                                account.loading -> "loading"
                                account.error != null -> "error"
                                else -> "empty"
                            },
                        ) { current ->
                            when (current) {
                                "loading" -> LoadingState("正在同步歌单…")
                                "error" -> ErrorState(
                                    account.error ?: "同步失败",
                                ) {
                                    scope.launch {
                                        account.refreshAll(manual = true)
                                    }
                                }
                                else -> EmptyState(
                                    text = "暂无可加入的歌单",
                                    subtitle = "先新建一个歌单",
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            Modifier.heightIn(max = 360.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(2.dp),
                        ) {
                            items(editable, key = { it.id }) { playlist ->
                                Surface(
                                    modifier = animatedItemModifier()
                                        .fillMaxWidth()
                                        .pressClickable(enabled = !busy) {
                                            busy = true
                                            scope.launch {
                                                onNotice(
                                                    account.addToPlaylist(playlist, songs),
                                                )
                                                busy = false
                                                onDismiss()
                                            }
                                        },
                                    shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    ListItem(
                                        colors = ListItemDefaults.colors(
                                            containerColor =
                                                Color.Transparent,
                                        ),
                                        headlineContent = {
                                            Text(
                                                style = MaterialTheme.typography.titleMedium,
                                                text = playlist.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                style = MaterialTheme.typography.bodyMedium,
                                                text = playlist.songCount?.let { "$it 首" }
                                                    ?: "歌单",
                                            )
                                        },
                                        leadingContent = {
                                            // qrow thumb48：我喜欢同
                                            // 48 封面位（无封面时
                                            // errorContainer 心形盒）
                                            if (playlist.isLikedPlaylist &&
                                                playlist.coverUrl.isNullOrEmpty()
                                            ) {
                                                Box(
                                                    Modifier
                                                        .size(
                                                            Contract
                                                                .TOUCH_TARGET_MIN_DP.dp,
                                                        )
                                                        .clip(
                                                            RoundedCornerShape(
                                                                Contract
                                                                    .SHAPE_MEDIUM_DP.dp,
                                                            ),
                                                        )
                                                        .background(
                                                            MaterialTheme
                                                                .colorScheme
                                                                .errorContainer,
                                                        ),
                                                    contentAlignment =
                                                        Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Symbols.Material
                                                            .Rounded.Filled
                                                            .Favorite,
                                                        contentDescription =
                                                            null,
                                                        tint = MaterialTheme
                                                            .colorScheme
                                                            .onErrorContainer,
                                                        modifier = Modifier
                                                            .size(
                                                                Contract
                                                                    .ICON_SIZE_DP.dp,
                                                            ),
                                                    )
                                                }
                                            } else {
                                                CoverImage(
                                                    url = playlist.coverUrl,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .size(Contract.TOUCH_TARGET_MIN_DP.dp)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                Contract.SHAPE_MEDIUM_DP.dp,
                                                            ),
                                                        ),
                                                )
                                            }
                                        },
                                        trailingContent = {
                                            Icon(
                                                Symbols.Material.Rounded.Filled.ChevronRight,
                                                contentDescription = null,
                                            )
                                        },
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

/** 新建歌单弹窗（画布内 overlay，收藏列表页用；弹窗共享件 M17）。 */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    CanvasDialogScaffold(
        icon = Symbols.Material.Rounded.Filled.PlaylistAdd,
        title = "新建歌单",
        onDismiss = onDismiss,
        confirmLabel = "新建",
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onCreate(name) },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = {
                Text(
                    "歌单名",
                    style = MaterialTheme.typography.labelLarge,
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 字节格式化（云盘容量/缓存占用：GB/MB/KB 一位小数）。 */
fun formatBytes(bytes: Long?): String {
    if (bytes == null) return "—"
    return when {
        bytes >= 1_000_000_000L -> "%.1f GB".format(bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1_000_000.0)
        bytes >= 1_000L -> "%.1f KB".format(bytes / 1_000.0)
        else -> "$bytes B"
    }
}
