package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class CouiColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceSecondary: Color,
    val surfaceHighlight: Color,
    val cardBorder: Color,
    val navBar: Color,
    val primary: Color,
    val onPrimary: Color,
    // COUI 官方 primaryContainer（强蓝填充 + 白字）
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    // COUI 官方 tertiaryContainer（淡蓝底 + 主题蓝字），用于选中/标签/浅色强调
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val onBackgroundVariant: Color,
    val divider: Color,
    val switchTrackOff: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color
)

private val LightCouiPalette = CouiColorPalette(
    isDark = false,
    background = CouiBackgroundLight,
    surface = CouiSurfaceLight,
    surfaceSecondary = CouiSurfaceVariantLight,
    surfaceHighlight = CouiSurfaceContainerHighLight,
    cardBorder = CouiCardBorderLight,
    navBar = CouiNavBarLight,
    primary = CouiPrimaryLight,
    onPrimary = CouiOnPrimaryLight,
    primaryContainer = CouiPrimaryContainerLight,
    onPrimaryContainer = CouiOnPrimaryContainerLight,
    tertiaryContainer = CouiTertiaryContainerLight,
    onTertiaryContainer = CouiOnTertiaryContainerLight,
    textPrimary = CouiTextPrimaryLight,
    textSecondary = CouiTextSecondaryLight,
    textTertiary = CouiTextTertiaryLight,
    onBackgroundVariant = CouiOnBackgroundVariantLight,
    divider = CouiDividerLight,
    switchTrackOff = CouiSwitchTrackOffLight,
    success = CouiSuccessLight,
    successContainer = CouiSuccessContainerLight,
    warning = CouiWarningLight,
    warningContainer = CouiWarningContainerLight,
    error = CouiErrorLight,
    onError = CouiOnErrorLight,
    errorContainer = CouiErrorContainerLight,
    onErrorContainer = CouiOnErrorContainerLight
)

private val DarkCouiPalette = CouiColorPalette(
    isDark = true,
    background = CouiBackgroundDark,
    surface = CouiSurfaceDark,
    surfaceSecondary = CouiSurfaceVariantDark,
    surfaceHighlight = CouiSurfaceContainerHighDark,
    cardBorder = CouiCardBorderDark,
    navBar = CouiNavBarDark,
    primary = CouiPrimaryDark,
    onPrimary = CouiOnPrimaryDark,
    primaryContainer = CouiPrimaryContainerDark,
    onPrimaryContainer = CouiOnPrimaryContainerDark,
    tertiaryContainer = CouiTertiaryContainerDark,
    onTertiaryContainer = CouiOnTertiaryContainerDark,
    textPrimary = CouiTextPrimaryDark,
    textSecondary = CouiTextSecondaryDark,
    textTertiary = CouiTextTertiaryDark,
    onBackgroundVariant = CouiOnBackgroundVariantDark,
    divider = CouiDividerDark,
    switchTrackOff = CouiSwitchTrackOffDark,
    success = CouiSuccessDark,
    successContainer = CouiSuccessContainerDark,
    warning = CouiWarningDark,
    warningContainer = CouiWarningContainerDark,
    error = CouiErrorDark,
    onError = CouiOnErrorDark,
    errorContainer = CouiErrorContainerDark,
    onErrorContainer = CouiOnErrorContainerDark
)

val LocalCouiColors = staticCompositionLocalOf { LightCouiPalette }

object CouiTheme {
    val colors: CouiColorPalette
        @Composable get() = LocalCouiColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = CouiPrimaryDark,
    onPrimary = CouiOnPrimaryDark,
    primaryContainer = CouiPrimaryContainerDark,
    onPrimaryContainer = CouiOnPrimaryContainerDark,
    secondary = CouiSurfaceVariantDark,
    onSecondary = CouiTextPrimaryDark,
    tertiary = CouiPrimaryDark,
    onTertiary = CouiOnPrimaryDark,
    background = CouiBackgroundDark,
    onBackground = CouiTextPrimaryDark,
    surface = CouiSurfaceDark,
    onSurface = CouiTextPrimaryDark,
    surfaceVariant = CouiSurfaceVariantDark,
    surfaceContainer = CouiSurfaceDark,
    surfaceContainerLow = CouiSurfaceDark,
    surfaceContainerHigh = CouiSurfaceContainerHighDark,
    onSurfaceVariant = CouiTextSecondaryDark,
    error = CouiErrorDark,
    onError = CouiOnErrorDark,
    errorContainer = CouiErrorContainerDark,
    onErrorContainer = CouiOnErrorContainerDark,
    outline = CouiDividerDark,
    outlineVariant = CouiDividerDark
)

private val LightColorScheme = lightColorScheme(
    primary = CouiPrimaryLight,
    onPrimary = CouiOnPrimaryLight,
    primaryContainer = CouiPrimaryContainerLight,
    onPrimaryContainer = CouiOnPrimaryContainerLight,
    secondary = CouiSurfaceVariantLight,
    onSecondary = CouiTextPrimaryLight,
    tertiary = CouiPrimaryLight,
    onTertiary = CouiOnPrimaryLight,
    background = CouiBackgroundLight,
    onBackground = CouiTextPrimaryLight,
    surface = CouiSurfaceLight,
    onSurface = CouiTextPrimaryLight,
    surfaceVariant = CouiSurfaceVariantLight,
    surfaceContainer = CouiSurfaceLight,
    surfaceContainerLow = CouiSurfaceLight,
    surfaceContainerHigh = CouiSurfaceContainerHighLight,
    onSurfaceVariant = CouiTextSecondaryLight,
    error = CouiErrorLight,
    onError = CouiOnErrorLight,
    errorContainer = CouiErrorContainerLight,
    onErrorContainer = CouiOnErrorContainerLight,
    outline = CouiDividerLight,
    outlineVariant = CouiDividerLight
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val couiPalette = if (darkTheme) DarkCouiPalette else LightCouiPalette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalCouiColors provides couiPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
