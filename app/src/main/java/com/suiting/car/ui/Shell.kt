package com.suiting.car.ui

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Home
import io.github.hlcaptain.symbols.material.rounded.vectors.Explore
import io.github.hlcaptain.symbols.material.rounded.vectors.LibraryMusic
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.Search
import io.github.hlcaptain.symbols.material.rounded.vectors.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import com.suiting.car.R
import com.suiting.car.ui.theme.LocalReducedMotion
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import com.suiting.car.data.LibraryStore
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.PlayerEngine
import com.suiting.car.ui.theme.SuiTingTheme
import kotlinx.coroutines.launch

/**
 * 随听外壳。规格：music-md3ex-car-design-v14.html 规格节 + docs/contract.json。
 * 车机尺寸直铺：设计区 2560×1440 = 1280×720 逻辑 dp，合同 dp 数值直接
 * 布局铺满（无等比缩放 letterbox，手机不再保证同画面）；三窗格：导航轨 80（指示器官方 56×32）+
 * 固定播放器 384 + 内容窗格；五目的地首页/发现/搜索/资料库/设置，
 * 二级页只在内容窗格导航栈内（左播放器与导航不动）。
 * S-16 状态保持：目的地/路由栈/登录态/深色选择 rememberSaveable，
 * 各内容页内部状态（排序/多选/标签/搜索词等）同口径。
 * 控件全部真实可点；未接数据的功能须同处标注批次占位注释 + 界面文案含同一批次号，
 * 不留空 onClick。
 */
