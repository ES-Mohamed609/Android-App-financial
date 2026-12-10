package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Raw brand palette. Screens should read colors from [androidx.compose.material3.MaterialTheme.colorScheme]
 * or [FinanceTheme.colors] rather than referencing these values directly.
 */
internal object FinancePalette {
    // Brand
    val Emerald50 = Color(0xFFECFDF5)
    val Emerald100 = Color(0xFFD1FAE5)
    val Emerald200 = Color(0xFFA7F3D0)
    val Emerald400 = Color(0xFF34D399)
    val Emerald500 = Color(0xFF10B981)
    val Emerald700 = Color(0xFF047857)
    val Emerald800 = Color(0xFF065F46)
    val Emerald900 = Color(0xFF064E3B)
    val Emerald950 = Color(0xFF022C22)

    // Semantic
    val Income = Color(0xFF34D399)
    val Expense = Color(0xFFFB7185)
    val Warning = Color(0xFFFBBF24)

    // Backgrounds
    val NightBackground = Color(0xFF101820)
    val DayBackground = Color(0xFFF7F9FC)
}

internal val LightFinanceColorScheme: ColorScheme = lightColorScheme(
    primary = FinancePalette.Emerald500,
    onPrimary = FinancePalette.Emerald950,
    primaryContainer = FinancePalette.Emerald100,
    onPrimaryContainer = FinancePalette.Emerald900,
    inversePrimary = FinancePalette.Emerald400,
    secondary = Color(0xFF475569),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF0891B2),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFFAFE),
    onTertiaryContainer = Color(0xFF164E63),
    error = Color(0xFFBE123C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
    background = FinancePalette.DayBackground,
    onBackground = Color(0xFF0F172A),
    surface = FinancePalette.DayBackground,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceTint = FinancePalette.Emerald500,
    inverseSurface = Color(0xFF1E293B),
    inverseOnSurface = Color(0xFFF1F5F9),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDCE2EA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFE),
    surfaceContainer = Color(0xFFF1F4F9),
    surfaceContainerHigh = Color(0xFFEBEFF5),
    surfaceContainerHighest = Color(0xFFE4E9F0),
)

internal val DarkFinanceColorScheme: ColorScheme = darkColorScheme(
    primary = FinancePalette.Emerald500,
    onPrimary = FinancePalette.Emerald950,
    primaryContainer = FinancePalette.Emerald900,
    onPrimaryContainer = FinancePalette.Emerald200,
    inversePrimary = FinancePalette.Emerald700,
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF334155),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF22D3EE),
    onTertiary = Color(0xFF083344),
    tertiaryContainer = Color(0xFF155E75),
    onTertiaryContainer = Color(0xFFCFFAFE),
    error = FinancePalette.Expense,
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF881337),
    onErrorContainer = Color(0xFFFFE4E6),
    background = FinancePalette.NightBackground,
    onBackground = Color(0xFFE6EDF3),
    surface = FinancePalette.NightBackground,
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF2A3644),
    onSurfaceVariant = Color(0xFF9AA8B8),
    surfaceTint = FinancePalette.Emerald500,
    inverseSurface = Color(0xFFE6EDF3),
    inverseOnSurface = Color(0xFF1E293B),
    outline = Color(0xFF4B5A6B),
    outlineVariant = Color(0xFF2A3644),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2C3846),
    surfaceDim = FinancePalette.NightBackground,
    surfaceContainerLowest = Color(0xFF0B121A),
    surfaceContainerLow = Color(0xFF141D27),
    surfaceContainer = Color(0xFF18222D),
    surfaceContainerHigh = Color(0xFF1E2935),
    surfaceContainerHighest = Color(0xFF25313E),
)
