// 批4 设置全集。规格：v14 设置屏（外观深浅 ButtonGroup/动态取色/种子色菜单、
// 播放与车机）、均衡器屏（预设 Chip、五段竖滑杆偏差保留）、账号管理屏、
// 存储与缓存屏（清理 tonal、上限 ButtonGroup）、关于与更新屏（手动检查、
// 不自动检测）、车载歌词屏（蓝牙/通知/HUD 三开关）、音质菜单屏（当前档勾选）。
// 口径对原版：启动自动播放+安全确认仅启动弹、播放常亮仅播放中、
// 方控开关、缓存上限 256/512/1G/2G/不限默认 512、检查更新仅手动。
package com.suiting.car.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.player.EqPresets
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.theme.PALETTE_STYLE_OPTIONS
import com.suiting.car.ui.theme.styleSupportsSpec2025
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import kotlin.math.roundToInt

/** 主题设置状态（Shell 持有，设置页修改即时生效并持久化）。 */
data class ThemeSettings(
    val mode: Int,
    val dynamicColor: Boolean,
    val seedColorArgb: Long,
    val paletteStyle: String,
    val colorSpec: String,
)

private enum class SettingsSub { Main, Equalizer, CarLyrics, Lyric, Cache, About }

private val SEED_OPTIONS: List<Pair<String, Long>> = listOf(
    "海蓝" to 0xFF0F6FD8L,
    "湖绿" to 0xFF0E7C66L,
    "青柠" to 0xFF5B8C00L,
    "琥珀" to 0xFFB26A00L,
    "珊瑚" to 0xFFD84A35L,
    "玫红" to 0xFFC2185BL,
    "紫罗兰" to 0xFF6A4FD8L,
    "靛蓝" to 0xFF2F4BD8L,
)

@Composable
fun SettingsPage(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    onNotice: (String) -> Unit,
    onOpenLogin: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
) {
    var subName by rememberSaveable { mutableStateOf(SettingsSub.Main.name) }
    val sub = SettingsSub.entries.firstOrNull { it.name == subName } ?: SettingsSub.Main
    BackHandler(enabled = sub != SettingsSub.Main) { subName = SettingsSub.Main.name }

    when (sub) {
        SettingsSub.Main -> SettingsMain(
            engine = engine,
            prefs = prefs,
            theme = theme,
            onThemeChange = onThemeChange,
            onNotice = onNotice,
            onOpenLogin = onOpenLogin,
            openRoute = openRoute,
            openSub = { subName = it.name },
        )
        SettingsSub.Equalizer -> EqualizerPage(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onBack = { subName = SettingsSub.Main.name },
        )
        SettingsSub.CarLyrics -> CarLyricsPage(
            engine = engine,
            onNotice = onNotice,
            onBack = { subName = SettingsSub.Main.name },
        )
        SettingsSub.Lyric -> LyricSettingsPage(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onBack = { subName = SettingsSub.Main.name },
        )
        SettingsSub.Cache -> CachePage(
            prefs = prefs,
            onNotice = onNotice,
            onBack = { subName = SettingsSub.Main.name },
        )
        SettingsSub.About -> AboutPage(
            engine = engine,
            onNotice = onNotice,
            onBack = { subName = SettingsSub.Main.name },
        )
    }
}

