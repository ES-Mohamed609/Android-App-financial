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

    // Light mode accent: premium gold
    val Gold200 = Color(0xFFE3C26B)
    val Gold100 = Color(0xFFF6E7C1)
    val Gold600 = Color(0xFF9C7418)
    val Gold950 = Color(0xFF3D2C00)

    // Dark mode accent: blue on deep navy
    val Blue300 = Color(0xFF5B8DEF)
    val Blue100 = Color(0xFFD6E4FF)
    val Blue700 = Color(0xFF1E4FB8)
    val Blue800 = Color(0xFF1D3A7A)
    val Blue950 = Color(0xFF061A40)

    // Backgrounds
    val NightBackground = Color(0xFF0A1530)
    val DayBackground = Color(0xFFFAF8F3)
}

/** Light mode: warm ivory surfaces with a premium gold accent and navy as the supporting tone. */
internal val LightFinanceColorScheme: ColorScheme = lightColorScheme(
    primary = FinancePalette.Gold600,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = FinancePalette.Gold100,
    onPrimaryContainer = FinancePalette.Gold950,
    inversePrimary = FinancePalette.Gold200,
    secondary = Color(0xFF6B6152),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEDE6D8),
    onSecondaryContainer = Color(0xFF2E2920),
    tertiary = Color(0xFF1E3A6E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCE5F5),
    onTertiaryContainer = Color(0xFF0F1F3D),
    error = Color(0xFFBE123C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF881337),
    background = FinancePalette.DayBackground,
    onBackground = Color(0xFF1C1A16),
    surface = FinancePalette.DayBackground,
    onSurface = Color(0xFF1C1A16),
    surfaceVariant = Color(0xFFECE5D6),
    onSurfaceVariant = Color(0xFF5C5446),
    surfaceTint = FinancePalette.Gold600,
    inverseSurface = Color(0xFF2E2A22),
    inverseOnSurface = Color(0xFFF6F1E7),
    outline = Color(0xFFA39A88),
    outlineVariant = Color(0xFFD9D0BE),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE0D9CA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = Color(0xFFF4F0E7),
    surfaceContainerHigh = Color(0xFFEFEADF),
    surfaceContainerHighest = Color(0xFFE8E2D5),
)

/** Dark mode: deep navy surfaces with a blue accent and soft gold as the supporting tone. */
internal val DarkFinanceColorScheme: ColorScheme = darkColorScheme(
    primary = FinancePalette.Blue300,
    onPrimary = FinancePalette.Blue950,
    primaryContainer = FinancePalette.Blue800,
    onPrimaryContainer = FinancePalette.Blue100,
    inversePrimary = FinancePalette.Blue700,
    secondary = Color(0xFFA5B4D4),
    onSecondary = Color(0xFF0F1C3A),
    secondaryContainer = Color(0xFF263A66),
    onSecondaryContainer = Color(0xFFDDE6F7),
    tertiary = FinancePalette.Gold200,
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF4A3A10),
    onTertiaryContainer = Color(0xFFF7E7B5),
    error = FinancePalette.Expense,
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF881337),
    onErrorContainer = Color(0xFFFFE4E6),
    background = FinancePalette.NightBackground,
    onBackground = Color(0xFFE6ECF8),
    surface = FinancePalette.NightBackground,
    onSurface = Color(0xFFE6ECF8),
    surfaceVariant = Color(0xFF1E2E52),
    onSurfaceVariant = Color(0xFF9AABCB),
    surfaceTint = FinancePalette.Blue300,
    inverseSurface = Color(0xFFE6ECF8),
    inverseOnSurface = Color(0xFF132243),
    outline = Color(0xFF43547A),
    outlineVariant = Color(0xFF1E2E52),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF26385F),
    surfaceDim = FinancePalette.NightBackground,
    surfaceContainerLowest = Color(0xFF060F24),
    surfaceContainerLow = Color(0xFF0F1C3A),
    surfaceContainer = Color(0xFF132243),
    surfaceContainerHigh = Color(0xFF19294D),
    surfaceContainerHighest = Color(0xFF203158),
)
