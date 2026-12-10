package com.esmohamed609.personalfinance.core.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController

interface NavigationDestination {
    val route: String
}

fun NavHostController.navigateTo(destination: NavigationDestination) {
    navigate(destination.route)
}

/**
 * Switches bottom-bar tabs the standard way: keeps one copy of each tab on the back stack,
 * saves and restores each tab's state, and makes Back from any tab return to the start tab.
 */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