@Composable
private fun SettingsScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (onBack != null) {
            SecondaryHeader(title = title, onBack = onBack)
        } else {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        content()
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(vertical = 8.dp)) { content() }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMain(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    onNotice: (String) -> Unit,
    onOpenLogin: () -> Unit,
    openRoute: (ContentRoute) -> Unit,
    openSub: (SettingsSub) -> Unit,
) {
    val account = LocalAccount.current
    val playerState by engine.state.collectAsState()
    var autoPlay by remember { mutableStateOf(prefs.autoPlayOnStartup) }
    var autoPlayConfirm by remember { mutableStateOf(prefs.startupAutoPlayConfirm) }
    var keepScreen by remember { mutableStateOf(prefs.keepScreenOn) }
    var seedMenu by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }

    SettingsScaffold("设置") {
        // 账号行
        SettingsCard {
            ListItem(
                headlineContent = {
                    Text(
                        account?.displayName ?: "游客模式",
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                supportingContent = {
                    Text(
                        if (account != null && account.isLoggedIn) {
                            "酷狗账号已登录 · ${account.vip?.displayLabel ?: "VIP 同步中"}"
                        } else {
                            "游客模式，收藏/云盘需登录"
                        },
                    )
                },
                leadingContent = {
                    Icon(Icons.Filled.Person, contentDescription = null)
                },
                trailingContent = {
                    if (account != null && account.isLoggedIn) {
                        OutlinedButton(
                            onClick = { openRoute(ContentRoute(RouteKind.Account)) },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("账号管理")
                        }
                    } else {
                        Button(
                            onClick = onOpenLogin,
                            modifier = Modifier.height(52.dp),
                        ) {
                            Text("扫码登录")
                        }
                    }
                },
            )
        }

        SectionLabel("外观")
        SettingsCard {
            ListItem(
                headlineContent = {
                    Text("深浅色", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("跟随系统 / 浅色 / 深色") },
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-1 to "跟随系统", 0 to "浅色", 1 to "深色")
                            .forEach { (mode, label) ->
                                FilterChip(
                                    selected = theme.mode == mode,
                                    onClick = {
                                        onThemeChange(theme.copy(mode = mode))
                                        onNotice("深浅色：$label")
                                    },
                                    label = { Text(label) },
                                    leadingIcon = if (theme.mode == mode) {
                                        { ChipCheckIcon() }
                                    } else {
                                        null
                                    },
                                )
                            }
                    }
                },
            )
            SettingsSwitchRow(
                title = "动态取色",
                subtitle = "种子取自壁纸，角色映射不变（Android 12+）",
                checked = theme.dynamicColor,
                onCheckedChange = {
                    onThemeChange(theme.copy(dynamicColor = it))
                    onNotice("动态取色${if (it) "已开" else "已关"}")
                },
            )
            ListItem(
                headlineContent = {
                    Text("种子色", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text(
                        "${PALETTE_STYLE_OPTIONS.firstOrNull { it.first == theme.paletteStyle }?.second ?: theme.paletteStyle}" +
                            " · ${theme.colorSpec}",
                    )
                },
                trailingContent = {
                    Box {
                        FilledTonalButton(
                            onClick = { seedMenu = true },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(20.dp),
                                shape = CircleShape,
                                color = Color(theme.seedColorArgb),
                            ) {}
                            Spacer(Modifier.width(8.dp))
                            Text(
                                SEED_OPTIONS.firstOrNull {
                                    it.second == theme.seedColorArgb
                                }?.first ?: "自定义",
                            )
                        }
                        DropdownMenu(
                            expanded = seedMenu,
                            onDismissRequest = { seedMenu = false },
                        ) {
                            SEED_OPTIONS.forEach { (name, argb) ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    leadingIcon = {
                                        Surface(
                                            modifier = Modifier.size(20.dp),
                                            shape = CircleShape,
                                            color = Color(argb),
                                        ) {}
                                    },
                                    trailingIcon = if (argb == theme.seedColorArgb) {
                                        { ChipCheckIcon() }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        seedMenu = false
                                        onThemeChange(theme.copy(seedColorArgb = argb))
                                        onNotice("种子色：$name")
                                    },
                                )
                            }
                        }
                    }
                },
            )
            ListItem(
                headlineContent = {
                    Text("配色风格", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text(
                        if (styleSupportsSpec2025(theme.paletteStyle)) {
                            "色彩规范可选 2021 / 2025"
                        } else {
                            "保真/内容官方仅支持 SPEC_2021"
                        },
                    )
                },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box {
                            FilledTonalButton(
                                onClick = { styleMenu = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text(
                                    PALETTE_STYLE_OPTIONS.firstOrNull {
                                        it.first == theme.paletteStyle
                                    }?.second ?: theme.paletteStyle,
                                )
                            }
                            DropdownMenu(
                                expanded = styleMenu,
                                onDismissRequest = { styleMenu = false },
                            ) {
                                PALETTE_STYLE_OPTIONS.forEach { (name, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        trailingIcon = if (name == theme.paletteStyle) {
                                            { ChipCheckIcon() }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            styleMenu = false
                                            // 色彩规范过滤：保真/内容强制 2021
                                            val spec = if (
                                                styleSupportsSpec2025(name)
                                            ) {
                                                theme.colorSpec
                                            } else {
                                                "SPEC_2021"
                                            }
                                            onThemeChange(
                                                theme.copy(
                                                    paletteStyle = name,
                                                    colorSpec = spec,
                                                ),
                                            )
                                            onNotice("配色风格：$label · $spec")
                                        },
                                    )
                                }
                            }
                        }
                        listOf("SPEC_2021", "SPEC_2025").forEach { spec ->
                            val enabled = spec == "SPEC_2021" ||
                                styleSupportsSpec2025(theme.paletteStyle)
                            FilterChip(
                                selected = theme.colorSpec == spec,
                                onClick = {
                                    onThemeChange(theme.copy(colorSpec = spec))
                                    onNotice("色彩规范：$spec")
                                },
                                enabled = enabled,
                                label = { Text(spec.removePrefix("SPEC_")) },
                                leadingIcon = if (theme.colorSpec == spec) {
                                    { ChipCheckIcon() }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                },
            )
        }

        SectionLabel("播放与车机")
        SettingsCard {
            SettingsSwitchRow(
                title = "启动自动播放",
                subtitle = "安全确认后继续上次队列",
                checked = autoPlay,
                onCheckedChange = {
                    autoPlay = it
                    prefs.autoPlayOnStartup = it
                    onNotice("启动自动播放${if (it) "已开" else "已关"}")
                },
            )
            if (autoPlay) {
                SettingsSwitchRow(
                    title = "安全确认",
                    subtitle = "仅启动自动播放时弹窗确认",
                    checked = autoPlayConfirm,
                    onCheckedChange = {
                        autoPlayConfirm = it
                        prefs.startupAutoPlayConfirm = it
                        onNotice("安全确认${if (it) "已开" else "已关"}")
                    },
                )
            }
            SettingsSwitchRow(
                title = "播放时保持屏幕常亮",
                subtitle = "仅播放中常亮，暂停后交回系统休眠",
                checked = keepScreen,
                onCheckedChange = {
                    keepScreen = it
                    prefs.keepScreenOn = it
                    onNotice("播放常亮${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                title = "方向盘与 HUD",
                subtitle = "Flyme Auto EAS 媒体中心方控与 HUD",
                checked = playerState.easEnabled,
                onCheckedChange = {
                    engine.setEasEnabled(it)
                    onNotice("方向盘控制${if (it) "已开" else "已关"}")
                },
            )
            ListItem(
                headlineContent = {
                    Text("播放音质", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("按账号权益可选，取流失败逐档降") },
                trailingContent = {
                    Box {
                        FilledTonalButton(
                            onClick = { qualityMenu = true },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text(playerState.quality.label)
                        }
                        DropdownMenu(
                            expanded = qualityMenu,
                            onDismissRequest = { qualityMenu = false },
                        ) {
                            AudioQuality.entries.forEach { quality ->
                                DropdownMenuItem(
                                    text = { Text("${quality.label} ${quality.badge}") },
                                    trailingIcon = if (quality == playerState.quality) {
                                        { ChipCheckIcon() }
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
                },
            )
            SettingsNavRow(
                title = "均衡器",
                subtitle = "预设与五段竖滑杆",
                value = prefs.eqPresetName,
                onClick = { openSub(SettingsSub.Equalizer) },
            )
            SettingsNavRow(
                title = "车载歌词",
                subtitle = "蓝牙 / 通知 / HUD 三开关",
                onClick = { openSub(SettingsSub.CarLyrics) },
            )
            SettingsNavRow(
                title = "歌词设置",
                subtitle = "字号 / 偏移 / 翻译",
                value = "调整",
                onClick = { openSub(SettingsSub.Lyric) },
            )
        }

        SectionLabel("存储与关于")
        SettingsCard {
            SettingsNavRow(
                title = "存储与缓存",
                subtitle = "缓存占用 / 清理 / 上限",
                onClick = { openSub(SettingsSub.Cache) },
            )
            SettingsNavRow(
                title = "关于与更新",
                subtitle = "手动检查更新，不自动检测",
                onClick = { openSub(SettingsSub.About) },
            )
        }
    }
}

// ---------------------------------------------------------------- 均衡器

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerPage(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var enabled by remember { mutableStateOf(prefs.eqEnabled) }
    var presetName by remember { mutableStateOf(prefs.eqPresetName) }
    var levels10 by remember { mutableStateOf(prefs.eqLevels) }
    val uiLevels = EqPresets.uiLevels(levels10)

    fun apply(name: String, levels: List<Int>) {
        presetName = name
        levels10 = levels
        engine.setEqualizer(enabled, name, levels)
    }

    SettingsScaffold("均衡器", onBack) {
        SettingsCard {
            SettingsSwitchRow(
                title = "均衡器",
                subtitle = "关闭时平直输出，曲线保留",
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    engine.setEqualizer(it, presetName, levels10)
                    onNotice("均衡器${if (it) "已开" else "已关"}")
                },
            )
        }
        // 预设 Chip（16 条 + 自定义态）
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EqPresets.PRESETS.chunked(6).forEach { rowPresets ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowPresets.forEach { preset ->
                        FilterChip(
                            selected = presetName == preset.name,
                            onClick = {
                                apply(preset.name, preset.levels)
                                onNotice("均衡器预设：${preset.name}")
                            },
                            label = { Text(preset.name) },
                            leadingIcon = if (presetName == preset.name) {
                                { ChipCheckIcon() }
                            } else {
                                null
                            },
                        )
                    }
                    if (rowPresets.size < 6 && presetName == "自定义") {
                        FilterChip(
                            selected = true,
                            onClick = { onNotice("当前为自定义曲线") },
                            label = { Text("自定义") },
                            leadingIcon = { ChipCheckIcon() },
                        )
                    }
                }
            }
        }
        // 五段竖滑杆（偏差保留：轨 16×300、拇指横条）
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(
                Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                uiLevels.forEachIndexed { index, level ->
                    EqVerticalSlider(
                        label = EqPresets.UI_BAND_LABELS[index],
                        levelMillibel = level,
                        enabled = enabled,
                        onLevelChange = { newLevel ->
                            val nextUi = uiLevels.toMutableList()
                                .also { it[index] = newLevel }
                            apply("自定义", EqPresets.fromUiLevels(nextUi))
                        },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(
                onClick = {
                    apply("平直", EqPresets.byName("平直")!!.levels)
                    onNotice("均衡器已重置为平直")
                },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Text("重置")
            }
            Button(
                onClick = {
                    engine.setEqualizer(enabled, presetName, levels10)
                    onNotice("已保存为$presetName")
                },
                modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Text("保存为自定义")
            }
        }
    }
}

@Composable
private fun EqVerticalSlider(
    label: String,
    levelMillibel: Int,
    enabled: Boolean,
    onLevelChange: (Int) -> Unit,
) {
    val fraction = (levelMillibel + 1200) / 2400f
    var heightPx by remember { mutableFloatStateOf(1f) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "%+.1f".format(levelMillibel / 100.0),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .width(Contract.TOUCH_TARGET_MIN_DP.dp)
                .height(Contract.EQ_TRACK_HEIGHT_DP.dp)
                .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val f = 1f - (offset.y / heightPx).coerceIn(0f, 1f)
                        onLevelChange((f * 2400 - 1200).roundToInt())
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        val f = 1f - (change.position.y / heightPx).coerceIn(0f, 1f)
                        onLevelChange((f * 2400 - 1200).roundToInt())
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // 轨（粗轨 16，secondaryContainer）+ 填充（primary）
            Box(
                Modifier
                    .width(Contract.EQ_TRACK_WIDTH_DP.dp)
                    .height(Contract.EQ_TRACK_HEIGHT_DP.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
            Box(
                Modifier
                    .width(Contract.EQ_TRACK_WIDTH_DP.dp)
                    .height((Contract.EQ_TRACK_HEIGHT_DP * fraction).dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
            )
            // 拇指横条（44×10，稿面 .eqbar .thumb）
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            0,
                            (-(Contract.EQ_TRACK_HEIGHT_DP * fraction) + 5).roundToInt(),
                        )
                    }
                    .width(44.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

// ---------------------------------------------------------------- 车载歌词

@Composable
private fun CarLyricsPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by engine.state.collectAsState()
    SettingsScaffold("车载歌词", onBack) {
        SettingsCard {
            SettingsSwitchRow(
                title = "蓝牙歌词",
                subtitle = "当前行写入标题，提前约 400ms 滚动",
                checked = state.bluetoothLyrics,
                onCheckedChange = {
                    engine.setBluetoothLyrics(it)
                    onNotice("蓝牙歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                title = "通知栏歌词",
                subtitle = "通知副标题显示当前行",
                checked = state.notificationLyrics,
                onCheckedChange = {
                    engine.setNotificationLyrics(it)
                    onNotice("通知栏歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                title = "HUD 歌词",
                subtitle = "仪表/HUD 卡片显示当前行",
                checked = state.hudLyrics,
                onCheckedChange = {
                    engine.setHudLyrics(it)
                    onNotice("HUD 歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                title = "方向盘与 HUD",
                subtitle = "Flyme Auto EAS 媒体中心总开关",
                checked = state.easEnabled,
                onCheckedChange = {
                    engine.setEasEnabled(it)
                    onNotice("方向盘控制${if (it) "已开" else "已关"}")
                },
            )
        }
    }
}

// ---------------------------------------------------------------- 歌词设置

@Composable
private fun LyricSettingsPage(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    var fontScale by remember { mutableFloatStateOf(prefs.lyricFontScale) }
    var offsetSec by remember {
        mutableFloatStateOf(prefs.lyricOffsetMs / 1000f)
    }
    var translation by remember { mutableStateOf(prefs.lyricTranslation) }

    SettingsScaffold("歌词设置", onBack) {
        SettingsCard {
            ListItem(
                headlineContent = {
                    Text("歌词字号", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text("${(fontScale * 100).roundToInt()}%（70–150%）")
                },
            )
            Slider(
                value = fontScale,
                onValueChange = {
                    fontScale = it
                    prefs.lyricFontScale = it
                },
                onValueChangeFinished = {
                    onNotice("歌词字号 ${(fontScale * 100).roundToInt()}%")
                },
                valueRange = 0.7f..1.5f,
                steps = 15,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            ListItem(
                headlineContent = {
                    Text("歌词偏移", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text(
                        "全局偏移 %+.1f 秒（正=提前显示，±20 秒）".format(offsetSec),
                    )
                },
                trailingContent = {
                    TextButton(
                        onClick = {
                            offsetSec = 0f
                            engine.setLyricOffsetMs(0L)
                            onNotice("歌词偏移已重置")
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("重置")
                    }
                },
            )
            Slider(
                value = offsetSec,
                onValueChange = {
                    offsetSec = it
                    engine.setLyricOffsetMs((it * 1000).toLong())
                },
                onValueChangeFinished = {
                    onNotice("歌词偏移 %+.1f 秒".format(offsetSec))
                },
                valueRange = -20f..20f,
                steps = 79,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            SettingsSwitchRow(
                title = "歌词翻译",
                subtitle = "双语歌词显示翻译行",
                checked = translation,
                onCheckedChange = {
                    translation = it
                    prefs.lyricTranslation = it
                    onNotice("歌词翻译${if (it) "已开" else "已关"}")
                },
            )
        }
    }
}

// ---------------------------------------------------------------- 缓存

private fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
}

private fun clearDir(file: File?) {
    if (file == null || !file.exists()) return
    file.listFiles()?.forEach { child ->
        if (child.isDirectory) {
            clearDir(child)
            child.delete()
        } else {
            child.delete()
        }
    }
}

private fun enforceCacheLimit(dirs: List<File?>, limitBytes: Long) {
    if (limitBytes <= 0) return
    val files = mutableListOf<File>()
    fun collect(file: File?) {
        if (file == null || !file.exists()) return
        if (file.isFile) {
            files += file
        } else {
            file.listFiles()?.forEach { collect(it) }
        }
    }
    dirs.forEach { collect(it) }
    var total = files.sumOf { it.length() }
    if (total <= limitBytes) return
    for (file in files.sortedBy { it.lastModified() }) {
        if (total <= limitBytes) break
        val length = file.length()
        if (file.delete()) total -= length
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CachePage(
    prefs: PlayerPrefs,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableLongStateOf(-1L) }
    var limitMb by remember { mutableStateOf(prefs.cacheLimitMb) }
    var clearing by rememberSaveable { mutableStateOf(false) }

    val cacheDirs = remember {
        listOf(context.cacheDir, context.externalCacheDir, context.codeCacheDir)
    }
    fun refreshSize() {
        scope.launch(Dispatchers.IO) {
            val size = cacheDirs.sumOf { dirSize(it) }
            withContext(Dispatchers.Main) { cacheBytes = size }
        }
    }
    LaunchedEffect(Unit) { refreshSize() }

    SettingsScaffold("存储与缓存", onBack) {
        SettingsCard {
            ListItem(
                headlineContent = {
                    Text("缓存占用", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = {
                    Text(
                        if (cacheBytes < 0) {
                            "正在统计…"
                        } else {
                            "歌曲与封面缓存 ${formatBytes(cacheBytes)}"
                        },
                    )
                },
                trailingContent = {
                    FilledTonalButton(
                        onClick = { clearing = true },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("清理缓存")
                    }
                },
            )
            ListItem(
                headlineContent = {
                    Text("缓存位置", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("车机内部存储") },
                trailingContent = {
                    Text(
                        "内部",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            ListItem(
                headlineContent = {
                    Text("缓存上限", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("达到后自动清理旧缓存") },
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            256 to "256 MB",
                            512 to "512 MB",
                            1024 to "1 GB",
                            2048 to "2 GB",
                            0 to "不限",
                        ).forEach { (mb, label) ->
                            FilterChip(
                                selected = limitMb == mb,
                                onClick = {
                                    limitMb = mb
                                    prefs.cacheLimitMb = mb
                                    scope.launch(Dispatchers.IO) {
                                        enforceCacheLimit(
                                            cacheDirs,
                                            if (mb == 0) 0L else mb * 1024L * 1024L,
                                        )
                                        withContext(Dispatchers.Main) {
                                            refreshSize()
                                            onNotice("缓存上限：$label")
                                        }
                                    }
                                },
                                label = { Text(label) },
                                leadingIcon = if (limitMb == mb) {
                                    { ChipCheckIcon() }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                },
            )
        }
    }
    if (clearing) {
        ConfirmDialog(
            title = "清理缓存？",
            text = "将删除歌曲与封面缓存 ${formatBytes(cacheBytes)}，不影响账号与收藏。",
            confirmLabel = "清理",
            onConfirm = {
                clearing = false
                scope.launch(Dispatchers.IO) {
                    cacheDirs.forEach { clearDir(it) }
                    withContext(Dispatchers.Main) {
                        clearCoverBitmapCache()
                        refreshSize()
                        onNotice("缓存已清理")
                    }
                }
            },
            onDismiss = { clearing = false },
        )
    }
}

// ---------------------------------------------------------------- 关于与更新

private data class UpdateInfo(
    val tagName: String,
    val notes: String,
    val downloadUrl: String?,
    val htmlUrl: String?,
)

private fun compareVersions(a: String, b: String): Int {
    val pa = a.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
    val pb = b.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val diff = (pa.getOrNull(i) ?: 0) - (pb.getOrNull(i) ?: 0)
        if (diff != 0) return diff
    }
    return 0
}

@Composable
private fun AboutPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.5.0"
    }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var showNotes by rememberSaveable { mutableStateOf(false) }

    SettingsScaffold("关于与更新", onBack) {
        SettingsCard {
            ListItem(
                headlineContent = {
                    Text("随听", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("版本 $versionName · 车机版 · ${Contract.SLOGAN}") },
            )
            ListItem(
                headlineContent = {
                    Text("检查更新", style = MaterialTheme.typography.titleMedium)
                },
                supportingContent = { Text("手动检查，不自动检测") },
                trailingContent = {
                    FilledTonalButton(
                        onClick = {
                            if (checking) return@FilledTonalButton
                            checking = true
                            scope.launch {
                                val info = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val request = Request.Builder()
                                            .url(
                                                "https://api.github.com/repos/" +
                                                    "6666600000/SuiTing/releases/latest",
                                            )
                                            .header("Accept", "application/vnd.github+json")
                                            .build()
                                        engine.kgClientRef.http.newCall(request)
                                            .execute().use { resp ->
                                                val body = resp.body?.string()
                                                    ?: return@use null
                                                val root = JsonParser.parseString(body)
                                                    .asJsonObject
                                                val assets = root.get("assets")
                                                    ?.takeIf { it.isJsonArray }
                                                    ?.asJsonArray
                                                val apk = assets?.firstOrNull {
                                                    it.asJsonObject.get("name")
                                                        ?.asString
                                                        ?.endsWith(".apk") == true
                                                }?.asJsonObject
                                                UpdateInfo(
                                                    tagName = root.get("tag_name")
                                                        ?.asString ?: "",
                                                    notes = root.get("body")
                                                        ?.asString ?: "",
                                                    downloadUrl = apk
                                                        ?.get("browser_download_url")
                                                        ?.asString,
                                                    htmlUrl = root.get("html_url")
                                                        ?.asString,
                                                )
                                            }
                                    }.getOrNull()
                                }
                                checking = false
                                when {
                                    info == null ->
                                        onNotice("检查更新失败，检查网络后重试")
                                    compareVersions(info.tagName, versionName) > 0 ->
                                        update = info
                                    else ->
                                        onNotice("已是最新版本 $versionName")
                                }
                            }
                        },
                        enabled = !checking,
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text(if (checking) "检查中…" else "检查更新")
                    }
                },
            )
            SettingsNavRow(
                title = "更新日志",
                subtitle = "本版变更",
                value = "查看",
                onClick = { showNotes = true },
            )
        }
    }
    update?.let { info ->
        AlertDialog(
            onDismissRequest = { update = null },
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            title = { Text("发现新版本 ${info.tagName}", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    info.notes.ifEmpty { "新版本已发布。" },
                    modifier = Modifier
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = info.downloadUrl ?: info.htmlUrl
                        if (url != null) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                                )
                            }
                        }
                        update = null
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("下载更新")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { update = null },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("稍后")
                }
            },
        )
    }
    if (showNotes) {
        AlertDialog(
            onDismissRequest = { showNotes = false },
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            title = { Text("本版变更 $versionName", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "资料库（账号/VIP、我喜欢、收藏歌单/专辑、云盘、最近播放、" +
                        "关注歌手、预览磁贴、游客降级）；设置全集（外观/种子/风格/" +
                        "规范、启动自动播放+安全确认、常亮、均衡器、音质、方控、" +
                        "蓝牙/通知/HUD、歌词字号偏移翻译、缓存、账号登出、手动更新）；" +
                        "队列底抽屉定位+多选；歌曲菜单/加入歌单/多选收藏同步账号。",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Button(
                    onClick = { showNotes = false },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text("知道了")
                }
            },
        )
    }
}


/** 左播放器「音效」入口：均衡器底抽屉（与设置均衡器页同一实现）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerSheet(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(
            topStart = Contract.SHAPE_EXTRA_LARGE_DP.dp,
            topEnd = Contract.SHAPE_EXTRA_LARGE_DP.dp,
        ),
    ) {
        Box(Modifier.width(Contract.SHEET_WIDTH_DP.dp).height(640.dp)) {
            EqualizerPage(
                engine = engine,
                prefs = prefs,
                onNotice = onNotice,
                onBack = onDismiss,
            )
        }
    }
}
