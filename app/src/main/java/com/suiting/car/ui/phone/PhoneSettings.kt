@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import com.suiting.car.data.networkHintText

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.kugou.api.AudioQuality
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.AccountController
import com.suiting.car.ui.CanvasDropdownMenu
import com.suiting.car.ui.CanvasMenuItem
import com.suiting.car.ui.CanvasSearchBar
import com.suiting.car.ui.ChipCheckIcon
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.RouteKind
import com.suiting.car.ui.COVER_CACHE_LIMIT_BYTES
import com.suiting.car.ui.Contract
import com.suiting.car.ui.EmptyState
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.EqualizerPage
import com.suiting.car.ui.QualityMenuItems
import com.suiting.car.ui.SEED_OPTIONS
import com.suiting.car.ui.SettingsCard
import com.suiting.car.ui.SettingsNavRow
import com.suiting.car.ui.SettingsRow
import com.suiting.car.ui.SettingsSwitchRow
import com.suiting.car.ui.ThemeSettings
import com.suiting.car.ui.UpdateCheckResult
import com.suiting.car.ui.UpdateInfo
import com.suiting.car.ui.cacheClearNotice
import com.suiting.car.ui.clearCoverBitmapCache
import com.suiting.car.ui.clearDir
import com.suiting.car.ui.coverCacheStats
import com.suiting.car.ui.dirSize
import com.suiting.car.ui.formatBytes
import com.suiting.car.ui.parseUpdateCheck
import com.suiting.car.ui.theme.PALETTE_STYLE_OPTIONS
import com.suiting.car.ui.theme.styleSupportsSpec2025
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Add
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import io.github.hlcaptain.symbols.material.rounded.vectors.Bluetooth
import io.github.hlcaptain.symbols.material.rounded.vectors.Colorize
import io.github.hlcaptain.symbols.material.rounded.vectors.Contrast
import io.github.hlcaptain.symbols.material.rounded.vectors.Description
import io.github.hlcaptain.symbols.material.rounded.vectors.ExpandMore
import io.github.hlcaptain.symbols.material.rounded.vectors.FormatSize
import io.github.hlcaptain.symbols.material.rounded.vectors.GraphicEq
import io.github.hlcaptain.symbols.material.rounded.vectors.HighQuality
import io.github.hlcaptain.symbols.material.rounded.vectors.Info
import io.github.hlcaptain.symbols.material.rounded.vectors.LightMode
import io.github.hlcaptain.symbols.material.rounded.vectors.Lyrics
import io.github.hlcaptain.symbols.material.rounded.vectors.Notifications
import io.github.hlcaptain.symbols.material.rounded.vectors.Palette
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.Remove
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Schedule
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import io.github.hlcaptain.symbols.material.rounded.vectors.Storage
import io.github.hlcaptain.symbols.material.rounded.vectors.SystemUpdate
import io.github.hlcaptain.symbols.material.rounded.vectors.Translate
import io.github.hlcaptain.symbols.material.rounded.vectors.Tune
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import kotlin.math.roundToInt

/**
 * 手机设置（批2，定稿 08+23–27 屏）：搜索设置、账号行、
 * 播放音质（副标题真实口径，不写流量分档假口径，自查 D4）、均衡器整页（五段滑杆真实生效、默认关与车机
 * 同步，复用车机 EqualizerPage compact 形态轨高 230）、
 * 启动自动播放/常亮开关、歌词设置子页、歌词与通知子页
 * （蓝牙/通知开关，隐藏 EAS/HUD，D-P6/D-P8）、外观
 * （深浅色跟随系统默认、种子色、动态取色、对比度、
 * 配色风格菜单组 23 屏）、存储与缓存、关于与更新
 * （版本真实、检查更新真实、居中弹窗）。
 * 全部绑现有 prefs/engine 真实生效；手机隐藏项登记：
 * 方向盘与 HUD、安全确认（D-P7）、HUD 歌词。
 * 批D 中5 组件手机化：设置行57/搜索框48/EQ手机整页/
 * 歌词字号stepper（共享件参数化，车机默认值不变）。
 */
