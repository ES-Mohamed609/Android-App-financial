package com.esmohamed609.personalfinance.core.navigation

/**
 * Screens opened on top of a tab. They keep [parent] highlighted in the bottom bar and show a back
 * arrow in the top bar.
 */
enum class SecondaryDestination(override val route: String, val parent: TopLevelDestination) : NavigationDestination {
    TRANSFERS("transfers", TopLevelDestination.WALLETS),

    /** The Budget Dashboard, opened from the budget card on Reports. */
    BUDGETS("budgets", TopLevelDestination.REPORTS),
    ;

    companion object {
        fun fromRoute(route: String?): SecondaryDestination? = entries.firstOrNull { it.route == route }
    }
}
