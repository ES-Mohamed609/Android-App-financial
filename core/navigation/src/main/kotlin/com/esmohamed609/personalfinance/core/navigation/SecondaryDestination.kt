package com.esmohamed609.personalfinance.core.navigation

/**
 * Full screens that open on top of a tab and keep that tab selected in the bottom bar.
 *
 * @property parent the tab the screen belongs to.
 */
enum class SecondaryDestination(override val route: String, val parent: TopLevelDestination) : NavigationDestination {
    /** The Budget Dashboard, opened from Reports (and from Home's budget card). */
    BUDGETS("budgets", TopLevelDestination.REPORTS),
    ;

    companion object {
        fun fromRoute(route: String?): SecondaryDestination? = entries.firstOrNull { it.route == route }
    }
}