private enum class PhoneSettingsSub {
    Main, Equalizer, Lyric, LyricNotify, Cache, About,
}

/** 设置搜索匹配（纯函数单测）：空查询全显，关键词命中任一。 */
internal fun phoneSettingsMatches(
    query: String,
    vararg keywords: String,
): Boolean {
    val q = query.trim()
    return q.isEmpty() || keywords.any { it.contains(q) }
}

/** 音质行副标题真实口径（纯函数单测，禁流量分档假口径 D4）。 */
internal fun phoneQualitySubtitle(
    quality: AudioQuality,
    qualityAuto: Boolean,
): String = if (qualityAuto) {
    "自动 · 按账号权益可选，取流失败逐档降"
} else {
    "${quality.label} · 按账号权益可选，取流失败逐档降"
}

@Composable
internal fun PhoneSettingsPage(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    account: AccountController,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    var subName by rememberSaveable {
        mutableStateOf(PhoneSettingsSub.Main.name)
    }
    val sub = PhoneSettingsSub.entries.firstOrNull { it.name == subName }
        ?: PhoneSettingsSub.Main
    BackHandler(enabled = sub != PhoneSettingsSub.Main) {
        subName = PhoneSettingsSub.Main.name
    }
    when (sub) {
        PhoneSettingsSub.Main -> PhoneSettingsMain(
            engine = engine,
            prefs = prefs,
            account = account,
            theme = theme,
            onThemeChange = onThemeChange,
            onNotice = onNotice,
            openSub = { subName = it.name },
        )
        PhoneSettingsSub.Equalizer -> PhoneSettingsSubScaffold(
            title = null,
            onBack = { subName = PhoneSettingsSub.Main.name },
            hideHeader = true,
        ) {
            // 批D 中5：EQ 手机整页形态（页头返回+标题20+开关、
            // 预设chip、五段滑杆数值标注、轨高230）
            EqualizerPage(
                engine = engine,
                prefs = prefs,
                onNotice = onNotice,
                onBack = { subName = PhoneSettingsSub.Main.name },
                compact = true,
                compactTrackHeightDp = Contract.PHONE_EQ_TRACK_HEIGHT_DP,
                phoneLayout = true,
            )
        }
        PhoneSettingsSub.Lyric -> PhoneLyricSettingsPage(
            engine = engine,
            prefs = prefs,
            onNotice = onNotice,
            onBack = { subName = PhoneSettingsSub.Main.name },
        )
        PhoneSettingsSub.LyricNotify -> PhoneLyricNotifyPage(
            engine = engine,
            onNotice = onNotice,
            onBack = { subName = PhoneSettingsSub.Main.name },
        )
        PhoneSettingsSub.Cache -> PhoneCachePage(
            onNotice = onNotice,
            onBack = { subName = PhoneSettingsSub.Main.name },
        )
        PhoneSettingsSub.About -> PhoneAboutPage(
            engine = engine,
            onNotice = onNotice,
            onBack = { subName = PhoneSettingsSub.Main.name },
        )
    }
}

@Composable
private fun PhoneSettingsSubScaffold(
    title: String?,
    onBack: () -> Unit,
    hideHeader: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hideHeader) {
            // 内容自带页头（EQ 手机整页）
        } else if (title != null) {
            PhonePageHeader(title = title, onBack = onBack)
        } else {
            Row(Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Icon(
                        Symbols.Material.Rounded.Filled.ArrowBack,
                        contentDescription = "返回",
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
            }
        }
        content()
    }
}

