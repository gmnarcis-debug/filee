package com.filee.pro.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class FiloSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp
)

@Immutable
data class FiloRadius(
    val sm: Dp = 10.dp,
    val md: Dp = 14.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 26.dp,
    val pill: Dp = 999.dp
)

@Immutable
data class FiloElevation(
    val flat: Dp = 0.dp,
    val subtle: Dp = 1.dp,
    val card: Dp = 2.dp,
    val floating: Dp = 6.dp
)

@Immutable
data class FiloSemanticColors(
    val isDark: Boolean,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val heroGradientStart: Color,
    val heroGradientMiddle: Color,
    val heroGradientEnd: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color
)

val FiloLightSemanticColors = FiloSemanticColors(
    isDark = false,
    success = Color(0xFF15803D),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFDCFCE7),
    onSuccessContainer = Color(0xFF14532D),
    warning = Color(0xFFB45309),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
    info = Color(0xFF0369A1),
    onInfo = Color(0xFFFFFFFF),
    infoContainer = Color(0xFFE0F2FE),
    onInfoContainer = Color(0xFF0C4A6E),
    heroGradientStart = Color(0xFF312E81),
    heroGradientMiddle = Color(0xFF4338CA),
    heroGradientEnd = Color(0xFF6D28D9),
    onHero = Color(0xFFFFFFFF),
    onHeroMuted = Color(0xFFE0E7FF),
    glassSurface = Color(0xCCFFFFFF),
    glassBorder = Color(0x66FFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFF0F3FA)
)

val FiloDarkSemanticColors = FiloSemanticColors(
    isDark = true,
    success = Color(0xFF4ADE80),
    onSuccess = Color(0xFF052E16),
    successContainer = Color(0xFF0F2E1E),
    onSuccessContainer = Color(0xFFBBF7D0),
    warning = Color(0xFFFBBF24),
    onWarning = Color(0xFF451A03),
    warningContainer = Color(0xFF2E210A),
    onWarningContainer = Color(0xFFFDE68A),
    info = Color(0xFF38BDF8),
    onInfo = Color(0xFF082F49),
    infoContainer = Color(0xFF0F263A),
    onInfoContainer = Color(0xFFBAE6FD),
    heroGradientStart = Color(0xFF1E1B4B),
    heroGradientMiddle = Color(0xFF312E81),
    heroGradientEnd = Color(0xFF4C1D95),
    onHero = Color(0xFFF8FAFC),
    onHeroMuted = Color(0xFFC7D2FE),
    glassSurface = Color(0xB3161E31),
    glassBorder = Color(0x33FFFFFF),
    surfaceElevated = Color(0xFF161E31),
    surfaceSubtle = Color(0xFF1B2438)
)

val LocalFiloColors = staticCompositionLocalOf { FiloLightSemanticColors }
val LocalFiloSpacing = staticCompositionLocalOf { FiloSpacing() }
val LocalFiloRadius = staticCompositionLocalOf { FiloRadius() }
val LocalFiloElevation = staticCompositionLocalOf { FiloElevation() }

object FiloThemeTokens {
    val colors: FiloSemanticColors
        @Composable get() = LocalFiloColors.current

    val spacing: FiloSpacing
        @Composable get() = LocalFiloSpacing.current

    val radius: FiloRadius
        @Composable get() = LocalFiloRadius.current

    val elevation: FiloElevation
        @Composable get() = LocalFiloElevation.current
}
