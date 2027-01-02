// 手机版自查修复批A 单测：底部 inset 统一策略纯函数
// （H3 二级页底距 / 中3 Snackbar 底距 / 中13 IME 差额 / 中14 底栏档）。
package com.suiting.car.ui.phone

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneInsetsTest {

    // H3：二级页迷你条底距 max(8, 导航 inset)，三键档不落导航区
    @Test
    fun secondaryMiniSpacerAvoidsNavigationBar() {
        assertEquals(
            8f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = false,
                miniVisible = true,
                navigationBarInsetDp = 0f,
            ),
            0.001f,
        )
        assertEquals(
            48f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = false,
                miniVisible = true,
                navigationBarInsetDp = 48f,
            ),
            0.001f,
        )
    }

    // H3 无当前曲：二级页内容底距=导航 inset（多选浮动卡随之上移）
    @Test
    fun secondaryNoMiniSpacerIsNavigationInset() {
        assertEquals(
            48f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = false,
                miniVisible = false,
                navigationBarInsetDp = 48f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = false,
                miniVisible = false,
                navigationBarInsetDp = 0f,
            ),
            0.001f,
        )
    }

    // 一级页：迷你条与底栏间隙 8（底栏自带 inset），无迷你条无 spacer
    @Test
    fun primarySpacerIsMiniGapOnly() {
        assertEquals(
            8f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = true,
                miniVisible = true,
                navigationBarInsetDp = 48f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            phoneChromeBottomSpacerDp(
                bottomBarVisible = true,
                miniVisible = false,
                navigationBarInsetDp = 48f,
            ),
            0.001f,
        )
    }

    // 中14：底栏档 chrome=80+inset（inset 在 80 之外不挤压）
    @Test
    fun chromeBelowContentStacks() {
        // 一级页无迷你条手势档
        assertEquals(80f, phoneChromeBelowContentDp(true, false, 0f), 0.001f)
        // 一级页+迷你条三键档：80+48+8+64
        assertEquals(
            200f,
            phoneChromeBelowContentDp(true, true, 48f),
            0.001f,
        )
        // 二级页+迷你条三键档：48+64
        assertEquals(
            112f,
            phoneChromeBelowContentDp(false, true, 48f),
            0.001f,
        )
        // 二级页无迷你条：仅导航 inset
        assertEquals(
            48f,
            phoneChromeBelowContentDp(false, false, 48f),
            0.001f,
        )
    }

    // 中3：Snackbar 定稿 bottom:96 下限，一级页无迷你条手势档恰 96
    @Test
    fun snackbarBottomDesignFloor() {
        assertEquals(
            96f,
            phoneSnackbarBottomDp(true, false, 0f, 0f),
            0.001f,
        )
        // 登录/播放页无 chrome：下限 96
        assertEquals(
            96f,
            phoneSnackbarBottomDp(false, false, 0f, 0f),
            0.001f,
        )
        // 二级页+迷你条手势档：64+8+16=88 < 96 取下限
        assertEquals(
            96f,
            phoneSnackbarBottomDp(false, true, 0f, 0f),
            0.001f,
        )
    }

    // 中3：chrome 更高时抬到栈上方 16，不压底栏/迷你条
    @Test
    fun snackbarBottomAboveChromeStack() {
        // 一级页+迷你条手势档：80+8+64+16
        assertEquals(
            168f,
            phoneSnackbarBottomDp(true, true, 0f, 0f),
            0.001f,
        )
        // 一级页+迷你条三键档：80+48+8+64+16
        assertEquals(
            216f,
            phoneSnackbarBottomDp(true, true, 48f, 0f),
            0.001f,
        )
        // 二级页+迷你条三键档：48+64+16
        assertEquals(
            128f,
            phoneSnackbarBottomDp(false, true, 48f, 0f),
            0.001f,
        )
    }

    // 中3+中13：键盘打开时抬到键盘上方 16
    @Test
    fun snackbarBottomAboveIme() {
        assertEquals(
            316f,
            phoneSnackbarBottomDp(true, false, 0f, 300f),
            0.001f,
        )
    }

    // 中13：内容区只补键盘差额，扣下方 chrome 栈高
    @Test
    fun contentImePaddingIsDifferenceOnly() {
        // 键盘未开
        assertEquals(
            0f,
            phoneContentImePaddingDp(true, true, 0f, 0f),
            0.001f,
        )
        // 一级页+迷你条手势档键盘 300：300-(80+8+64)
        assertEquals(
            148f,
            phoneContentImePaddingDp(true, true, 0f, 300f),
            0.001f,
        )
        // 二级页筛选键盘 300 三键档无迷你条：300-48
        assertEquals(
            252f,
            phoneContentImePaddingDp(false, false, 48f, 300f),
            0.001f,
        )
        // 键盘矮于 chrome 栈：不补（不负数）
        assertEquals(
            0f,
            phoneContentImePaddingDp(true, true, 48f, 120f),
            0.001f,
        )
    }

    // 中13 登录页：底距取导航 inset/IME 较大者
    @Test
    fun fullScreenClearanceTakesLarger() {
        assertEquals(48f, phoneFullScreenBottomClearanceDp(48f, 0f), 0.001f)
        assertEquals(300f, phoneFullScreenBottomClearanceDp(48f, 300f), 0.001f)
        assertEquals(0f, phoneFullScreenBottomClearanceDp(0f, 0f), 0.001f)
    }
}
