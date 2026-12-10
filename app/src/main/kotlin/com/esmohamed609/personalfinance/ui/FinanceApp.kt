package com.esmohamed609.personalfinance.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.esmohamed609.personalfinance.R
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.SecondaryDestination
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import com.esmohamed609.personalfinance.core.navigation.navigateToTopLevel

/**
 * Root of the app: applies the theme for [themeMode] and shows the five-tab shell.
 *
 * @param onThemeModeChange called when the user picks a theme; the caller persists it and feeds the
 * new value back through [themeMode].
 * @param walletsContent the Wallets tab, given a way to open the transfers screen; when null a
 * placeholder is shown (used by shell tests that run without a database).
 * @param homeContent the Home dashboard, given a way to switch tabs; when null a placeholder is shown.
 * @param activityContent the Activity tab (income for now), given a way to switch tabs; when null a
 * placeholder is shown.
 * @param transfersContent the transfers screen, opened from Wallets; when null a placeholder is shown.
 * @param recurringContent the recurring rules screen, opened from the Activity tab's top bar; when
 * null the entry point is hidden.
 */
@Composable
fun FinanceApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    walletsContent: (@Composable (openTransfers: () -> Unit) -> Unit)? = null,
    activityContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)? = null,
    transfersContent: (@Composable () -> Unit)? = null,
    homeContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)? = null,
    recurringContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)? = null,
) {
    FinanceManagerTheme(darkTheme = themeMode.isDark()) {
        FinanceAppShell(
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            walletsContent = walletsContent,
            activityContent = activityContent,
            transfersContent = transfersContent,
            homeContent = homeContent,
            recurringContent = recurringContent,
            navController = navController,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FinanceAppShell(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    navController: NavHostController,
    walletsContent: (@Composable (openTransfers: () -> Unit) -> Unit)?,
    activityContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)?,
    transfersContent: (@Composable () -> Unit)?,
    homeContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)?,
    recurringContent: (@Composable (openTab: (TopLevelDestination) -> Unit) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val secondary = SecondaryDestination.fromRoute(route)
    val currentDestination = secondary?.parent
        ?: TopLevelDestination.fromRoute(route)
        ?: TopLevelDestination.START
    var showThemePicker by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(stringResource(if (secondary != null) secondary.titleRes else currentDestination.ui.labelRes))
                },
                navigationIcon = {
                    if (secondary != null) {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            modifier = Modifier.testTag(AppTestTags.BACK_BUTTON),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                        }
                    }
                },
                actions = {
                    if (currentDestination == TopLevelDestination.ACTIVITY && secondary == null && recurringContent != null) {
                        IconButton(
                            onClick = { navController.navigate(SecondaryDestination.RECURRING.route) { launchSingleTop = true } },
                            modifier = Modifier.testTag(AppTestTags.RECURRING_BUTTON),
                        ) {
                            Icon(Icons.Outlined.EventRepeat, contentDescription = stringResource(R.string.recurring_open))
                        }
                    }
                    IconButton(
                        onClick = { showThemePicker = true },
                        modifier = Modifier.testTag(AppTestTags.THEME_BUTTON),
                    ) {
                        Icon(Icons.Outlined.Palette, contentDescription = stringResource(R.string.theme_picker_open))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = destination == currentDestination
                    val ui = destination.ui
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navController.navigateToTopLevel(destination) },
                        icon = {
                            Icon(
                                imageVector = if (selected) ui.selectedIcon else ui.unselectedIcon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(ui.labelRes)) },
                        modifier = Modifier.testTag(AppTestTags.navItem(destination)),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.START.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            TopLevelDestination.entries.forEach { destination ->
                composable(destination.route) {
                    when {
                        destination == TopLevelDestination.HOME && homeContent != null ->
                            TabContent(destination) {
                                homeContent { tab -> navController.navigateToTopLevel(tab) }
                            }
                        destination == TopLevelDestination.WALLETS && walletsContent != null ->
                            TabContent(destination) {
                                walletsContent { navController.navigate(SecondaryDestination.TRANSFERS.route) }
                            }
                        destination == TopLevelDestination.ACTIVITY && activityContent != null ->
                            TabContent(destination) {
                                activityContent { tab -> navController.navigateToTopLevel(tab) }
                            }
                        else -> PlaceholderScreen(destination)
                    }
                }
            }
            composable(SecondaryDestination.TRANSFERS.route) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(AppTestTags.secondaryScreen(SecondaryDestination.TRANSFERS)),
                ) {
                    transfersContent?.invoke()
                }
            }
            composable(SecondaryDestination.RECURRING.route) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(AppTestTags.secondaryScreen(SecondaryDestination.RECURRING)),
                ) {
                    recurringContent?.invoke { tab -> navController.navigateToTopLevel(tab) }
                }
            }
        }
    }

    if (showThemePicker) {
        ThemePickerSheet(
            selected = themeMode,
            onSelect = onThemeModeChange,
            onDismissRequest = { showThemePicker = false },
        )
    }
}

/** Hosts a real tab screen with the tag the shell tests look for. */
@Composable
private fun TabContent(destination: TopLevelDestination, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(AppTestTags.screen(destination)),
    ) { content() }
}

private val SecondaryDestination.titleRes: Int
    get() = when (this) {
        SecondaryDestination.TRANSFERS -> R.string.transfers_title
        SecondaryDestination.RECURRING -> R.string.recurring_screen_title
    }
