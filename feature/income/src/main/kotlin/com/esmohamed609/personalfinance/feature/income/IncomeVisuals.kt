package com.esmohamed609.personalfinance.feature.income

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val IncomeCategory.icon: ImageVector
    get() = when (defaultKey) {
        DefaultIncomeCategory.SALARY -> Icons.Outlined.Work
        DefaultIncomeCategory.FREELANCING -> Icons.Outlined.Laptop
        DefaultIncomeCategory.TEACHING -> Icons.Outlined.School
        DefaultIncomeCategory.PROJECTS -> Icons.Outlined.Lightbulb
        DefaultIncomeCategory.GIFTS -> Icons.Outlined.CardGiftcard
        DefaultIncomeCategory.OTHER_INCOME -> Icons.Outlined.Payments
        null -> Icons.Outlined.Sell
    }

/** Category icon on a soft income-tinted disc. */
@Composable
internal fun CategoryAvatar(category: IncomeCategory, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = FinanceTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .background(colors.incomeContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(category.icon, contentDescription = null, tint = colors.onIncomeContainer, modifier = Modifier.size(size * 0.5f))
    }
}

internal fun formatMoney(amount: Long, currencyCode: String): String = Money.format(amount, currencyCode)

/** "+EGP 1,250.00": income is always shown as money coming in. */
internal fun formatIncome(amount: Long, currencyCode: String): String = "+" + Money.format(amount, currencyCode)

private val MediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val FullDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

internal fun LocalDate.formatMedium(): String = MediumDate.format(this)

internal fun LocalDate.formatFull(): String = FullDate.format(this)

/** Material date pickers work in UTC midnight milliseconds. */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
