package com.suiting.car.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.theme.SuiTingTheme
import kotlin.math.min

/**
 * 随听外壳。规格：music-md3ex-car-design-v14.html 规格节 + docs/contract.json。
 * 1280×720 固定画布等比缩放 letterbox（手机=车机同画面，无 WindowSizeClass
 * 重排/底栏/迷你条，Manifest 不锁方向）；三窗格：导航轨 80（指示器官方 56×32）+
 * 固定播放器 384 + 内容窗格；五目的地首页/发现/搜索/资料库/设置，
 * 二级页只在内容窗格导航栈内（左播放器与导航不动）。
 * S-16 状态保持：目的地/路由栈/登录态/深色选择 rememberSaveable，
 * 各内容页内部状态（排序/多选/标签/搜索词等）同口径。
 * 控件全部真实可点；未接数据的功能明示批次（PLACEHOLDER(批N) 注释 + 界面文案含批），
 * 不留空 onClick。
 */
@Composable
fun SuiTingShell(
    gateway: QrAuthGateway?,
    engine: PlayerEngine,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    // -1 跟随系统 / 0 浅色 / 1 深色（S-16 可保存编码）
    var darkCode by rememberSaveable { mutableIntStateOf(-1) }
    val systemDark = isSystemInDarkTheme()
    val isDark = when (darkCode) {
        0 -> false
        1 -> true
        else -> systemDark
    }
    SuiTingTheme(isDark = isDark) {
        ScaledCanvas {
            ShellContent(
                gateway = gateway,
                engine = engine,
                onLoginSuccess = onLoginSuccess,
                isDark = isDark,
                onDarkChange = { darkCode = if (it) 1 else 0 },
            )
        }
    }
}

/**
 * 固定画布缩放：scale=min(w/1280,h/720)，letterbox 居中。
 * 通过放大 LocalDensity 实现等比缩放，触控坐标与字号随画布一致放大，
 * 任意窗口（手机竖屏/车机横屏）都是同一画面，不重排。
 */
@Composable
fun ScaledCanvas(content: @Composable () -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center,
    ) {
        val scale = min(
            maxWidth.value / Contract.CANVAS_WIDTH_DP,
            maxHeight.value / Contract.CANVAS_HEIGHT_DP,
        ).coerceAtLeast(0.01f)
        val baseDensity = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(baseDensity.density * scale, baseDensity.fontScale),
        ) {
            Surface(
                modifier = Modifier.size(Contract.CANVAS_WIDTH_DP.dp, Contract.CANVAS_HEIGHT_DP.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                content()
            }
        }
    }
}

private enum class Destination(val label: String, val icon: ImageVector) {
    Home("首页", Icons.Filled.Home),
    Discover("发现", Icons.Filled.Star),
    Search("搜索", Icons.Filled.Search),
    Library("资料库", Icons.Filled.List),
    Settings("设置", Icons.Filled.Settings),
}

