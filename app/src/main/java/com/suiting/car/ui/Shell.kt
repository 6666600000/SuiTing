package com.suiting.car.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.suiting.car.kugou.SongInfo
import com.suiting.car.kugou.api.KgApiResult
import com.suiting.car.kugou.api.SongApi
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.theme.SuiTingTheme
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * 随听批1外壳。规格：music-md3ex-car-design-v14.html 规格节 + docs/contract.json。
 * 1280×720 固定画布等比缩放 letterbox（手机=车机同画面，无 WindowSizeClass
 * 重排/底栏/迷你条，Manifest 不锁方向）；三窗格：导航轨 80（指示器官方 56×32）+
 * 固定播放器 384 + 内容窗格；五目的地首页/发现/搜索/资料库/设置。
 * 控件全部真实可点；未接数据的功能明示批次（PLACEHOLDER(批N) 注释 + 界面文案含批），
 * 不留空 onClick。
 * 图标只用 material-icons-core 现有字形，缺字形（上一首/下一首/暂停等）用文字标签。
 */
@Composable
fun SuiTingShell(
    gateway: QrAuthGateway?,
    engine: PlayerEngine,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    var isDark by remember { mutableStateOf<Boolean?>(null) }
    val systemDark = isSystemInDarkTheme()
    SuiTingTheme(isDark = isDark ?: systemDark) {
        ScaledCanvas {
            ShellContent(
                gateway = gateway,
                engine = engine,
                onLoginSuccess = onLoginSuccess,
                isDark = isDark ?: systemDark,
                onDarkChange = { isDark = it },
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
    var destination by remember { mutableStateOf(Destination.Home) }
    var showLogin by remember { mutableStateOf(false) }
    var accountLabel by remember { mutableStateOf("游客模式") }
    var notice by remember { mutableStateOf<String?>(null) }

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
                    selected = destination == dest && !showLogin,
                    onClick = {
                        destination = dest
                        showLogin = false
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
                        when (destination) {
                            Destination.Home -> HomePage(
                                accountLabel = accountLabel,
                                onOpenLogin = { showLogin = true },
                                onGoDiscover = { destination = Destination.Discover },
                                onNotice = { notice = it },
                            )
                            Destination.Discover -> DiscoverPage(onNotice = { notice = it })
                            Destination.Search -> SearchPage(engine = engine, onNotice = { notice = it })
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
                    notice?.let { text ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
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
                                    Text("知道了", color = MaterialTheme.colorScheme.inversePrimary)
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
    Row(modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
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

// ---------------------------------------------------------------- 内容页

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
private fun HomePage(
    accountLabel: String,
    onOpenLogin: () -> Unit,
    onGoDiscover: () -> Unit,
    onNotice: (String) -> Unit,
) {
    PageScaffold("晚上好") {
        Text(
            "$accountLabel · ${Contract.SLOGAN}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // PLACEHOLDER(批3)：推荐歌单批3接酷狗数据，批1卡片点击明示/跳转真实目的地
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("每日推荐", "夜航电台", "新歌速递").forEach { name ->
                Surface(
                    modifier = Modifier.weight(1f).height(160.dp).clickable {
                        onNotice("$name 批3接数据，先看发现页骨架")
                        onGoDiscover()
                    },
                    shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "批3接数据",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Button(onClick = onOpenLogin, modifier = Modifier.height(52.dp)) {
            Text("扫码登录同步歌单")
        }
    }
}

@Composable
private fun DiscoverPage(onNotice: (String) -> Unit) {
    var selectedChip by remember { mutableStateOf("推荐") }
    PageScaffold("发现") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // PLACEHOLDER(批3)：分类内容批3接数据，批1选中态真实切换
            listOf("推荐", "排行榜", "电台", "艺人", "专辑").forEach { chip ->
                FilterChip(
                    selected = selectedChip == chip,
                    onClick = {
                        selectedChip = chip
                        onNotice("$chip 内容批3接数据")
                    },
                    label = { Text(chip) },
                    leadingIcon = if (selectedChip == chip) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().height(220.dp).clickable {
                onNotice("精选宽卡批3接数据")
            },
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Column(Modifier.padding(28.dp)) {
                Text(
                    "$selectedChip · 精选",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "批3接酷狗数据后填充真实封面与歌单",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SearchPage(engine: PlayerEngine, onNotice: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongInfo>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun doSearch() {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            onNotice("先输入关键词")
            return
        }
        searching = true
        scope.launch {
            val result = runCatching {
                SongApi.searchSongs(engine.kgClientRef, keyword)
            }.getOrElse { e ->
                searching = false
                onNotice("搜索失败：${e.message}")
                return@launch
            }
            searching = false
            when (result) {
                is KgApiResult.Success -> {
                    results = result.value.songs
                    if (results.isEmpty()) onNotice("没有找到「$keyword」")
                }
                is KgApiResult.Failure ->
                    onNotice("搜索失败 error_code=${result.errorCode}")
            }
        }
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("搜索", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).height(56.dp),
                placeholder = { Text("搜索歌曲、艺人") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "清空")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(percent = 50),
            )
            Button(onClick = { doSearch() }, modifier = Modifier.height(52.dp)) {
                Text(if (searching) "搜索中…" else "搜索")
            }
        }
        if (results.isEmpty()) {
            Text(
                if (searching) "正在搜索…" else "输入关键词搜索酷狗曲库，点歌曲开始播放",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(results) { index, song ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable {
                            engine.playQueue(results, index)
                            onNotice("播放「${song.name}」")
                        },
                        shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        ListItem(
                            headlineContent = { Text(song.name) },
                            supportingContent = { Text("${song.singer} · ${song.albumName}") },
                            trailingContent = { Text(formatTime(song.duration.toInt())) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPage(accountLabel: String, onOpenLogin: () -> Unit, onNotice: (String) -> Unit) {
    var selected by remember { mutableStateOf<String?>(null) }
    PageScaffold("资料库") {
        Text(
            "$accountLabel · 收藏/云盘需登录同步",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // PLACEHOLDER(批4)：资料库条目批4接账号数据，批1选中态真实切换
        listOf("我喜欢", "云盘", "收藏歌单", "最近播放").forEach { name ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable {
                    selected = name
                    onNotice("$name 批4接账号数据")
                },
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = if (selected == name) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            ) {
                ListItem(
                    headlineContent = { Text(name, style = MaterialTheme.typography.titleMedium) },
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
    var autoPlay by remember { mutableStateOf(false) }
    var lyricTranslation by remember { mutableStateOf(true) }
    PageScaffold("设置") {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                ListItem(
                    headlineContent = { Text("账号", style = MaterialTheme.typography.titleMedium) },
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
                    headlineContent = { Text("深色模式", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("种子 #0F6FD8 · Fidelity · SPEC_2021") },
                    trailingContent = {
                        Switch(checked = isDark, onCheckedChange = onDarkChange)
                    },
                )
                ListItem(
                    headlineContent = { Text("蓝牙歌词", style = MaterialTheme.typography.titleMedium) },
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
                    headlineContent = { Text("通知栏歌词", style = MaterialTheme.typography.titleMedium) },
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
                    headlineContent = { Text("方向盘控制", style = MaterialTheme.typography.titleMedium) },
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
                // PLACEHOLDER(批3)：启动自动播放批3接队列恢复，开关状态真实保存于界面
                ListItem(
                    headlineContent = { Text("启动自动播放", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("批3接队列恢复后生效") },
                    trailingContent = {
                        Switch(
                            checked = autoPlay,
                            onCheckedChange = {
                                autoPlay = it
                                onNotice("启动自动播放${if (it) "已开" else "已关"}（批3生效）")
                            },
                        )
                    },
                )
                // PLACEHOLDER(批5)：歌词翻译批5接经典歌词页，开关状态真实保存于界面
                ListItem(
                    headlineContent = { Text("歌词翻译", style = MaterialTheme.typography.titleMedium) },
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
                    headlineContent = { Text("关于随听", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("${Contract.SLOGAN} · 批2播放内核") },
                    trailingContent = {
                        TextButton(
                            onClick = { onNotice("随听批2：播放内核+方控+左播放器接真") },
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
