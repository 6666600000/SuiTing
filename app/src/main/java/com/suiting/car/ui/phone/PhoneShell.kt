package com.suiting.car.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.suiting.car.data.LibraryStore
import com.suiting.car.data.PlayerPrefs
import com.suiting.car.player.PlayerEngine
import com.suiting.car.player.PlayerUiState
import com.suiting.car.ui.AccountController
import com.suiting.car.ui.ContentRoute
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.Destination
import com.suiting.car.ui.LocalAccount
import com.suiting.car.ui.LocalNotice
import com.suiting.car.ui.LocalOpenLogin
import com.suiting.car.ui.QrAuthGateway
import com.suiting.car.ui.QrPoll
import com.suiting.car.ui.ThemeSettings
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Pause
import io.github.hlcaptain.symbols.material.rounded.vectors.PlayArrow
import io.github.hlcaptain.symbols.material.rounded.vectors.SkipNext

/**
 * 手机版壳（批1，用户 2027-01-02 拍板开工）。
 * 定稿：music-md3ex-phone-design-v3.html 33 屏全 A。
 * 同一 APK 宽度自适应：窗口宽 <600dp 手机壳、≥600dp 车机三窗格
 * （官方 compact/medium 界 600；手机横屏落车机壳，登记
 * contract.json phoneDeviations）。判定集中 [isPhoneWidth] 一处。
 * 底栏官方 NavigationBar 五目的地（与车机 rail 同源 Destination，
 * 选中实心/未选描边同车机口径）；迷你条批D裁定③定版A全宽
 * 胶囊（偏差 D-P1 改写：边距12/高64不变、圆角32全圆角、
 * 封面圆形48、进度沿底缘内侧弧线3，定稿原圆角20卡作废）。
 * 主题与车机同一 SuiTingTheme（种子/深色选择共用 prefs），
 * 手机深色跟随系统为设置默认值口径（批2 设置页已落地）。
 */
internal fun isPhoneWidth(widthDp: Float): Boolean =
    widthDp < Contract.PHONE_BREAKPOINT_DP

/** 迷你条左右滑切歌决策（纯函数单测覆盖）。 */
internal enum class PhoneMiniSwipeDecision {
    Stay,
    Previous,
    Next,
}

/**
 * 迷你条滑切判定（D-P13）：左滑（位移为负）过阈值下一首、
 * 右滑过阈值上一首，阈值含边界；未过阈值不切（点按打开
 * 播放页不受影响，拖动消费后 clickable 不触发）。
 */
internal fun phoneMiniSwipeDecision(
    dragDp: Float,
    thresholdDp: Float,
): PhoneMiniSwipeDecision = when {
    dragDp <= -thresholdDp -> PhoneMiniSwipeDecision.Next
    dragDp >= thresholdDp -> PhoneMiniSwipeDecision.Previous
    else -> PhoneMiniSwipeDecision.Stay
}