@Composable
fun SuiTingShell(
    gateway: QrAuthGateway?,
    engine: PlayerEngine,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { PlayerPrefs(context) }
    // 批E 离线感知初始化（幂等，PlayerHub 亦调）
    remember { com.suiting.car.data.NetworkStatus.init(context) }
    val account = remember { AccountController(context, engine, prefs) }
    var theme by remember {
        mutableStateOf(
            ThemeSettings(
                mode = prefs.themeMode,
                dynamicColor = prefs.dynamicColor,
                seedColorArgb = prefs.seedColorArgb,
                paletteStyle = prefs.paletteStyle,
                colorSpec = prefs.colorSpec,
                contrastLevel = prefs.contrastLevel,
            ),
        )
    }
    val systemDark = isSystemInDarkTheme()
    val isDark = when (theme.mode) {
        0 -> false
        1 -> true
        else -> systemDark
    }
    // 播放常亮：开关开且播放中才 FLAG_KEEP_SCREEN_ON（app_shell.dart 口径）
    val playerState by engine.state.collectAsState()
    val view = LocalView.current
    val keepScreen = prefs.keepScreenOn && playerState.isPlaying
    DisposableEffect(view, keepScreen) {
        val window = (view.context as? android.app.Activity)?.window
        if (keepScreen) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    // 通知权限时机（批5 自查 I1 + 批E 中9，共享路径双端一致）：
    // 不冷启弹，首次真播放时请求一次；仅 Activity resumed（前台）
    // 时请求并置已请求——后台开播无弹窗不消耗机会，回前台播放中
    // 仍可请求。拒绝后双端设置页引导行去系统设置开启。
    var notificationRequested by rememberSaveable {
        mutableStateOf(false)
    }
    val activityResumed = rememberActivityResumed()
    LaunchedEffect(playerState.isPlaying, activityResumed) {
        val activity = context as? android.app.Activity
            ?: return@LaunchedEffect
        if (!shouldRequestNotificationPermission(
                isPlaying = playerState.isPlaying,
                alreadyRequested = notificationRequested,
                activityResumed = activityResumed,
                sdkInt = android.os.Build.VERSION.SDK_INT,
                granted = notificationPermissionGranted(activity),
            )
        ) {
            return@LaunchedEffect
        }
        notificationRequested = true
        androidx.core.app.ActivityCompat.requestPermissions(
            activity,
            arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
            1,
        )
    }
    // 系统栏融入背景：状态栏/导航栏透明，图标明暗随 App 主题
    // （enableEdgeToEdge 默认按系统夜模式，与 App 内主题选择不一致时
    // 浅色界面顶着黑条白图标，多张截图实证）。
    DisposableEffect(view, isDark) {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            val lightBars = if (isDark) 0 else
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val mask = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                (window.decorView.systemUiVisibility and mask.inv()) or lightBars
        }
        onDispose { }
    }
    SuiTingTheme(
        isDark = isDark,
        seedColorArgb = theme.seedColorArgb,
        paletteStyleName = theme.paletteStyle,
        colorSpecName = theme.colorSpec,
        dynamicColor = theme.dynamicColor,
        contrastLevel = theme.contrastLevel,
    ) {
        Box(Modifier.fillMaxSize()) {
        // 手机版批1：宽度自适应切换集中一处——窗口宽 <600dp 走
        // 手机壳（ui/phone 独立包），≥600dp 现有车机三窗格原样。
        // 判定用真实窗口 dp（CarCanvas 密度覆写之前），车机
        // 1280 逻辑宽恒 ≥600 不受影响；手机横屏落车机壳登记。
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (com.suiting.car.ui.phone.isPhoneWidth(maxWidth.value)) {
                com.suiting.car.ui.phone.PhoneShell(
                    engine = engine,
                    account = account,
                    prefs = prefs,
                    theme = theme,
                    onThemeChange = { next ->
                        theme = next
                        prefs.themeMode = next.mode
                        prefs.dynamicColor = next.dynamicColor
                        prefs.seedColorArgb = next.seedColorArgb
                        prefs.paletteStyle = next.paletteStyle
                        prefs.colorSpec = next.colorSpec
                        prefs.contrastLevel = next.contrastLevel
                    },
                    // 批5：登录网关/成功回调与车机同一出口
                    gateway = gateway,
                    onLoginSuccess = onLoginSuccess,
                )
            } else {
        CarCanvas {
            ShellContent(
                gateway = gateway,
                engine = engine,
                prefs = prefs,
                account = account,
                theme = theme,
                onThemeChange = { next ->
                    theme = next
                    prefs.themeMode = next.mode
                    prefs.dynamicColor = next.dynamicColor
                    prefs.seedColorArgb = next.seedColorArgb
                    prefs.paletteStyle = next.paletteStyle
                    prefs.colorSpec = next.colorSpec
                    prefs.contrastLevel = next.contrastLevel
                },
                onLoginSuccess = onLoginSuccess,
            )
        }
            }
        }
        // 启动页整屏独立居中，不进 CarCanvas 的 inset 避让区：
        // 冷启首帧 safeDrawing inset 尚未上报（为 0），inset 到达后
        // 画布可用区顶部收缩、居中基准下移，启动页内容整体下跳
        // （视频量测 blob 顶 1212→1280px，恰为状态栏 inset 一半）。
        // 独立整屏层位置不随 inset 变化，首帧即稳定。
        SplashOverlay()
        }
    }
}

/**
 * 车机尺寸画布（用户 2026-12-31「按照车机的尺寸做」+ 截图反馈修正）：
 * 设计区 2560×1440 物理像素 = 1280×720 逻辑 dp 不变，用密度缩放铺满——
 * LocalDensity 强制 density = 可用区宽px / 1280（KuPlay uiScale 同原理），
 * 布局始终按 1280×720 dp 合同数值渲染并铺满屏幕宽度，无 letterbox、
 * 无拉宽变形；高度按同一 density 居中（16:10 面板多出的高度均分上下）。
 * WindowInsets.safeDrawing 先扣再算可用区（dock/状态栏避让保留），
 * fontScale 锁定 1f。
 */
