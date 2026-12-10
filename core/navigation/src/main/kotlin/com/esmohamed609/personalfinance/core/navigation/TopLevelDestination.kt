package com.esmohamed609.personalfinance.core.navigation

/**
 * The five destinations shown in the app's bottom navigation bar, in display order.
 *
 * Routes live here so feature modules can navigate to a tab without depending on :app.
 * Labels and icons are UI concerns and are mapped in :app.
 */
enum class TopLevelDestination(override val route: String) : NavigationDestination {
    HOME("home"),
    ACTIVITY("activity"),
    WALLETS("wallets"),
    GOALS("goals"),
    REPORTS("reports"),
    ;

    companion object {
        /** The tab the app opens on. */
        val START: TopLevelDestination = HOME

        fun fromRoute(route: String?): TopLevelDestination? = entries.firstOrNull { it.route == route }
    }
}
