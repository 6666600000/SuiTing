@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.suiting.car.ui

import androidx.compose.material3.IconButtonDefaults

import androidx.compose.material3.ButtonDefaults

import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.CheckCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 登录屏（内容窗格内，规格：music-md3ex-car-design-v14.html 登录屏）。
 * 二维码白卡 300dp（Contract.QR_CARD_DP，白底保证扫码对比度，深浅主题一致），
 * 状态全覆盖：取码中/待扫/待确认/过期/成功/失败（错误码露出）。
 * [gateway] 为 null 时明示登录暂不可用，游客跳过与返回仍真实可用。
 */
@Composable
fun LoginScreen(
    gateway: QrAuthGateway?,
    onBack: () -> Unit,
    onGuestSkip: () -> Unit,
    onLoginSuccess: (QrPoll) -> Unit,
    modifier: Modifier = Modifier,
) {
    val machine = remember { LoginStateMachine() }
    var loginState by remember { mutableStateOf<LoginState>(machine.state) }
    var notice by remember { mutableStateOf<String?>(null) }
    var showMobileLogin by remember { mutableStateOf(false) }
    val effects = remember { Channel<LoginEffect>(Channel.UNLIMITED) }
    val scope = rememberCoroutineScope()

    fun dispatch(newEffects: List<LoginEffect>) {
        loginState = machine.state
        newEffects.forEach { effects.trySend(it) }
    }

    // 副作用执行器：按状态机给的 delay 执行取码/轮询，generation 已过期则跳过在途请求。
    LaunchedEffect(gateway) {
        if (gateway == null) return@LaunchedEffect
        dispatch(machine.start())
        for (effect in effects) {
            when (effect) {
                is LoginEffect.FetchKey -> {
                    if (effect.delayMs > 0) delay(effect.delayMs)
                    if (machine.state.generation != effect.generation) continue
                    runCatching { gateway.fetchQrKey() }
                        .onSuccess { dispatch(machine.onKeyLoaded(effect.generation, it, System.currentTimeMillis())) }
                        .onFailure {
                            dispatch(machine.onKeyFailed(effect.generation, it.message ?: "取二维码失败", null))
                        }
                }
                is LoginEffect.Poll -> {
                    delay(effect.delayMs)
                    if (machine.state.generation != effect.generation) continue
                    runCatching { gateway.pollQr(effect.key) }
                        .onSuccess { dispatch(machine.onPollResult(effect.generation, it, System.currentTimeMillis())) }
                        .onFailure {
                            dispatch(machine.onPollFailed(effect.generation, it.message ?: "轮询失败", null))
                        }
                }
                is LoginEffect.Succeeded -> onLoginSuccess(effect.poll)
            }
        }
    }

    // 1s 时钟：待扫满 30s 自动换码（待确认停换，状态机内判定）。
    LaunchedEffect(gateway) {
        if (gateway == null) return@LaunchedEffect
        while (true) {
            delay(1_000)
            dispatch(machine.tick(System.currentTimeMillis()))
        }
    }

    DisposableEffect(Unit) {
        onDispose { machine.cancel() }
    }

    Column(
        modifier = modifier.fillMaxSize().panePadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(
                // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                shapes = IconButtonDefaults.shapes(),
                onClick = onBack,
                modifier = Modifier.size(Contract.SIDE_BUTTON_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(Contract.ICON_SIZE_LARGE_DP.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Text("登录", style = paneTitleStyle())
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QrWhiteCard(state = loginState, gatewayMissing = gateway == null)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "酷狗扫码登录",
                    // M19 标题 26/800
                    style = MaterialTheme.typography
                        .headlineSmallEmphasized.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                )
                Text(
                    "用酷狗音乐 App 扫码\n同步歌单、收藏与云盘\n游客模式可直接听推荐与歌单",
                    // M19 正文行高 1.7（14×1.7≈23.8sp）
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 23.8.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = statusText(loginState, gateway == null),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (loginState is LoginState.Failed || loginState is LoginState.Expired) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
                errorText(loginState)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                notice?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            notice = null
                            if (gateway == null) {
                                notice = "登录网络未接入，可先游客跳过"
                            } else {
                                scope.launch { dispatch(machine.refresh()) }
                            }
                        },
                        modifier = Modifier.height(
                            Contract.TONAL_LARGE_BUTTON_HEIGHT_DP.dp,
                        ),
                    ) {
                        Icon(Symbols.Material.Rounded.Filled.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "刷新二维码",
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    OutlinedButton(
                        // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                        shapes = ButtonDefaults.shapes(),
                        onClick = {
                            if (gateway == null) {
                                notice = "登录网络未接入，可先游客跳过"
                            } else {
                                showMobileLogin = true
                            }
                        },
                        modifier = Modifier.height(
                            Contract.TONAL_LARGE_BUTTON_HEIGHT_DP.dp,
                        ),
                    ) {
                        Text(
                            "手机号登录",
                            style = MaterialTheme.typography.labelLarge
                                .copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Text(
                    "二维码 30 秒未扫自动刷新 · 扫码后在手机确认",
                    // M19 脚注 13
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onGuestSkip, modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp), shapes = ButtonDefaults.shapes()) {
                    Text("游客跳过，先听歌", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Text(
            Contract.SLOGAN,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showMobileLogin && gateway != null) {
        MobileLoginDialog(
            gateway = gateway,
            onDismiss = { showMobileLogin = false },
            onSuccess = { poll ->
                showMobileLogin = false
                onLoginSuccess(poll)
            },
        )
    }
}

/**
 * 手机号验证码登录弹窗（批4，login.rs send_sms_code/login_by_mobile）：
 * 发码 60s 倒计时、多账号 34175 候选选择后同验证码重登。
 */
@Composable
private fun MobileLoginDialog(
    gateway: QrAuthGateway,
    onDismiss: () -> Unit,
    onSuccess: (QrPoll) -> Unit,
) {
    var mobile by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var accounts by remember {
        mutableStateOf<List<com.suiting.car.kugou.api.AuthApi.MobileAccount>>(emptyList())
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1_000)
            countdown--
        }
    }

    fun doLogin(userid: String? = null) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            val result = runCatching {
                gateway.loginByMobile(mobile.trim(), code.trim(), userid)
            }.getOrElse {
                busy = false
                error = it.message ?: "登录失败"
                return@launch
            }
            busy = false
            when (result) {
                is com.suiting.car.kugou.api.AuthApi.MobileLoginResult.Success ->
                    onSuccess(
                        QrPoll(
                            status = 4,
                            token = result.token,
                            userId = result.userId,
                            nickname = result.nickname,
                            avatar = result.avatar,
                        ),
                    )
                is com.suiting.car.kugou.api.AuthApi.MobileLoginResult.AccountSelection -> {
                    accounts = result.accounts
                    error = result.message
                }
                is com.suiting.car.kugou.api.AuthApi.MobileLoginResult.Failure ->
                    error = result.message +
                        (result.errorCode?.let { "（错误码 $it）" } ?: "")
            }
        }
    }

    CanvasDialogScaffold(
        icon = Symbols.Material.Rounded.Filled.Person,
        title = "手机号登录",
        onDismiss = onDismiss,
        dismissLabel = "取消",
        confirmLabel = if (accounts.isEmpty()) {
            if (busy) "登录中…" else "登录"
        } else {
            null
        },
        confirmEnabled = mobile.length >= 11 &&
            code.isNotEmpty() && !busy,
        onConfirm = { doLogin() },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (accounts.isEmpty()) {
                    OutlinedTextField(
                        value = mobile,
                        onValueChange = { mobile = it.filter { c -> c.isDigit() } },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("手机号", style = MaterialTheme.typography.labelLarge) },
                        singleLine = true,
                        shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter { c -> c.isDigit() } },
                            modifier = Modifier.weight(1f),
                            label = { Text("验证码", style = MaterialTheme.typography.labelLarge) },
                            singleLine = true,
                            shape = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
                        )
                        FilledTonalButton(
                            // B08 官方 pressed morph（shapes 重载，DefaultEffects 防弹跳）
                            shapes = ButtonDefaults.shapes(),
                            onClick = {
                                if (busy || countdown > 0) return@FilledTonalButton
                                busy = true
                                error = null
                                scope.launch {
                                    runCatching { gateway.sendSmsCode(mobile.trim()) }
                                        .onSuccess { countdown = 60 }
                                        .onFailure {
                                            error = it.message ?: "发送验证码失败"
                                        }
                                    busy = false
                                }
                            },
                            enabled = mobile.length >= 11 && countdown == 0 && !busy,
                            modifier = Modifier.height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                        ) {
                            Text(if (countdown > 0) "${countdown}s" else "发送验证码", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    accounts.forEach { account ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().pressClickable { doLogin(account.userId) },
                            shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            ListItem(
                                colors = ListItemDefaults.colors(
                                    containerColor = Color.Transparent,
                                ),
                                headlineContent = { Text(account.displayName, style = MaterialTheme.typography.titleMedium) },
                                supportingContent = {
                                    Text(
                                        // L13 supporting bodyMedium 14
                                        style = MaterialTheme.typography.bodyMedium,
                                        text = listOfNotNull(
                                            account.username,
                                            account.appId?.takeIf { it != 0L }
                                                ?.let { "AppID $it" },
                                        ).joinToString(" · ").ifEmpty { "酷狗账号" },
                                    )
                                },
                                leadingContent = {
                                    CoverImage(
                                        url = account.avatar,
                                        contentDescription = null,
                                        modifier = Modifier.size(48.dp)
                                            .clip(CircleShape),
                                    )
                                },
                            )
                        }
                    }
                }
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
        }
    }
}

private fun statusText(state: LoginState, gatewayMissing: Boolean): String = when {
    gatewayMissing -> "登录暂不可用，请稍后重试"
    state is LoginState.Idle -> "准备登录…"
    state is LoginState.LoadingKey ->
        if (state.failures > 0) "取二维码失败，退避重试中（第 ${state.failures} 次）" else "正在获取二维码…"
    state is LoginState.WaitingScan ->
        if (state.failures > 0) "等待扫码（轮询重试中，第 ${state.failures} 次）" else "等待扫码"
    state is LoginState.WaitingConfirm -> "已扫码，请在手机上确认登录"
    state is LoginState.Expired -> "二维码已过期，请点刷新二维码"
    state is LoginState.Success -> "登录成功${state.nickname?.let { "，$it" } ?: ""}"
    state is LoginState.Failed -> "登录失败：${state.message}（连续失败 ${state.failures} 次已终止，可刷新重试）"
    else -> ""
}

private fun errorText(state: LoginState): String? {
    val code = when (state) {
        is LoginState.LoadingKey -> state.lastErrorCode
        is LoginState.WaitingScan -> state.lastErrorCode
        is LoginState.WaitingConfirm -> state.lastErrorCode
        is LoginState.Expired -> state.errorCode
        is LoginState.Failed -> state.errorCode
        else -> null
    }
    val message = when (state) {
        is LoginState.LoadingKey -> state.lastError
        is LoginState.WaitingScan -> state.lastError
        is LoginState.WaitingConfirm -> state.lastError
        else -> null
    }
    return when {
        code != null && code != 0L -> "错误码 错误码 $code${message?.let { " · $it" } ?: ""}"
        message != null -> message
        else -> null
    }
}

/** 二维码白卡 300dp：白底固定（扫码对比度），内含图片/加载/过期/成功覆盖态。 */
@Composable
private fun QrWhiteCard(state: LoginState, gatewayMissing: Boolean) {
    val imageUrl = when (state) {
        is LoginState.WaitingScan -> state.imageUrl
        is LoginState.WaitingConfirm -> state.imageUrl
        else -> ""
    }
    Surface(
        modifier = Modifier.size(Contract.QR_CARD_DP.dp),
        shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        color = Color.White,
        shadowElevation = 1.dp,
    ) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            when {
                gatewayMissing -> Text(
                    "登录暂不可用\n请稍后重试",
                    color = Color.DarkGray,
                    style = MaterialTheme.typography.titleMedium,
                )
                state is LoginState.Success -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Symbols.Material.Rounded.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("登录成功", color = Color.DarkGray, style = MaterialTheme.typography.titleMedium)
                }
                state is LoginState.Expired -> Text(
                    "二维码已过期\n请刷新",
                    color = Color.DarkGray,
                    style = MaterialTheme.typography.titleMedium,
                )
                imageUrl.isNotEmpty() -> QrImage(imageUrl = imageUrl, dimmed = state is LoginState.WaitingConfirm)
                else -> CanvasLoadingIndicator()
            }
            if (state is LoginState.WaitingConfirm) {
                Box(
                    Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("已扫码\n请在手机确认", color = Color.DarkGray, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun QrImage(imageUrl: String, dimmed: Boolean) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, imageUrl) {
        value = withContext(Dispatchers.IO) { decodeQrImage(imageUrl) }
    }
    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = "登录二维码",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            alpha = if (dimmed) 0.35f else 1f,
        )
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CanvasLoadingIndicator()
            Spacer(Modifier.height(12.dp))
            Text("二维码加载中…", color = Color.DarkGray, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * qrcode_img 双解：data URI（data:image/...;base64,....）直接解码；
 * http(s) 地址下载后解码。失败返回 null，界面保持加载态并可刷新。
 */
private fun decodeQrImage(imageUrl: String): ImageBitmap? = runCatching {
    val bytes: ByteArray = if (imageUrl.startsWith("data:")) {
        val base64 = imageUrl.substringAfter(",", "")
        if (base64.isEmpty()) return null
        Base64.decode(base64, Base64.DEFAULT)
    } else {
        val connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
        }
        try {
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
