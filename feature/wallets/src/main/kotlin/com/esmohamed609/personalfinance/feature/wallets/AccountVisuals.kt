package com.esmohamed609.personalfinance.feature.wallets

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.Money

internal val AccountIcon.imageVector: ImageVector
    get() = when (this) {
        AccountIcon.WALLET -> Icons.Outlined.AccountBalanceWallet
        AccountIcon.CASH -> Icons.Outlined.Payments
        AccountIcon.BANK -> Icons.Outlined.AccountBalance
        AccountIcon.PHONE -> Icons.Outlined.PhoneAndroid
        AccountIcon.TRANSFER -> Icons.Outlined.SwapHoriz
        AccountIcon.SAVINGS -> Icons.Outlined.Savings
        AccountIcon.CARD -> Icons.Outlined.CreditCard
        AccountIcon.BRIEFCASE -> Icons.Outlined.Work
        AccountIcon.HOME -> Icons.Outlined.Home
        AccountIcon.SHOPPING -> Icons.Outlined.ShoppingBag
        AccountIcon.TRAVEL -> Icons.Outlined.Flight
        AccountIcon.STAR -> Icons.Outlined.Star
    }

internal val AccountColor.composeColor: Color get() = Color(argb.toInt())

@get:StringRes
internal val AccountType.labelRes: Int
    get() = when (this) {
        AccountType.CASH -> R.string.account_type_cash
        AccountType.BANK_ACCOUNT -> R.string.account_type_bank
        AccountType.VODAFONE_CASH -> R.string.account_type_vodafone_cash
        AccountType.INSTAPAY -> R.string.account_type_instapay
        AccountType.SAVINGS_ACCOUNT -> R.string.account_type_savings
        AccountType.CUSTOM -> R.string.account_type_custom
        AccountType.SAVINGS_FUND -> R.string.account_type_savings_fund
    }

/** Account icon on a soft disc of the account's color. */
@Composable
internal fun AccountAvatar(
    icon: AccountIcon,
    color: AccountColor,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    dimmed: Boolean = false,
) {
    val tint = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant else color.composeColor
    Box(
        modifier = modifier
            .size(size)
            .background(tint.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.imageVector, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Text color for an amount: the expense tone for negative balances. */
@Composable
internal fun amountColor(amount: Long): Color =
    if (amount < 0) FinanceTheme.colors.expenseContent else MaterialTheme.colorScheme.onSurface

internal fun formatMoney(amount: Long, currencyCode: String): String = Money.format(amount, currencyCode)
