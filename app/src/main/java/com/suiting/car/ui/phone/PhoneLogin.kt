@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.suiting.car.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suiting.car.kugou.api.AuthApi
import com.suiting.car.ui.Contract
import com.suiting.car.ui.CoverImage
import com.suiting.car.ui.LoginEffect
import com.suiting.car.ui.LoginState
import com.suiting.car.ui.LoginStateMachine
import com.suiting.car.ui.QrAuthGateway
import com.suiting.car.ui.QrImage
import com.suiting.car.ui.QrPoll
import io.github.hlcaptain.symbols.Symbols
import io.github.hlcaptain.symbols.material.Filled
import io.github.hlcaptain.symbols.material.Material
import io.github.hlcaptain.symbols.material.Rounded
import io.github.hlcaptain.symbols.material.rounded.vectors.ArrowBack
import io.github.hlcaptain.symbols.material.rounded.vectors.CheckCircle
import io.github.hlcaptain.symbols.material.rounded.vectors.CloudOff
import io.github.hlcaptain.symbols.material.rounded.vectors.MusicNote
import io.github.hlcaptain.symbols.material.rounded.vectors.Person
import io.github.hlcaptain.symbols.material.rounded.vectors.QrCode2
import io.github.hlcaptain.symbols.material.rounded.vectors.Refresh
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 手机登录（批5，定稿 13 短信首选 + 31 扫码四态，偏差 D-P5）：
 * 协议与车机同一 [QrAuthGateway]（酷狗短信/扫码原版语义，
 * LoginStateMachine 状态码 0/1/2/4），不重写协议。
 * 输入高 56 圆角 16、主按钮高 56 full 圆角（定稿规格节：
 * 官方 text field / filled button，按钮高车机合同
 * PRIMARY_BUTTON 56）；扫码白卡沿车机 QR_CARD 300 白底
 * （扫码对比度，深浅主题一致，登记非 token 色）。
 * 游客模式真实可用：关页回游客态，不登录也能听。
 */

/** 手机号校验（纯函数单测）：11 位数字、1 开头（+86 大陆号）。 */
internal fun phoneSmsMobileValid(mobile: String): Boolean =
    mobile.length == 11 && mobile.all { it.isDigit() } &&
        mobile.startsWith("1")

/** 验证码校验（纯函数单测）：非空纯数字（长度不自创协议约束）。 */
internal fun phoneSmsCodeValid(code: String): Boolean =
    code.isNotEmpty() && code.all { it.isDigit() }

/** 扫码四态（定稿 31）：待扫/已扫待确认/过期刷新/获取失败重试。 */
internal enum class PhoneQrPhase {
    Loading,
    WaitingScan,
    WaitingConfirm,
    Expired,
    Failed,
    Success,
}

/** 状态机 → 手机四态映射（纯函数单测覆盖全分支）。 */
internal fun phoneQrPhase(state: LoginState): PhoneQrPhase = when (state) {
    is LoginState.Idle -> PhoneQrPhase.Loading
    is LoginState.LoadingKey ->
        if (state.failures > 0) {
            PhoneQrPhase.Failed
        } else {
            PhoneQrPhase.Loading
        }
    is LoginState.WaitingScan -> PhoneQrPhase.WaitingScan
    is LoginState.WaitingConfirm -> PhoneQrPhase.WaitingConfirm
    is LoginState.Expired -> PhoneQrPhase.Expired
    is LoginState.Success -> PhoneQrPhase.Success
    is LoginState.Failed -> PhoneQrPhase.Failed
}

@Composable
internal fun PhoneLoginPage(
    gateway: QrAuthGateway?,
    onBack: () -> Unit,
    onGuestSkip: () -> Unit,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    // 批C 中11/12：扫码是登录内子态，返回先退回短信登录
    // 不关整个登录（内层后注册先拦截壳层 CloseLogin）；
    // showQr 瞬时态 remember 不进 savedInstanceState
    var showQr by remember { mutableStateOf(false) }
    BackHandler(enabled = showQr) { showQr = false }
    // 批C 中12：手机号+验证码+倒计时上提登录页 remember——
    // 扫码往返不丢已填内容，但绝不进 savedInstanceState
    // 明文落盘（验证码必清、手机号同口径）；关登录页即随
    // 组合销毁清空。旧实现三者 rememberSaveable 明文进 bundle。
    var mobile by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var countdown by remember { mutableIntStateOf(0) }
    if (showQr) {
        PhoneQrLoginPage(
            gateway = gateway,
            onBack = { showQr = false },
            onLoginSuccess = onLoginSuccess,
        )
    } else {
        PhoneSmsLoginPage(
            gateway = gateway,
            mobile = mobile,
            onMobileChange = { mobile = it },
            code = code,
            onCodeChange = { code = it },
            countdown = countdown,
            onCountdownChange = { countdown = it },
            onBack = onBack,
            onGuestSkip = onGuestSkip,
            onOpenQr = { showQr = true },
            onLoginSuccess = onLoginSuccess,
        )
    }
}