@Composable
fun CarCanvas(content: @Composable () -> Unit) {
    val baseDensity = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val insetStart = with(baseDensity) { insets.getLeft(baseDensity, layoutDirection).toDp() }
    val insetTop = with(baseDensity) { insets.getTop(baseDensity).toDp() }
    val insetEnd = with(baseDensity) { insets.getRight(baseDensity, layoutDirection).toDp() }
    val insetBottom = with(baseDensity) { insets.getBottom(baseDensity).toDp() }
    // IME 不在 safeDrawing 内：键盘 inset 单独扣（edge-to-edge 下
    // adjustResize 不缩窗，旧实现键盘盖住/裁切搜索框）。底部取
    // safeDrawing 与 ime 较大者，下方密度按可用高封顶防裁切。
    // 批3 N2 复核：bottomInset 先扣键盘高、availHeight 为键盘上方
    // 可用高，canvasDensity=min(宽比,高比) 保证 720×density≤可用高
    // 且 1280×density≤可用宽，画布居中完整落在键盘上方，搜索框
    // 不裁切（机制成立，无需改）；代价是键盘打开整画布等比缩小。
    // 车机键盘是否上报 ime inset 仍待实机验证。
    val imeBottom = with(baseDensity) {
        WindowInsets.ime.getBottom(baseDensity).toDp()
    }
    val bottomInset = maxOf(insetBottom, imeBottom)
    // 外层先铺 surface 背景再扣 inset：旧实现 Surface 先 padding
    // 后上色，状态栏/dock inset 区未涂色露出窗口黑底成黑条。
    // 主题切换背景色走 effects 轨过渡（批3 A9），不硬切。
    // B20：主题色 Theme 层已逐角色动画，此处直读不套第二层
    val canvasSurface = MaterialTheme.colorScheme.surface
    Box(
        Modifier
            .fillMaxSize()
            .background(canvasSurface),
    ) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = insetStart,
                top = insetTop,
                end = insetEnd,
                bottom = bottomInset,
            ),
        color = canvasSurface,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val availWidthPx = with(baseDensity) { maxWidth.toPx() }
            val availHeightPx = with(baseDensity) { maxHeight.toPx() }
            // 键盘打开时可用高变小：density 按高封顶，整画布缩进
            // 键盘上方不裁切（搜索框可见）；无键盘时宽档更小、行为不变。
            val canvasDensity = minOf(
                availWidthPx / Contract.CANVAS_WIDTH_DP,
                availHeightPx / Contract.CANVAS_HEIGHT_DP,
            )
            CompositionLocalProvider(
                LocalDensity provides Density(canvasDensity, 1f),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(
                            Contract.CANVAS_WIDTH_DP.dp,
                            Contract.CANVAS_HEIGHT_DP.dp,
                        ),
                    ) {
                        content()
                    }
                }
            }
        }
    }
    }
}

/**
 * rail 五目的地图标对（批4 M1）：未选描边（FILL=0 普通 getter）、
 * 选中实心（.Filled FILL=1）。图标库 symbols-material-vectors-rounded
 * 2.2.0 官方文档：ordinary getters select unfilled icons，.Filled
 * selects filled appearance——Rounded 包内无 .Outlined 段，
 * 描边变体即无后缀 getter（同 vectors import）。
 */
internal enum class Destination(
    val label: String,
    val iconFilled: ImageVector,
    val iconOutlined: ImageVector,
) {
    Home(
        "首页",
        Symbols.Material.Rounded.Filled.Home,
        Symbols.Material.Rounded.Home,
    ),
    Discover(
        "发现",
        Symbols.Material.Rounded.Filled.Explore,
        Symbols.Material.Rounded.Explore,
    ),
    Search(
        "搜索",
        Symbols.Material.Rounded.Filled.Search,
        Symbols.Material.Rounded.Search,
    ),
    Library(
        "资料库",
        Symbols.Material.Rounded.Filled.LibraryMusic,
        Symbols.Material.Rounded.LibraryMusic,
    ),
    Settings(
        "设置",
        Symbols.Material.Rounded.Filled.Settings,
        Symbols.Material.Rounded.Settings,
    ),
}

/**
 * rail 选中归属（裁决 C14，高12）：二级页保持所属目的地选中，
 * 恒有一项选中。云盘/收藏/账号→资料库；排行/电台→发现；
 * 艺人/专辑→来源目的地（设置来源落发现）；歌单/每日/新歌/卡片
 * 保持来源；歌词/登录不传 route、保持进入前目的地。
 */
