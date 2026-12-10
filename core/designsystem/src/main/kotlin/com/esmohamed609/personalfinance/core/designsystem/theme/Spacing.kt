package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4dp-based spacing scale. Read it with `FinanceTheme.spacing`. */
@Immutable
data class Spacing(
    val none: Dp = 0.dp,
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    /** Horizontal padding for screen content. */
    val screenHorizontal: Dp = 20.dp,
    /** Inner padding of cards. */
    val cardPadding: Dp = 20.dp,
    /** Minimum height of buttons and other touch targets. */
    val touchTarget: Dp = 52.dp,
)

internal val LocalSpacing = staticCompositionLocalOf { Spacing() }
