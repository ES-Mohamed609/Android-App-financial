package com.esmohamed609.personalfinance

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.esmohamed609.personalfinance.core.datastore.ThemeSettingsStore
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import com.esmohamed609.personalfinance.feature.home.HomeRoute
import com.esmohamed609.personalfinance.feature.home.HomeViewModel
import com.esmohamed609.personalfinance.feature.income.IncomeRoute
import com.esmohamed609.personalfinance.feature.income.IncomeViewModel
import com.esmohamed609.personalfinance.feature.reports.ReportsRoute
import com.esmohamed609.personalfinance.feature.reports.ReportsViewModel
import com.esmohamed609.personalfinance.feature.wallets.WalletsRoute
import com.esmohamed609.personalfinance.feature.wallets.WalletsViewModel
import com.esmohamed609.personalfinance.ui.FinanceApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // Manual wiring until a DI library is introduced.
    private val themeSettingsStore by lazy { ThemeSettingsStore.create(applicationContext) }
    private val container by lazy { (application as FinanceApplication).container }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode by themeSettingsStore.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

            FinanceApp(
                themeMode = themeMode,
                onThemeModeChange = { mode ->
                    lifecycleScope.launch { themeSettingsStore.setThemeMode(mode) }
                },
                homeContent = { openTab ->
                    HomeRoute(
                        viewModel = viewModel(
                            factory = HomeViewModel.factory(
                                dashboard = container.dashboardUseCases,
                                hideBalances = container.privacySettings.hideBalances,
                                setHideBalances = container.privacySettings::setHideBalances,
                            ),
                        ),
                        onOpenWallets = { openTab(TopLevelDestination.WALLETS) },
                        onOpenActivity = { openTab(TopLevelDestination.ACTIVITY) },
                    )
                },
                walletsContent = {
                    WalletsRoute(
                        viewModel = viewModel(factory = WalletsViewModel.factory(container.accountUseCases)),
                    )
                },
                activityContent = { openTab ->
                    IncomeRoute(
                        viewModel = viewModel(
                            factory = IncomeViewModel.factory(container.incomeUseCases, container.accountUseCases),
                        ),
                        onOpenWallets = { openTab(TopLevelDestination.WALLETS) },
                    )
                },
                reportsContent = { openTab ->
                    ReportsRoute(
                        viewModel = viewModel(factory = ReportsViewModel.factory(container.analyticsUseCases)),
                        onOpenWallets = { openTab(TopLevelDestination.WALLETS) },
                    )
                },
            )
        }
    }
}
