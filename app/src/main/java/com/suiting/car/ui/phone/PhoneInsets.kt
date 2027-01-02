package com.suiting.car.ui.phone

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import com.suiting.car.ui.Contract

/**
 * 手机版底部 inset 统一策略（自查修复批A：H3+中3/13/14+低5）。
 * 一级页/二级页/迷你条/多选栏/Snackbar/IME 全部同口径，不各修各的：
 *
 * - 底部 chrome 栈（自屏底向上）：系统导航 inset → 底栏 80
 *   （仅一级页，inset 在 80 之外不挤压，见 PhoneShell）→ 间隙 8
 *   → 迷你条 64（有当前曲时）。二级页无底栏，迷你条底距
 *   max(8, 导航 inset)，无迷你条时内容底距 = 导航 inset
 *   （多选浮动卡自带底边距 8，叠加后不落导航区）。
 * - Snackbar 底距 = max(定稿 96, chrome 栈高 + 16, IME 高 + 16)：
 *   一级页无迷你条、手势导航时恰为定稿 bottom:96，其余档位
 *   抬到栏/键盘上方不压栏。
 * - IME：内容区只补「键盘高 − 内容下方 chrome 栈高」的差额，
 *   输入框（登录/筛选/搜索/设置搜索）不被键盘盖，也不重复
 *   扣已在内容下方的底栏/迷你条高度；键盘盖住底栏/迷你条
 *   本身为系统常态，不把 chrome 顶到键盘上方。
 * - 登录页无 chrome：底距 = max(导航 inset, IME 高)。
 *
 * inset 数值读法同车机 Shell.kt 先例（WindowInsets.ime /
 * safeDrawing getBottom(density)）；纯函数单测覆盖各档位。
 * 迷你条形态（圆角/形状）本批不动，只修避让。
 */

/** 底部 inset 快照（dp）：系统导航栏 + 输入法。 */
internal data class PhoneBottomInsets(
    val navigationBarDp: Float,
    val imeDp: Float,
)

/** 读当前底部 inset（edge-to-edge 下真实上报，首帧可能为 0 后更新）。 */
@Composable
internal fun rememberPhoneBottomInsets(): PhoneBottomInsets {
    val density = LocalDensity.current
    return PhoneBottomInsets(
        navigationBarDp = with(density) {
            WindowInsets.navigationBars.getBottom(density).toDp().value
        },
        imeDp = with(density) {
            WindowInsets.ime.getBottom(density).toDp().value
        },
    )
}

/**
 * chrome 栈中内容区下方的总高（dp）：底栏档 = 80 + 导航 inset
 * （+ 迷你条 64 + 间隙 8）；二级页档 = 底距 spacer
 * （+ 迷你条 64）。Snackbar/IME 差额共用此一处口径。
 */
internal fun phoneChromeBelowContentDp(
    bottomBarVisible: Boolean,
    miniVisible: Boolean,
    navigationBarInsetDp: Float,
): Float {
    val base = if (bottomBarVisible) {
        Contract.PHONE_NAV_BAR_HEIGHT_DP + navigationBarInsetDp
    } else {
        phoneChromeBottomSpacerDp(
            bottomBarVisible = false,
            miniVisible = miniVisible,
            navigationBarInsetDp = navigationBarInsetDp,
        )
    }
    val mini = if (miniVisible) {
        Contract.PHONE_MINI_HEIGHT_DP +
            if (bottomBarVisible) Contract.PHONE_MINI_GAP_DP else 0
    } else {
        0
    }
    return base + mini
}

/**
 * 迷你条/内容下方的底距 spacer（dp）：一级页迷你条与底栏间隙 8
 * （底栏自带 inset 避让）；二级页迷你条底距 max(8, 导航 inset)
 * 不落系统导航区（H3），无迷你条时为导航 inset 本身
 * （多选浮动卡/游客登录钮等贴底件随之上移）；一级页无迷你条为 0。
 */
internal fun phoneChromeBottomSpacerDp(
    bottomBarVisible: Boolean,
    miniVisible: Boolean,
    navigationBarInsetDp: Float,
): Float = when {
    bottomBarVisible ->
        if (miniVisible) Contract.PHONE_MINI_GAP_DP.toFloat() else 0f
    miniVisible -> maxOf(
        Contract.PHONE_MINI_GAP_DP.toFloat(),
        navigationBarInsetDp,
    )
    else -> navigationBarInsetDp
}

/**
 * Snackbar 底距（dp，中3）：定稿 bottom:96 为下限，chrome 栈或
 * 键盘更高时抬到其上方 16（页面边距同档），不压底栏/迷你条/键盘。
 * 登录/播放页无 chrome 时传双 false，下限 96 生效。
 */
internal fun phoneSnackbarBottomDp(
    bottomBarVisible: Boolean,
    miniVisible: Boolean,
    navigationBarInsetDp: Float,
    imeInsetDp: Float,
): Float = maxOf(
    Contract.PHONE_SNACKBAR_MIN_BOTTOM_DP.toFloat(),
    phoneChromeBelowContentDp(
        bottomBarVisible,
        miniVisible,
        navigationBarInsetDp,
    ) + Contract.PHONE_PAGE_MARGIN_DP,
    imeInsetDp + Contract.PHONE_PAGE_MARGIN_DP,
)

/**
 * 内容区 IME 补高（dp，中13）：键盘高扣掉内容下方已有 chrome
 * 栈高，差额为正才补；键盘未开/未盖到内容区时 0。
 */
internal fun phoneContentImePaddingDp(
    bottomBarVisible: Boolean,
    miniVisible: Boolean,
    navigationBarInsetDp: Float,
    imeInsetDp: Float,
): Float = (
    imeInsetDp - phoneChromeBelowContentDp(
        bottomBarVisible,
        miniVisible,
        navigationBarInsetDp,
    )
    ).coerceAtLeast(0f)

/**
 * 无 chrome 全屏页（登录）底距（dp）：导航 inset 与 IME 取大，
 * 低位输入/按钮不落导航区、不被键盘盖（中13）。
 */
internal fun phoneFullScreenBottomClearanceDp(
    navigationBarInsetDp: Float,
    imeInsetDp: Float,
): Float = maxOf(navigationBarInsetDp, imeInsetDp)
