package com.esmohamed609.personalfinance.feature.expense

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Icon for a built-in expense category; custom categories get a tag. */
fun expenseCategoryIcon(key: DefaultExpenseCategory?): ImageVector = when (key) {
    DefaultExpenseCategory.FOOD -> Icons.Outlined.Restaurant
    DefaultExpenseCategory.TRANSPORTATION -> Icons.Outlined.DirectionsBus
    DefaultExpenseCategory.SHOPPING -> Icons.Outlined.ShoppingBag
    DefaultExpenseCategory.BILLS -> Icons.Outlined.ElectricBolt
    DefaultExpenseCategory.EDUCATION -> Icons.Outlined.School
    DefaultExpenseCategory.ENTERTAINMENT -> Icons.Outlined.Movie
    DefaultExpenseCategory.HEALTH -> Icons.Outlined.LocalHospital
    DefaultExpenseCategory.FAMILY -> Icons.Outlined.FamilyRestroom
    DefaultExpenseCategory.SUBSCRIPTIONS -> Icons.Outlined.Subscriptions
    DefaultExpenseCategory.OTHER -> Icons.Outlined.MoreHoriz
    null -> Icons.Outlined.Sell
}

internal val ExpenseCategory.icon: ImageVector get() = expenseCategoryIcon(defaultKey)

internal val Necessity.labelRes: Int
    get() = when (this) {
        Necessity.ESSENTIAL -> R.string.expense_essential
        Necessity.OPTIONAL -> R.string.expense_optional
    }

/** Category icon on a soft expense-tinted disc. */
@Composable
internal fun ExpenseCategoryAvatar(category: ExpenseCategory, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = FinanceTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .background(colors.expenseContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = null, tint = colors.onExpenseContainer, modifier = Modifier.size(size * 0.5f))
    }
}

private val MediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val FullDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

internal fun LocalDate.formatMedium(): String = MediumDate.format(this)

internal fun LocalDate.formatFull(): String = FullDate.format(this)

/** Material date pickers work in UTC midnight milliseconds. */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