/** 迷你条进度比例：时长未知/0 时 0，钳制 0..1（单测覆盖）。 */
internal fun miniProgressFraction(positionMs: Long, durationMs: Long): Float =
    if (durationMs <= 0L) {
        0f
    } else {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

/** 冷启继续播放决策（批5 收口自查 D3，纯函数单测三分支）。 */
internal enum class PhoneStartupDecision {
    /** 无上次队列：不恢复、不弹窗。 */
    None,

    /** 有队列且自动播放开：直接续播不弹窗。 */
    AutoPlay,

    /** 有队列且自动播放关：居中弹窗确认（定稿 30 屏）。 */
    AskConfirm,
}

/**
 * 继续播放口径（D-P7 改写）：手机删行车安全确认行后，
 * 弹窗触发条件只由启动自动播放开关决定——开=直接续播、
 * 关=弹窗确认（继续续播/不用了清恢复态）、无队列不弹。
 */
internal fun phoneStartupDecision(
    hasQueue: Boolean,
    autoPlayOnStartup: Boolean,
): PhoneStartupDecision = when {
    !hasQueue -> PhoneStartupDecision.None
    autoPlayOnStartup -> PhoneStartupDecision.AutoPlay
    else -> PhoneStartupDecision.AskConfirm
}

/** 位置格式化 m:ss（继续播放弹窗文案，纯函数单测）。 */
internal fun phoneFormatPosition(positionMs: Long): String {
    val totalSec = (positionMs.coerceAtLeast(0L) / 1_000L).toInt()
    return "%d:%02d".format(totalSec / 60, totalSec % 60)
}

/** 继续播放弹窗正文（定稿 30 屏文案，纯函数单测）。 */
internal fun phoneContinuePlayText(
    songName: String,
    singer: String,
    positionMs: Long,
): String {
    val who = if (singer.isEmpty()) songName else "$songName · $singer"
    return "上次听到「$who」，要从 " +
        "${phoneFormatPosition(positionMs)} 继续吗？"
}

/**
 * 通知条消息（自查批A 中3，同车机 Shell A5 口径）：带自增 seq，
 * 同文案连续触发也重启动画重弹，旧 String? 等值赋值不触发
 * LaunchedEffect（连点下一首「已经是最后一首」只弹一次）。
 */
internal data class PhoneNotice(val text: String, val seq: Int)

/** 下一条通知：seq 在上一条基础上自增（纯函数单测）。 */
internal fun nextPhoneNotice(
    previous: PhoneNotice?,
    message: String,
): PhoneNotice = PhoneNotice(message, (previous?.seq ?: 0) + 1)

/**
 * 播放错误上提判定（批B 中1，纯函数单测）：错误唯一消费点在
 * PhoneShell 常驻层——列表/详情/登录/播放页任一界面都弹，
 * 播放页不再自消费（防双弹）；无错误不弹。消费后引擎
 * clearError 清空，同文案下一次失败重新置位照常再弹。
 */
internal fun phonePlaybackErrorNotice(error: String?): String? =
    error?.takeIf { it.isNotEmpty() }

/** 壳层返回动作（批C 中11，纯函数单测全层级）。 */
internal enum class PhoneShellBackAction {
    CloseLogin,
    ClosePlayer,
    PopRoute,
    GoHome,
    System,
}

/**
 * 壳层返回层级判定（批C 中11）：登录 > 播放页 > 二级栈 >
 * 非首页 tab 回首页 > 系统默认（退出）。内层状态（多选/
 * 筛选/搜索态/扫码子态/歌词页/设置子页/弹窗抽屉菜单）
 * 由各页后注册的 BackHandler/原生弹窗先行拦截——
 * dispatcher 后注册先派发，壳层只兜底以上五档。
 */
internal fun phoneShellBackAction(
    showLogin: Boolean,
    showPlayer: Boolean,
    routeDepth: Int,
    isHomeDestination: Boolean,
): PhoneShellBackAction = when {
    showLogin -> PhoneShellBackAction.CloseLogin
    showPlayer -> PhoneShellBackAction.ClosePlayer
    routeDepth > 0 -> PhoneShellBackAction.PopRoute
    !isHomeDestination -> PhoneShellBackAction.GoHome
    else -> PhoneShellBackAction.System
}

@Composable
fun PhoneShell(
    engine: PlayerEngine,
    account: AccountController,
    prefs: PlayerPrefs,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
    gateway: QrAuthGateway?,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var destinationName by rememberSaveable {
        mutableStateOf(Destination.Home.name)
    }
    val destination = Destination.entries
        .firstOrNull { it.name == destinationName } ?: Destination.Home
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    // 批5 登录页（13 短信首选/31 扫码次要）：全屏覆盖，
    // 底栏/迷你条隐藏（定稿 13 无底栏），返回回原页
    var showLogin by rememberSaveable { mutableStateOf(false) }
    // 批4 二级页导航栈：ContentRoute 编码串 rememberSaveable
    // （同车机 S-16 口径），push/pop 纯函数在 PhoneCommon
    var routeStack by rememberSaveable {
        mutableStateOf<List<String>>(emptyList())
    }
    val currentRoute = routeStack.lastOrNull()
        ?.let { ContentRoute.decode(it) }
    val playerState by engine.state.collectAsState()
    // 批C 中12：SaveableStateHolder 上提壳层常驻——登录/播放
    // 覆盖时二级页/tab 保存态不丢，pop 时 removeState 清单页
    val routeStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }
    // 批A 中3：notice 带 seq，同文案重弹（同车机 A5 口径）
    var notice by remember { mutableStateOf<PhoneNotice?>(null) }
    fun postNotice(message: String) {
        notice = nextPhoneNotice(notice, message)
    }
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(current.text)
        if (notice?.seq == current.seq) notice = null
    }
    // 批B 中1：播放错误上提常驻层唯一消费（旧唯一消费点在
    // 播放页，列表点歌失败静默无反馈）；Snackbar 宿主在分支外，
    // 登录/播放/二级页同弹一处，消费即清不重复弹
    LaunchedEffect(playerState.error) {
        phonePlaybackErrorNotice(playerState.error)?.let {
            postNotice(it)
            engine.clearError()
        }
    }
    // 批A 底部 inset 统一策略（PhoneInsets）：底栏/迷你条/
    // Snackbar/IME/登录页同口径读导航+键盘 inset
    val bottomInsets = rememberPhoneBottomInsets()
    // 冷启继续播放（批5 收口自查 D3，D-P7 改写口径）：
    // 自动播放开=直接续播不弹窗；关=恢复队列暂停态 +
    // 居中弹窗确认（定稿 30），不用了清恢复态；无队列不弹。
    var startupHandled by rememberSaveable { mutableStateOf(false) }
    var startupConfirmSong by rememberSaveable {
        mutableStateOf<String?>(null)
    }
    var startupConfirmSinger by rememberSaveable { mutableStateOf("") }
    var startupConfirmPositionMs by rememberSaveable {
        mutableStateOf(0L)
    }
    LaunchedEffect(Unit) {
        if (startupHandled) return@LaunchedEffect
        startupHandled = true
        if (engine.state.value.queue.isNotEmpty()) return@LaunchedEffect
        val snapshot = LibraryStore(context).loadQueue()
        when (
            phoneStartupDecision(
                hasQueue = snapshot != null &&
                    snapshot.songs.isNotEmpty(),
                autoPlayOnStartup = prefs.autoPlayOnStartup,
            )
        ) {
            PhoneStartupDecision.None -> Unit
            PhoneStartupDecision.AutoPlay -> engine.loadQueue(
                snapshot!!.songs,
                snapshot.currentIndex,
                snapshot.positionMs,
                startPlaying = true,
            )
            PhoneStartupDecision.AskConfirm -> {
                engine.loadQueue(
                    snapshot!!.songs,
                    snapshot.currentIndex,
                    snapshot.positionMs,
                    startPlaying = false,
                )
                val song = snapshot.songs
                    .getOrNull(snapshot.currentIndex)
                startupConfirmSong = song?.name ?: "上次歌曲"
                startupConfirmSinger = song?.singer ?: ""
                startupConfirmPositionMs = snapshot.positionMs
            }
        }
    }
    LaunchedEffect(account.isLoggedIn) {
        if (account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    // 批C 中12：pop 同步清该页 SaveableState（旧实现无
    // removeState，pop 后状态永驻 holder 泄漏且重进复活）
    fun popRoute() {
        val top = routeStack.lastOrNull() ?: return
        routeStateHolder.removeState(
            phoneRouteStateKey(routeStack.size, top),
        )
        routeStack = phoneRoutePop(routeStack)
    }
    // 批C 中15：登录身份变化（登录/登出/换号）整清详情
    // 缓存，游客与账号数据不串；首次组合不清（进程新启为空）
    val cacheIdentity = phoneDetailCacheIdentity(
        account.isLoggedIn,
        account.session.userid,
    )
    var lastCacheIdentity by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cacheIdentity) {
        val previous = lastCacheIdentity
        if (previous != null && previous != cacheIdentity) {
            PhoneDetailCache.clear()
        }
        lastCacheIdentity = cacheIdentity
    }
    // 返回键层级（批C 中11）：壳层五档判定单 handler 分派，
    // 内层状态 handler 后注册先拦截（多选/筛选/搜索/扫码/
    // 歌词/设置子页），弹窗抽屉菜单走原生返回关闭
    val shellBackAction = phoneShellBackAction(
        showLogin = showLogin,
        showPlayer = showPlayer,
        routeDepth = routeStack.size,
        isHomeDestination = destination == Destination.Home,
    )
    BackHandler(
        enabled = shellBackAction != PhoneShellBackAction.System,
    ) {
        when (shellBackAction) {
            PhoneShellBackAction.CloseLogin -> showLogin = false
            PhoneShellBackAction.ClosePlayer -> showPlayer = false
            PhoneShellBackAction.PopRoute -> popRoute()
            PhoneShellBackAction.GoHome ->
                destinationName = Destination.Home.name
            PhoneShellBackAction.System -> Unit
        }
    }

    CompositionLocalProvider(
        LocalAccount provides account,
        LocalNotice provides { postNotice(it) },
        // 批5：游客入口直达登录页（定稿 07 口径），
        // 漏挂 Provider 会当场崩（批3 补齐）
        LocalOpenLogin provides { showLogin = true },
        LocalPhoneOpenRoute provides { route ->
            routeStack = phoneRoutePush(routeStack, route)
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            if (showLogin) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        // 批A 中13：登录页无 chrome，底距取
                        // 导航 inset/IME 较大者，低位输入不被盖
                        .padding(
                            bottom = phoneFullScreenBottomClearanceDp(
                                bottomInsets.navigationBarDp,
                                bottomInsets.imeDp,
                            ).dp,
                        ),
                ) {
                    PhoneLoginPage(
                        gateway = gateway,
                        onBack = { showLogin = false },
                        onGuestSkip = {
                            showLogin = false
                            postNotice("游客模式，先听歌")
                        },
                        onLoginSuccess = { poll ->
                            onLoginSuccess(poll)
                            showLogin = false
                            postNotice(
                                "登录成功" +
                                    (poll.nickname?.let { "，$it" } ?: ""),
                            )
                            // 登录后全页刷新：账号中枢拉全量，
                            // 首页按 isLoggedIn 键重载（批5）
                            scope.launch { account.refreshAll() }
                        },
                    )
                }
            } else if (showPlayer && playerState.current != null) {
                PhonePlayerPage(
                    engine = engine,
                    state = playerState,
                    prefs = prefs,
                    onNotice = { postNotice(it) },
                    onClose = { showPlayer = false },
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    // 切 tab 状态保存：各目的地 SaveableStateProvider
                    // 独立保存滚动/内部状态（批C holder 已上提壳层）。
                    // 批4：二级页覆盖内容区（底栏隐藏、迷你条常驻），
                    // 转场 slide+fade 与 tab 同口径（进深右入、
                    // 返回左入，位移 full/8 只滑不淡叠重影 D5）
                    val motion = MaterialTheme.motionScheme
                    AnimatedContent(
                        targetState = routeStack.size to currentRoute,
                        transitionSpec = {
                            val forward =
                                targetState.first > initialState.first
                            val enter = slideInHorizontally(
                                animationSpec =
                                    motion.defaultSpatialSpec(),
                            ) { full ->
                                if (forward) full / 8 else -full / 8
                            } + fadeIn(
                                animationSpec =
                                    motion.defaultEffectsSpec(),
                            )
                            val exit = slideOutHorizontally(
                                animationSpec = motion.fastSpatialSpec(),
                            ) { full ->
                                if (forward) -full / 8 else full / 8
                            } + fadeOut(
                                animationSpec = motion.fastEffectsSpec(),
                            )
                            enter togetherWith exit
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            // 批D 实机新增：Hero 头图页 edge-to-edge
                            // 顶状态栏（顶scrim+白图标在Hero内），
                            // 其余页照常 statusBarsPadding
                            .then(
                                if (phoneRouteHeroEdgeToEdge(
                                        currentRoute?.kind,
                                    )
                                ) {
                                    Modifier
                                } else {
                                    Modifier.statusBarsPadding()
                                },
                            )
                            // 批A 中13：内容区补键盘差额（扣下方
                            // chrome 栈高），筛选/搜索/设置搜索
                            // 输入与结果不被键盘盖
                            .padding(
                                bottom = phoneContentImePaddingDp(
                                    bottomBarVisible =
                                        phoneBottomBarVisible(
                                            routeStack.size,
                                        ),
                                    miniVisible =
                                        playerState.current != null,
                                    navigationBarInsetDp =
                                        bottomInsets.navigationBarDp,
                                    imeInsetDp = bottomInsets.imeDp,
                                ).dp,
                            ),
                        label = "phoneRoute",
                    ) { (depth, route) ->
                        if (route != null) {
                            routeStateHolder.SaveableStateProvider(
                                phoneRouteStateKey(
                                    depth,
                                    route.encode(),
                                ),
                            ) {
                                PhoneRoutePage(
                                    route = route,
                                    engine = engine,
                                    onNotice = { postNotice(it) },
                                    onBack = { popRoute() },
                                )
                            }
                        } else {
                        routeStateHolder.SaveableStateProvider(destination.name) {
                            when (destination) {
                                Destination.Home -> PhoneHomePage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { postNotice(it) },
                                )
                                Destination.Discover -> PhoneDiscoverPage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { postNotice(it) },
                                )
                                Destination.Search -> PhoneSearchPage(
                                    engine = engine,
                                    onNotice = { postNotice(it) },
                                )
                                Destination.Library -> PhoneLibraryPage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { postNotice(it) },
                                )
                                Destination.Settings -> PhoneSettingsPage(
                                    engine = engine,
                                    prefs = prefs,
                                    account = account,
                                    theme = theme,
                                    onThemeChange = onThemeChange,
                                    onNotice = { postNotice(it) },
                                )
                            }
                        }
                        }
                    }
                    if (playerState.current != null) {
                        PhoneMiniPlayer(
                            state = playerState,
                            onOpenPlayer = { showPlayer = true },
                            onTogglePlay = { engine.togglePlay() },
                            onNext = {
                                if (!engine.next()) {
                                    postNotice("已经是最后一首")
                                }
                            },
                            onSwipe = { decision ->
                                when (decision) {
                                    PhoneMiniSwipeDecision.Next ->
                                        if (!engine.next()) {
                                            postNotice("已经是最后一首")
                                        }
                                    PhoneMiniSwipeDecision.Previous ->
                                        if (!engine.previousTrack()) {
                                            postNotice("已经是第一首")
                                        }
                                    PhoneMiniSwipeDecision.Stay -> Unit
                                }
                            },
                        )
                    }
                    // 批A H3：底距 spacer 统一策略——一级页间隙 8；
                    // 二级页迷你条底距 max(8, 导航 inset) 不落系统
                    // 导航区，无迷你条时内容底距=导航 inset（多选
                    // 浮动卡/游客钮贴底件随之上移）。高度动画与底栏
                    // 展开/收起同轨，二级页进出不跳位。
                    val chromeSpacerDp by animateFloatAsState(
                        targetValue = phoneChromeBottomSpacerDp(
                            bottomBarVisible = phoneBottomBarVisible(
                                routeStack.size,
                            ),
                            miniVisible = playerState.current != null,
                            navigationBarInsetDp =
                                bottomInsets.navigationBarDp,
                        ),
                        animationSpec = MaterialTheme.motionScheme
                            .defaultSpatialSpec(),
                        label = "phoneChromeSpacer",
                    )
                    if (chromeSpacerDp > 0f) {
                        Spacer(Modifier.height(chromeSpacerDp.dp))
                    }
                    // 官方 NavigationBar（内容高 80 默认形态，
                    // 指示器 64×32 secondaryContainer 官方默认）；
                    // 批A 中14：heightIn(min=80) 不再固定高钳死，
                    // 导航 inset 在 80 之外由组件 windowInsets
                    // 默认叠加，三键档图标标签不被压。
                    // 批4：二级页隐藏底栏只留迷你条（定稿全 A），
                    // 纵向展开/收起 + 淡入淡出官方动效轨
                    AnimatedVisibility(
                        visible = phoneBottomBarVisible(routeStack.size),
                        enter = expandVertically(
                            animationSpec =
                                MaterialTheme.motionScheme
                                    .defaultSpatialSpec(),
                        ) + fadeIn(
                            animationSpec = MaterialTheme.motionScheme
                                .defaultEffectsSpec(),
                        ),
                        exit = shrinkVertically(
                            animationSpec = MaterialTheme.motionScheme
                                .defaultSpatialSpec(),
                        ) + fadeOut(
                            animationSpec = MaterialTheme.motionScheme
                                .fastEffectsSpec(),
                        ),
                    ) {
                    NavigationBar(
                        modifier = Modifier.heightIn(
                            min = Contract.PHONE_NAV_BAR_HEIGHT_DP.dp,
                        ),
                    ) {
                        Destination.entries.forEach { dest ->
                            val selected = dest == destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    destinationName = dest.name
                                },
                                icon = {
                                    Icon(
                                        if (selected) {
                                            dest.iconFilled
                                        } else {
                                            dest.iconOutlined
                                        },
                                        contentDescription = dest.label,
                                        modifier = Modifier.size(
                                            Contract.ICON_SIZE_DP.dp,
                                        ),
                                    )
                                },
                                label = { Text(dest.label) },
                            )
                        }
                    }
                    }
                }
            }
            startupConfirmSong?.let { songName ->
                PhoneCenterDialog(
                    title = "继续播放？",
                    // 遮罩/返回关闭=不用了（清恢复态），与点
                    // 「不用了」同口径，登记 D-P7
                    onDismiss = {
                        startupConfirmSong = null
                        engine.clearQueue()
                    },
                    dismissLabel = "不用了",
                    confirmLabel = "继续播放",
                    onConfirm = {
                        startupConfirmSong = null
                        engine.play()
                    },
                    content = {
                        Text(
                            phoneContinuePlayText(
                                songName,
                                startupConfirmSinger,
                                startupConfirmPositionMs,
                            ),
                            style = MaterialTheme.typography
                                .bodyMedium,
                            color = MaterialTheme.colorScheme
                                .onSurfaceVariant,
                        )
                    },
                )
            }
            // 批A 中3：Snackbar 抬到 chrome 栈/键盘上方，
            // 定稿 bottom:96 为下限（PhoneInsets 统一策略）；
            // 登录/播放页无底栏迷你条，按无 chrome 档算。
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        end = Contract.PHONE_PAGE_MARGIN_DP.dp,
                        bottom = phoneSnackbarBottomDp(
                            bottomBarVisible = !showLogin &&
                                !showPlayer &&
                                phoneBottomBarVisible(routeStack.size),
                            miniVisible = !showLogin && !showPlayer &&
                                playerState.current != null,
                            navigationBarInsetDp =
                                bottomInsets.navigationBarDp,
                            imeInsetDp = bottomInsets.imeDp,
                        ).dp,
                    ),
            )
        }
    }
}

