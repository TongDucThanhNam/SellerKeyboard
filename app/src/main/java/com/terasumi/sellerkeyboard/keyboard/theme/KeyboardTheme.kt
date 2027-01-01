package com.terasumi.sellerkeyboard.keyboard.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.settings.KeyboardThemeMode

internal fun usesDarkTheme(preferences: KeyboardPreferences, isSystemDark: Boolean): Boolean =
    when (preferences.themeMode) {
        KeyboardThemeMode.SYSTEM -> isSystemDark
        KeyboardThemeMode.LIGHT -> false
        KeyboardThemeMode.DARK -> true
    }

internal fun keyboardColors(context: Context, isDark: Boolean, isHighContrast: Boolean): KeyboardColors = when {
    isHighContrast && isDark -> HighContrastDarkKeyboardColors
    isHighContrast -> HighContrastLightKeyboardColors
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> wallpaperKeyboardColors(context, isDark)
    isDark -> DarkKeyboardColors
    else -> LightKeyboardColors
}

/** A new wallpaper arrives as a new configuration. */
@Composable
internal fun rememberKeyboardColors(isDark: Boolean, isHighContrast: Boolean): KeyboardColors {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration, isDark, isHighContrast) {
        keyboardColors(context, isDark, isHighContrast)
    }
}

/** Gives Material components inside the panels the colors of the keys around them. */
@Composable
internal fun KeyboardTheme(colors: KeyboardColors, isDark: Boolean, content: @Composable () -> Unit) {
    val scheme = remember(colors, isDark) {
        val base = if (isDark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = colors.keyActionBackground,
            onPrimary = colors.onActionColor,
            primaryContainer = colors.keyActionBackground,
            onPrimaryContainer = colors.onActionColor,
            secondary = colors.keyActionBackground,
            onSecondary = colors.onActionColor,
            secondaryContainer = colors.keyAltBackground,
            onSecondaryContainer = colors.onAltColor,
            background = colors.keyboardBackground,
            onBackground = colors.iconColor,
            surface = colors.keyboardBackground,
            onSurface = colors.iconColor,
            surfaceVariant = colors.keyBackground,
            onSurfaceVariant = colors.hintColor,
            surfaceContainer = colors.keyBackground,
            surfaceContainerHigh = colors.keyBackground,
            surfaceContainerHighest = colors.keyBackground,
            surfaceContainerLow = colors.keyBackground,
            outline = colors.hintColor,
            outlineVariant = colors.keyAltBackground
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
