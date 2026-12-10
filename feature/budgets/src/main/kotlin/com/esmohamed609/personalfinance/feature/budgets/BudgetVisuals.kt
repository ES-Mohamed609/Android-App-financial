package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory

/** Icon for a built-in expense category, or a tag for custom ones. */
internal fun BudgetCategory.icon(): ImageVector = when (defaultKey) {
    "FOOD" -> Icons.Outlined.Restaurant
    "TRANSPORTATION" -> Icons.Outlined.DirectionsCar
    "SHOPPING" -> Icons.Outlined.ShoppingBag
    "BILLS" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "EDUCATION" -> Icons.Outlined.School
    "ENTERTAINMENT" -> Icons.Outlined.Movie
    "HEALTH" -> Icons.Outlined.LocalHospital
    "FAMILY" -> Icons.Outlined.FamilyRestroom
    "SUBSCRIPTIONS" -> Icons.Outlined.Subscriptions
    null -> Icons.Outlined.Sell
    else -> Icons.Outlined.Category
}

/**
 * Bar color for a usage level: brand green while comfortable, amber from 75%, rose from 90% and
 * when over budget.
 */
@Composable
internal fun levelColor(level: BudgetAlertLevel?): Color = when (level) {
    null, BudgetAlertLevel.HALF -> MaterialTheme.colorScheme.primary
    BudgetAlertLevel.THREE_QUARTERS -> FinanceTheme.colors.warning
    BudgetAlertLevel.NINETY, BudgetAlertLevel.EXCEEDED -> FinanceTheme.colors.expense
}

/** Text color for a usage level that stays readable on the background. */
@Composable
internal fun levelContentColor(level: BudgetAlertLevel?): Color = when (level) {
    null, BudgetAlertLevel.HALF -> FinanceTheme.colors.incomeContent
    BudgetAlertLevel.THREE_QUARTERS -> FinanceTheme.colors.warningContent
    BudgetAlertLevel.NINETY, BudgetAlertLevel.EXCEEDED -> FinanceTheme.colors.expenseContent
}

/**
 * A rounded progress bar that fills from empty when first shown and glides to new values, with
 * faint marks at the 50, 75 and 90% alert thresholds.
 *
 * @param progress spent divided by limit; values above 1 show a full bar.
 */
@Composable
fun BudgetProgressBar(
    progress: Float,
    level: BudgetAlertLevel?,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp,
    showThresholds: Boolean = true,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val target = progress.coerceIn(0f, 1f)
    // Starts at zero on first composition so the bar sweeps in; survives configuration changes.
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val animated by animateFloatAsState(
        targetValue = if (started) target else 0f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "budgetProgress",
    )
    val barColor by animateColorAsState(levelColor(level), animationSpec = tween(600), label = "budgetColor")
    val markColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .clip(CircleShape)
                .background(barColor),
        )
        if (showThresholds) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                listOf(0.5f, 0.75f, 0.9f).forEach { fraction ->
                    val x = size.width * fraction
                    drawLine(markColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                }
            }
        }
    }
}

/** Round tinted badge with the category icon. */
@Composable
internal fun CategoryBadge(category: BudgetCategory, level: BudgetAlertLevel?, modifier: Modifier = Modifier) {
    val color = levelColor(level)
    Box(
        modifier = modifier
            .size(44.dp)
            .background(color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon(), contentDescription = null, tint = levelContentColor(level), modifier = Modifier.size(22.dp))
    }
}

