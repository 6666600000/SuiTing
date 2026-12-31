// 状态码语义出处：原版 lib/models/user_vip.dart 的 QrCheckResult
// （0 过期 / 1 待扫 / 2 待确认 / 4 成功，成功还须 token 非空），
// 与 kugou/api/AuthApi.kt 的 QrCheckResult 映射一致，不自创状态码。
// 本文件纯 Kotlin：不依赖 Android / Compose / 协程，时钟与网络结果由外部喂入，
// 副作用以 LoginEffect 返回，单测可完整模拟 0/1/2/4/错误/竞态/退避。
package com.suiting.car.ui

/** 二维码 key 与图片地址，对应原版 QrCodeInfo（qrcode / qrcode_img 原样透传）。 */
data class QrKey(val key: String, val imageUrl: String)

/**
 * 一次轮询结果，对应原版 QrCheckResult（status/token/userid/nickname/pic）。
 * [errorCode] 为上游 error_code/errcode，露出不吞。
 */
data class QrPoll(
    val status: Int,
    val token: String? = null,
    val userId: String? = null,
    val nickname: String? = null,
    val avatar: String? = null,
    val errorCode: Long? = null,
)

/** 登录网络网关：实现方把 AuthApi 结果映射到 QrKey/QrPoll，失败抛异常或带 errorCode 返回。 */
interface QrAuthGateway {
    suspend fun fetchQrKey(): QrKey
    suspend fun pollQr(key: String): QrPoll

    /** 短信登录（批4）：发送验证码，失败抛异常带错误码。 */
    suspend fun sendSmsCode(mobile: String) {
        throw IllegalStateException("短信登录未接入")
    }

    /** 短信登录（批4）：验证码登录，多账号时返回候选待选。 */
    suspend fun loginByMobile(
        mobile: String,
        code: String,
        userid: String? = null,
    ): com.suiting.car.kugou.api.AuthApi.MobileLoginResult {
        throw IllegalStateException("短信登录未接入")
    }
}

sealed interface LoginState {
    val generation: Int

    data class Idle(override val generation: Int = 0) : LoginState

    /** 正在取二维码（首取或换码），[failures] 为连续失败次数。 */
    data class LoadingKey(
        override val generation: Int,
        val failures: Int = 0,
        val lastError: String? = null,
        val lastErrorCode: Long? = null,
    ) : LoginState

    /** status=1 待扫：[issuedAtMs] 起 30s 未扫自动换码。 */
    data class WaitingScan(
        override val generation: Int,
        val key: String,
        val imageUrl: String,
        val issuedAtMs: Long,
        val failures: Int = 0,
        val lastError: String? = null,
        val lastErrorCode: Long? = null,
    ) : LoginState

    /** status=2 待确认：已扫，停止 30s 换码，只继续轮询等手机确认。 */
    data class WaitingConfirm(
        override val generation: Int,
        val key: String,
        val imageUrl: String,
        val failures: Int = 0,
        val lastError: String? = null,
        val lastErrorCode: Long? = null,
    ) : LoginState

    /** status=0 过期：停轮询，等用户点刷新（或 start）重新取码。 */
    data class Expired(
        override val generation: Int,
        val errorCode: Long? = null,
    ) : LoginState

    /** status=4 且 token 非空。终态，后续轮询结果一律忽略。 */
    data class Success(
        override val generation: Int,
        val token: String,
        val userId: String?,
        val nickname: String?,
        val avatar: String?,
    ) : LoginState

    /** 连续失败达上限终止；[errorCode] 露出，界面明示后可手动重试。 */
    data class Failed(
        override val generation: Int,
        val message: String,
        val errorCode: Long? = null,
        val failures: Int = LoginStateMachine.MAX_CONSECUTIVE_FAILURES,
    ) : LoginState
}

sealed interface LoginEffect {
    /** [delayMs] 后取新二维码（退避时非 0）。 */
    data class FetchKey(val generation: Int, val delayMs: Long = 0) : LoginEffect

    /** [delayMs] 后轮询 [key]（正常 2s，失败退避 4/8/16/30s）。 */
    data class Poll(val generation: Int, val key: String, val delayMs: Long) : LoginEffect

    data class Succeeded(val poll: QrPoll) : LoginEffect
}

/**
 * 扫码登录状态机（reducer 形态）。
 *
 * 规则：
 * - 轮询间隔 2s；待扫满 30s 未扫自动换码（generation+1 重新取码）；
 * - 已扫待确认（status=2）停止换码；
 * - 取码/轮询失败按 4s→8s→16s→30s 退避重试，连续失败 5 次终止为 Failed；
 * - 任意一次成功响应（status 0/1/2/4 的合法业务结果）清零连续失败计数；
 * - generation 竞态：refresh/start/cancel/换码都递增 generation，
 *   旧 generation 的取码/轮询回调一律忽略，不覆盖新状态；
 * - status=4 但 token 为空、未知 status、error_code 非 0（且非成功）按失败退避，
 *   错误码保留在状态里露出。
 */
class LoginStateMachine {
    var state: LoginState = LoginState.Idle()
        private set

    /** 开始（或从过期/失败/成功后重新开始）一轮扫码登录。 */
    fun start(): List<LoginEffect> {
        val gen = state.generation + 1
        state = LoginState.LoadingKey(gen)
        return listOf(LoginEffect.FetchKey(gen))
    }

    /** 手动刷新二维码：等价于新一轮，旧码的在途回调被 generation 挡掉。 */
    fun refresh(): List<LoginEffect> = start()

    /** 离开登录页：递增 generation 使在途回调失效，回到 Idle。 */
    fun cancel(): List<LoginEffect> {
        state = LoginState.Idle(state.generation + 1)
        return emptyList()
    }

