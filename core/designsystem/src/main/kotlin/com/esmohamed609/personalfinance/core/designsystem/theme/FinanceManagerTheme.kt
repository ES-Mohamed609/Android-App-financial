package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalFinanceTextStyles = staticCompositionLocalOf { DefaultFinanceTextStyles }

/**
 * App theme. Wraps [MaterialTheme] with the brand color schemes, typography and shapes, and provides
 * finance-specific tokens through [FinanceTheme].
 *
 * The persisted Light / Dark / System choice lives in core:model's ThemeMode; resolve it to
 * [darkTheme] at the call site. The default follows the system setting.
 */
@Composable
fun FinanceManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFinanceColors provides if (darkTheme) DarkFinanceColors else LightFinanceColors,
        LocalSpacing provides Spacing(),
        LocalFinanceTextStyles provides DefaultFinanceTextStyles,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkFinanceColorScheme else LightFinanceColorScheme,
            typography = FinanceTypography,
            shapes = FinanceShapes,
            content = content,
        )
    }
}

/** Access to design tokens that Material 3 does not cover. */
object FinanceTheme {
    val colors: FinanceColors
        @Composable @ReadOnlyComposable
        get() = LocalFinanceColors.current

    val spacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current

    val textStyles: FinanceTextStyles
        @Composable @ReadOnlyComposable
        get() = LocalFinanceTextStyles.current
}