internal fun railOwner(
    destination: Destination,
    routeKind: RouteKind?,
): Destination = when (routeKind) {
    null -> destination
    RouteKind.CollectedPlaylists, RouteKind.CollectedAlbums,
    RouteKind.Cloud, RouteKind.Recent, RouteKind.Follows,
    RouteKind.Account -> Destination.Library
    RouteKind.RankList, RouteKind.Rank, RouteKind.RankMore,
    RouteKind.Radio,
    RouteKind.FmStation, RouteKind.PersonalFm -> Destination.Discover
    RouteKind.Artist, RouteKind.Album ->
        if (destination == Destination.Settings) {
            Destination.Discover
        } else {
            destination
        }
    RouteKind.Playlist, RouteKind.Daily, RouteKind.NewSongs,
    RouteKind.Card -> destination
}

/**
 * 内容窗格页快照（换页动画 targetState）：退场页按快照渲染，
 * 不读当前状态，避免 AnimatedContent 退场期串成新页内容。
 * depth 定滑动方向（进深向右入、返回向左入），同深按目的地序。
 */
/** 通知条消息（A5：seq 区分同文案重触发）。 */
private data class Notice(val text: String, val seq: Int)

private data class ShellPageState(
    val showLyrics: Boolean,
    val showLogin: Boolean,
    val route: ContentRoute?,
    val routeDepth: Int,
    val destination: Destination,
) {
    val depth: Int
        get() = routeDepth + if (showLyrics || showLogin) 1 else 0
}

