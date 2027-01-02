package com.suiting.car.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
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
 * 选中实心/未选描边同车机口径）；迷你条浮动卡为自创形态
 * （偏差 D-P1：高 64/边距 12/间隙 8/封面 48/底进度 3）。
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

@Composable
fun PhoneShell(
    engine: PlayerEngine,
    account: AccountController,
    prefs: PlayerPrefs,
    theme: ThemeSettings,
    onThemeChange: (ThemeSettings) -> Unit,
) {
    val context = LocalContext.current
    var destinationName by rememberSaveable {
        mutableStateOf(Destination.Home.name)
    }
    val destination = Destination.entries
        .firstOrNull { it.name == destinationName } ?: Destination.Home
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    // 批4 二级页导航栈：ContentRoute 编码串 rememberSaveable
    // （同车机 S-16 口径），push/pop 纯函数在 PhoneCommon
    var routeStack by rememberSaveable {
        mutableStateOf<List<String>>(emptyList())
    }
    val currentRoute = routeStack.lastOrNull()
        ?.let { ContentRoute.decode(it) }
    val playerState by engine.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        val message = notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        if (notice == message) notice = null
    }
    // 冷启恢复上次队列（暂停态，不自动出声）：继续播放弹窗触发
    // 条件未定义（自查 D3：D-P7 与 30 屏矛盾待用户终裁），批1
    // 只恢复队列到迷你条，自动播放/确认弹窗批5 登录收尾时定。
    var startupHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (startupHandled) return@LaunchedEffect
        startupHandled = true
        if (engine.state.value.queue.isNotEmpty()) return@LaunchedEffect
        val snapshot = LibraryStore(context).loadQueue()
            ?: return@LaunchedEffect
        engine.loadQueue(
            snapshot.songs,
            snapshot.currentIndex,
            snapshot.positionMs,
            startPlaying = false,
        )
    }
    LaunchedEffect(account.isLoggedIn) {
        if (account.isLoggedIn && account.playlists.isEmpty()) {
            account.refreshAll()
        }
    }
    // 返回键优先级：播放页 > 二级页栈 > 系统默认（退出）
    BackHandler(enabled = showPlayer) { showPlayer = false }
    BackHandler(enabled = !showPlayer && routeStack.isNotEmpty()) {
        routeStack = phoneRoutePop(routeStack)
    }

    CompositionLocalProvider(
        LocalAccount provides account,
        LocalNotice provides { notice = it },
        // 登录页批5 落地：加入歌单等游客入口点按明示批次，
        // 不画假跳转（漏挂 Provider 会当场崩，批3 补齐）
        LocalOpenLogin provides { notice = "登录功能批5落地" },
        LocalPhoneOpenRoute provides { route ->
            routeStack = phoneRoutePush(routeStack, route)
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            if (showPlayer && playerState.current != null) {
                PhonePlayerPage(
                    engine = engine,
                    state = playerState,
                    prefs = prefs,
                    onNotice = { notice = it },
                    onClose = { showPlayer = false },
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    // 切 tab 状态保存：各目的地 SaveableStateProvider
                    // 独立保存滚动/内部状态（骨架，批2 各页接入）。
                    val stateHolder = rememberSaveableStateHolder()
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
                            .statusBarsPadding(),
                        label = "phoneRoute",
                    ) { (depth, route) ->
                        if (route != null) {
                            stateHolder.SaveableStateProvider(
                                "route-$depth-${route.encode()}",
                            ) {
                                PhoneRoutePage(
                                    route = route,
                                    engine = engine,
                                    onNotice = { notice = it },
                                    onBack = {
                                        routeStack =
                                            phoneRoutePop(routeStack)
                                    },
                                )
                            }
                        } else {
                        stateHolder.SaveableStateProvider(destination.name) {
                            when (destination) {
                                Destination.Home -> PhoneHomePage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { notice = it },
                                )
                                Destination.Discover -> PhoneDiscoverPage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { notice = it },
                                )
                                Destination.Search -> PhoneSearchPage(
                                    engine = engine,
                                    onNotice = { notice = it },
                                )
                                Destination.Library -> PhoneLibraryPage(
                                    engine = engine,
                                    account = account,
                                    onNotice = { notice = it },
                                )
                                Destination.Settings -> PhoneSettingsPage(
                                    engine = engine,
                                    prefs = prefs,
                                    account = account,
                                    theme = theme,
                                    onThemeChange = onThemeChange,
                                    onNotice = { notice = it },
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
                                    notice = "已经是最后一首"
                                }
                            },
                            onSwipe = { decision ->
                                when (decision) {
                                    PhoneMiniSwipeDecision.Next ->
                                        if (!engine.next()) {
                                            notice = "已经是最后一首"
                                        }
                                    PhoneMiniSwipeDecision.Previous ->
                                        if (!engine.previousTrack()) {
                                            notice = "已经是第一首"
                                        }
                                    PhoneMiniSwipeDecision.Stay -> Unit
                                }
                            },
                        )
                        Spacer(
                            Modifier.height(
                                Contract.PHONE_MINI_GAP_DP.dp,
                            ),
                        )
                    }
                    // 官方 NavigationBar（高 80 默认形态含手势区留白，
                    // 指示器 64×32 secondaryContainer 官方默认）；
                    // 导航栏 inset 由组件 windowInsets 默认处理。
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
                        modifier = Modifier.height(
                            Contract.PHONE_NAV_BAR_HEIGHT_DP.dp,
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
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp),
            )
        }
    }
}

/**
 * 浮动迷你条（D-P1）：无队列时不显示（定稿无空态口径，
 * 登记待定——批1 按不显示落地，首页内容区自动补高）。
 * 封面/歌名/歌手/播放暂停/下一首/底边细进度全部绑真实状态。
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
                    Contract.SHAPE_LARGE_INCREASED_DP.dp,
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
        shape = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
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
                        .clip(
                            RoundedCornerShape(
                                Contract.SHAPE_MEDIUM_DP.dp,
                            ),
                        ),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        song.name,
                        style = MaterialTheme.typography.titleSmall,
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
                    Icon(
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
            // 底边细进度 3dp（D-P1）：轨道 surfaceContainer、
            // 已播 primary，贴卡底边圆角内。
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(Contract.PHONE_MINI_PROGRESS_DP.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainer,
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(
                            miniProgressFraction(
                                state.positionMs,
                                state.durationMs,
                            ),
                        )
                        .height(Contract.PHONE_MINI_PROGRESS_DP.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
