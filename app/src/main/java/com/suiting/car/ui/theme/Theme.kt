package com.suiting.car.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.material3.rememberDynamicColorScheme
import com.suiting.car.ui.Contract

/**
 * 随听主题。规格出处：music-md3ex-car-design-v14.html 规格节 05/06 + docs/contract.json。
 * 种子 #0F6FD8，material-kolor-material3 6.1.0 算法生成全角色，
 * Fidelity 保真 + SPEC_2021（保真官方仅支持 SPEC_2021），禁止手填色值。
 * 形状阶梯只用官方值 4/8/12/16/20/28（contract.json shapeLadderDp）。
 * 字阶用官方 Typography 默认档位（headlineLarge 32/40、headlineSmall 24/32、
 * titleLarge 22/28、titleMedium 16/24、bodyMedium 14/20、labelLarge 14/20、
 * labelMedium 12/16），禁止档位外字号。
 */
@Composable
fun SuiTingTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = rememberDynamicColorScheme(
        seedColor = Color(0xFF0F6FD8),
        isDark = isDark,
        style = PaletteStyle.Fidelity,
        specVersion = ColorSpec.SpecVersion.SPEC_2021,
    )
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