@Composable
private fun ShellContent(
    gateway: QrAuthGateway?,
    engine: PlayerEngine,
    prefs: PlayerPrefs,
    account: AccountController,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    var destinationName by rememberSaveable { mutableStateOf(Destination.Home.name) }
    val destination = Destination.entries
        .firstOrNull { it.name == destinationName } ?: Destination.Home
    var showLogin by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var routeStack by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val snackbarHostState = remember { SnackbarHostState() }
    // A5：notice 带自增 seq——同文案连续触发（连点收藏/偏移）
    // 也重启动画重弹，旧 String? 等值赋值不触发 LaunchedEffect。
    var notice by remember { mutableStateOf<Notice?>(null) }
    var noticeSeq by remember { mutableStateOf(0) }
    fun postNotice(message: String) {
        noticeSeq += 1
        notice = Notice(message, noticeSeq)
    }
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = current.text,
            actionLabel = "知道了",
            duration = SnackbarDuration.Short,
        )
        if ((result == SnackbarResult.ActionPerformed ||
                result == SnackbarResult.Dismissed) &&
            notice?.seq == current.seq
        ) {
            notice = null
        }
    }
    val context = LocalContext.current
    val overlayState = remember { CanvasOverlayHostState() }
    val scope = rememberCoroutineScope()
    // 启动自动播放：冷启恢复上次队列，安全确认开则仅启动弹一次
    // （home_page.dart：数据就绪才弹窗，取消/遮罩/返回=本次不播，队列已装载）
    var startupConfirmSong by remember { mutableStateOf<String?>(null) }
    var startupHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (startupHandled) return@LaunchedEffect
        startupHandled = true
        if (engine.state.value.queue.isNotEmpty()) return@LaunchedEffect
        val snapshot = LibraryStore(context).loadQueue() ?: return@LaunchedEffect
        if (!prefs.autoPlayOnStartup) {
            // 未开自动播放也恢复队列（不播），左播放器显示上次曲目
            engine.loadQueue(
                snapshot.songs, snapshot.currentIndex, snapshot.positionMs,
                startPlaying = false,
            )
            return@LaunchedEffect
        }
        if (prefs.startupAutoPlayConfirm) {
            engine.loadQueue(
                snapshot.songs, snapshot.currentIndex, snapshot.positionMs,
                startPlaying = false,
            )
            startupConfirmSong =
                snapshot.songs.getOrNull(snapshot.currentIndex)?.name ?: "上次歌曲"
        } else {
            engine.loadQueue(
                snapshot.songs, snapshot.currentIndex, snapshot.positionMs,
                startPlaying = true,
            )
        }
    }
    LaunchedEffect(account.isLoggedIn) {
        if (account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }

    val currentRoute = routeStack.lastOrNull()?.let { ContentRoute.decode(it) }
    fun openRoute(route: ContentRoute) {
        routeStack = routeStack + route.encode()
    }
    fun goBack() {
        when {
            showLyrics -> showLyrics = false
            showLogin -> showLogin = false
            routeStack.isNotEmpty() -> routeStack = routeStack.dropLast(1)
        }
    }
    BackHandler(
        enabled = showLyrics || showLogin || routeStack.isNotEmpty(),
    ) { goBack() }

    CompositionLocalProvider(
        LocalAccount provides account,
        LocalNotice provides { postNotice(it) },
        LocalOpenLogin provides { showLogin = true },
        LocalCanvasOverlay provides overlayState,
    ) {
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize()) {
        // v15 .rail：宽80、padding20/0/16、gap12 紧凑顶排、无底色
        // （surface）；.railitem 宽72 min-height56、指示器56×32
        // secondaryContainer、icon24、label12/600。官方
        // NavigationRail 默认分布使 item pitch 约84dp（2027-01-01
        // 截图量测），改合同紧凑顶排（指示器形态/色角色与官方
        // 一致，账号入口在首页页头）。批1：二级页选中保持所属
        // 目的地（railOwner，裁决C14）、指示器单件滑移
        // （defaultSpatialSpec）、selectable 选中语义（高12）。
        val railSelected = railOwner(destination, currentRoute?.kind)
        val railMotion = MaterialTheme.motionScheme
        // B22/B31：指示器位移走 graphicsLayer（不逐帧 layout），
        // 与图标/标签同 default 档节奏对齐
        val railDensity = LocalDensity.current.density
        val indicatorOffsetPx by animateFloatAsState(
            targetValue = (
                Contract.RAIL_TOP_PADDING_DP +
                    railSelected.ordinal *
                    (Contract.RAIL_ITEM_MIN_HEIGHT_DP +
                        Contract.RAIL_GAP_DP)
                ) * railDensity,
            animationSpec = railMotion.defaultSpatialSpec(),
            label = "railIndicator",
        )
        Box(
            Modifier
                .width(Contract.RAIL_WIDTH_DP.dp)
                .fillMaxHeight(),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer { translationY = indicatorOffsetPx }
                    .size(
                        width = Contract.RAIL_INDICATOR_WIDTH_DP.dp,
                        height = Contract.RAIL_INDICATOR_HEIGHT_DP.dp,
                    )
                    .clip(CircleShape)
                    // B20：主题色已在 Theme 层动画，不再套第二层
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(
                        top = Contract.RAIL_TOP_PADDING_DP.dp,
                        bottom = 16.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(
                    Contract.RAIL_GAP_DP.dp,
                ),
            ) {
                Destination.entries.forEach { dest ->
                    val selected = railSelected == dest
                    val railSource = remember { MutableInteractionSource() }
                    Column(
                        Modifier
                            .width(Contract.RAIL_ITEM_WIDTH_DP.dp)
                            .heightIn(
                                min = Contract.RAIL_ITEM_MIN_HEIGHT_DP.dp,
                            )
                            // H5 残留：rail 按压回弹与全站自绘面同口径
                            .pressScale(railSource)
                            .clip(
                                RoundedCornerShape(
                                    Contract.SHAPE_LARGE_DP.dp,
                                ),
                            )
                            .selectable(
                                interactionSource = railSource,
                                indication = LocalIndication.current,
                                selected = selected,
                                role = Role.Tab,
                            ) {
                                destinationName = dest.name
                                showLogin = false
                                showLyrics = false
                                routeStack = emptyList()
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier.size(
                                width = Contract.RAIL_INDICATOR_WIDTH_DP.dp,
                                height =
                                    Contract.RAIL_INDICATOR_HEIGHT_DP.dp,
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            // M1+A8：未选描边/选中实心 Crossfade，
                            // tint 同步 effects 轨动画
                            Crossfade(
                                targetState = selected,
                                animationSpec = railMotion
                                    .fastEffectsSpec(),
                                label = "railIcon",
                            ) { isSelected ->
                            Icon(
                                if (isSelected) {
                                    dest.iconFilled
                                } else {
                                    dest.iconOutlined
                                },
                                // B32：标签文字承载语义，图标不重复（Crossfade 双份）
                                contentDescription = null,
                                tint = animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme
                                            .onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme
                                            .onSurfaceVariant
                                    },
                                    animationSpec = railMotion
                                        .defaultEffectsSpec(),
                                    label = "railIconTint",
                                ).value,
                                modifier = Modifier.size(
                                    Contract.ICON_SIZE_DP.dp,
                                ),
                            )
                            }
                        }
                        Text(
                            dest.label,
                            style = MaterialTheme.typography.labelMedium
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant
                                },
                                animationSpec = railMotion
                                    .defaultEffectsSpec(),
                                label = "railLabelColor",
                            ).value,
                        )
                    }
                }
            }
        }

        PlayerPane(
            engine = engine,
            onNotice = { postNotice(it) },
            onOpenLyrics = { showLyrics = true },
        )

        Column(Modifier.weight(1f).fillMaxHeight()) {
            // 换页动画（自查 B 段）：AnimatedContent 整页过渡，
            // 位移 slowSpatial（整页大位移档）、淡入淡出 defaultEffects，
            // 左播放器与导航轨不动。旧版瞬时替换无动画。
            val motion = MaterialTheme.motionScheme
            // 状态保持：各目的地 rememberSaveable 状态（列表滚动位置/
            // 选中页签等）跨换页保留，不随 AnimatedContent 销毁重置。
            val pageStateHolder = rememberSaveableStateHolder()
            AnimatedContent(
                targetState = ShellPageState(
                    showLyrics = showLyrics,
                    showLogin = showLogin,
                    route = currentRoute,
                    routeDepth = routeStack.size,
                    destination = destination,
                ),
                transitionSpec = {
                    // B11/N3 官方 Transitions：top-level（rail 五页
                    // depth=0 互切）fade-through 无 lateral；二级
                    // 进/退 lateral 方向按深度，退场加速（fast 档）；
                    // 同深度非 top-level（歌词↔登录）fade 不冒充方向
                    val topLevel = initialState.depth == 0 &&
                        targetState.depth == 0
                    val sameDepth = targetState.depth ==
                        initialState.depth
                    if (topLevel || sameDepth) {
                        fadeIn(
                            animationSpec = motion.defaultEffectsSpec(),
                        ) togetherWith fadeOut(
                            animationSpec = motion.fastEffectsSpec(),
                        )
                    } else {
                        val forward = targetState.depth >
                            initialState.depth
                        val enter = slideInHorizontally(
                            animationSpec = motion.defaultSpatialSpec(),
                        ) { full ->
                            if (forward) full / 12 else -full / 12
                        } + fadeIn(
                            animationSpec = motion.defaultEffectsSpec(),
                        )
                        val exit = slideOutHorizontally(
                            animationSpec = motion.fastSpatialSpec(),
                        ) { full ->
                            if (forward) -full / 12 else full / 12
                        } + fadeOut(
                            animationSpec = motion.fastEffectsSpec(),
                        )
                        enter togetherWith exit
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "shellPage",
            ) { page ->
                Box(Modifier.fillMaxSize()) {
                    when {
                        page.showLyrics -> LyricPage(
                            engine = engine,
                            onBack = { showLyrics = false },
                            onNotice = { postNotice(it) },
                        )
                        page.showLogin -> LoginScreen(
                            gateway = gateway,
                            onBack = { showLogin = false },
                            onGuestSkip = {
                                showLogin = false
                                postNotice("已进入游客模式，推荐与歌单可直接听")
                            },
                            onLoginSuccess = { poll ->
                                showLogin = false
                                postNotice("登录成功${poll.nickname?.let { "，$it" } ?: ""}")
                                onLoginSuccess(poll)
                                scope.launch { account.refreshAll() }
                            },
                        )
                        page.route != null -> ContentRoutePage(
                            route = page.route,
                            engine = engine,
                            onNotice = { postNotice(it) },
                            onBack = { goBack() },
                            openRoute = { openRoute(it) },
                        )
                        else -> pageStateHolder.SaveableStateProvider(
                            page.destination.name,
                        ) {
                            when (page.destination) {
                            Destination.Home -> HomePage(
                                accountLabel = account.displayName,
                                engine = engine,
                                onNotice = { postNotice(it) },
                                openRoute = { openRoute(it) },
                            )
                            Destination.Discover -> DiscoverPage(
                                engine = engine,
                                onNotice = { postNotice(it) },
                                openRoute = { openRoute(it) },
                            )
                            Destination.Search -> SearchPage(
                                engine = engine,
                                onNotice = { postNotice(it) },
                                openRoute = { openRoute(it) },
                            )
                            Destination.Library -> LibraryPage(
                                engine = engine,
                                onNotice = { postNotice(it) },
                                onOpenLogin = { showLogin = true },
                                openRoute = { openRoute(it) },
                            )
                            Destination.Settings -> SettingsPage(
                                engine = engine,
                                prefs = prefs,
                                theme = theme,
                                onThemeChange = onThemeChange,
                                onNotice = { postNotice(it) },
                                onOpenLogin = { showLogin = true },
                                openRoute = { openRoute(it) },
                            )
                            }
                        }
                    }
                }
            }
        }
    }
    CanvasOverlayHost(overlayState)
    // N6：通知条在 overlay 之上组合，抽屉内操作反馈不被 scrim 盖
    // 通知条：官方 Snackbar 规格（宽 288–568、圆角 4、边距 16）；
    // 批4 UI A-13 锚内容窗格底部居中——整画布居中左端压进
    // 播放器窗格约 108dp 且横跨工具行，offset 右移
    // (rail80+player384)/2=232 使中心对齐内容窗格中心 872，
    // 568 宽时 x588–1156 不再压播放器。底距 24。
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .offset(
                x = ((Contract.RAIL_WIDTH_DP +
                    Contract.PLAYER_PANE_WIDTH_DP) / 2).dp,
            )
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .widthIn(
                min = Contract.SNACKBAR_MIN_WIDTH_DP.dp,
                max = Contract.SNACKBAR_MAX_WIDTH_DP.dp,
            ),
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_SMALL_DP.dp),
        )
    }
    startupConfirmSong?.let { songName ->
        ConfirmDialog(
            title = "继续播放？",
            text = "上次听到《$songName》，确认行车安全后继续播放。",
            confirmLabel = "继续播放",
            dismissLabel = "本次不播",
            onConfirm = {
                startupConfirmSong = null
                engine.play()
            },
            onDismiss = { startupConfirmSong = null },
        )
    }
    }
    }
}

