package com.suiting.car.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.rememberDynamicColorScheme
import com.suiting.car.ui.Contract

/**
 * 随听主题。规格出处：music-md3ex-car-design-v14.html 规格节 05/06 + docs/contract.json。
 * 默认种子 #0F6FD8，material-kolor-material3 6.1.0 算法生成全角色，
 * Fidelity 保真 + SPEC_2021（保真官方仅支持 SPEC_2021），禁止手填色值。
 * 批4 设置可换种子色/配色风格/色彩规范：Fidelity 与 Content 仅支持
 * SPEC_2021（官方过滤，选这两风格时规范强制 2021）；动态取色开启走
 * dynamicDark/LightColorScheme（规格09 落地映射，Android 12+，
 * 低版本回退种子生成），角色映射不变。
 * 形状阶梯只用官方值 4/8/12/16/20/28（contract.json shapeLadderDp）。
 * 字阶用官方 Typography 默认档位（headlineLarge 32/40、headlineSmall 24/32、
 * titleLarge 22/28、titleMedium 16/24、bodyMedium 14/20、labelLarge 14/20、
 * labelMedium 12/16），禁止档位外字号。
 */
/** 配色风格选项（material-kolor PaletteStyle 官方枚举，设置菜单用）。 */
val PALETTE_STYLE_OPTIONS: List<Pair<String, String>> = listOf(
    "Fidelity" to "保真 Fidelity",
    "Content" to "内容 Content",
    "TonalSpot" to "色调点 TonalSpot",
    "Neutral" to "中性 Neutral",
    "Vibrant" to "鲜艳 Vibrant",
    "Expressive" to "表现 Expressive",
    "Rainbow" to "彩虹 Rainbow",
    "FruitSalad" to "水果沙拉 FruitSalad",
    "Monochrome" to "单色 Monochrome",
)

/** 仅支持 SPEC_2021 的风格（官方过滤口径）。 */
fun styleSupportsSpec2025(styleName: String): Boolean =
    styleName != "Fidelity" && styleName != "Content"

@Composable
fun SuiTingTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    seedColorArgb: Long = 0xFF0F6FD8L,
    paletteStyleName: String = "Fidelity",
    colorSpecName: String = "SPEC_2021",
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val style = when (paletteStyleName) {
        "Content" -> PaletteStyle.Content
        "TonalSpot" -> PaletteStyle.TonalSpot
        "Neutral" -> PaletteStyle.Neutral
        "Vibrant" -> PaletteStyle.Vibrant
        "Expressive" -> PaletteStyle.Expressive
        "Rainbow" -> PaletteStyle.Rainbow
        "FruitSalad" -> PaletteStyle.FruitSalad
        "Monochrome" -> PaletteStyle.Monochrome
        else -> PaletteStyle.Fidelity
    }
    val spec = if (
        colorSpecName == "SPEC_2025" && styleSupportsSpec2025(paletteStyleName)
    ) {
        ColorSpec.SpecVersion.SPEC_2025
    } else {
        ColorSpec.SpecVersion.SPEC_2021
    }
    val seedScheme = rememberDynamicColorScheme(
        seedColor = Color(seedColorArgb),
        isDark = isDark,
        style = style,
        specVersion = spec,
    )
    val colorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        seedScheme
    }
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(Contract.SHAPE_EXTRA_SMALL_DP.dp),
        small = RoundedCornerShape(Contract.SHAPE_SMALL_DP.dp),
        medium = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
        large = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
        largeIncreased = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        extraLarge = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
    )
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = shapes,
        typography = Typography(),
        content = content,
    )
}

/**
 * 动效令牌（v14 动效节 MotionScheme 双轨数值，S-17）：
 * spatial 管位置/尺寸（可过冲），effects 管颜色/透明（不过冲）。
 * 锁定 material3 的 MaterialExpressiveTheme/MotionScheme 签名未经本地
 * 编译核实，不猜 API（硬规矩）；此处以官方数值同值弹簧令牌落地，
 * 全站动画统一取用，待锁定版 API 核实后平移为 MotionScheme.expressive()。
 */
object SuiTingMotion {
    /** spatial fast：导航指示器/按钮按压，stiffness 1400/damping 0.9。 */
    val spatialFast: SpringSpec<Float> = spring(stiffness = 1400f, dampingRatio = 0.9f)
    /** spatial default：页面切换/封面切歌/抽屉，stiffness 700/damping 0.9。 */
    val spatialDefault: SpringSpec<Float> = spring(stiffness = 700f, dampingRatio = 0.9f)
    /** spatial slow：歌词行推进，stiffness 300/damping 0.9。 */
    val spatialSlow: SpringSpec<Float> = spring(stiffness = 300f, dampingRatio = 0.9f)
    /** effects default：颜色/透明度，stiffness 1600/damping 1.0 无过冲。 */
    val effectsDefault: SpringSpec<Float> = spring(stiffness = 1600f, dampingRatio = 1.0f)
}