@Composable
private fun ShellContent(
    gateway: QrAuthGateway?,
    engine: PlayerEngine,
    onLoginSuccess: (QrPoll) -> Unit,
    isDark: Boolean,
    onDarkChange: (Boolean) -> Unit,
) {
    var destinationName by rememberSaveable { mutableStateOf(Destination.Home.name) }
    val destination = Destination.entries
        .firstOrNull { it.name == destinationName } ?: Destination.Home
    var showLogin by rememberSaveable { mutableStateOf(false) }
    var accountLabel by rememberSaveable { mutableStateOf("游客模式") }
    var routeStack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var notice by remember { mutableStateOf<String?>(null) }

    val currentRoute = routeStack.lastOrNull()?.let { ContentRoute.decode(it) }
    fun openRoute(route: ContentRoute) {
        routeStack = routeStack + route.encode()
    }
    fun goBack() {
        when {
            showLogin -> showLogin = false
            routeStack.isNotEmpty() -> routeStack = routeStack.dropLast(1)
        }
    }
    BackHandler(enabled = showLogin || routeStack.isNotEmpty()) { goBack() }

    Row(Modifier.fillMaxSize()) {
        NavigationRail(
            modifier = Modifier.width(Contract.RAIL_WIDTH_DP.dp).fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Spacer(Modifier.height(24.dp))
            Text(
                "随听",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(24.dp))
            Destination.entries.forEach { dest ->
                NavigationRailItem(
                    selected = destination == dest && !showLogin && currentRoute == null,
                    onClick = {
                        destinationName = dest.name
                        showLogin = false
                        routeStack = emptyList()
                    },
                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                    label = { Text(dest.label) },
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { showLogin = true },
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(Icons.Filled.Person, contentDescription = "账号登录")
            }
            Spacer(Modifier.height(16.dp))
        }

        PlayerPane(engine = engine, onNotice = { notice = it })

        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (showLogin) {
                LoginScreen(
                    gateway = gateway,
                    onBack = { showLogin = false },
                    onGuestSkip = {
                        showLogin = false
                        accountLabel = "游客模式"
                        notice = "已进入游客模式，推荐与歌单可直接听"
                    },
                    onLoginSuccess = { poll ->
                        accountLabel = poll.nickname ?: "酷狗账号已登录"
                        showLogin = false
                        notice = "登录成功${poll.nickname?.let { "，$it" } ?: ""}"
                        onLoginSuccess(poll)
                    },
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        if (currentRoute != null) {
                            ContentRoutePage(
                                route = currentRoute,
                                engine = engine,
                                onNotice = { notice = it },
                                onBack = { goBack() },
                                openRoute = { openRoute(it) },
                            )
                        } else {
                            when (destination) {
                                Destination.Home -> HomePage(
                                    accountLabel = accountLabel,
                                    engine = engine,
                                    onNotice = { notice = it },
                                    openRoute = { openRoute(it) },
                                )
                                Destination.Discover -> DiscoverPage(
                                    engine = engine,
                                    onNotice = { notice = it },
                                    openRoute = { openRoute(it) },
                                )
                                Destination.Search -> SearchPage(
                                    engine = engine,
                                    onNotice = { notice = it },
                                    openRoute = { openRoute(it) },
                                )
                                Destination.Library -> LibraryPage(
                                    accountLabel = accountLabel,
                                    onOpenLogin = { showLogin = true },
                                    onNotice = { notice = it },
                                )
                                Destination.Settings -> SettingsPage(
                                    engine = engine,
                                    accountLabel = accountLabel,
                                    isDark = isDark,
                                    onDarkChange = onDarkChange,
                                    onOpenLogin = { showLogin = true },
                                    onNotice = { notice = it },
                                )
                            }
                        }
                    }
                    notice?.let { text ->
                        Surface(
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                            color = MaterialTheme.colorScheme.inverseSurface,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                )
                                TextButton(onClick = { notice = null }) {
                                    Text(
                                        "知道了",
                                        color = MaterialTheme.colorScheme.inversePrimary,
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

/** 偏差保留：三柱均衡器动画（eq-bar now-playing animation，contract.json deviations）。 */
@Composable
fun EqBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phases = listOf(0, 180, 360)
    Row(
        modifier.height(24.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        phases.forEachIndexed { index, offset ->
            val fraction by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 520 + offset, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "eqBar$index",
            )
            val heightDp = if (isPlaying) (6 + 18 * fraction) else 6f
            Box(
                Modifier
                    .width(5.dp)
                    .height(heightDp.dp)
                    .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_SMALL_DP.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

// ---------------------------------------------------------------- 资料库/设置

@Composable
private fun PageScaffold(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun LibraryPage(
    accountLabel: String,
    onOpenLogin: () -> Unit,
    onNotice: (String) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    PageScaffold("资料库") {
        Text(
            "$accountLabel · 收藏/云盘需登录同步",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // PLACEHOLDER(批4)：资料库条目批4接账号数据，选中态真实切换
        listOf("我喜欢", "云盘", "收藏歌单", "最近播放").forEach { name ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable {
                    selected = name
                    onNotice("$name 批4接账号数据")
                },
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = if (selected == name) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            ) {
                ListItem(
                    headlineContent = {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("批4接数据") },
                    trailingContent = {
                        if (selected == name) {
                            Icon(Icons.Filled.Check, contentDescription = "已选中")
                        }
                    },
                )
            }
        }
        Button(onClick = onOpenLogin, modifier = Modifier.height(52.dp)) {
            Text("扫码登录")
        }
    }
}

@Composable
private fun SettingsPage(
    engine: PlayerEngine,
    accountLabel: String,
    isDark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onOpenLogin: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val playerState by engine.state.collectAsState()
    var autoPlay by rememberSaveable { mutableStateOf(false) }
    var lyricTranslation by rememberSaveable { mutableStateOf(true) }
    PageScaffold("设置") {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ListItem(
                    headlineContent = {
                        Text("账号", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text(accountLabel) },
                    trailingContent = {
                        FilledTonalButton(
                            onClick = onOpenLogin,
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("扫码登录")
                        }
                    },
                )
                ListItem(
                    headlineContent = {
                        Text("深色模式", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("种子 #0F6FD8 · Fidelity · SPEC_2021") },
                    trailingContent = {
                        Switch(checked = isDark, onCheckedChange = onDarkChange)
                    },
                )
                ListItem(
                    headlineContent = {
                        Text("蓝牙歌词", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("车机蓝牙标题显示歌词行，提前 400ms") },
                    trailingContent = {
                        Switch(
                            checked = playerState.bluetoothLyrics,
                            onCheckedChange = {
                                engine.setBluetoothLyrics(it)
                                onNotice("蓝牙歌词${if (it) "已开" else "已关"}")
                            },
                        )
                    },
                )
                ListItem(
                    headlineContent = {
                        Text("通知栏歌词", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("通知副标题显示当前歌词行") },
                    trailingContent = {
                        Switch(
                            checked = playerState.notificationLyrics,
                            onCheckedChange = {
                                engine.setNotificationLyrics(it)
                                onNotice("通知栏歌词${if (it) "已开" else "已关"}")
                            },
                        )
                    },
                )
                ListItem(
                    headlineContent = {
                        Text("方向盘控制", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("Flyme Auto 媒体中心方控与 HUD") },
                    trailingContent = {
                        Switch(
                            checked = playerState.easEnabled,
                            onCheckedChange = {
                                engine.setEasEnabled(it)
                                onNotice("方向盘控制${if (it) "已开" else "已关"}")
                            },
                        )
                    },
                )
                // PLACEHOLDER(批4)：启动自动播放批4接队列恢复，开关状态真实保存
                ListItem(
                    headlineContent = {
                        Text("启动自动播放", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("批4接队列恢复后生效") },
                    trailingContent = {
                        Switch(
                            checked = autoPlay,
                            onCheckedChange = {
                                autoPlay = it
                                onNotice("启动自动播放${if (it) "已开" else "已关"}（批4生效）")
                            },
                        )
                    },
                )
                // PLACEHOLDER(批5)：歌词翻译批5接经典歌词页，开关状态真实保存
                ListItem(
                    headlineContent = {
                        Text("歌词翻译", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("批5接经典歌词页后生效") },
                    trailingContent = {
                        Switch(
                            checked = lyricTranslation,
                            onCheckedChange = {
                                lyricTranslation = it
                                onNotice("歌词翻译${if (it) "已开" else "已关"}（批5生效）")
                            },
                        )
                    },
                )
                ListItem(
                    headlineContent = {
                        Text("关于随听", style = MaterialTheme.typography.titleMedium)
                    },
                    supportingContent = { Text("${Contract.SLOGAN} · 批3内容页") },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                onNotice("随听批3：首页/发现/详情/搜索/排行榜/电台/艺人/专辑")
                            },
                            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                        ) {
                            Text("版本")
                        }
                    },
                )
            }
        }
    }
}