/**
 * 启动页整屏覆盖层：独立于 CarCanvas 的 inset 避让与密度重算，
 * 按整屏尺寸算同一密度公式居中 1280×720 画布，冷启 inset
 * 首帧后上报也不会移动居中基准（下跳根因修复，见调用处）。
 */
@Composable
private fun SplashOverlay() {
    var showSplash by remember { mutableStateOf(true) }
    // B21：减少动效不停留 1.2s、不滑动，只短淡出
    val reducedMotion = LocalReducedMotion.current
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) kotlinx.coroutines.delay(1200)
        showSplash = false
    }
    AnimatedVisibility(
        visible = showSplash,
        exit = if (reducedMotion) {
            fadeOut(
                animationSpec = MaterialTheme.motionScheme
                    .fastEffectsSpec(),
            )
        } else {
            slideOutHorizontally(
                animationSpec = MaterialTheme.motionScheme
                    .fastSpatialSpec(),
            ) { -it / 12 } + fadeOut(
                animationSpec = MaterialTheme.motionScheme
                    .fastEffectsSpec(),
            )
        },
    ) {
        val baseDensity = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                // B28：启动页吞触摸，不穿透下层误触
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach {
                                it.consume()
                            }
                        }
                    }
                }
                // B20：主题色 Theme 层已动画，不套第二层
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            // 批D 中16：手机整屏启动页不按1280画布缩三成
            // （真实密度整屏），车机画布公式不变；单调用点
            val phoneSplash =
                com.suiting.car.ui.phone.isPhoneWidth(maxWidth.value)
            val canvasDensity = if (phoneSplash) {
                baseDensity.density
            } else {
                minOf(
                    with(baseDensity) { maxWidth.toPx() } /
                        Contract.CANVAS_WIDTH_DP,
                    with(baseDensity) { maxHeight.toPx() } /
                        Contract.CANVAS_HEIGHT_DP,
                )
            }
            CompositionLocalProvider(
                LocalDensity provides Density(
                    canvasDensity,
                    if (phoneSplash) baseDensity.fontScale else 1f,
                ),
            ) {
                Box(
                    if (phoneSplash) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.size(
                            Contract.CANVAS_WIDTH_DP.dp,
                            Contract.CANVAS_HEIGHT_DP.dp,
                        )
                    },
                ) {
                    SplashScreen()
                }
            }
        }
    }
}