@Composable
private fun PhoneSmsLoginPage(
    gateway: QrAuthGateway?,
    mobile: String,
    onMobileChange: (String) -> Unit,
    code: String,
    onCodeChange: (String) -> Unit,
    countdown: Int,
    onCountdownChange: (Int) -> Unit,
    onBack: () -> Unit,
    onGuestSkip: () -> Unit,
    onOpenQr: () -> Unit,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var accounts by remember {
        mutableStateOf<List<AuthApi.MobileAccount>>(emptyList())
    }
    val scope = rememberCoroutineScope()

    LaunchedEffect(countdown) {
        if (countdown > 0) {
            delay(1_000)
            onCountdownChange(countdown - 1)
        }
    }
    // 批C 中11：多账号选择子态返回先回短信表单，不关登录
    BackHandler(enabled = accounts.isNotEmpty()) {
        accounts = emptyList()
        error = null
    }

    fun doLogin(userid: String? = null) {
        if (busy || gateway == null) return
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
                is AuthApi.MobileLoginResult.Success ->
                    onLoginSuccess(
                        QrPoll(
                            status = 4,
                            token = result.token,
                            userId = result.userId,
                            nickname = result.nickname,
                            avatar = result.avatar,
                        ),
                    )
                is AuthApi.MobileLoginResult.AccountSelection -> {
                    accounts = result.accounts
                    error = result.message
                }
                is AuthApi.MobileLoginResult.Failure ->
                    error = result.message +
                        (result.errorCode?.let { "（错误码 $it）" } ?: "")
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
        }
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(Contract.PHONE_LOGIN_LOGO_DP.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Symbols.Material.Rounded.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Text(
                "随听",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                Contract.SLOGAN,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "登录同步歌单、收藏与云盘",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (gateway == null) {
            Text(
                "登录暂不可用，请稍后重试；可先游客模式听歌",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (accounts.isEmpty()) {
            OutlinedTextField(
                value = mobile,
                onValueChange = {
                    onMobileChange(
                        it.filter { c -> c.isDigit() }.take(11),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                label = { Text("手机号") },
                placeholder = { Text("138 0000 0000") },
                prefix = { Text("+86") },
                singleLine = true,
                enabled = gateway != null && !busy,
                shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                ),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        onCodeChange(
                            it.filter { c -> c.isDigit() }.take(8),
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
                    label = { Text("验证码") },
                    placeholder = { Text("6 位短信验证码") },
                    singleLine = true,
                    enabled = gateway != null && !busy,
                    shape = RoundedCornerShape(
                        Contract.SHAPE_MEDIUM_DP.dp,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                    ),
                )
                FilledTonalButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = {
                        if (busy || countdown > 0 || gateway == null) {
                            return@FilledTonalButton
                        }
                        busy = true
                        error = null
                        scope.launch {
                            runCatching {
                                gateway.sendSmsCode(mobile.trim())
                            }.onSuccess { onCountdownChange(60) }
                                .onFailure {
                                    error = it.message ?: "发送验证码失败"
                                }
                            busy = false
                        }
                    },
                    enabled = gateway != null &&
                        phoneSmsMobileValid(mobile) &&
                        countdown == 0 && !busy,
                    modifier = Modifier.height(
                        Contract.PRIMARY_BUTTON_HEIGHT_DP.dp,
                    ),
                ) {
                    Text(
                        if (countdown > 0) {
                            "${countdown}s 后重发"
                        } else {
                            "获取验证码"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Button(
                shapes = ButtonDefaults.shapes(),
                onClick = { doLogin() },
                enabled = gateway != null &&
                    phoneSmsMobileValid(mobile) &&
                    phoneSmsCodeValid(code) && !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Contract.PRIMARY_BUTTON_HEIGHT_DP.dp),
            ) {
                Text(
                    if (busy) "登录中…" else "短信登录",
                    style = MaterialTheme.typography.labelLarge
                        .copy(fontWeight = FontWeight.Bold),
                )
            }
        } else {
            Text(
                "该手机号关联多个酷狗账号，请选择",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            accounts.forEach { account ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(
                            RoundedCornerShape(
                                Contract.SHAPE_LARGE_DP.dp,
                            ),
                        )
                        .clickable(enabled = !busy) {
                            doLogin(account.userId)
                        },
                    shape = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                        ),
                        headlineContent = {
                            Text(
                                account.displayName,
                                style = MaterialTheme.typography
                                    .titleMedium,
                            )
                        },
                        supportingContent = {
                            Text(
                                listOfNotNull(
                                    account.username,
                                    account.appId
                                        ?.takeIf { it != 0L }
                                        ?.let { "AppID $it" },
                                ).joinToString(" · ")
                                    .ifEmpty { "酷狗账号" },
                                style = MaterialTheme.typography
                                    .bodyMedium,
                            )
                        },
                        leadingContent = {
                            CoverImage(
                                url = account.avatar,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(Contract.PHONE_MINI_COVER_DP.dp)
                                    .clip(CircleShape),
                            )
                        },
                    )
                }
            }
            TextButton(
                onClick = {
                    accounts = emptyList()
                    error = null
                },
                modifier = Modifier.height(
                    Contract.TOUCH_TARGET_MIN_DP.dp,
                ),
            ) {
                Text("换个手机号")
            }
        }
        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                shapes = ButtonDefaults.shapes(),
                onClick = onOpenQr,
                modifier = Modifier.height(
                    Contract.TOUCH_TARGET_MIN_DP.dp,
                ),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.QrCode2,
                    contentDescription = null,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("扫码登录")
            }
            TextButton(
                shapes = ButtonDefaults.shapes(),
                onClick = onGuestSkip,
                modifier = Modifier.height(
                    Contract.TOUCH_TARGET_MIN_DP.dp,
                ),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("游客模式")
            }
        }
        Text(
            "登录即代表同意《用户协议》与《隐私政策》",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 扫码次要页（定稿 31 四态）：待扫/已扫待确认/过期点击刷新/
 * 获取失败重试，状态机与车机共用（30s 未扫自动换码、
 * 待确认停换、失败退避）。成功回调与短信同一出口。
 */
@Composable
private fun PhoneQrLoginPage(
    gateway: QrAuthGateway?,
    onBack: () -> Unit,
    onLoginSuccess: (QrPoll) -> Unit,
) {
    val machine = remember { LoginStateMachine() }
    var loginState by remember { mutableStateOf<LoginState>(machine.state) }
    val effects = remember { Channel<LoginEffect>(Channel.UNLIMITED) }

    fun dispatch(newEffects: List<LoginEffect>) {
        loginState = machine.state
        newEffects.forEach { effects.trySend(it) }
    }

    LaunchedEffect(gateway) {
        if (gateway == null) return@LaunchedEffect
        dispatch(machine.start())
        for (effect in effects) {
            when (effect) {
                is LoginEffect.FetchKey -> {
                    if (effect.delayMs > 0) delay(effect.delayMs)
                    if (machine.state.generation != effect.generation) {
                        continue
                    }
                    runCatching { gateway.fetchQrKey() }
                        .onSuccess {
                            dispatch(
                                machine.onKeyLoaded(
                                    effect.generation,
                                    it,
                                    System.currentTimeMillis(),
                                ),
                            )
                        }
                        .onFailure {
                            dispatch(
                                machine.onKeyFailed(
                                    effect.generation,
                                    it.message ?: "取二维码失败",
                                    null,
                                ),
                            )
                        }
                }
                is LoginEffect.Poll -> {
                    delay(effect.delayMs)
                    if (machine.state.generation != effect.generation) {
                        continue
                    }
                    runCatching { gateway.pollQr(effect.key) }
                        .onSuccess {
                            dispatch(
                                machine.onPollResult(
                                    effect.generation,
                                    it,
                                    System.currentTimeMillis(),
                                ),
                            )
                        }
                        .onFailure {
                            dispatch(
                                machine.onPollFailed(
                                    effect.generation,
                                    it.message ?: "轮询失败",
                                    null,
                                ),
                            )
                        }
                }
                is LoginEffect.Succeeded -> onLoginSuccess(effect.poll)
            }
        }
    }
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

    val phase = phoneQrPhase(loginState)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Contract.PHONE_PAGE_MARGIN_DP.dp,
                vertical = 12.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(Contract.TOUCH_TARGET_MIN_DP.dp),
            ) {
                Icon(
                    Symbols.Material.Rounded.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
                )
            }
            Text(
                "扫码登录",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = phonePageTitleFontSp().sp,
                ),
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            "用酷狗音乐 App 扫码",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // 二维码白卡：白底固定保证扫码对比度（车机同口径，
        // 深色主题不反色，登记非 token 色）
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = Contract.PHONE_QR_CARD_DP.dp)
                .aspectRatio(1f)
                .clickable(
                    enabled = gateway != null &&
                        (phase == PhoneQrPhase.Expired ||
                            phase == PhoneQrPhase.Failed),
                ) { dispatch(machine.refresh()) },
            shape = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
            color = Color.White,
            shadowElevation = 1.dp,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val imageUrl = when (val state = loginState) {
                    is LoginState.WaitingScan -> state.imageUrl
                    is LoginState.WaitingConfirm -> state.imageUrl
                    else -> ""
                }
                when {
                    gateway == null -> QrCardMessage(
                        icon = Symbols.Material.Rounded.Filled.CloudOff,
                        text = "登录暂不可用\n请稍后重试",
                    )
                    phase == PhoneQrPhase.Success -> QrCardMessage(
                        icon = Symbols.Material.Rounded.Filled
                            .CheckCircle,
                        text = "登录成功",
                    )
                    phase == PhoneQrPhase.Expired -> QrCardMessage(
                        icon = Symbols.Material.Rounded.Filled.Refresh,
                        text = "二维码已过期\n点击刷新",
                    )
                    phase == PhoneQrPhase.Failed &&
                        imageUrl.isEmpty() -> QrCardMessage(
                        icon = Symbols.Material.Rounded.Filled.CloudOff,
                        text = "获取失败\n点击重试",
                    )
                    imageUrl.isNotEmpty() -> QrImage(
                        imageUrl = imageUrl,
                        dimmed = phase == PhoneQrPhase.WaitingConfirm,
                    )
                    else -> CircularProgressIndicator()
                }
                if (phase == PhoneQrPhase.WaitingConfirm) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "已扫码\n请在手机确认",
                            color = Color.DarkGray,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        Text(
            text = when {
                gateway == null -> "登录暂不可用，请稍后重试"
                phase == PhoneQrPhase.Loading -> "正在获取二维码…"
                phase == PhoneQrPhase.WaitingScan -> "等待扫码"
                phase == PhoneQrPhase.WaitingConfirm ->
                    "等待确认 · 已扫码，请在手机确认"
                phase == PhoneQrPhase.Expired -> "二维码已过期，点击刷新"
                phase == PhoneQrPhase.Failed -> "获取失败，点击重试"
                else -> "登录成功"
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (
                phase == PhoneQrPhase.Expired ||
                phase == PhoneQrPhase.Failed
            ) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
        )
        phoneQrErrorText(loginState)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        OutlinedButton(
            shapes = ButtonDefaults.shapes(),
            onClick = {
                if (gateway != null) dispatch(machine.refresh())
            },
            enabled = gateway != null,
            modifier = Modifier.height(Contract.TOUCH_TARGET_MIN_DP.dp),
        ) {
            Icon(
                Symbols.Material.Rounded.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(Contract.ICON_SIZE_DP.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("刷新二维码")
        }
        Text(
            "二维码 30 秒未扫自动刷新；短信登录为首选，扫码为次要入口",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QrCardMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.DarkGray,
            modifier = Modifier.size(Contract.PHONE_QR_STATE_ICON_DP.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text,
            color = Color.DarkGray,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** 扫码错误露出（错误码/退避次数不吞，同车机口径）。 */
internal fun phoneQrErrorText(state: LoginState): String? {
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
        is LoginState.Failed -> state.message
        else -> null
    }
    return when {
        code != null && code != 0L ->
            "错误码 $code${message?.let { " · $it" } ?: ""}"
        message != null -> message
        else -> null
    }
}
