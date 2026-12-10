package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Finance-specific semantic colors that Material 3 has no slot for.
 *
 * - `income`, `expense`, `warning` are the exact brand tones. Use them for fills, chart series,
 *   icons and indicators.
 * - `*Content` is a tone guaranteed to be readable as text on the background in the current mode
 *   (the brand tones are too light for text on the light background).
 * - `*Container` / `on*Container` are for chips, badges and tinted cards.
 */
@Immutable
data class FinanceColors(
    val income: Color,
    val incomeContent: Color,
    val incomeContainer: Color,
    val onIncomeContainer: Color,
    val expense: Color,
    val expenseContent: Color,
    val expenseContainer: Color,
    val onExpenseContainer: Color,
    val warning: Color,
    val warningContent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

internal val LightFinanceColors = FinanceColors(
    income = FinancePalette.Income,
    incomeContent = FinancePalette.Emerald700,
    incomeContainer = FinancePalette.Emerald100,
    onIncomeContainer = FinancePalette.Emerald900,
    expense = FinancePalette.Expense,
    expenseContent = Color(0xFFBE123C),
    expenseContainer = Color(0xFFFFE4E6),
    onExpenseContainer = Color(0xFF881337),
    warning = FinancePalette.Warning,
    warningContent = Color(0xFFB45309),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF78350F),
)

internal val DarkFinanceColors = FinanceColors(
    income = FinancePalette.Income,
    incomeContent = FinancePalette.Income,
    incomeContainer = Color(0xFF0F3D2E),
    onIncomeContainer = FinancePalette.Emerald200,
    expense = FinancePalette.Expense,
    expenseContent = FinancePalette.Expense,
    expenseContainer = Color(0xFF4A1D28),
    onExpenseContainer = Color(0xFFFFE4E6),
    warning = FinancePalette.Warning,
    warningContent = FinancePalette.Warning,
    warningContainer = Color(0xFF3F2E0A),
    onWarningContainer = Color(0xFFFEF3C7),
)

internal val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }
