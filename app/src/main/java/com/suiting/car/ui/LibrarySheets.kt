// 批4 弹窗/底抽屉共享件。规格：v14 加入歌单屏（底抽屉选择列表、新建歌单）、
// 安全确认弹窗屏（AlertDialog 居中圆角 28）、规格07 菜单圆角 12 行高 48、
// 弹窗/底抽屉圆角 28。游客点账号功能 toast 引导登录（无登录门）。
package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.ChevronRight
import io.github.hlcaptain.symbols.material.rounded.vectors.Favorite
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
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
    CanvasBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 16.dp),
        ) {
            Text(
                "加入歌单",
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Text(
                if (songs.size == 1) "「${songs.first().name}」" else "已选 ${songs.size} 首",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
                            onClick = { creating = false },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("取消", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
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
                    FilledTonalButton(
                        onClick = { creating = true },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Icon(Symbols.Material.Rounded.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("新建歌单", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (editable.isEmpty()) {
                        when {
                            account.loading -> LoadingState("正在同步歌单…")
                            account.error != null -> ErrorState(account.error!!) {
                                scope.launch { account.refreshAll(manual = true) }
                            }
                            else -> EmptyState(
                                text = "暂无可加入的歌单",
                                subtitle = "先新建一个歌单",
                            )
                        }
                    } else {
                        LazyColumn(Modifier.height(360.dp)) {
                            items(editable, key = { it.id }) { playlist ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !busy) {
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
                                            if (playlist.isLikedPlaylist) {
                                                Icon(
                                                    Symbols.Material.Rounded.Filled.Favorite,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                                                )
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
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * 通用确认弹窗（画布内 overlay 居中圆角 28 宽 440，安全确认/登出/
 * 清理/删除共用；自查 C 段锚定画布，不再物理屏 AlertDialog）。
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    dismissLabel: String = "取消",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    CanvasAlertDialog(onDismiss = onDismiss) {
        Column(Modifier.padding(24.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Text(
                        dismissLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.height(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Text(
                        confirmLabel,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/** 新建歌单弹窗（画布内 overlay，收藏列表页用）。 */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    CanvasAlertDialog(onDismiss = onDismiss) {
        Column(Modifier.padding(24.dp)) {
            Text(
                "新建歌单",
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            Spacer(Modifier.height(16.dp))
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
            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onCreate(name) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.height(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Text(
                        "新建",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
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

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = {
            Text(title, style = MaterialTheme.typography.titleMedium)
        },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodyMedium) },
        trailingContent = {
            androidx.compose.material3.Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}

@Composable
internal fun SettingsNavRow(
    title: String,
    subtitle: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        ListItem(
            headlineContent = {
                Text(title, style = MaterialTheme.typography.titleMedium)
            },
            supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodyMedium) },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!value.isNullOrEmpty()) {
                        Text(
                            value,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(Symbols.Material.Rounded.Filled.ChevronRight, contentDescription = null)
                }
            },
        )
    }
}
