package com.filee.pro.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

val FileeLightColorScheme: ColorScheme = lightColorScheme(
    primary = FileePrimaryLight,
    onPrimary = FileeOnPrimaryLight,
    primaryContainer = FileePrimaryContainerLight,
    onPrimaryContainer = FileeOnPrimaryContainerLight,
    secondary = FileeSecondaryLight,
    onSecondary = FileeOnSecondaryLight,
    secondaryContainer = FileeSecondaryContainerLight,
    onSecondaryContainer = FileeOnSecondaryContainerLight,
    tertiary = FileeTertiaryLight,
    onTertiary = FileeOnTertiaryLight,
    tertiaryContainer = FileeTertiaryContainerLight,
    onTertiaryContainer = FileeOnTertiaryContainerLight,
    background = FileeBackgroundLight,
    onBackground = FileeOnBackgroundLight,
    surface = FileeSurfaceLight,
    onSurface = FileeOnSurfaceLight,
    surfaceVariant = FileeSurfaceVariantLight,
    onSurfaceVariant = FileeOnSurfaceVariantLight,
    outline = FileeOutlineLight,
    outlineVariant = FileeOutlineVariantLight,
    error = FileeErrorLight,
    onError = FileeOnErrorLight,
    errorContainer = FileeErrorContainerLight,
    onErrorContainer = FileeOnErrorContainerLight
)

val FileeDarkColorScheme: ColorScheme = darkColorScheme(
    primary = FileePrimaryDark,
    onPrimary = FileeOnPrimaryDark,
    primaryContainer = FileePrimaryContainerDark,
    onPrimaryContainer = FileeOnPrimaryContainerDark,
    secondary = FileeSecondaryDark,
    onSecondary = FileeOnSecondaryDark,
    secondaryContainer = FileeSecondaryContainerDark,
    onSecondaryContainer = FileeOnSecondaryContainerDark,
    tertiary = FileeTertiaryDark,
    onTertiary = FileeOnTertiaryDark,
    tertiaryContainer = FileeTertiaryContainerDark,
    onTertiaryContainer = FileeOnTertiaryContainerDark,
    background = FileeBackgroundDark,
    onBackground = FileeOnBackgroundDark,
    surface = FileeSurfaceDark,
    onSurface = FileeOnSurfaceDark,
    surfaceVariant = FileeSurfaceVariantDark,
    onSurfaceVariant = FileeOnSurfaceVariantDark,
    outline = FileeOutlineDark,
    outlineVariant = FileeOutlineVariantDark,
    error = FileeErrorDark,
    onError = FileeOnErrorDark,
    errorContainer = FileeErrorContainerDark,
    onErrorContainer = FileeOnErrorContainerDark
)

val FileeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

fun resolveDarkTheme(
    themePreference: ThemePreference,
    systemInDarkTheme: Boolean
): Boolean = when (themePreference) {
    ThemePreference.SYSTEM -> systemInDarkTheme
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
}

@Composable
fun FileeTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDarkTheme = resolveDarkTheme(
        themePreference = themePreference,
        systemInDarkTheme = isSystemInDarkTheme()
    )

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDarkTheme -> FileeDarkColorScheme
        else -> FileeLightColorScheme
    }

    val semanticColors = if (useDarkTheme) FiloDarkSemanticColors else FiloLightSemanticColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalFiloColors provides semanticColors,
        LocalFiloSpacing provides FiloSpacing(),
        LocalFiloRadius provides FiloRadius(),
        LocalFiloElevation provides FiloElevation()
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FileeTypography,
            shapes = FileeShapes,
            content = content
        )
    }
}

@Composable
fun FiloProTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    FileeTheme(
        themePreference = themePreference,
        dynamicColor = dynamicColor,
        content = content
    )
}
