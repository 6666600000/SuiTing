package com.suiting.car.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * 形状阶梯只用官方值 4/8/12/16/20/28/32/48 + full（contract.json shapeLadderDp，自查 C 段补 32/48）。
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

/**
 * 减少动效判定（批4包D L7，纯函数单测覆盖）：系统
 * animatorDurationScale（Settings.Global.ANIMATOR_DURATION_SCALE）
 * 为 0 即用户在开发者选项/无障碍关动画——切 MotionScheme.standard
 * （spatial 档更稳、少过冲）并停自动轮换（LocalReducedMotion
 * 下发，轮播读它）。非 0（含 0.5/1/1.5）恒 expressive 不降级，
 * 不自创中间档。
 */
fun reducedMotionEnabled(animatorDurationScale: Float): Boolean =
    animatorDurationScale == 0f

/** 减少动效下发：轮播自动轮换等持续动画读它停转。 */
val LocalReducedMotion = compositionLocalOf { false }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SuiTingTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    seedColorArgb: Long = 0xFF0F6FD8L,
    paletteStyleName: String = "Fidelity",
    colorSpecName: String = "SPEC_2021",
    dynamicColor: Boolean = false,
    // N19 对比度三档 0 标准 / 1 中 / 2 高
    contrastLevel: Int = 0,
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
    // N19：material-kolor 6.1.0 rememberDynamicColorScheme
    // contrastLevel Double（-1..1，官方标准步进
    // Contrast.Medium/High = 0.5/1.0，库文档核实）；
    // 动态取色官方 API 无对比度参数，该模式下不生效
    // （设置行副标题明示，不自创近似）。
    val seedScheme = rememberDynamicColorScheme(
        seedColor = Color(seedColorArgb),
        isDark = isDark,
        style = style,
        contrastLevel = when (contrastLevel) {
            1 -> 0.5
            2 -> 1.0
            else -> 0.0
        },
        specVersion = spec,
    )
    val targetScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        seedScheme
    }
    // L7：读系统 animatorDurationScale 并监听变更（ContentObserver），
    // =0 切 standard + LocalReducedMotion=true 停自动轮换；
    // MotionScheme.standard()/expressive() 为 material3 官方
    // 双档（1.4+ 稳定、锁定 1.5.0），不自研降级弹簧数值。
    var animatorDurationScale by remember(context) {
        mutableFloatStateOf(
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ),
        )
    }
    DisposableEffect(context) {
        val observer = object : ContentObserver(
            Handler(Looper.getMainLooper()),
        ) {
            override fun onChange(selfChange: Boolean) {
                animatorDurationScale = Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.Global.getUriFor(
                Settings.Global.ANIMATOR_DURATION_SCALE,
            ),
            false,
            observer,
        )
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }
    val reducedMotion = reducedMotionEnabled(animatorDurationScale)
    val motionScheme = remember(reducedMotion) {
        if (reducedMotion) {
            MotionScheme.standard()
        } else {
            MotionScheme.expressive()
        }
    }
    // A9：主题全角色颜色过渡——逐角色 animateColorAsState
    // defaultEffects（effects 轨不过冲），深浅/种子/风格切换
    // 不硬切。性能口径：约 48 个 Animatable 常驻、仅目标色变化
    // 时起动画，过渡期整树本就因颜色变化逐帧重组，无额外
    // 布局/绘制层；静止期零帧成本。copy 未列角色（若锁定版
    // 新增）取目标值直达，不编译失败但不动画，升级须补列。
    val colorScheme = animateColorScheme(targetScheme, motionScheme)
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(Contract.SHAPE_EXTRA_SMALL_DP.dp),
        small = RoundedCornerShape(Contract.SHAPE_SMALL_DP.dp),
        medium = RoundedCornerShape(Contract.SHAPE_MEDIUM_DP.dp),
        large = RoundedCornerShape(Contract.SHAPE_LARGE_DP.dp),
        largeIncreased = RoundedCornerShape(Contract.SHAPE_LARGE_INCREASED_DP.dp),
        extraLarge = RoundedCornerShape(Contract.SHAPE_EXTRA_LARGE_DP.dp),
        extraLargeIncreased = RoundedCornerShape(
            Contract.SHAPE_EXTRA_LARGE_INCREASED_DP.dp,
        ),
        extraExtraLarge = RoundedCornerShape(
            Contract.SHAPE_EXTRA_EXTRA_LARGE_DP.dp,
        ),
    )
    // 动效纠轨（自查 B 段）：官方 MaterialExpressiveTheme +
    // MotionScheme.expressive() 六档（spatial 800/0.6、380/0.8、
    // 200/0.8；effects 3800/1600/800@1.0，数值登记
    // docs/contract.json motion，check_contract 校验）。
    // 签名出处：锁定 composeBom 2026.11.01 / material3 1.5.0，
    // 与 OneBoxNeo Md3PureTheme 同 BOM 已编译用法一致。
    // 全站取用分轨：位置/尺寸 spatial，alpha/颜色 effects，
    // 经 MaterialTheme.motionScheme 取官方规格，不自研数值令牌。
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = motionScheme,
        shapes = shapes,
        typography = Typography(),
    ) {
        CompositionLocalProvider(
            LocalReducedMotion provides reducedMotion,
            content = content,
        )
    }
}

