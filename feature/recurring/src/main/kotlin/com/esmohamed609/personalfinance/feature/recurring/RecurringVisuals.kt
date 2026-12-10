package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val RecurringKind.icon: ImageVector
    get() = when (this) {
        RecurringKind.SALARY -> Icons.Outlined.Payments
        RecurringKind.SUBSCRIPTION -> Icons.Outlined.Subscriptions
        RecurringKind.BILL -> Icons.AutoMirrored.Outlined.ReceiptLong
        RecurringKind.OTHER_INCOME -> Icons.Outlined.Savings
        RecurringKind.OTHER_EXPENSE -> Icons.Outlined.ShoppingBag
    }

internal val RecurringKind.labelRes: Int
    get() = when (this) {
        RecurringKind.SALARY -> R.string.kind_salary
        RecurringKind.SUBSCRIPTION -> R.string.kind_subscription
        RecurringKind.BILL -> R.string.kind_bill
        RecurringKind.OTHER_INCOME -> R.string.kind_other_income
        RecurringKind.OTHER_EXPENSE -> R.string.kind_other_expense
    }

@Composable
internal fun RecurrenceSchedule.label(): String = when {
    interval == 1 && unit == FrequencyUnit.DAY -> stringResource(R.string.frequency_daily)
    interval == 1 && unit == FrequencyUnit.WEEK -> stringResource(R.string.frequency_weekly)
    interval == 1 && unit == FrequencyUnit.MONTH -> stringResource(R.string.frequency_monthly)
    interval == 1 && unit == FrequencyUnit.YEAR -> stringResource(R.string.frequency_yearly)
    unit == FrequencyUnit.DAY -> stringResource(R.string.frequency_every_days, interval)
    unit == FrequencyUnit.WEEK -> stringResource(R.string.frequency_every_weeks, interval)
    unit == FrequencyUnit.MONTH -> stringResource(R.string.frequency_every_months, interval)
    else -> stringResource(R.string.frequency_every_years, interval)
}

/** "+EGP 1,000.00" for income, "−EGP 250.00" for expenses. */
internal fun formatSigned(amount: Long, currencyCode: String, type: RecurringType): String =
    (if (type == RecurringType.INCOME) "+" else "−") + Money.format(amount, currencyCode)

private val MediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

internal fun LocalDate.formatMedium(): String = format(MediumDate)

/** Material date pickers work in UTC milliseconds at midnight. */
internal fun LocalDate.toPickerMillis(): Long = toEpochDay() * 86_400_000L

internal fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
