@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

// 批4 设置全集。规格：v14 设置屏（外观深浅 ButtonGroup/动态取色/种子色菜单、
// 播放与车机）、均衡器屏（预设 Chip、五段竖滑杆偏差保留）、账号管理屏、
// 存储与缓存屏（真实占用/清理，批2改口径）、关于与更新屏（手动检查、
// 不自动检测）、车载歌词屏（蓝牙/通知/HUD 三开关）、音质菜单屏（当前档勾选）。
// 口径对原版：启动自动播放+安全确认仅启动弹、播放常亮仅播放中、
// 方控开关、无磁盘歌曲缓存（缓存页只报封面内存+临时文件）、检查更新仅手动。
package com.suiting.car.ui

import com.suiting.car.data.loadFailureText

import androidx.compose.ui.semantics.setProgress

import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.semantics.progressBarRangeInfo

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.ProgressBarRangeInfo

import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.Translate
import io.github.hlcaptain.symbols.material.rounded.vectors.SystemUpdate
import io.github.hlcaptain.symbols.material.rounded.vectors.Storage
import io.github.hlcaptain.symbols.material.rounded.vectors.Shield
import io.github.hlcaptain.symbols.material.rounded.vectors.Schedule
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Palette
import io.github.hlcaptain.symbols.material.rounded.vectors.Notifications
import io.github.hlcaptain.symbols.material.rounded.vectors.Lyrics
import io.github.hlcaptain.symbols.material.rounded.vectors.LightMode
import io.github.hlcaptain.symbols.material.rounded.vectors.Info
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.FormatSize
import io.github.hlcaptain.symbols.material.rounded.vectors.ExpandMore
import io.github.hlcaptain.symbols.material.rounded.vectors.DirectionsCar
import io.github.hlcaptain.symbols.material.rounded.vectors.Description
import io.github.hlcaptain.symbols.material.rounded.vectors.Contrast
import io.github.hlcaptain.symbols.material.rounded.vectors.Colorize
import io.github.hlcaptain.symbols.material.rounded.vectors.Bluetooth
import io.github.hlcaptain.symbols.material.rounded.vectors.RestartAlt
import io.github.hlcaptain.symbols.material.rounded.vectors.Save
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.EqPresets
import com.suiting.car.player.EqApplyResult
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
    // N19 对比度三档：0 标准 / 1 中 / 2 高
    val contrastLevel: Int = 0,
)

private enum class SettingsSub { Main, Equalizer, CarLyrics, Lyric, Cache, About }