/**
 * 启动页 slogan 整屏（v14 .splash，自查 C 段）：blob 120 + music_note 64
 * + 随听 +「夜航有星，好歌有伴」+ 副文，冷启约 1.2s 后淡出让位主界面。
 * 系统 splash 照 OneBox Neo 隐身（透明图标 + 同 surface 底色，
 * values-v31/themes.xml），整屏形态在此画布内完成，无缝衔接
 * 只见一页；低版本无系统 splash 时本屏同样成立。
 */
@Composable
private fun SplashScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                modifier = Modifier.size(Contract.SPLASH_BLOB_DP.dp),
                // L2：圆角矩形（与桌面图标 G A线性版同步），primary 底白线性双音符
                shape = splashLogoShape(),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(Contract.SPLASH_ICON_DP.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "随听",
                // A-20：品牌 36/800 显式 ExtraBold（sceneType）
                style = MaterialTheme.typography.displaySmallEmphasized
                    .copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                Contract.SLOGAN,
                // L2：slogan 22/700（titleLarge 22/28 + Bold）
                // titleLarge 本档即 22，不写字面量（A-20/A-21）
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "为每一次出发备好歌单",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 偏差保留：三柱均衡器动画（eq-bar now-playing animation，contract.json deviations）。 */
@Composable
fun EqBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    // B20：主题色 Theme 层已动画，不套第二层
    val barColor = MaterialTheme.colorScheme.primary
    val barWidths = listOf(3.5.dp, 2.5.dp, 2.dp)
    // B01：暂停/减少动效不启动 infinite transition（旧版暂停仍
    // 逐帧重组永不停）；静止高走 effects 轨过渡到 6dp
    val reducedMotion = LocalReducedMotion.current
    val animating = isPlaying && !reducedMotion
    val playFraction by animateFloatAsState(
        targetValue = if (animating) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme
            .defaultEffectsSpec(),
        label = "eqPlayFraction",
    )
    Row(
        modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (animating) {
            val transition = rememberInfiniteTransition(label = "eq")
            listOf(0, 180, 360).forEachIndexed { index, offset ->
                val fraction by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = 520 + offset,
                            easing = LinearEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "eqBar$index",
                )
                EqBar(
                    width = barWidths[index],
                    heightFraction = (6f +
                        (5f + 11f * fraction - 6f) * playFraction) / 16f,
                    color = barColor,
                )
            }
        } else {
            // 静止三柱：高度由 playFraction 过渡回 6dp 后完全停表
            listOf(0.55f, 0.8f, 0.4f).forEachIndexed { index, rest ->
                EqBar(
                    width = barWidths[index],
                    heightFraction = (6f +
                        (16f * rest - 6f) * playFraction) / 16f,
                    color = barColor,
                )
            }
        }
    }
}

/** EqBars 单柱：固定 16dp 高 + graphicsLayer scaleY（B22 不逐帧 layout）。 */
@Composable
private fun EqBar(
    width: androidx.compose.ui.unit.Dp,
    heightFraction: Float,
    color: androidx.compose.ui.graphics.Color,
) {
    Box(
        Modifier
            .width(width)
            .height(16.dp)
            .graphicsLayer {
                scaleY = heightFraction.coerceIn(0.05f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clip(RoundedCornerShape(Contract.SHAPE_EXTRA_SMALL_DP.dp))
            .background(color),
    )
}