@Composable
private fun PhoneSettingsMain(
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    account: AccountController,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    onNotice: (String) -> Unit,
    openSub: (PhoneSettingsSub) -> Unit,
) {
    val openRoute = LocalPhoneOpenRoute.current
    val openLogin = LocalOpenLogin.current
    val playerState by engine.state.collectAsState()
    var autoPlay by remember { mutableStateOf(prefs.autoPlayOnStartup) }
    var keepScreen by remember { mutableStateOf(prefs.keepScreenOn) }
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    // 批C 中11：设置搜索筛选态返回先清词，初始态交壳层回首页
    BackHandler(enabled = settingsQuery.isNotBlank()) {
        settingsQuery = ""
    }
    var qualityMenu by remember { mutableStateOf(false) }
    var modeMenu by remember { mutableStateOf(false) }
    var seedMenu by remember { mutableStateOf(false) }
    var contrastMenu by remember { mutableStateOf(false) }
    var styleMenu by remember { mutableStateOf(false) }
    val query = settingsQuery.trim()
    fun matches(vararg keywords: String): Boolean =
        phoneSettingsMatches(query, *keywords)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhonePageHeader(title = "设置")
        CanvasSearchBar(
            value = settingsQuery,
            onValueChange = { settingsQuery = it },
            onSearch = { settingsQuery = it },
            placeholder = "搜索设置",
            modifier = Modifier.fillMaxWidth(),
            heightDp = Contract.PHONE_SETTINGS_SEARCH_HEIGHT_DP,
        )
        if (query.isNotEmpty() && !matches(
                "账号", "播放", "音质", "均衡器", "自动播放", "常亮",
                "歌词", "通知", "蓝牙", "外观", "深浅色", "种子色",
                "动态取色", "对比度", "配色风格", "存储", "缓存",
                "关于", "更新",
            )
        ) {
            EmptyState(
                "没有匹配「$query」的设置",
                phoneLayout = true,
                subtitle = "换个关键词试试",
                icon = Symbols.Material.Rounded.Filled.Search,
            )
        }
        if (matches("账号", "登录", "游客")) {
            SettingsCard(title = "账号") {
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Person,
                    avatarUrl = account.avatarUrl,
                    title = if (account.isLoggedIn) {
                        account.displayName
                    } else {
                        "游客模式"
                    },
                    subtitle = if (account.isLoggedIn) {
                        "酷狗账号已登录 · " +
                            (account.vip?.displayLabel
                                ?: if (account.loading) "VIP 同步中"
                                else "VIP 未同步")
                    } else {
                        "游客模式，收藏/云盘需登录"
                    },
                    trailing = {
                        if (account.isLoggedIn) {
                            FilledTonalButton(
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
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                            }
                        } else {
                            Button(
                                shapes = ButtonDefaults.shapes(),
                                onClick = {
                                    openLogin()
                                },
                                modifier = Modifier.height(
                                    Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                                ),
                            ) {
                                Text(
                                    "登录",
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                            }
                        }
                    },
                )
            }
        }
        if (matches("播放", "音质", "均衡器", "自动播放", "常亮")) {
            SettingsCard(title = "播放") {
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.HighQuality,
                    title = "播放音质",
                    subtitle = phoneQualitySubtitle(
                        playerState.quality,
                        playerState.qualityAuto,
                    ),
                    trailing = {
                        Box {
                            FilledTonalButton(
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
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = "选择音质",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                widthDp = Contract.PHONE_MENU_WIDTH_DP,
                                expanded = qualityMenu,
                                onDismissRequest = { qualityMenu = false },
                            ) {
                                QualityMenuItems(
                                    current = playerState.quality,
                                    auto = playerState.qualityAuto,
                                    onSelectAuto = {
                                        qualityMenu = false
                                        engine.setQualityAuto(true)
                                        onNotice(
                                            "音质已设为自动，重新取流中",
                                        )
                                    },
                                    onSelect = { quality ->
                                        qualityMenu = false
                                        engine.setQuality(quality)
                                        onNotice(
                                            "音质已设为${quality.label}，" +
                                                "重新取流中",
                                        )
                                    },
                                )
                            }
                        }
                    },
                )
                SettingsNavRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.GraphicEq,
                    title = "均衡器",
                    subtitle = "预设与五段竖滑杆",
                    value = prefs.eqPresetName,
                    onClick = { openSub(PhoneSettingsSub.Equalizer) },
                )
                SettingsSwitchRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.PlayCircle,
                    title = "启动自动播放",
                    subtitle = "开：打开直接续播；关：弹窗确认后继续",
                    checked = autoPlay,
                    onCheckedChange = {
                        autoPlay = it
                        prefs.autoPlayOnStartup = it
                        onNotice(
                            "启动自动播放${if (it) "已开" else "已关"}",
                        )
                    },
                )
                SettingsSwitchRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.LightMode,
                    title = "播放时保持常亮",
                    subtitle = "仅播放中常亮，暂停后交回系统休眠",
                    checked = keepScreen,
                    onCheckedChange = {
                        keepScreen = it
                        prefs.keepScreenOn = it
                        onNotice(
                            "播放常亮${if (it) "已开" else "已关"}",
                        )
                    },
                )
            }
        }
        if (matches("歌词", "通知", "蓝牙")) {
            SettingsCard(title = "歌词") {
                SettingsNavRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Lyrics,
                    title = "歌词设置",
                    subtitle = "字号 / 偏移 / 翻译",
                    onClick = { openSub(PhoneSettingsSub.Lyric) },
                )
                SettingsNavRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Notifications,
                    title = "歌词与通知",
                    subtitle = "蓝牙 / 通知栏歌词",
                    onClick = { openSub(PhoneSettingsSub.LyricNotify) },
                )
            }
        }
        if (matches(
                "外观", "深浅色", "种子色", "动态取色", "对比度",
                "配色风格",
            )
        ) {
            SettingsCard(title = "外观") {
                val modes = listOf(
                    -1 to "跟随系统",
                    0 to "浅色",
                    1 to "深色",
                )
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Contrast,
                    title = "深浅色",
                    subtitle = modes.firstOrNull {
                        it.first == theme.mode
                    }?.second ?: "跟随系统",
                    trailing = {
                        Box {
                            FilledTonalButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = { modeMenu = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text(
                                    modes.firstOrNull {
                                        it.first == theme.mode
                                    }?.second ?: "跟随系统",
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = "选择深浅色",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                widthDp = Contract.PHONE_MENU_WIDTH_DP,
                                expanded = modeMenu,
                                onDismissRequest = { modeMenu = false },
                            ) {
                                modes.forEach { (mode, label) ->
                                    CanvasMenuItem(
                                        label = label,
                                        icon = Symbols.Material.Rounded
                                            .Filled.Contrast,
                                        selected = mode == theme.mode,
                                        onClick = {
                                            modeMenu = false
                                            onThemeChange(
                                                theme.copy(mode = mode),
                                            )
                                            onNotice("深浅色：$label")
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Colorize,
                    title = "种子色",
                    subtitle = (SEED_OPTIONS.firstOrNull {
                        it.second == theme.seedColorArgb
                    }?.first ?: "自定义") + " · " +
                        (PALETTE_STYLE_OPTIONS.firstOrNull {
                            it.first == theme.paletteStyle
                        }?.second ?: theme.paletteStyle),
                    trailing = {
                        Box {
                            FilledTonalButton(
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
                                    SEED_OPTIONS.firstOrNull {
                                        it.second == theme.seedColorArgb
                                    }?.first ?: "自定义",
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = "选择种子色",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                widthDp = Contract.PHONE_MENU_WIDTH_DP,
                                expanded = seedMenu,
                                onDismissRequest = { seedMenu = false },
                            ) {
                                SEED_OPTIONS.forEach { (name, argb) ->
                                    CanvasMenuItem(
                                        label = name,
                                        selected =
                                            argb == theme.seedColorArgb,
                                        leadingContent = {
                                            Surface(
                                                modifier = Modifier
                                                    .size(20.dp),
                                                shape = CircleShape,
                                                color = Color(argb),
                                            ) {}
                                        },
                                        onClick = {
                                            seedMenu = false
                                            onThemeChange(
                                                theme.copy(
                                                    seedColorArgb = argb,
                                                ),
                                            )
                                            onNotice("种子色：$name")
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
                SettingsSwitchRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Palette,
                    title = "动态取色",
                    subtitle = "跟随壁纸取色（Android 12+）",
                    checked = theme.dynamicColor,
                    onCheckedChange = {
                        onThemeChange(theme.copy(dynamicColor = it))
                        onNotice(
                            "动态取色${if (it) "已开" else "已关"}",
                        )
                    },
                )
                val contrastLevels = listOf("标准", "中", "高")
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Tune,
                    title = "对比度",
                    subtitle = if (theme.dynamicColor) {
                        "动态取色时不生效，关动态取色后按档生成"
                    } else {
                        contrastLevels[
                            theme.contrastLevel.coerceIn(0, 2)
                        ]
                    },
                    trailing = {
                        Box {
                            FilledTonalButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = { contrastMenu = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text(
                                    contrastLevels[
                                        theme.contrastLevel.coerceIn(0, 2)
                                    ],
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = "选择对比度",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                widthDp = Contract.PHONE_MENU_WIDTH_DP,
                                expanded = contrastMenu,
                                onDismissRequest = {
                                    contrastMenu = false
                                },
                            ) {
                                contrastLevels.forEachIndexed {
                                    index, label ->
                                    CanvasMenuItem(
                                        label = label,
                                        icon = Symbols.Material.Rounded
                                            .Filled.Contrast,
                                        selected =
                                            index == theme.contrastLevel,
                                        onClick = {
                                            contrastMenu = false
                                            onThemeChange(
                                                theme.copy(
                                                    contrastLevel = index,
                                                ),
                                            )
                                            onNotice("对比度：$label")
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
                SettingsRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Palette,
                    title = "配色风格",
                    subtitle = (PALETTE_STYLE_OPTIONS.firstOrNull {
                        it.first == theme.paletteStyle
                    }?.second ?: theme.paletteStyle) +
                        " · ${theme.colorSpec}",
                    trailing = {
                        Box {
                            FilledTonalButton(
                                shapes = ButtonDefaults.shapes(),
                                onClick = { styleMenu = true },
                                modifier = Modifier.height(
                                    Contract.TOUCH_TARGET_MIN_DP.dp,
                                ),
                            ) {
                                Text(
                                    PALETTE_STYLE_OPTIONS.firstOrNull {
                                        it.first == theme.paletteStyle
                                    }?.second ?: theme.paletteStyle,
                                    style = MaterialTheme.typography
                                        .labelLarge,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Symbols.Material.Rounded.Filled
                                        .ExpandMore,
                                    contentDescription = "选择配色风格",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            CanvasDropdownMenu(
                                widthDp = Contract.PHONE_MENU_WIDTH_DP,
                                expanded = styleMenu,
                                onDismissRequest = { styleMenu = false },
                            ) {
                                PALETTE_STYLE_OPTIONS.forEach {
                                    (name, label) ->
                                    CanvasMenuItem(
                                        label = label,
                                        icon = Symbols.Material.Rounded
                                            .Filled.Palette,
                                        selected =
                                            name == theme.paletteStyle,
                                        onClick = {
                                            styleMenu = false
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
                    },
                )
                // 色彩规范 2021/2025（保真/内容仅 2021 官方过滤）
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(
                        horizontal = 16.dp,
                        vertical = 8.dp,
                    ),
                ) {
                    listOf("SPEC_2021", "SPEC_2025").forEach { spec ->
                        val enabled = spec == "SPEC_2021" ||
                            styleSupportsSpec2025(theme.paletteStyle)
                        val chipMotion = MaterialTheme.motionScheme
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
                                        animationSpec = chipMotion
                                            .fastSpatialSpec(),
                                    ) + fadeIn(
                                        animationSpec = chipMotion
                                            .fastEffectsSpec(),
                                    ),
                                    exit = shrinkHorizontally(
                                        animationSpec = chipMotion
                                            .fastSpatialSpec(),
                                    ) + fadeOut(
                                        animationSpec = chipMotion
                                            .fastEffectsSpec(),
                                    ),
                                ) {
                                    ChipCheckIcon()
                                }
                            },
                        )
                    }
                }
            }
        }
        if (matches("存储", "缓存", "关于", "更新")) {
            SettingsCard(title = "存储与关于") {
                SettingsNavRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Storage,
                    title = "存储与缓存",
                    subtitle = "封面缓存 / 临时文件 / 清理",
                    onClick = { openSub(PhoneSettingsSub.Cache) },
                )
                SettingsNavRow(
                    minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                    icon = Symbols.Material.Rounded.Filled.Info,
                    title = "关于与更新",
                    subtitle = "手动检查更新，不自动检测",
                    onClick = { openSub(PhoneSettingsSub.About) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------- 歌词设置（24 屏）

/** 歌词字号 stepper 步进（批D 中5，纯函数单测）：±5%，钳70–150%。 */
internal fun phoneLyricFontScaleStep(
    current: Float,
    deltaSteps: Int,
): Float = ((current * 100).roundToInt() + deltaSteps * 5)
    .coerceIn(70, 150) / 100f

/** 歌词偏移 stepper 步进（纯函数单测）：±0.5秒，钳±20秒。 */
internal fun phoneLyricOffsetStep(
    currentSec: Float,
    deltaSteps: Int,
): Float = ((currentSec * 2).roundToInt() + deltaSteps)
    .coerceIn(-40, 40) / 2f

@Composable
private fun PhoneStepperRow(
    valueLabel: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment
            .CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FilledTonalIconButton(
            shapes = IconButtonDefaults.shapes(),
            onClick = onMinus,
            enabled = minusEnabled,
            modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
        ) {
            Icon(
                Symbols.Material.Rounded.Filled.Remove,
                contentDescription = "减小",
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
        }
        Text(
            valueLabel,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
        )
        FilledTonalIconButton(
            shapes = IconButtonDefaults.shapes(),
            onClick = onPlus,
            enabled = plusEnabled,
            modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
        ) {
            Icon(
                Symbols.Material.Rounded.Filled.Add,
                contentDescription = "增大",
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
        }
    }
}

@Composable
private fun PhoneLyricSettingsPage(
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

    PhoneSettingsSubScaffold(title = "歌词设置", onBack = onBack) {
        SettingsCard(title = "显示") {
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.FormatSize,
                title = "歌词字号",
                subtitle = "${(fontScale * 100).roundToInt()}%" +
                    "（70–150%，当前行 30 · 其余行 21）",
            )
            PhoneStepperRow(
                valueLabel = "${(fontScale * 100).roundToInt()}%",
                onMinus = {
                    fontScale = phoneLyricFontScaleStep(fontScale, -1)
                    prefs.lyricFontScale = fontScale
                    onNotice(
                        "歌词字号 ${(fontScale * 100).roundToInt()}%",
                    )
                },
                onPlus = {
                    fontScale = phoneLyricFontScaleStep(fontScale, 1)
                    prefs.lyricFontScale = fontScale
                    onNotice(
                        "歌词字号 ${(fontScale * 100).roundToInt()}%",
                    )
                },
                minusEnabled = fontScale > 0.7f,
                plusEnabled = fontScale < 1.5f,
            )
            // 预览随字号实时缩放（真实预览，非静态示意）
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "夜航的星在云层之上",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (Contract.LYRIC_LINE_FONT_SP *
                            fontScale).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "照着没说完的约定",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = (Contract.LYRIC_CURRENT_FONT_SP *
                            fontScale).sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "如果海岛有来信",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (Contract.LYRIC_LINE_FONT_SP *
                            fontScale).sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsSwitchRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Translate,
                title = "歌词翻译",
                subtitle = "有译文时在原行下方显示",
                checked = translation,
                onCheckedChange = {
                    translation = it
                    prefs.lyricTranslation = it
                    onNotice("歌词翻译${if (it) "已开" else "已关"}")
                },
            )
        }
        SettingsCard(title = "同步") {
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Schedule,
                title = "歌词偏移",
                subtitle = "全局偏移 %+.1f 秒（正=提前显示，±20 秒）"
                    .format(offsetSec),
                trailing = {
                    TextButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            offsetSec = 0f
                            engine.setLyricOffsetMs(0L)
                            onNotice("歌词偏移已重置")
                        },
                        modifier = Modifier.height(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Text(
                            "重置",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
            )
            PhoneStepperRow(
                valueLabel = "%+.1f 秒".format(offsetSec),
                onMinus = {
                    offsetSec = phoneLyricOffsetStep(offsetSec, -1)
                    engine.setLyricOffsetMs(
                        (offsetSec * 1000).toLong(),
                    )
                    onNotice("歌词偏移 %+.1f 秒".format(offsetSec))
                },
                onPlus = {
                    offsetSec = phoneLyricOffsetStep(offsetSec, 1)
                    engine.setLyricOffsetMs(
                        (offsetSec * 1000).toLong(),
                    )
                    onNotice("歌词偏移 %+.1f 秒".format(offsetSec))
                },
                minusEnabled = offsetSec > -20f,
                plusEnabled = offsetSec < 20f,
            )
        }
    }
}

// ---------------------------------------------------------------- 歌词与通知（25 屏）

@Composable
private fun PhoneLyricNotifyPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by engine.state.collectAsState()
    PhoneSettingsSubScaffold(title = "歌词与通知", onBack = onBack) {
        // 批E 中9：通知权限引导双端共用卡（拒绝后引导去系统设置）
        com.suiting.car.ui.NotificationPermissionGuideCard(
            onNotice = onNotice,
            minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
        )
        SettingsCard(title = "车载与耳机") {
            SettingsSwitchRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Bluetooth,
                title = "蓝牙歌词",
                subtitle = "车载/耳机标题显示当前行，提前约 400ms",
                checked = state.bluetoothLyrics,
                onCheckedChange = {
                    engine.setBluetoothLyrics(it)
                    onNotice("蓝牙歌词${if (it) "已开" else "已关"}")
                },
            )
            SettingsSwitchRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Notifications,
                title = "通知栏歌词",
                subtitle = "通知副标题显示当前行",
                checked = state.notificationLyrics,
                onCheckedChange = {
                    engine.setNotificationLyrics(it)
                    onNotice("通知栏歌词${if (it) "已开" else "已关"}")
                },
            )
        }
        Text(
            "连车载蓝牙时，标题走歌词行。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

// ---------------------------------------------------------------- 存储与缓存（26 屏）

@Composable
private fun PhoneCachePage(
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tempBytes by remember { mutableLongStateOf(-1L) }
    var coverStats by remember { mutableStateOf(coverCacheStats()) }
    var clearing by remember { mutableStateOf(false) }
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

    PhoneSettingsSubScaffold(title = "存储与缓存", onBack = onBack) {
        SettingsCard(title = "明细") {
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Storage,
                title = "缓存占用",
                subtitle = if (tempBytes < 0) {
                    "正在统计…"
                } else {
                    "封面内存缓存 ${formatBytes(coverStats.first)} · " +
                        "${coverStats.second} 张" +
                        "（上限 ${formatBytes(COVER_CACHE_LIMIT_BYTES)}，" +
                        "自动淘汰）\n应用临时文件 " +
                        formatBytes(tempBytes)
                },
                trailing = {
                    FilledTonalButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = { clearing = true },
                        modifier = Modifier.height(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Text(
                            "清理缓存",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
            )
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.PlayCircle,
                title = "歌曲缓存",
                subtitle = "无磁盘歌曲缓存，在线取流播放，不占存储",
            )
        }
    }
    if (clearing) {
        PhoneCenterDialog(
            title = "清理缓存？",
            onDismiss = { clearing = false },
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
        ) {
            Text(
                "将清空封面内存缓存并删除应用临时文件，" +
                    "不影响账号与收藏。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

// ---------------------------------------------------------------- 关于与更新（27 屏）

@Composable
private fun PhoneAboutPage(
    engine: PlayerEngine,
    onNotice: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val versionName = remember {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var showNotes by remember { mutableStateOf(false) }

    PhoneSettingsSubScaffold(title = "关于与更新", onBack = onBack) {
        SettingsCard {
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Info,
                title = "随听",
                subtitle = "${Contract.SLOGAN} · 版本 " +
                    "${versionName ?: "未知"} 手机版",
            )
        }
        SettingsCard(title = "更新") {
            SettingsRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.SystemUpdate,
                title = "检查更新",
                subtitle = "手动检查，不自动检测",
                trailing = {
                    FilledTonalButton(
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            if (checking) return@FilledTonalButton
                            checking = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val request = Request.Builder()
                                            .url(
                                                "https://api.github.com/" +
                                                    "repos/6666600000/" +
                                                    "SuiTing/releases/latest",
                                            )
                                            .header(
                                                "Accept",
                                                "application/vnd.github+json",
                                            )
                                            .build()
                                        engine.kgClientRef.http
                                            .newCall(request)
                                            .execute().use { resp ->
                                                parseUpdateCheck(
                                                    resp.code,
                                                    resp.body?.string(),
                                                    versionName,
                                                )
                                            }
                                    }.getOrElse {
                                        UpdateCheckResult.Failed(
                                            "检查更新失败，" +
                                                networkHintText(),
                                        )
                                    }
                                }
                                checking = false
                                when (result) {
                                    is UpdateCheckResult.Failed ->
                                        onNotice(result.message)
                                    is UpdateCheckResult.UpToDate ->
                                        onNotice(
                                            "已是最新版本 " +
                                                result.versionName,
                                        )
                                    is UpdateCheckResult.Available ->
                                        update = result.info
                                }
                            }
                        },
                        enabled = !checking,
                        modifier = Modifier.height(
                            Contract.TOUCH_TARGET_MIN_DP.dp,
                        ),
                    ) {
                        Text(
                            if (checking) "检查中…" else "检查更新",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                },
            )
            SettingsNavRow(
                minHeightDp = Contract.PHONE_SETTINGS_ROW_MIN_HEIGHT_DP,
                icon = Symbols.Material.Rounded.Filled.Description,
                title = "更新日志",
                subtitle = "查看本版本变更",
                onClick = { showNotes = true },
            )
        }
    }
    update?.let { info ->
        PhoneCenterDialog(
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
                info.notes.ifEmpty { "新版本已发布。" },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .heightIn(max = Contract.PHONE_FEATURE_CARD_HEIGHT_DP.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
    if (showNotes) {
        PhoneCenterDialog(
            title = "本版变更 ${versionName ?: "未知版本"}",
            onDismiss = { showNotes = false },
            dismissLabel = null,
            confirmLabel = "知道了",
            onConfirm = { showNotes = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "本版变更以 GitHub Release 说明为准，" +
                        "点下方按钮打开查看。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        val opened = runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(
                                        "https://github.com/6666600000/" +
                                            "SuiTing/releases",
                                    ),
                                ),
                            )
                        }.isSuccess
                        if (!opened) {
                            onNotice("打开失败，检查浏览器后重试")
                        }
                    },
                    modifier = Modifier.height(
                        Contract.TOUCH_TARGET_MIN_DP.dp,
                    ),
                ) {
                    Text(
                        "打开 Release 说明",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
