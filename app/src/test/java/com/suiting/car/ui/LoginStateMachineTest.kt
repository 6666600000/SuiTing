package com.suiting.car.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模拟原版 QrCheckResult 状态码语义（user_vip.dart）：
 * 0 过期 / 1 待扫 / 2 待确认 / 4 成功；错误/竞态/退避一并覆盖。
 */
class LoginStateMachineTest {

    private fun machineWaitingScan(issuedAtMs: Long = 0L): Pair<LoginStateMachine, Int> {
        val machine = LoginStateMachine()
        val effects = machine.start()
        val fetch = effects.single() as LoginEffect.FetchKey
        val pollEffects = machine.onKeyLoaded(fetch.generation, QrKey("key-1", "data:image/png;base64,AA=="), issuedAtMs)
        val poll = pollEffects.single() as LoginEffect.Poll
        assertEquals(LoginStateMachine.POLL_INTERVAL_MS, poll.delayMs)
        assertEquals("key-1", poll.key)
        assertTrue(machine.state is LoginState.WaitingScan)
        return machine to fetch.generation
    }

    @Test
    fun `status 1 waiting scan keeps polling every 2s`() {
        val (machine, gen) = machineWaitingScan()
        val effects = machine.onPollResult(gen, QrPoll(status = 1), nowMs = 2_000)
        assertTrue(machine.state is LoginState.WaitingScan)
        assertEquals(2_000L, (effects.single() as LoginEffect.Poll).delayMs)
    }

    @Test
    fun `status 2 waiting confirm stops qr refresh`() {
        val (machine, gen) = machineWaitingScan(issuedAtMs = 0)
        machine.onPollResult(gen, QrPoll(status = 2), nowMs = 2_000)
        assertTrue(machine.state is LoginState.WaitingConfirm)
        // 已扫后即使超过 30s 也不换码
        assertTrue(machine.tick(nowMs = 60_000).isEmpty())
        assertTrue(machine.state is LoginState.WaitingConfirm)
        val effects = machine.onPollResult(gen, QrPoll(status = 2), nowMs = 62_000)
        assertEquals(2_000L, (effects.single() as LoginEffect.Poll).delayMs)
    }

    @Test
    fun `status 0 expired stops polling until refresh`() {
        val (machine, gen) = machineWaitingScan()
        val effects = machine.onPollResult(gen, QrPoll(status = 0), nowMs = 2_000)
        assertTrue(effects.isEmpty())
        assertTrue(machine.state is LoginState.Expired)
        val refreshEffects = machine.refresh()
        assertTrue(machine.state is LoginState.LoadingKey)
        assertTrue((refreshEffects.single() as LoginEffect.FetchKey).generation > gen)
    }

    @Test
    fun `status 4 with token succeeds and is terminal`() {
        val (machine, gen) = machineWaitingScan()
        machine.onPollResult(gen, QrPoll(status = 2), nowMs = 2_000)
        val effects = machine.onPollResult(
            gen,
            QrPoll(status = 4, token = "tok", userId = "42", nickname = "夜航"),
            nowMs = 4_000,
        )
        val state = machine.state as LoginState.Success
        assertEquals("tok", state.token)
        assertEquals("夜航", state.nickname)
        assertEquals("tok", (effects.single() as LoginEffect.Succeeded).poll.token)
        // 终态后旧轮询不再改变状态
        assertTrue(machine.onPollResult(gen, QrPoll(status = 1), nowMs = 6_000).isEmpty())
        assertTrue(machine.state is LoginState.Success)
    }

    @Test
    fun `status 4 without token is failure with backoff`() {
        val (machine, gen) = machineWaitingScan()
        val effects = machine.onPollResult(gen, QrPoll(status = 4, token = ""), nowMs = 2_000)
        val state = machine.state as LoginState.WaitingScan
        assertEquals(1, state.failures)
        assertEquals(4_000L, (effects.single() as LoginEffect.Poll).delayMs)
    }

    @Test
    fun `waiting scan refreshes qr after 30s`() {
        val (machine, gen) = machineWaitingScan(issuedAtMs = 10_000)
        assertTrue(machine.tick(nowMs = 39_999).isEmpty())
        val effects = machine.tick(nowMs = 40_000)
        val fetch = effects.single() as LoginEffect.FetchKey
        assertEquals(gen + 1, fetch.generation)
        assertTrue(machine.state is LoginState.LoadingKey)
    }

    @Test
    fun `poll failures backoff 4 8 16 30 then terminate at 5`() {
        val (machine, gen) = machineWaitingScan()
        val expectedDelays = listOf(4_000L, 8_000L, 16_000L, 30_000L)
        expectedDelays.forEachIndexed { index, delay ->
            val effects = machine.onPollFailed(gen, "网络错误", errorCode = 500L + index)
            assertEquals(delay, (effects.single() as LoginEffect.Poll).delayMs)
            val state = machine.state as LoginState.WaitingScan
            assertEquals(index + 1, state.failures)
            assertEquals(500L + index, state.lastErrorCode)
        }
        val effects = machine.onPollFailed(gen, "网络错误", errorCode = 999L)
        assertTrue(effects.isEmpty())
        val failed = machine.state as LoginState.Failed
        assertEquals(5, failed.failures)
        assertEquals(999L, failed.errorCode)
    }

