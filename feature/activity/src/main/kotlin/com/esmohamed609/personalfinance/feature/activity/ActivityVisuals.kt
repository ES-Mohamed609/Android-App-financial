package com.esmohamed609.personalfinance.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Icon for a category of the given kind, by its built-in key. */
internal fun categoryIcon(kind: TransactionKind, defaultKey: String?): ImageVector = when (kind) {
    TransactionKind.EXPENSE -> when (defaultKey) {
        "FOOD" -> Icons.Outlined.Restaurant
        "TRANSPORTATION" -> Icons.Outlined.DirectionsBus
        "SHOPPING" -> Icons.Outlined.ShoppingBag
        "BILLS" -> Icons.Outlined.ElectricBolt
        "EDUCATION" -> Icons.Outlined.School
        "ENTERTAINMENT" -> Icons.Outlined.Movie
        "HEALTH" -> Icons.Outlined.LocalHospital
        "FAMILY" -> Icons.Outlined.FamilyRestroom
        "SUBSCRIPTIONS" -> Icons.Outlined.Subscriptions
        "OTHER" -> Icons.Outlined.MoreHoriz
        else -> Icons.Outlined.Sell
    }
    TransactionKind.INCOME -> when (defaultKey) {
        "SALARY" -> Icons.Outlined.Work
        "FREELANCING" -> Icons.Outlined.Laptop
        "TEACHING" -> Icons.Outlined.School
        "PROJECTS" -> Icons.Outlined.Lightbulb
        "GIFTS" -> Icons.Outlined.CardGiftcard
        "OTHER_INCOME" -> Icons.Outlined.Payments
        else -> Icons.Outlined.Sell
    }
    TransactionKind.TRANSFER -> Icons.Outlined.SwapHoriz
    TransactionKind.SAVINGS -> Icons.Outlined.Savings
}

internal data class KindColors(val content: Color, val container: Color, val onContainer: Color)

@Composable
internal fun kindColors(kind: TransactionKind): KindColors {
    val colors = FinanceTheme.colors
    return when (kind) {
        TransactionKind.INCOME -> KindColors(colors.incomeContent, colors.incomeContainer, colors.onIncomeContainer)
        TransactionKind.EXPENSE -> KindColors(colors.expenseContent, colors.expenseContainer, colors.onExpenseContainer)
        TransactionKind.TRANSFER, TransactionKind.SAVINGS -> {
            val scheme = androidx.compose.material3.MaterialTheme.colorScheme
            KindColors(scheme.onSurface, scheme.secondaryContainer, scheme.onSecondaryContainer)
        }
    }
}

/** Category icon on a disc tinted by the transaction's direction. */
@Composable
internal fun TransactionAvatar(item: TransactionItem, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = kindColors(item.kind)
    Box(
        modifier = modifier
            .size(size)
            .background(colors.container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            categoryIcon(item.kind, item.categoryDefaultKey),
            contentDescription = null,
            tint = colors.onContainer,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

internal fun formatMoney(amount: Long, currencyCode: String): String = Money.format(amount, currencyCode)

/** "+EGP 100.00" for income, "−EGP 100.00" for expenses, plain for transfers. */
internal fun formatSigned(item: TransactionItem): String {
    val text = Money.format(item.amount, item.currencyCode)
    return when (item.kind) {
        TransactionKind.INCOME -> "+$text"
        TransactionKind.EXPENSE -> "−$text"
        TransactionKind.TRANSFER, TransactionKind.SAVINGS -> text
    }
}

/** Signed amount for a net figure: "+EGP 5.00" or "−EGP 5.00". */
internal fun formatNet(amount: Long, currencyCode: String): String = when {
    amount > 0 -> "+" + Money.format(amount, currencyCode)
    amount < 0 -> "−" + Money.format(-amount, currencyCode)
    else -> Money.format(0, currencyCode)
}

internal val TransactionKind.labelRes: Int
    get() = when (this) {
        TransactionKind.INCOME -> R.string.activity_kind_income
        TransactionKind.EXPENSE -> R.string.activity_kind_expense
        TransactionKind.TRANSFER -> R.string.activity_kind_transfer
        TransactionKind.SAVINGS -> R.string.activity_kind_savings
    }

internal val Necessity.labelRes: Int
    get() = when (this) {
        Necessity.ESSENTIAL -> R.string.activity_essential
        Necessity.OPTIONAL -> R.string.activity_optional
    }

private val MediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val FullDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

internal fun LocalDate.formatMedium(): String = MediumDate.format(this)

internal fun LocalDate.formatFull(): String = FullDate.format(this)

internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