    fun onKeyLoaded(generation: Int, qrKey: QrKey, nowMs: Long): List<LoginEffect> {
        val current = state
        if (current !is LoginState.LoadingKey || generation != current.generation) return emptyList()
        if (qrKey.key.isEmpty()) {
            return onKeyFailed(generation, "二维码 key 为空", null)
        }
        state = LoginState.WaitingScan(
            generation = generation,
            key = qrKey.key,
            imageUrl = qrKey.imageUrl,
            issuedAtMs = nowMs,
        )
        return listOf(LoginEffect.Poll(generation, qrKey.key, POLL_INTERVAL_MS))
    }

    fun onKeyFailed(generation: Int, message: String, errorCode: Long?): List<LoginEffect> {
        val current = state
        if (current !is LoginState.LoadingKey || generation != current.generation) return emptyList()
        val failures = current.failures + 1
        if (failures >= MAX_CONSECUTIVE_FAILURES) {
            state = LoginState.Failed(generation, message, errorCode, failures)
            return emptyList()
        }
        state = current.copy(failures = failures, lastError = message, lastErrorCode = errorCode)
        return listOf(LoginEffect.FetchKey(generation, backoffMs(failures)))
    }

    fun onPollResult(generation: Int, poll: QrPoll, nowMs: Long): List<LoginEffect> {
        val current = state
        val key = when (current) {
            is LoginState.WaitingScan -> current.key
            is LoginState.WaitingConfirm -> current.key
            else -> return emptyList()
        }
        if (generation != current.generation) return emptyList()

        val businessError = poll.errorCode != null && poll.errorCode != 0L
        return when {
            poll.status == 4 && !poll.token.isNullOrEmpty() -> {
                state = LoginState.Success(
                    generation = generation,
                    token = poll.token,
                    userId = poll.userId,
                    nickname = poll.nickname,
                    avatar = poll.avatar,
                )
                listOf(LoginEffect.Succeeded(poll))
            }
            businessError -> onPollFailure(
                generation, "登录接口错误（status=${poll.status}）", poll.errorCode,
            )
            poll.status == 1 -> {
                // 待扫：若此前已待确认又回到待扫（手机取消），恢复待扫并重置换码计时。
                val issuedAt = (current as? LoginState.WaitingScan)?.issuedAtMs ?: nowMs
                val imageUrl = when (current) {
                    is LoginState.WaitingScan -> current.imageUrl
                    is LoginState.WaitingConfirm -> current.imageUrl
                    else -> ""
                }
                state = LoginState.WaitingScan(generation, key, imageUrl, issuedAt)
                listOf(LoginEffect.Poll(generation, key, POLL_INTERVAL_MS))
            }
            poll.status == 2 -> {
                val imageUrl = when (current) {
                    is LoginState.WaitingScan -> current.imageUrl
                    is LoginState.WaitingConfirm -> current.imageUrl
                    else -> ""
                }
                state = LoginState.WaitingConfirm(generation, key, imageUrl)
                listOf(LoginEffect.Poll(generation, key, POLL_INTERVAL_MS))
            }
            poll.status == 0 -> {
                state = LoginState.Expired(generation, poll.errorCode)
                emptyList()
            }
            poll.status == 4 -> onPollFailure(generation, "登录成功但 token 为空", poll.errorCode)
            else -> onPollFailure(generation, "未知登录状态 status=${poll.status}", poll.errorCode)
        }
    }

    /** 轮询网络失败（异常/超时）：退避重试，连续 5 次终止。 */
    fun onPollFailed(generation: Int, message: String, errorCode: Long?): List<LoginEffect> =
        onPollFailure(generation, message, errorCode)

    private fun onPollFailure(generation: Int, message: String, errorCode: Long?): List<LoginEffect> {
        val current = state
        if (generation != current.generation) return emptyList()
        val failures = when (current) {
            is LoginState.WaitingScan -> current.failures + 1
            is LoginState.WaitingConfirm -> current.failures + 1
            else -> return emptyList()
        }
        if (failures >= MAX_CONSECUTIVE_FAILURES) {
            state = LoginState.Failed(generation, message, errorCode, failures)
            return emptyList()
        }
        state = when (current) {
            is LoginState.WaitingScan ->
                current.copy(failures = failures, lastError = message, lastErrorCode = errorCode)
            is LoginState.WaitingConfirm ->
                current.copy(failures = failures, lastError = message, lastErrorCode = errorCode)
            else -> current
        }
        val key = when (current) {
            is LoginState.WaitingScan -> current.key
            is LoginState.WaitingConfirm -> current.key
            else -> return emptyList()
        }
        return listOf(LoginEffect.Poll(generation, key, backoffMs(failures)))
    }

    /**
     * 时钟推进：仅待扫状态在满 30s 时换码；待确认停换，其余状态无动作。
     * 界面层每秒调用一次即可。
     */
    fun tick(nowMs: Long): List<LoginEffect> {
        val current = state
        if (current is LoginState.WaitingScan && nowMs - current.issuedAtMs >= QR_REFRESH_AFTER_MS) {
            val gen = current.generation + 1
            state = LoginState.LoadingKey(gen)
            return listOf(LoginEffect.FetchKey(gen))
        }
        return emptyList()
    }

    companion object {
        const val POLL_INTERVAL_MS = 2_000L
        const val QR_REFRESH_AFTER_MS = 30_000L
        const val MAX_CONSECUTIVE_FAILURES = 5

        /** 第 [failures] 次连续失败后的退避：4s→8s→16s→30s（封顶）。 */
        fun backoffMs(failures: Int): Long = when {
            failures <= 1 -> 4_000L
            failures == 2 -> 8_000L
            failures == 3 -> 16_000L
            else -> 30_000L
        }
    }
}