    @Test
    fun `key fetch failures backoff then terminate at 5`() {
        val machine = LoginStateMachine()
        val gen = (machine.start().single() as LoginEffect.FetchKey).generation
        listOf(4_000L, 8_000L, 16_000L, 30_000L).forEach { delay ->
            val effects = machine.onKeyFailed(gen, "取码失败", errorCode = 123L)
            assertEquals(delay, (effects.single() as LoginEffect.FetchKey).delayMs)
        }
        assertTrue(machine.onKeyFailed(gen, "取码失败", errorCode = 123L).isEmpty())
        val failed = machine.state as LoginState.Failed
        assertEquals(123L, failed.errorCode)
    }

    @Test
    fun `business error code is exposed and counted as failure`() {
        val (machine, gen) = machineWaitingScan()
        val effects = machine.onPollResult(gen, QrPoll(status = 1, errorCode = 20001L), nowMs = 2_000)
        val state = machine.state as LoginState.WaitingScan
        assertEquals(1, state.failures)
        assertEquals(20001L, state.lastErrorCode)
        assertEquals(4_000L, (effects.single() as LoginEffect.Poll).delayMs)
    }

    @Test
    fun `unknown status is failure not crash`() {
        val (machine, gen) = machineWaitingScan()
        machine.onPollResult(gen, QrPoll(status = 3), nowMs = 2_000)
        val state = machine.state as LoginState.WaitingScan
        assertEquals(1, state.failures)
        assertTrue(state.lastError!!.contains("status=3"))
    }

    @Test
    fun `successful poll resets consecutive failures`() {
        val (machine, gen) = machineWaitingScan()
        machine.onPollFailed(gen, "网络错误", null)
        machine.onPollFailed(gen, "网络错误", null)
        assertEquals(2, (machine.state as LoginState.WaitingScan).failures)
        machine.onPollResult(gen, QrPoll(status = 1), nowMs = 10_000)
        assertEquals(0, (machine.state as LoginState.WaitingScan).failures)
        // 再次失败从 4s 退避重新开始
        val effects = machine.onPollFailed(gen, "网络错误", null)
        assertEquals(4_000L, (effects.single() as LoginEffect.Poll).delayMs)
    }

    @Test
    fun `stale generation callbacks are ignored after refresh`() {
        val (machine, gen) = machineWaitingScan()
        machine.refresh()
        val loading = machine.state as LoginState.LoadingKey
        assertTrue(loading.generation > gen)
        // 旧码的轮询成功回调不能覆盖新一轮
        assertTrue(
            machine.onPollResult(gen, QrPoll(status = 4, token = "old"), nowMs = 2_000).isEmpty(),
        )
        assertTrue(machine.state is LoginState.LoadingKey)
        // 旧 generation 的取码回调同样忽略
        assertTrue(machine.onKeyLoaded(gen, QrKey("old-key", ""), nowMs = 2_000).isEmpty())
        assertTrue(machine.state is LoginState.LoadingKey)
        // 新 generation 正常推进
        machine.onKeyLoaded(loading.generation, QrKey("new-key", "https://example.invalid/qr.png"), nowMs = 3_000)
        assertEquals("new-key", (machine.state as LoginState.WaitingScan).key)
    }

    @Test
    fun `cancel invalidates in-flight callbacks`() {
        val (machine, gen) = machineWaitingScan()
        machine.cancel()
        assertTrue(machine.state is LoginState.Idle)
        assertTrue(machine.onPollResult(gen, QrPoll(status = 4, token = "tok"), nowMs = 2_000).isEmpty())
        assertTrue(machine.state is LoginState.Idle)
    }

    @Test
    fun `confirm back to waiting scan restarts refresh timer`() {
        val (machine, gen) = machineWaitingScan(issuedAtMs = 0)
        machine.onPollResult(gen, QrPoll(status = 2), nowMs = 20_000)
        machine.onPollResult(gen, QrPoll(status = 1), nowMs = 25_000)
        assertTrue(machine.state is LoginState.WaitingScan)
        assertTrue(machine.tick(nowMs = 54_999).isEmpty())
        assertTrue(machine.tick(nowMs = 55_000).isNotEmpty())
    }

    @Test
    fun `empty qr key counts as fetch failure`() {
        val machine = LoginStateMachine()
        val gen = (machine.start().single() as LoginEffect.FetchKey).generation
        val effects = machine.onKeyLoaded(gen, QrKey("", ""), nowMs = 0)
        assertEquals(4_000L, (effects.single() as LoginEffect.FetchKey).delayMs)
        assertEquals(1, (machine.state as LoginState.LoadingKey).failures)
    }
}