internal val SEED_OPTIONS: List<Pair<String, Long>> = listOf(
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
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .panePadding(),
        verticalArrangement = Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
    ) {
        if (onBack != null) {
            // 页头右置动作（M14 EQ Switch）：返回+标题+动作同行
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.spacedBy(Contract.PANE_GAP_DP.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    SecondaryHeader(title = title, onBack = onBack)
                }
                headerAction?.invoke()
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = paneTitleStyle(),
                    modifier = Modifier.weight(1f),
                )
                headerAction?.invoke()
            }
        }
        content()
    }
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
    val chipMotion = MaterialTheme.motionScheme
    val playerState by engine.state.collectAsState()
    var autoPlay by remember { mutableStateOf(prefs.autoPlayOnStartup) }
    var autoPlayConfirm by remember { mutableStateOf(prefs.startupAutoPlayConfirm) }
    var keepScreen by remember { mutableStateOf(prefs.keepScreenOn) }
    var seedMenu by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }
    var qualityMenu by remember { mutableStateOf(false) }
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    val query = settingsQuery.trim()
    fun matches(vararg keywords: String): Boolean =
        query.isEmpty() || keywords.any { it.contains(query) }

    SettingsScaffold(
        "设置",
        headerAction = {
            // M13：页头 searchbar 320 常显（v15 设置屏），
            // 旧折叠 48 图标钮已删
            CanvasSearchBar(
                value = settingsQuery,
                onValueChange = { settingsQuery = it },
                onSearch = { settingsQuery = it },
                placeholder = "搜索设置",
                modifier = Modifier.width(320.dp),
            )
        },
    ) {
        // 四态残留补（批4包D）：设置搜索无匹配空态淡入淡出
        AnimatedVisibility(
            visible = query.isNotEmpty() &&
                !matches(
                    "账号", "外观", "深浅色", "动态取色", "对比度", "种子色",
                    "配色风格", "播放", "自动播放", "常亮", "方向盘", "音质",
                    "均衡器", "歌词", "存储", "缓存", "关于", "更新",
                ),
            enter = fadeIn(
                animationSpec = chipMotion.defaultEffectsSpec(),
            ),
            exit = fadeOut(
                animationSpec = chipMotion.fastEffectsSpec(),
            ),
        ) {
            EmptyState("没有匹配「$query」的设置", subtitle = "换个关键词试试", icon = Symbols.Material.Rounded.Filled.Search)
        }
        // 账号行（SettingsRow 共享件，ic 图标盒补齐 Q3）
        if (matches("账号", "登录", "游客")) SettingsCard {
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Person,
                avatarUrl = account?.avatarUrl,
                title = account?.displayName ?: "游客模式",
                subtitle = if (account != null && account.isLoggedIn) {
                    "酷狗账号已登录 · ${account.vip?.displayLabel ?: if (account.loading) "VIP 同步中" else "VIP 未同步"}"
                } else {
                    "游客模式，收藏/云盘需登录"
                },
                trailing = {
                    if (account != null && account.isLoggedIn) {
                        OutlinedButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                openRoute(ContentRoute(RouteKind.Account))
                            },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                "账号管理",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    } else {
                        Button(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = onOpenLogin,
                            modifier = Modifier.height(
                                Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                            ),
                        ) {
                            Text(
                                "扫码登录",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                },
            )
        }

        if (matches("外观", "深浅色", "动态取色", "对比度", "种子色", "配色风格")) {
        SettingsCard(title = "外观") {
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Contrast,
                title = "深浅色",
                subtitle = "跟随系统 / 浅色 / 深色",
                trailing = {
                    // 深浅色 ButtonGroup（v15 设置屏）
                    val modes = listOf(-1 to "跟随系统", 0 to "浅色", 1 to "深色")
                    ConnectedTabGroup(
                        tabs = modes.map { it.second },
                        selectedIndex = modes.indexOfFirst {
                            it.first == theme.mode
                        }.coerceAtLeast(0),
                        onSelect = { index ->
                            val (mode, label) = modes[index]
                            onThemeChange(theme.copy(mode = mode))
                            onNotice("深浅色：$label")
                        },
                        modifier = Modifier.width(320.dp),
                    )
                },
            )
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.Palette,
                title = "动态取色",
                subtitle = "种子取自壁纸，角色映射不变（Android 12+）",
                checked = theme.dynamicColor,
                onCheckedChange = {
                    onThemeChange(theme.copy(dynamicColor = it))
                    onNotice("动态取色${if (it) "已开" else "已关"}")
                },
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Contrast,
                title = "对比度",
                subtitle = if (theme.dynamicColor) {
                    "动态取色时不生效，关动态取色后按档生成"
                } else {
                    "标准 / 中 / 高，走官方 contrast 参数"
                },
                trailing = {
                    val levels = listOf("标准", "中", "高")
                    ConnectedTabGroup(
                        tabs = levels,
                        selectedIndex = theme.contrastLevel
                            .coerceIn(0, 2),
                        onSelect = { index ->
                            onThemeChange(
                                theme.copy(contrastLevel = index),
                            )
                            onNotice("对比度：${levels[index]}")
                        },
                        modifier = Modifier.width(320.dp),
                    )
                },
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Colorize,
                title = "种子色",
                subtitle = "${PALETTE_STYLE_OPTIONS.firstOrNull { it.first == theme.paletteStyle }?.second ?: theme.paletteStyle}" +
                    " · ${theme.colorSpec}",
                trailing = {
                    Box {
                        FilledTonalButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = { seedMenu = true },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Surface(
                                modifier = Modifier.size(20.dp),
                                shape = CircleShape,
                                color = Color(theme.seedColorArgb),
                            ) {}
                            Spacer(Modifier.width(8.dp))
                            Text(
                                style = MaterialTheme.typography.labelLarge,
                                text = SEED_OPTIONS.firstOrNull {
                                    it.second == theme.seedColorArgb
                                }?.first ?: "自定义",
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Symbols.Material.Rounded.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        CanvasDropdownMenu(
                            expanded = seedMenu,
                            onDismissRequest = { seedMenu = false },
                        ) {
                            SEED_OPTIONS.forEach { (name, argb) ->
                                CanvasMenuItem(
                                    label = name,
                                    selected = argb == theme.seedColorArgb,
                                    leadingContent = {
                                        Surface(
                                            modifier = Modifier.size(20.dp),
                                            shape = CircleShape,
                                            color = Color(argb),
                                        ) {}
                                    },
                                    onClick = {
                                        seedMenu = false
                                        onThemeChange(
                                            theme.copy(seedColorArgb = argb),
                                        )
                                        onNotice("种子色：$name")
                                    },
                                )
                            }
                        }
                    }
                },
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Palette,
                title = "配色风格",
                subtitle = if (styleSupportsSpec2025(theme.paletteStyle)) {
                    "色彩规范可选 2021 / 2025"
                } else {
                    "保真/内容官方仅支持 SPEC_2021"
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box {
                            FilledTonalButton(
                                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                                shapes = ButtonDefaults.shapes(),
                                onClick = { styleMenu = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text(
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                    text = PALETTE_STYLE_OPTIONS
                                        .firstOrNull {
                                            it.first == theme.paletteStyle
                                        }?.second ?: theme.paletteStyle,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                expanded = styleMenu,
                                onDismissRequest = { styleMenu = false },
                            ) {
                                PALETTE_STYLE_OPTIONS.forEach {
                                    (name, label) ->
                                    CanvasMenuItem(
                                        label = label,
                                        icon = Symbols.Material.Rounded
                                            .Filled.Palette,
                                        unselectedIcon = Symbols.Material
                                            .Rounded.Palette,
                                        selected = name == theme.paletteStyle,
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
                                            onNotice(
                                                "配色风格：$label · $spec",
                                            )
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
                                    onThemeChange(
                                        theme.copy(colorSpec = spec),
                                    )
                                    onNotice("色彩规范：$spec")
                                },
                                enabled = enabled,
                                label = {
                                    Text(
                                        spec.removePrefix("SPEC_"),
                                        style = MaterialTheme.typography
                                            .labelLarge,
                                    )
                                },
                                leadingIcon = {
                                    AnimatedVisibility(
                                        visible = theme.colorSpec == spec,
                                        enter = expandHorizontally(
                                            animationSpec = chipMotion.fastSpatialSpec(),
                                        ) + fadeIn(
                                            animationSpec = chipMotion.fastEffectsSpec(),
                                        ),
                                        exit = shrinkHorizontally(
                                            animationSpec = chipMotion.fastSpatialSpec(),
                                        ) + fadeOut(
                                            animationSpec = chipMotion.fastEffectsSpec(),
                                        ),
                                    ) {
                                        ChipCheckIcon()
                                    }
                                },
                            )
                        }
                    }
                },
            )
        }

        }
        if (matches("播放", "自动播放", "常亮", "方向盘", "音质", "均衡器", "歌词", "车机")) {
        SettingsCard(title = "播放与车机") {
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.PlayCircle,
                title = "启动自动播放",
                subtitle = "安全确认后继续上次队列",
                checked = autoPlay,
                onCheckedChange = {
                    autoPlay = it
                    prefs.autoPlayOnStartup = it
                    onNotice("启动自动播放${if (it) "已开" else "已关"}")
                },
            )
            // B1：安全确认行随自动播放纵向展开/收起
            AnimatedVisibility(
                visible = autoPlay,
                enter = androidx.compose.animation.expandVertically(
                    animationSpec = chipMotion.defaultSpatialSpec(),
                ) + androidx.compose.animation.fadeIn(
                    animationSpec = chipMotion.fastEffectsSpec(),
                ),
                exit = androidx.compose.animation.shrinkVertically(
                    animationSpec = chipMotion.defaultSpatialSpec(),
                ) + androidx.compose.animation.fadeOut(
                    animationSpec = chipMotion.fastEffectsSpec(),
                ),
            ) {
                SettingsSwitchRow(
                    icon = Symbols.Material.Rounded.Filled.Shield,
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
                icon = Symbols.Material.Rounded.Filled.LightMode,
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
                icon = Symbols.Material.Rounded.Filled.DirectionsCar,
                title = "方向盘与 HUD",
                subtitle = "Flyme Auto EAS 媒体中心方控与 HUD",
                checked = playerState.easEnabled,
                onCheckedChange = {
                    engine.setEasEnabled(it)
                    onNotice(if (it) "方向盘控制已开启，注册中" else "方向盘控制已关闭")
                },
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.HighQuality,
                title = "播放音质",
                subtitle = "按账号权益可选，取流失败逐档降",
                trailing = {
                    Box {
                        FilledTonalButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = { qualityMenu = true },
                            modifier = Modifier.height(
                                Contract.TOUCH_TARGET_MIN_DP.dp,
                            ),
                        ) {
                            Text(
                                if (playerState.qualityAuto) {
                                    "自动"
                                } else {
                                    playerState.quality.label
                                        .removeSuffix("音质")
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Symbols.Material.Rounded.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        CanvasDropdownMenu(
                            expanded = qualityMenu,
                            onDismissRequest = { qualityMenu = false },
                        ) {
                            QualityMenuItems(
                                current = playerState.quality,
                                auto = playerState.qualityAuto,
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
                },
            )
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.GraphicEq,
                    title = "均衡器",
                subtitle = "预设与五段竖滑杆",
                value = prefs.eqPresetName,
                onClick = { openSub(SettingsSub.Equalizer) },
            )
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.Bluetooth,
                title = "车载歌词",
                subtitle = "蓝牙 / 通知 / HUD 三开关",
                onClick = { openSub(SettingsSub.CarLyrics) },
            )
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.Lyrics,
                title = "歌词设置",
                subtitle = "字号 / 偏移 / 翻译",
                onClick = { openSub(SettingsSub.Lyric) },
            )
        }

        }
        if (matches("存储", "缓存", "关于", "更新")) {
        SettingsCard(title = "存储与关于") {
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.Storage,
                title = "存储与缓存",
                subtitle = "封面内存缓存 / 临时文件 / 清理",
                onClick = { openSub(SettingsSub.Cache) },
            )
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.Info,
                title = "关于与更新",
                subtitle = "手动检查更新，不自动检测",
                onClick = { openSub(SettingsSub.About) },
            )
        }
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
    compact: Boolean = false,
    compactTrackHeightDp: Int = Contract.EQ_SHEET_TRACK_HEIGHT_DP,
    // 批D 中5：手机整页形态（页头返回+标题20+开关、滑杆
    // 数值标注/行距放大），默认车机整页/抽屉不变
    phoneLayout: Boolean = false,
) {
    val chipMotion = MaterialTheme.motionScheme
    var enabled by remember { mutableStateOf(prefs.eqEnabled) }
    var presetName by remember { mutableStateOf(prefs.eqPresetName) }
    var levels10 by remember { mutableStateOf(prefs.eqLevels) }
    var customLevels by remember { mutableStateOf(prefs.eqCustomLevels) }

    // EQ 开关提示按引擎真实应用结果报（三态，不乐观报已开）
    fun eqNotice(on: Boolean) {
        val result = engine.setEqualizer(on, presetName, levels10)
        onNotice(
            when {
                !on -> "均衡器已关"
                result == EqApplyResult.Applied -> "均衡器已开"
                result == EqApplyResult.PendingSession ->
                    "均衡器已开启，播放开始后生效"
                else -> "均衡器开启失败，设备不支持"
            },
        )
    }
    val uiLevels = EqPresets.uiLevels(levels10)

    fun apply(name: String, levels: List<Int>) {
        presetName = name
        levels10 = levels
        engine.setEqualizer(enabled, name, levels)
    }

    // 合同 v14 均衡器屏：页头（返回+标题+右侧 Switch）+ 单行预设 Chip +
    // 五段竖滑杆（轨 300、频段标签在轨下）+ 重置/保存工具栏，整页占
    // 内容窗格。抽屉形态（compact）同构压缩：标题+Switch 同行、预设
    // 单行横滑、轨高 EQ_SHEET_TRACK_HEIGHT_DP，整抽屉不滚动一屏可见
    // （旧实现把整页塞进 640 高抽屉，频段标签被截在折叠线下）。
    val content: @Composable () -> Unit = {
        if (phoneLayout) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = onBack)
                Text(
                    "均衡器",
                    style = MaterialTheme.typography.titleLarge
                        .copy(
                            fontSize =
                                Contract.PHONE_SECONDARY_TITLE_SP.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        eqNotice(it)
                    },
                )
            }
        } else if (compact) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "均衡器",
                    // R-25：抽屉标题 22/700 与队列/加入歌单同档，
                    // 整页仍 32 paneTitleStyle
                    style = MaterialTheme.typography
                        .titleLargeEmphasized
                        .copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        eqNotice(it)
                    },
                )
            }
        }
        // 整页形态页头 Switch 右置见下方 SettingsScaffold
        // headerAction（M14 同构抽屉，不再进卡）
        // 预设 Chip 单行横滑（M14 整页同构抽屉，旧整页
        // 三行平铺已删；16 预设 + 自定义态）
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(EqPresets.PRESETS, key = { it.name }) { preset ->
                FilterChip(
                    selected = presetName == preset.name,
                    onClick = {
                        apply(preset.name, preset.levels)
                        onNotice("均衡器预设：${preset.name}")
                    },
                    modifier = animatedItemModifier(),
                    label = {
                        Text(
                            preset.name,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = {
                        AnimatedVisibility(
                            visible = presetName == preset.name,
                            enter = expandHorizontally(
                                animationSpec =
                                    chipMotion.fastSpatialSpec(),
                            ) + fadeIn(
                                animationSpec =
                                    chipMotion.fastEffectsSpec(),
                            ),
                            exit = shrinkHorizontally(
                                animationSpec =
                                    chipMotion.fastSpatialSpec(),
                            ) + fadeOut(
                                animationSpec =
                                    chipMotion.fastEffectsSpec(),
                            ),
                        ) {
                            ChipCheckIcon()
                        }
                    },
                )
            }
            if (presetName == "自定义" || customLevels != null) {
                item(key = "eq-custom") {
                    FilterChip(
                        selected = presetName == "自定义",
                        onClick = {
                            val snapshot = customLevels
                            if (snapshot != null) {
                                apply("自定义", snapshot)
                                onNotice("已应用自定义曲线")
                            } else {
                                onNotice("尚未保存自定义曲线，调好后点保存为自定义")
                            }
                        },
                        modifier = animatedItemModifier(),
                        label = {
                            Text(
                                "自定义",
                                style = MaterialTheme.typography
                                    .labelLarge,
                            )
                        },
                        leadingIcon = {
                            AnimatedVisibility(
                                visible = presetName == "自定义",
                                enter = expandHorizontally(
                                    animationSpec =
                                        chipMotion.fastSpatialSpec(),
                                ) + fadeIn(
                                    animationSpec =
                                        chipMotion.fastEffectsSpec(),
                                ),
                                exit = shrinkHorizontally(
                                    animationSpec =
                                        chipMotion.fastSpatialSpec(),
                                ) + fadeOut(
                                    animationSpec =
                                        chipMotion.fastEffectsSpec(),
                                ),
                            ) {
                                ChipCheckIcon()
                            }
                        },
                    )
                }
            }
        }
        // 五段竖滑杆去卡（M14：eqbar padding12/24 gap28
        // 无卡，偏差保留竖滑杆轨16×300、拇指横条）
        Row(
            Modifier.fillMaxWidth()
                .padding(
                    horizontal = if (phoneLayout) 8.dp else 24.dp,
                    vertical = if (phoneLayout) 20.dp else 12.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(
                if (phoneLayout) 16.dp else 28.dp,
            ),
        ) {
            uiLevels.forEachIndexed { index, level ->
                EqVerticalSlider(
                    label = EqPresets.UI_BAND_LABELS[index],
                    levelMillibel = level,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    trackHeightDp = if (compact) {
                        compactTrackHeightDp
                    } else {
                        Contract.EQ_TRACK_HEIGHT_DP
                    },
                    showValue = phoneLayout,
                    onLevelChange = { newLevel ->
                        val nextUi = uiLevels.toMutableList()
                            .also { it[index] = newLevel }
                        apply("自定义", EqPresets.fromUiLevels(nextUi))
                    },
                )
            }
        }
        // toolbar 居中 toolbtn（M14：restart_alt 重置 /
        // save 保存为自定义）
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = Contract.TOOLBAR_MIN_HEIGHT_DP.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolButton(
                icon = Symbols.Material.Rounded.Filled.RestartAlt,
                label = "重置",
                onClick = {
                    apply("平直", EqPresets.byName("平直")!!.levels)
                    onNotice("均衡器已重置为平直")
                },
            )
            Spacer(Modifier.width(8.dp))
            ToolButton(
                icon = Symbols.Material.Rounded.Filled.Save,
                label = "保存为自定义",
                onClick = {
                    prefs.eqCustomLevels = levels10
                    customLevels = levels10
                    presetName = "自定义"
                    engine.setEqualizer(enabled, "自定义", levels10)
                    onNotice("已保存为自定义曲线")
                },
            )
        }
    }
    if (compact) {
        // 内边距宿主统一横28/底28（N16）
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    } else {
        SettingsScaffold(
            "均衡器",
            onBack,
            headerAction = {
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        eqNotice(it)
                    },
                )
            },
        ) { content() }
    }
}

