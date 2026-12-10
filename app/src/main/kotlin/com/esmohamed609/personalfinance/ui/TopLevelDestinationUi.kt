package com.esmohamed609.personalfinance.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.ui.graphics.vector.ImageVector
import com.esmohamed609.personalfinance.R
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination

/** Label and icons for a bottom bar tab. */
internal data class TopLevelDestinationUi(
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    @StringRes val placeholderTitleRes: Int,
    @StringRes val placeholderMessageRes: Int,
)

internal val TopLevelDestination.ui: TopLevelDestinationUi
    get() = when (this) {
        TopLevelDestination.HOME -> TopLevelDestinationUi(
            labelRes = R.string.destination_home,
            selectedIcon = Icons.Filled.Home,
            unselectedIcon = Icons.Outlined.Home,
            placeholderTitleRes = R.string.placeholder_home_title,
            placeholderMessageRes = R.string.placeholder_home_message,
        )
        TopLevelDestination.ACTIVITY -> TopLevelDestinationUi(
            labelRes = R.string.destination_activity,
            selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
            unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
            placeholderTitleRes = R.string.placeholder_activity_title,
            placeholderMessageRes = R.string.placeholder_activity_message,
        )
        TopLevelDestination.WALLETS -> TopLevelDestinationUi(
            labelRes = R.string.destination_wallets,
            selectedIcon = Icons.Filled.AccountBalanceWallet,
            unselectedIcon = Icons.Outlined.AccountBalanceWallet,
            placeholderTitleRes = R.string.placeholder_wallets_title,
            placeholderMessageRes = R.string.placeholder_wallets_message,
        )
        TopLevelDestination.GOALS -> TopLevelDestinationUi(
            labelRes = R.string.destination_goals,
            selectedIcon = Icons.Filled.Flag,
            unselectedIcon = Icons.Outlined.Flag,
            placeholderTitleRes = R.string.placeholder_goals_title,
            placeholderMessageRes = R.string.placeholder_goals_message,
        )
        TopLevelDestination.REPORTS -> TopLevelDestinationUi(
            labelRes = R.string.destination_reports,
            selectedIcon = Icons.Filled.BarChart,
            unselectedIcon = Icons.Outlined.BarChart,
            placeholderTitleRes = R.string.placeholder_reports_title,
            placeholderMessageRes = R.string.placeholder_reports_message,
        )
    }

/** Top bar title of a secondary screen. */
internal val com.esmohamed609.personalfinance.core.navigation.SecondaryDestination.titleRes: Int
    @StringRes get() = when (this) {
        com.esmohamed609.personalfinance.core.navigation.SecondaryDestination.BUDGETS -> R.string.destination_budgets
    }
