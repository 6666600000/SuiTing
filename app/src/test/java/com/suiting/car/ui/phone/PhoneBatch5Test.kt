// 手机版批5 单测：继续播放三分支（自查 D3 收口）、弹窗文案、
// 短信校验、扫码四态映射、账号未就绪兜底文案。
package com.suiting.car.ui.phone

import com.suiting.car.ui.LoginState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneBatch5Test {

    @Test
    fun startupDecisionThreeBranches() {
        // 无队列：不弹（开关开/关都一样）
        assertEquals(
            PhoneStartupDecision.None,
            phoneStartupDecision(
                hasQueue = false,
                autoPlayOnStartup = true,
            ),
        )
        assertEquals(
            PhoneStartupDecision.None,
            phoneStartupDecision(
                hasQueue = false,
                autoPlayOnStartup = false,
            ),
        )
        // 有队列 + 自动播放开：直接续播不弹窗
        assertEquals(
            PhoneStartupDecision.AutoPlay,
            phoneStartupDecision(
                hasQueue = true,
                autoPlayOnStartup = true,
            ),
        )
        // 有队列 + 自动播放关：居中弹窗确认
        assertEquals(
            PhoneStartupDecision.AskConfirm,
            phoneStartupDecision(
                hasQueue = true,
                autoPlayOnStartup = false,
            ),
        )
    }

    @Test
    fun continuePlayTextMatchesDesign30() {
        assertEquals(
            "上次听到「夜航星 · 林晚舟」，要从 1:42 继续吗？",
            phoneContinuePlayText("夜航星", "林晚舟", 102_000L),
        )
        // 无歌手只显歌名；位置 0 显 0:00；负数钳制
        assertEquals(
            "上次听到「夜航星」，要从 0:00 继续吗？",
            phoneContinuePlayText("夜航星", "", 0L),
        )
        assertEquals("0:00", phoneFormatPosition(-5_000L))
        assertEquals("12:05", phoneFormatPosition(725_000L))
    }

    @Test
    fun smsValidation() {
        assertTrue(phoneSmsMobileValid("13800000000"))
        assertFalse(phoneSmsMobileValid("1380000000"))
        assertFalse(phoneSmsMobileValid("138000000000"))
        assertFalse(phoneSmsMobileValid("23800000000"))
        assertFalse(phoneSmsMobileValid("1380000000a"))
        assertFalse(phoneSmsMobileValid(""))
        assertTrue(phoneSmsCodeValid("123456"))
        assertFalse(phoneSmsCodeValid(""))
        assertFalse(phoneSmsCodeValid("12345a"))
    }

    @Test
    fun qrPhaseFourStates() {
        assertEquals(
            PhoneQrPhase.Loading,
            phoneQrPhase(LoginState.Idle()),
        )
        assertEquals(
            PhoneQrPhase.Loading,
            phoneQrPhase(LoginState.LoadingKey(generation = 1)),
        )
        // 取码失败退避中 = 获取失败态（可点重试）
        assertEquals(
            PhoneQrPhase.Failed,
            phoneQrPhase(
                LoginState.LoadingKey(generation = 1, failures = 2),
            ),
        )
        assertEquals(
            PhoneQrPhase.WaitingScan,
            phoneQrPhase(
                LoginState.WaitingScan(
                    generation = 1,
                    key = "k",
                    imageUrl = "u",
                    issuedAtMs = 0L,
                ),
            ),
        )
        assertEquals(
            PhoneQrPhase.WaitingConfirm,
            phoneQrPhase(
                LoginState.WaitingConfirm(
                    generation = 1,
                    key = "k",
                    imageUrl = "u",
                ),
            ),
        )
        assertEquals(
            PhoneQrPhase.Expired,
            phoneQrPhase(LoginState.Expired(generation = 1)),
        )
        assertEquals(
            PhoneQrPhase.Failed,
            phoneQrPhase(
                LoginState.Failed(generation = 1, message = "x"),
            ),
        )
        assertEquals(
            PhoneQrPhase.Success,
            phoneQrPhase(
                LoginState.Success(
                    generation = 1,
                    token = "t",
                    userId = "1",
                    nickname = null,
                    avatar = null,
                ),
            ),
        )
    }

    @Test
    fun qrErrorTextExposesCode() {
        assertEquals(
            "错误码 34175 · 失败",
            phoneQrErrorText(
                LoginState.WaitingScan(
                    generation = 1,
                    key = "k",
                    imageUrl = "u",
                    issuedAtMs = 0L,
                    failures = 1,
                    lastError = "失败",
                    lastErrorCode = 34175L,
                ),
            ),
        )
        assertEquals(
            null,
            phoneQrErrorText(
                LoginState.WaitingScan(
                    generation = 1,
                    key = "k",
                    imageUrl = "u",
                    issuedAtMs = 0L,
                ),
            ),
        )
    }

    @Test
    fun accountUnavailableNotice() {
        assertEquals(
            "新建歌单暂不可用，账号未就绪",
            phoneAccountUnavailableNotice("新建歌单"),
        )
    }
}
