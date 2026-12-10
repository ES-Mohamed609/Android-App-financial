package com.esmohamed609.personalfinance.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Rounded shape scale.
 * - extraSmall: chips, small badges
 * - small: text fields, menus
 * - medium: list items, small cards
 * - large: cards
 * - extraLarge: dialogs, bottom sheets
 */
internal val FinanceShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
