package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

/** The user's appearance choice. */
enum class ThemeMode {
    Light,
    Dark,

    /** Follow the device's dark theme setting. */
    System,
}

/** Whether this mode resolves to a dark theme right now. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
    ThemeMode.System -> isSystemInDarkTheme()
}
