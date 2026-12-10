package com.esmohamed609.personalfinance

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.esmohamed609.personalfinance.core.datastore.ThemeSettingsStore
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import com.esmohamed609.personalfinance.feature.activity.ActivityActions
import com.esmohamed609.personalfinance.feature.activity.ActivityRoute
import com.esmohamed609.personalfinance.feature.activity.ActivityViewModel
import com.esmohamed609.personalfinance.feature.budgets.BudgetRoute
import com.esmohamed609.personalfinance.feature.budgets.BudgetSummaryCard
import com.esmohamed609.personalfinance.feature.budgets.BudgetViewModel
import com.esmohamed609.personalfinance.feature.expense.ExpenseOverlays
import com.esmohamed609.personalfinance.feature.expense.ExpenseViewModel
import com.esmohamed609.personalfinance.feature.home.HomeRoute
import com.esmohamed609.personalfinance.feature.home.HomeViewModel
import com.esmohamed609.personalfinance.feature.income.IncomeOverlays
import com.esmohamed609.personalfinance.feature.income.IncomeViewModel
import com.esmohamed609.personalfinance.feature.transfers.TransfersRoute
import com.esmohamed609.personalfinance.feature.transfers.TransfersViewModel
import com.esmohamed609.personalfinance.feature.wallets.WalletsRoute
import com.esmohamed609.personalfinance.feature.wallets.WalletsViewModel
import com.esmohamed609.personalfinance.ui.FinanceApp
import com.esmohamed609.personalfinance.ui.ReportsHome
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
                walletsContent = { openTransfers ->
                    WalletsRoute(
                        viewModel = viewModel(factory = WalletsViewModel.factory(container.accountUseCases)),
                        onOpenTransfers = openTransfers,
                    )
                },
                transfersContent = {
                    TransfersRoute(
                        viewModel = viewModel(
                            factory = TransfersViewModel.factory(container.transferUseCases, container.accountUseCases),
                        ),
                    )
                },
                activityContent = { openTab ->
                    // One list for income and expenses; each feature brings its own form and dialogs.
                    val incomeViewModel: IncomeViewModel = viewModel(
                        factory = IncomeViewModel.factory(container.incomeUseCases, container.accountUseCases),
                    )
                    val expenseViewModel: ExpenseViewModel = viewModel(
                        factory = ExpenseViewModel.factory(container.expenseUseCases, container.accountUseCases),
                    )
                    val snackbarHostState = remember { SnackbarHostState() }
                    ActivityRoute(
                        viewModel = viewModel(
                            factory = ActivityViewModel.factory(container.observeActivity, container.accountUseCases),
                        ),
                        actions = ActivityActions(
                            onAddExpense = expenseViewModel::startCreate,
                            onAddIncome = { incomeViewModel.startCreate() },
                            onEditExpense = expenseViewModel::startEdit,
                            onEditIncome = incomeViewModel::startEdit,
                            onDeleteExpense = expenseViewModel::requestDeleteById,
                            onDeleteIncome = incomeViewModel::requestDeleteById,
                            onOpenWallets = { openTab(TopLevelDestination.WALLETS) },
                        ),
                        snackbarHostState = snackbarHostState,
                    )
                    IncomeOverlays(viewModel = incomeViewModel, snackbarHostState = snackbarHostState)
                    ExpenseOverlays(viewModel = expenseViewModel, snackbarHostState = snackbarHostState)
                },
                reportsContent = { openBudgets ->
                    val budgetViewModel: BudgetViewModel = viewModel(factory = BudgetViewModel.factory(container.budgetUseCases))
                    val budgetState by budgetViewModel.uiState.collectAsStateWithLifecycle()
                    ReportsHome(budgetCard = { BudgetSummaryCard(uiState = budgetState, onOpen = openBudgets) })
                },
                budgetsContent = {
                    BudgetRoute(viewModel = viewModel(factory = BudgetViewModel.factory(container.budgetUseCases)))
                },
            )
        }
    }
}