/**
 * 浮动迷你条胶囊A（D-P1 批D定版）：无队列时不显示。
 * 边距12/高64/间隙8不变，圆角32、封面圆形48、阴影、
 * 歌名15/700、进度沿胶囊底缘内侧弧线3（轨道
 * secondaryContainer/已播primary）、buffering 播放钮位转圈。
 * 滑切手势/点开/批A inset避让不变。
 */
@Composable
private fun PhoneMiniPlayer(
    state: PlayerUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onSwipe: (PhoneMiniSwipeDecision) -> Unit,
) {
    val song = state.current ?: return
    // 左右滑切歌（D-P13）：累积横向位移跟手平移，松手按
    // 阈值判定；拖动消费事件后 clickable 不再触发打开。
    var dragPx by remember { mutableFloatStateOf(0f) }
    val onSwipeNow by rememberUpdatedState(onSwipe)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Contract.PHONE_MINI_MARGIN_DP.dp)
            .height(Contract.PHONE_MINI_HEIGHT_DP.dp)
            .graphicsLayer { translationX = dragPx }
            .clip(
                RoundedCornerShape(
                    Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
                ),
            )
            .pointerInput(Unit) {
                var totalDragPx = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        totalDragPx = 0f
                        dragPx = 0f
                    },
                    onDragEnd = {
                        val decision = phoneMiniSwipeDecision(
                            dragDp = totalDragPx.toDp().value,
                            thresholdDp =
                                Contract.PHONE_MINI_SWIPE_THRESHOLD_DP
                                    .toFloat(),
                        )
                        dragPx = 0f
                        onSwipeNow(decision)
                    },
                    onDragCancel = { dragPx = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    totalDragPx += dragAmount
                    dragPx = totalDragPx
                }
            }
            .clickable { onOpenPlayer() },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(
            Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
        ),
        shadowElevation = 6.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = song.image.takeIf { it.isNotEmpty() },
                    contentDescription = song.name,
                    modifier = Modifier
                        .size(Contract.PHONE_MINI_COVER_DP.dp)
                        .clip(CircleShape),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        song.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = Contract.PHONE_MINI_TITLE_SP.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.singer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    } else Icon(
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
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        Symbols.Material.Rounded.Filled.SkipNext,
                        contentDescription = "下一首",
                        modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                    )
                }
            }
            // 底缘弧线进度 3dp（胶囊A）：沿胶囊底缘内侧
            // （左下弧+底直段+右下弧）走，轨道
            // secondaryContainer、已播 primary
            val trackColor =
                MaterialTheme.colorScheme.secondaryContainer
            val playedColor = MaterialTheme.colorScheme.primary
            val fraction = miniProgressFraction(
                state.positionMs,
                state.durationMs,
            )
            val density = androidx.compose.ui.platform
                .LocalDensity.current
            val strokePx = with(density) {
                Contract.PHONE_MINI_PROGRESS_DP.dp.toPx()
            }
            val insetPx = strokePx / 2f + with(density) {
                1.dp.toPx()
            }
            Canvas(Modifier.fillMaxSize()) {
                val inset = insetPx
                val r = size.height / 2f - inset
                val path = Path().apply {
                    moveTo(inset, size.height / 2f)
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            inset, inset,
                            inset + r * 2f, size.height - inset,
                        ),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false,
                    )
                    lineTo(size.width - inset - r, size.height - inset)
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            size.width - inset - r * 2f, inset,
                            size.width - inset, size.height - inset,
                        ),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false,
                    )
                }
                drawPath(
                    path = path,
                    color = trackColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                if (fraction > 0f) {
                    val measure = android.graphics.PathMeasure(
                        path.asAndroidPath(), false,
                    )
                    val segment = android.graphics.Path()
                    measure.getSegment(
                        0f,
                        measure.length * fraction.coerceIn(0f, 1f),
                        segment,
                        true,
                    )
                    drawPath(
                        path = segment.asComposePath(),
                        color = playedColor,
                        style = Stroke(
                            width = strokePx,
                            cap = StrokeCap.Round,
                        ),
                    )
                }
            }
        }
    }
}
