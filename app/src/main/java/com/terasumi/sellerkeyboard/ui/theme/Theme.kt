package com.terasumi.sellerkeyboard.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun SellerKeyboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalSizes provides Sizes()
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkAppColors else LightAppColors,
            typography = Typography,
            content = content
        )
    }
}
