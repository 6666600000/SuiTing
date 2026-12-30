package com.suiting.car.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.suiting.car.ui.theme.SuiTingTheme
import kotlin.math.min
import kotlinx.coroutines.delay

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
    onLoginSuccess: (QrPoll) -> Unit,
) {
    var isDark by remember { mutableStateOf<Boolean?>(null) }
    val systemDark = isSystemInDarkTheme()
    SuiTingTheme(isDark = isDark ?: systemDark) {
        ScaledCanvas {
            ShellContent(
                gateway = gateway,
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

        PlayerPane(onNotice = { notice = it })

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
                            Destination.Search -> SearchPage(onNotice = { notice = it })
                            Destination.Library -> LibraryPage(
                                accountLabel = accountLabel,
                                onOpenLogin = { showLogin = true },
                                onNotice = { notice = it },
                            )
                            Destination.Settings -> SettingsPage(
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

// ---------------------------------------------------------------- 播放器窗格

private data class PlaceholderTrack(val title: String, val artist: String, val durationSec: Int)

// PLACEHOLDER(批2)：曲目为界面骨架示意，批2接酷狗数据与 Media3 播放
private val placeholderTracks = listOf(
    PlaceholderTrack("夜航星", "界面示意 · 批2接数据", 258),
    PlaceholderTrack("星尘集", "界面示意 · 批2接数据", 232),
    PlaceholderTrack("海岛来信", "界面示意 · 批2接数据", 248),
)

@Composable
private fun PlayerPane(onNotice: (String) -> Unit) {
    var trackIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var isFavorite by remember { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(false) }
    var repeat by remember { mutableStateOf(false) }
    var progressSec by remember { mutableFloatStateOf(0f) }
    val track = placeholderTracks[trackIndex]

    LaunchedEffect(isPlaying, trackIndex) {
        while (isPlaying) {
            delay(1_000)
            if (progressSec + 1f >= track.durationSec) {
                if (repeat) {
                    progressSec = 0f
                } else {
                    trackIndex = (trackIndex + 1) % placeholderTracks.size
                    progressSec = 0f
                }
            } else {
                progressSec += 1f
            }
        }
    }

    Surface(
        modifier = Modifier.width(Contract.PLAYER_PANE_WIDTH_DP.dp).fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                // 偏差保留：有机 blob 形状（contract.json deviations），封面背衬装饰
                BlobBackdrop(Modifier.size(Contract.COVER_SIZE_DP.dp))
                Surface(
                    modifier = Modifier.size(Contract.COVER_SIZE_DP.dp),
                    shape = RoundedCornerShape(Contract.COVER_CORNER_DP.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "随听",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                Contract.SLOGAN,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(16.dp))
                            EqBars(isPlaying = isPlaying)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        isFavorite = !isFavorite
                        onNotice(if (isFavorite) "已收藏（批2同步到账号）" else "已取消收藏")
                    },
                    modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (isFavorite) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = progressSec,
                onValueChange = { progressSec = it },
                valueRange = 0f..track.durationSec.toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatTime(progressSec.toInt()), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(
                    "-${formatTime(track.durationSec - progressSec.toInt())}",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // material-icons-core 无 shuffle/repeat/skip 字形，缺的用文字标签
                TextButton(
                    onClick = {
                        shuffle = !shuffle
                        onNotice(if (shuffle) "随机播放已开（批2接队列）" else "随机播放已关")
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text(if (shuffle) "随机·开" else "随机")
                }
                FilledTonalButton(
                    onClick = {
                        trackIndex = (trackIndex - 1 + placeholderTracks.size) % placeholderTracks.size
                        progressSec = 0f
                    },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    shape = CircleShape,
                ) {
                    Text("上首")
                }
                Button(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier.size(Contract.PLAY_BUTTON_DP.dp),
                    shape = CircleShape,
                ) {
                    if (isPlaying) {
                        Text("暂停", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "播放", modifier = Modifier.size(40.dp))
                    }
                }
                FilledTonalButton(
                    onClick = {
                        trackIndex = (trackIndex + 1) % placeholderTracks.size
                        progressSec = 0f
                    },
                    modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
                    shape = CircleShape,
                ) {
                    Text("下首")
                }
                TextButton(
                    onClick = {
                        repeat = !repeat
                        onNotice(if (repeat) "单曲循环已开" else "单曲循环已关")
                    },
                    modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                ) {
                    Text(if (repeat) "循环·开" else "循环")
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // PLACEHOLDER(批2)：队列/音质/歌词/音效批2接入，批1点击明示
                listOf("队列", "无损", "歌词", "音效").forEach { label ->
                    FilledTonalButton(
                        onClick = { onNotice("$label 批2接入，批1为界面骨架") },
                        modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
                    ) {
                        Text(label)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "播放引擎批2接入 · 批1界面骨架",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatTime(totalSec: Int): String {
    val sec = totalSec.coerceAtLeast(0)
    return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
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

/** 偏差保留：有机 blob 形状（organic blob shapes，contract.json deviations）。 */
@Composable
private fun BlobBackdrop(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.tertiaryContainer
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.52f, h * 0.02f)
            cubicTo(w * 0.82f, h * 0.00f, w * 1.00f, h * 0.24f, w * 0.97f, h * 0.52f)
            cubicTo(w * 0.94f, h * 0.82f, w * 0.76f, h * 1.00f, w * 0.46f, h * 0.98f)
            cubicTo(w * 0.18f, h * 0.96f, w * 0.00f, h * 0.78f, w * 0.03f, h * 0.48f)
            cubicTo(w * 0.06f, h * 0.18f, w * 0.24f, h * 0.04f, w * 0.52f, h * 0.02f)
            close()
        }
        drawPath(path, color)
        drawCircle(color, radius = w * 0.05f, center = Offset(w * 0.94f, h * 0.10f))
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
        // PLACEHOLDER(批2)：推荐歌单批2接酷狗数据，批1卡片点击明示/跳转真实目的地
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("每日推荐", "夜航电台", "新歌速递").forEach { name ->
                Surface(
                    modifier = Modifier.weight(1f).height(160.dp).clickable {
                        onNotice("$name 批2接数据，批1先看发现页骨架")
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
                            "批2接数据",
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
            // PLACEHOLDER(批2)：分类内容批2接数据，批1选中态真实切换
            listOf("推荐", "排行榜", "电台", "艺人", "专辑").forEach { chip ->
                FilterChip(
                    selected = selectedChip == chip,
                    onClick = {
                        selectedChip = chip
                        onNotice("$chip 内容批2接数据")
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
                onNotice("精选宽卡批2接数据")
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
                    "批2接酷狗数据后填充真实封面与歌单",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun SearchPage(onNotice: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    PageScaffold("搜索") {
        // PLACEHOLDER(批2)：搜索结果批2接数据，批1输入/清空/提交真实可用
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            placeholder = { Text("搜索歌曲、艺人、歌单") },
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
        Button(
            onClick = {
                onNotice(
                    if (query.isBlank()) "先输入关键词，搜索结果批2接数据"
                    else "「$query」搜索结果批2接数据",
                )
            },
            modifier = Modifier.height(52.dp),
        ) {
            Text("搜索")
        }
        Text(
            "热门搜索批2接数据",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        // PLACEHOLDER(批2)：资料库条目批2接账号数据，批1选中态真实切换
        listOf("我喜欢", "云盘", "收藏歌单", "最近播放").forEach { name ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable {
                    selected = name
                    onNotice("$name 批2接账号数据")
                },
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
                color = if (selected == name) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            ) {
                ListItem(
                    headlineContent = { Text(name, style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("批2接数据") },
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
    accountLabel: String,
    isDark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onOpenLogin: () -> Unit,
    onNotice: (String) -> Unit,
) {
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
                // PLACEHOLDER(批2)：自动播放/歌词翻译批2接播放与歌词，批1开关状态真实保存于界面
                ListItem(
                    headlineContent = { Text("启动自动播放", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("批2接播放引擎后生效") },
                    trailingContent = {
                        Switch(
                            checked = autoPlay,
                            onCheckedChange = {
                                autoPlay = it
                                onNotice("启动自动播放${if (it) "已开" else "已关"}（批2生效）")
                            },
                        )
                    },
                )
                ListItem(
                    headlineContent = { Text("歌词翻译", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("批2接歌词后生效") },
                    trailingContent = {
                        Switch(
                            checked = lyricTranslation,
                            onCheckedChange = {
                                lyricTranslation = it
                                onNotice("歌词翻译${if (it) "已开" else "已关"}（批2生效）")
                            },
                        )
                    },
                )
                ListItem(
                    headlineContent = { Text("关于随听", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("${Contract.SLOGAN} · 批1界面骨架") },
                    trailingContent = {
                        TextButton(
                            onClick = { onNotice("随听批1：外壳+主题+扫码登录状态机，批2接数据与播放") },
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
