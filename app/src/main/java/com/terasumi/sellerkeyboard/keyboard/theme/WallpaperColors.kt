package com.terasumi.sellerkeyboard.keyboard.theme

import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The colors that Android takes from the wallpaper, used the way Gboard does. */
@RequiresApi(Build.VERSION_CODES.S)
internal fun wallpaperKeyboardColors(context: Context, isDark: Boolean): KeyboardColors {
    fun color(@ColorRes id: Int) = Color(context.getColor(id))
    // The colors for surfaces have names since Android 14. Before, they are between two others.
    val hasSurfaces = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    return if (isDark) {
        val tone10 = color(android.R.color.system_neutral2_900)
        val tone20 = color(android.R.color.system_neutral2_800)
        val tone30 = color(android.R.color.system_neutral2_700)
        val keys = if (hasSurfaces) color(android.R.color.system_surface_bright_dark) else lerp(tone20, tone30, 0.4f)
        val text = color(android.R.color.system_neutral1_100)
        DarkKeyboardColors.copy(
            keyBackground = keys,
            keyAltBackground = color(android.R.color.system_accent2_700),
            onAltColor = color(android.R.color.system_accent2_100),
            keyActionBackground = color(android.R.color.system_accent1_200),
            onActionColor = color(android.R.color.system_accent1_800),
            keyboardBackground = if (hasSurfaces) {
                color(android.R.color.system_surface_container_dark)
            } else {
                lerp(tone10, tone20, 0.2f)
            },
            spaceBarBackground = keys,
            iconColor = text,
            hintColor = color(android.R.color.system_neutral2_200),
            popupBackground = lerp(tone30, color(android.R.color.system_neutral2_600), 0.5f),
            pressedOverlay = text.copy(alpha = 0.1f)
        )
    } else {
        val text = color(android.R.color.system_neutral1_900)
        LightKeyboardColors.copy(
            keyBackground = color(android.R.color.system_neutral2_100),
            keyAltBackground = color(android.R.color.system_accent2_100),
            onAltColor = color(android.R.color.system_accent2_700),
            keyActionBackground = color(android.R.color.system_accent1_600),
            keyboardBackground = if (hasSurfaces) {
                color(android.R.color.system_surface_container_light)
            } else {
                lerp(
                    color(android.R.color.system_neutral2_100),
                    color(android.R.color.system_neutral2_50),
                    0.8f
                )
            },
            iconColor = text,
            hintColor = color(android.R.color.system_neutral2_600),
            pressedOverlay = text.copy(alpha = 0.1f)
        )
    }
}
