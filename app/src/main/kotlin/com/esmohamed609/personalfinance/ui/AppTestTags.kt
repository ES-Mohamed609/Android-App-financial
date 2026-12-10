package com.esmohamed609.personalfinance.ui

import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.SecondaryDestination
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination

/** Stable test tags for the app shell, shared by the UI and its tests. */
object AppTestTags {
    const val THEME_BUTTON = "theme_button"
    const val THEME_PICKER = "theme_picker"
    const val RECURRING_BUTTON = "recurring_button"
    const val BACK_BUTTON = "back_button"
    fun navItem(destination: TopLevelDestination) = "nav_item_${destination.route}"
    fun screen(destination: TopLevelDestination) = "screen_${destination.route}"
    fun secondaryScreen(destination: SecondaryDestination) = "screen_${destination.route}"
    fun themeOption(mode: ThemeMode) = "theme_option_${mode.name}"
}