/** EQ 拇指纵向偏移（dp）：底对齐拇指中心移到 fraction×轨高处。 */
internal fun eqThumbOffsetDp(trackHeightDp: Int, fraction: Float): Float =
    -(trackHeightDp * fraction) + 5f

@Composable
private fun EqVerticalSlider(
    label: String,
    levelMillibel: Int,
    enabled: Boolean,
    onLevelChange: (Int) -> Unit,
    trackHeightDp: Int = Contract.EQ_TRACK_HEIGHT_DP,
    modifier: Modifier = Modifier,
    showValue: Boolean = false,
) {
    val fraction = (levelMillibel + 1200) / 2400f
    // B30：预设切换填充/拇指 spatial 动画到新值，拖动中直跟手
    var eqDragging by remember { mutableStateOf(false) }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = if (eqDragging) {
            androidx.compose.animation.core.snap()
        } else {
            MaterialTheme.motionScheme.fastSpatialSpec()
        },
        label = "eqFraction",
    )
    val displayFraction = if (eqDragging) fraction else animatedFraction
    var heightPx by remember { mutableFloatStateOf(1f) }
    // pointerInput 捕获审计：回调走最新值，拖一档改其他档不旧基线回滚
    val onLevelChangeNow by rememberUpdatedState(onLevelChange)
    // M14：无 +x.x 数值行（合同 eqbar 只有轨+频段标签）
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showValue) {
            Text(
                "%+.1f".format(levelMillibel / 100f),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
        }
        Box(
            modifier = Modifier
                .width(Contract.TOUCH_TARGET_MIN_DP.dp)
                .height(trackHeightDp.dp)
                .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
                // B30：slider 语义（读屏报值+可调）
                .semantics {
                    contentDescription = "$label 均衡器"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = fraction,
                        range = 0f..1f,
                    )
                    setProgress { target ->
                        if (enabled) {
                            onLevelChangeNow(
                                (target.coerceIn(0f, 1f) * 2400 - 1200)
                                    .roundToInt(),
                            )
                            true
                        } else {
                            false
                        }
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val f = 1f - (offset.y / heightPx).coerceIn(0f, 1f)
                        onLevelChangeNow((f * 2400 - 1200).roundToInt())
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { eqDragging = true },
                        onDragEnd = { eqDragging = false },
                        onDragCancel = { eqDragging = false },
                    ) { change, _ ->
                        val f = 1f - (change.position.y / heightPx).coerceIn(0f, 1f)
                        onLevelChangeNow((f * 2400 - 1200).roundToInt())
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // 轨（粗轨 16，secondaryContainer）+ 填充（primary）
            Box(
                Modifier
                    .width(Contract.SLIDER_TRACK_HEIGHT_DP.dp)
                    .height(trackHeightDp.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            )
            Box(
                Modifier
                    .width(Contract.SLIDER_TRACK_HEIGHT_DP.dp)
                    .height((trackHeightDp * displayFraction).dp)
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
                        // IntOffset 是 px：dp 值必须经 Density 换算
                        // （旧实现把 dp 当 px，density≠1 时拇指错位）
                        IntOffset(
                            0,
                            eqThumbOffsetDp(trackHeightDp, displayFraction)
                                .dp.roundToPx(),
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
        Spacer(Modifier.height(12.dp))
        Text(
            label,
            // eqbar span 13/650 onSurfaceVariant
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = Contract.EQ_BAND_LABEL_FONT_SP.sp,
                fontWeight = androidx.compose.ui.text.font
                    .FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        // 批E 中9：车机补通知权限引导行（同手机设置引导口径，
        // 已授予不渲染，拒绝后点按去系统设置开启）
        NotificationPermissionGuideCard(onNotice = onNotice)
        SettingsCard {
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.Bluetooth,
                title = "蓝牙歌词",
                subtitle = "当前行写入标题，提前约 400ms 滚动",
                checked = state.bluetoothLyrics,
                onCheckedChange = {
                    engine.setBluetoothLyrics(it)
                    onNotice("蓝牙歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.Notifications,
                title = "通知栏歌词",
                subtitle = "通知副标题显示当前行",
                checked = state.notificationLyrics,
                onCheckedChange = {
                    engine.setNotificationLyrics(it)
                    onNotice("通知栏歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.DirectionsCar,
                title = "HUD 歌词",
                subtitle = "仪表/HUD 卡片显示当前行",
                checked = state.hudLyrics,
                onCheckedChange = {
                    engine.setHudLyrics(it)
                    onNotice("HUD 歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                icon = Symbols.Material.Rounded.Filled.DirectionsCar,
                title = "方向盘与 HUD",
                subtitle = "Flyme Auto EAS 媒体中心总开关",
                checked = state.easEnabled,
                onCheckedChange = {
                    engine.setEasEnabled(it)
                    onNotice(if (it) "方向盘控制已开启，注册中" else "方向盘控制已关闭")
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
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.FormatSize,
                title = "歌词字号",
                subtitle = "${(fontScale * 100).roundToInt()}%（70–150%）",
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
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Schedule,
                title = "歌词偏移",
                subtitle = "全局偏移 %+.1f 秒（正=提前显示，±20 秒）"
                    .format(offsetSec),
                trailing = {
                    TextButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            offsetSec = 0f
                            engine.setLyricOffsetMs(0L)
                            onNotice("歌词偏移已重置")
                        },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("重置", style = MaterialTheme.typography.labelLarge)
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
                icon = Symbols.Material.Rounded.Filled.Translate,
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
//
// 批2 假成功清零（D-H1 改口径）：本应用无磁盘歌曲缓存（播放直连取流、
// OkHttp 无 Cache），旧页「歌曲与封面缓存 X + 2/5/10GB 上限」是假口径，
// 且按 mtime 删任意文件含 codeCacheDir。改后只报真实两项：封面内存
// 缓存（CoverLoader 字节 LRU，上限 32MB 自动淘汰）+ 应用临时文件
// （cacheDir/externalCacheDir 实测）；清理按实际释放/失败数报。

internal fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
}

/** 清目录并回报（释放字节, 失败项数），不假报全清。 */
internal fun clearDir(file: File?): Pair<Long, Int> {
    if (file == null || !file.exists()) return 0L to 0
    var freed = 0L
    var failed = 0
    file.listFiles()?.forEach { child ->
        if (child.isDirectory) {
            val (childFreed, childFailed) = clearDir(child)
            freed += childFreed
            failed += childFailed
            if (!child.delete() && child.exists()) failed++
        } else {
            val length = child.length()
            if (child.delete()) freed += length else failed++
        }
    }
    return freed to failed
}

/** 清理结果文案（纯函数单测）：全成报释放量，部分失败明说。 */
internal fun cacheClearNotice(freedBytes: Long, failedCount: Int): String =
    if (failedCount <= 0) {
        "缓存已清理，释放 ${formatBytes(freedBytes)}"
    } else {
        "部分缓存清理失败（$failedCount 项），已释放 ${formatBytes(freedBytes)}"
    }

@Composable
private fun CachePage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tempBytes by remember { mutableLongStateOf(-1L) }
    var coverStats by remember { mutableStateOf(coverCacheStats()) }
    var clearing by rememberSaveable { mutableStateOf(false) }

    val tempDirs = remember {
        listOf(context.cacheDir, context.externalCacheDir)
    }
    fun refreshSize() {
        coverStats = coverCacheStats()
        scope.launch(Dispatchers.IO) {
            val size = tempDirs.sumOf { dirSize(it) }
            withContext(Dispatchers.Main) { tempBytes = size }
        }
    }
    LaunchedEffect(Unit) { refreshSize() }

    SettingsScaffold("存储与缓存", onBack) {
        SettingsCard {
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Storage,
                title = "缓存占用",
                subtitle = if (tempBytes < 0) {
                    "正在统计…"
                } else {
                    "封面内存缓存 ${formatBytes(coverStats.first)} · " +
                        "${coverStats.second} 张" +
                        "（上限 ${formatBytes(COVER_CACHE_LIMIT_BYTES)}，" +
                        "自动淘汰）\n应用临时文件 ${formatBytes(tempBytes)}"
                },
                trailing = {
                    FilledTonalButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = { clearing = true },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text("清理缓存", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.PlayCircle,
                title = "歌曲缓存",
                subtitle = "无磁盘歌曲缓存，在线取流播放，不占存储",
            )
        }
    }
    if (clearing) {
        ConfirmDialog(
            icon = Symbols.Material.Rounded.Filled.Storage,
            title = "清理缓存？",
            text = "将清空封面内存缓存并删除应用临时文件，" +
                "不影响账号与收藏。",
            confirmLabel = "清理",
            onConfirm = {
                clearing = false
                scope.launch(Dispatchers.IO) {
                    var freed = 0L
                    var failed = 0
                    tempDirs.forEach { dir ->
                        val (dirFreed, dirFailed) = clearDir(dir)
                        freed += dirFreed
                        failed += dirFailed
                    }
                    withContext(Dispatchers.Main) {
                        freed += clearCoverBitmapCache()
                        refreshSize()
                        onNotice(cacheClearNotice(freed, failed))
                    }
                }
            },
            onDismiss = { clearing = false },
        )
    }
}

// ---------------------------------------------------------------- 关于与更新

internal data class UpdateInfo(
    val tagName: String,
    val notes: String,
    val downloadUrl: String?,
    val htmlUrl: String?,
)

/**
 * 版本比较：剥 v 前缀与 -beta/+build 后缀，逐段取数字前缀。
 * 任一侧无数字段返回 null（不可比），不许当 0 误判已是最新。
 */
internal fun compareVersions(a: String, b: String): Int? {
    fun parts(v: String): List<Int>? {
        val core = v.trim().removePrefix("v")
            .substringBefore("-").substringBefore("+")
        if (core.isEmpty()) return null
        val segments = core.split(".")
        val parsed = segments.map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull()
                ?: return null
        }
        return parsed
    }
    val pa = parts(a) ?: return null
    val pb = parts(b) ?: return null
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val diff = (pa.getOrNull(i) ?: 0) - (pb.getOrNull(i) ?: 0)
        if (diff != 0) return diff
    }
    return 0
}

/** 检查更新结果：失败与已是最新严格分开（D-H2）。 */
internal sealed interface UpdateCheckResult {
    data class Failed(val message: String) : UpdateCheckResult
    data class UpToDate(val versionName: String) : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
}

/**
 * 解析 GitHub releases/latest 响应（纯函数单测）：
 * 非 2xx、body 空/非 JSON、tag 缺失或不可比，一律 Failed，
 * 不再落 else 报已是最新。
 */
internal fun parseUpdateCheck(
    httpCode: Int,
    body: String?,
    currentVersion: String?,
): UpdateCheckResult {
    if (currentVersion.isNullOrBlank()) {
        return UpdateCheckResult.Failed("无法读取当前版本，检查更新失败")
    }
    if (httpCode !in 200..299) {
        return UpdateCheckResult.Failed(
            "检查更新失败（HTTP $httpCode），稍后重试",
        )
    }
    if (body.isNullOrBlank()) {
        return UpdateCheckResult.Failed("检查更新失败，稍后重试")
    }
    val root = runCatching {
        JsonParser.parseString(body).asJsonObject
    }.getOrNull() ?: return UpdateCheckResult.Failed(
        "检查更新失败，稍后重试",
    )
    val tag = root.get("tag_name")?.takeIf { it.isJsonPrimitive }
        ?.asString?.takeIf { it.isNotBlank() }
        ?: return UpdateCheckResult.Failed("检查更新失败，稍后重试")
    val cmp = compareVersions(tag, currentVersion)
        ?: return UpdateCheckResult.Failed("检查更新失败，稍后重试")
    if (cmp <= 0) return UpdateCheckResult.UpToDate(currentVersion)
    val assets = root.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray
    val apk = assets?.firstOrNull {
        it.isJsonObject &&
            it.asJsonObject.get("name")?.takeIf { n -> n.isJsonPrimitive }
                ?.asString?.endsWith(".apk") == true
    }?.asJsonObject
    return UpdateCheckResult.Available(
        UpdateInfo(
            tagName = tag,
            notes = root.get("body")?.takeIf { it.isJsonPrimitive }
                ?.asString ?: "",
            downloadUrl = apk?.get("browser_download_url")
                ?.takeIf { it.isJsonPrimitive }?.asString,
            htmlUrl = root.get("html_url")
                ?.takeIf { it.isJsonPrimitive }?.asString,
        ),
    )
}

@Composable
private fun AboutPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 读不到版本明说未知，不硬编码兜底假版本参与比较
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var showNotes by rememberSaveable { mutableStateOf(false) }

    SettingsScaffold("关于与更新", onBack) {
        SettingsCard {
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.Info,
                title = "随听",
                subtitle = "版本 ${versionName ?: "未知"} · 车机版 · ${Contract.SLOGAN}",
            )
            SettingsRow(
                icon = Symbols.Material.Rounded.Filled.SystemUpdate,
                title = "检查更新",
                subtitle = "手动检查，不自动检测",
                trailing = {
                    FilledTonalButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            if (checking) return@FilledTonalButton
                            checking = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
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
                                                parseUpdateCheck(
                                                    resp.code,
                                                    resp.body?.string(),
                                                    versionName,
                                                )
                                            }
                                    }.getOrElse {
                                        UpdateCheckResult.Failed(
                                            loadFailureText("检查更新"),
                                        )
                                    }
                                }
                                checking = false
                                when (result) {
                                    is UpdateCheckResult.Failed ->
                                        onNotice(result.message)
                                    is UpdateCheckResult.UpToDate ->
                                        onNotice("已是最新版本 ${result.versionName}")
                                    is UpdateCheckResult.Available ->
                                        update = result.info
                                }
                            }
                        },
                        enabled = !checking,
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text(if (checking) "检查中…" else "检查更新", style = MaterialTheme.typography.labelLarge)
                    }
                },
            )
            SettingsNavRow(
                icon = Symbols.Material.Rounded.Filled.Description,
                title = "更新日志",
                subtitle = "本版变更",
                onClick = { showNotes = true },
            )
        }
    }
    update?.let { info ->
        // 更新弹窗共享件（O2 登记形态：dic + btn-out 稍后 +
        // primary 下载更新，与确认弹窗同构）
        CanvasDialogScaffold(
            icon = Symbols.Material.Rounded.Filled.SystemUpdate,
            title = "发现新版本 ${info.tagName}",
            onDismiss = { update = null },
            dismissLabel = "稍后",
            confirmLabel = "下载更新",
            onConfirm = {
                val url = info.downloadUrl ?: info.htmlUrl
                when {
                    url == null ->
                        onNotice("新版本没有可下载的安装包，稍后重试")
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                        )
                    }.isSuccess -> update = null
                    else ->
                        onNotice("打开下载失败，检查浏览器后重试")
                }
            },
        ) {
            Text(
                style = MaterialTheme.typography.bodyMedium,
                text = info.notes.ifEmpty { "新版本已发布。" },
                modifier = Modifier
                    .height(320.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
    if (showNotes) {
        CanvasDialogScaffold(
            icon = Symbols.Material.Rounded.Filled.Description,
            title = "本版变更 ${versionName ?: "未知版本"}",
            onDismiss = { showNotes = false },
            dismissLabel = null,
            confirmLabel = "知道了",
            onConfirm = { showNotes = false },
        ) {
            Text(
                style = MaterialTheme.typography.bodyMedium,
                text = "本版变更以 GitHub Release 说明为准。",
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        }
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
    compactTrackHeightDp: Int = Contract.EQ_SHEET_TRACK_HEIGHT_DP,
) {
    AdaptiveBottomSheet(onDismiss = onDismiss, paneTitle = "均衡器") {
        EqualizerPage(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onBack = onDismiss,
            compact = true,
            compactTrackHeightDp = compactTrackHeightDp,
        )
    }
}