/** 全角色颜色动画（A9）：每角色独立 animateColorAsState。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun animateColorScheme(
    target: ColorScheme,
    motion: MotionScheme,
): ColorScheme {
    val spec = motion.defaultEffectsSpec<androidx.compose.ui.graphics.Color>()
    val primary by animateColorAsState(target.primary, spec, label = "csPrimary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "csOnPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "csPrimaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "csOnPrimaryContainer")
    val inversePrimary by animateColorAsState(target.inversePrimary, spec, label = "csInversePrimary")
    val secondary by animateColorAsState(target.secondary, spec, label = "csSecondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "csOnSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "csSecondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "csOnSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "csTertiary")
    val onTertiary by animateColorAsState(target.onTertiary, spec, label = "csOnTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "csTertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "csOnTertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "csBackground")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "csOnBackground")
    val surface by animateColorAsState(target.surface, spec, label = "csSurface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "csOnSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "csSurfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "csOnSurfaceVariant")
    val surfaceTint by animateColorAsState(target.surfaceTint, spec, label = "csSurfaceTint")
    val inverseSurface by animateColorAsState(target.inverseSurface, spec, label = "csInverseSurface")
    val inverseOnSurface by animateColorAsState(target.inverseOnSurface, spec, label = "csInverseOnSurface")
    val error by animateColorAsState(target.error, spec, label = "csError")
    val onError by animateColorAsState(target.onError, spec, label = "csOnError")
    val errorContainer by animateColorAsState(target.errorContainer, spec, label = "csErrorContainer")
    val onErrorContainer by animateColorAsState(target.onErrorContainer, spec, label = "csOnErrorContainer")
    val outline by animateColorAsState(target.outline, spec, label = "csOutline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "csOutlineVariant")
    val scrim by animateColorAsState(target.scrim, spec, label = "csScrim")
    val surfaceBright by animateColorAsState(target.surfaceBright, spec, label = "csSurfaceBright")
    val surfaceDim by animateColorAsState(target.surfaceDim, spec, label = "csSurfaceDim")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "csSurfaceContainer")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "csSurfaceContainerHigh")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "csSurfaceContainerHighest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "csSurfaceContainerLow")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "csSurfaceContainerLowest")
    val primaryFixed by animateColorAsState(target.primaryFixed, spec, label = "csPrimaryFixed")
    val primaryFixedDim by animateColorAsState(target.primaryFixedDim, spec, label = "csPrimaryFixedDim")
    val onPrimaryFixed by animateColorAsState(target.onPrimaryFixed, spec, label = "csOnPrimaryFixed")
    val onPrimaryFixedVariant by animateColorAsState(target.onPrimaryFixedVariant, spec, label = "csOnPrimaryFixedVariant")
    val secondaryFixed by animateColorAsState(target.secondaryFixed, spec, label = "csSecondaryFixed")
    val secondaryFixedDim by animateColorAsState(target.secondaryFixedDim, spec, label = "csSecondaryFixedDim")
    val onSecondaryFixed by animateColorAsState(target.onSecondaryFixed, spec, label = "csOnSecondaryFixed")
    val onSecondaryFixedVariant by animateColorAsState(target.onSecondaryFixedVariant, spec, label = "csOnSecondaryFixedVariant")
    val tertiaryFixed by animateColorAsState(target.tertiaryFixed, spec, label = "csTertiaryFixed")
    val tertiaryFixedDim by animateColorAsState(target.tertiaryFixedDim, spec, label = "csTertiaryFixedDim")
    val onTertiaryFixed by animateColorAsState(target.onTertiaryFixed, spec, label = "csOnTertiaryFixed")
    val onTertiaryFixedVariant by animateColorAsState(target.onTertiaryFixedVariant, spec, label = "csOnTertiaryFixedVariant")
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        inversePrimary = inversePrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = surfaceTint,
        inverseSurface = inverseSurface,
        inverseOnSurface = inverseOnSurface,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        outline = outline,
        outlineVariant = outlineVariant,
        scrim = scrim,
        surfaceBright = surfaceBright,
        surfaceDim = surfaceDim,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainerLowest = surfaceContainerLowest,
        primaryFixed = primaryFixed,
        primaryFixedDim = primaryFixedDim,
        onPrimaryFixed = onPrimaryFixed,
        onPrimaryFixedVariant = onPrimaryFixedVariant,
        secondaryFixed = secondaryFixed,
        secondaryFixedDim = secondaryFixedDim,
        onSecondaryFixed = onSecondaryFixed,
        onSecondaryFixedVariant = onSecondaryFixedVariant,
        tertiaryFixed = tertiaryFixed,
        tertiaryFixedDim = tertiaryFixedDim,
        onTertiaryFixed = onTertiaryFixed,
        onTertiaryFixedVariant = onTertiaryFixedVariant,
    )
}
