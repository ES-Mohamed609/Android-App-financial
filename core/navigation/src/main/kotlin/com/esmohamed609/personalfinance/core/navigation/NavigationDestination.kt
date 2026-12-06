package com.esmohamed609.personalfinance.core.navigation

import androidx.navigation.NavHostController

interface NavigationDestination {
    val route: String
}

fun NavHostController.navigateTo(destination: NavigationDestination) {
    navigate(destination.route)
}
