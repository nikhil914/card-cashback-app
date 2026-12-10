package com.nikhil914.cashback.app.ui

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.nikhil914.cashback.app.ui.design.CbColors
import com.nikhil914.cashback.app.ui.design.CbType
import com.nikhil914.cashback.app.ui.design.DarkCbColors
import com.nikhil914.cashback.app.ui.design.LightCbColors
import com.nikhil914.cashback.app.ui.design.LocalCbColors

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** True when the user asked for less motion or the system animator scale is 0. */
val LocalReduceMotion = staticCompositionLocalOf { false }

private val typography = Typography(
    displayLarge = CbType.display,
    displayMedium = CbType.display,
    displaySmall = CbType.display,
    headlineLarge = CbType.headline,
    headlineMedium = CbType.headline,
    headlineSmall = CbType.headline,
    titleLarge = CbType.title,
    titleMedium = CbType.bodyStrong,
    titleSmall = CbType.label,
    bodyLarge = CbType.body,
    bodyMedium = CbType.body,
    bodySmall = CbType.caption,
    labelLarge = CbType.label,
    labelMedium = CbType.label,
    labelSmall = CbType.caption,
)

private fun scheme(c: CbColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.action, onPrimary = c.onAction,
        secondary = c.action, onSecondary = c.onAction,
        secondaryContainer = c.surface3, onSecondaryContainer = c.textPrimary,
        tertiary = c.offer,
        background = c.background, onBackground = c.textPrimary,
        surface = c.background, onSurface = c.textPrimary,
        surfaceVariant = c.surface2, onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.surface1,
        surfaceContainer = c.surface1, surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3,
        surfaceBright = c.surface3, surfaceDim = c.background,
        error = c.risk, onError = c.onAction,
        outline = c.outline, outlineVariant = c.surface3,
        inverseSurface = c.textPrimary, inverseOnSurface = c.background,
    )
} else {
    lightColorScheme(
        primary = c.action, onPrimary = c.onAction,
        secondary = c.action, onSecondary = c.onAction,
        secondaryContainer = c.surface3, onSecondaryContainer = c.textPrimary,
        tertiary = c.offer,
        background = c.background, onBackground = c.textPrimary,
        surface = c.background, onSurface = c.textPrimary,
        surfaceVariant = c.surface2, onSurfaceVariant = c.textSecondary,
        surfaceContainerLowest = c.surface1, surfaceContainerLow = c.surface1,
        surfaceContainer = c.surface1, surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3,
        surfaceBright = c.surface1, surfaceDim = c.surface3,
        error = c.risk, onError = c.onAction,
        outline = c.outline, outlineVariant = c.surface3,
        inverseSurface = c.textPrimary, inverseOnSurface = c.background,
    )
}

@Composable
fun CashbackTheme(mode: ThemeMode = ThemeMode.DARK, reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val systemNoAnim = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val colors = if (dark) DarkCbColors else LightCbColors
    CompositionLocalProvider(LocalCbColors provides colors, LocalReduceMotion provides (reduceMotion || systemNoAnim)) {
        MaterialTheme(colorScheme = scheme(colors), typography = typography, content = content)
    }
}
