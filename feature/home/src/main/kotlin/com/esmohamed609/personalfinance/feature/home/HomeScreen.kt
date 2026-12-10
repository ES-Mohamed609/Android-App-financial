package com.esmohamed609.personalfinance.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import java.time.LocalDate

/** Stable test tags for the dashboard. */
object HomeTestTags {
    const val SCREEN = "home_screen"
    const val LIST = "home_list"
    const val TOTAL_BALANCE = "home_total_balance"
    const val HIDE_TOGGLE = "home_hide_toggle"
    const val INCOME = "home_income"
    const val EXPENSES = "home_expenses"
    const val SAVINGS = "home_savings"
    const val SAVINGS_RATE = "home_savings_rate"
    const val PERIOD_LABEL = "home_period_label"
    const val PERIOD_MONTHLY = "home_period_monthly"
    const val PERIOD_CUSTOM = "home_period_custom"
    const val PREVIOUS_MONTH = "home_previous_month"
    const val NEXT_MONTH = "home_next_month"
    const val CASH_FLOW = "home_cash_flow"
    const val BUDGETS = "home_budgets"
    const val RECENT = "home_recent"
    const val ACCOUNTS = "home_accounts"
    const val GOALS = "home_goals"
    fun recentItem(key: String) = "home_recent_$key"
    fun account(id: Long) = "home_account_$id"
}

/** Everything the screen can ask for. */
internal class HomeActions(
    val onToggleHide: () -> Unit = {},
    val onSelectMonthly: () -> Unit = {},
    val onSelectCustom: () -> Unit = {},
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onOpenWallets: () -> Unit = {},
    val onOpenActivity: () -> Unit = {},
)

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenWallets: () -> Unit,
    onOpenActivity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val hidden by viewModel.hideBalances.collectAsStateWithLifecycle()
    val refreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val animationKey by viewModel.animationKey.collectAsStateWithLifecycle()
    val showPicker by viewModel.showRangePicker.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        period = period,
        hidden = hidden,
        isRefreshing = refreshing,
        animationKey = animationKey,
        canGoForward = !viewModel.isLatestMonth(period),
        onRefresh = viewModel::refresh,
        onRetry = viewModel::retry,
        actions = HomeActions(
            onToggleHide = viewModel::toggleHideBalances,
            onSelectMonthly = viewModel::selectMonthly,
            onSelectCustom = { viewModel.showRangePicker(true) },
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onOpenWallets = onOpenWallets,
            onOpenActivity = onOpenActivity,
        ),
        modifier = modifier,
    )

    val success = state as? HomeUiState.Success
    if (showPicker && success != null) {
        DashboardRangeDialog(
            initial = period.range,
            today = success.today,
            onConfirm = viewModel::selectCustom,
            onDismissRequest = { viewModel.showRangePicker(false) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    state: HomeUiState,
    period: DashboardPeriod,
    hidden: Boolean,
    isRefreshing: Boolean,
    animationKey: Int,
    canGoForward: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().testTag(HomeTestTags.SCREEN)) {
        when (state) {
            HomeUiState.Loading -> LoadingState(
                message = stringResource(R.string.home_loading),
                modifier = Modifier.fillMaxSize(),
            )
            HomeUiState.Error -> ErrorState(
                title = stringResource(R.string.home_error_title),
                message = stringResource(R.string.home_error_message),
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            is HomeUiState.Success -> PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                Dashboard(
                    summary = state.summary,
                    today = state.today,
                    period = period,
                    hidden = hidden,
                    animationKey = animationKey,
                    canGoForward = canGoForward,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun Dashboard(
    summary: DashboardSummary,
    today: LocalDate,
    period: DashboardPeriod,
    hidden: Boolean,
    animationKey: Int,
    canGoForward: Boolean,
    actions: HomeActions,
) {
    val spacing = FinanceTheme.spacing
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 600.dp
        val kpiColumns = if (maxWidth >= 840.dp) 4 else 2
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1_200.dp)
                .testTag(HomeTestTags.LIST),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            item(key = "period") {
                PeriodBar(period = period, today = today, canGoForward = canGoForward, actions = actions)
            }
            item(key = "balance") {
                BalanceHero(summary = summary, hidden = hidden, animationKey = animationKey, onToggleHide = actions.onToggleHide)
            }
            if (!summary.hasAccounts) {
                item(key = "welcome") {
                    EmptyState(
                        title = stringResource(R.string.home_no_accounts_title),
                        message = stringResource(R.string.home_no_accounts_message),
                        actionText = stringResource(R.string.home_no_accounts_action),
                        onAction = actions.onOpenWallets,
                    )
                }
            }
            item(key = "kpis") {
                KpiGrid(summary = summary, hidden = hidden, animationKey = animationKey, columns = kpiColumns)
            }
            item(key = "flow_budget") {
                AdaptivePair(
                    wide = wide,
                    first = { CashFlowCard(summary, hidden, animationKey, Modifier.fillMaxWidth()) },
                    second = { BudgetCard(summary, hidden, animationKey, Modifier.fillMaxWidth()) },
                )
            }
            item(key = "accounts") {
                AccountsOverview(summary = summary, hidden = hidden, animationKey = animationKey, onManage = actions.onOpenWallets)
            }
            item(key = "recent_goals") {
                AdaptivePair(
                    wide = wide,
                    first = { RecentCard(summary, hidden, actions.onOpenActivity, Modifier.fillMaxWidth()) },
                    second = { GoalsCard(summary, hidden, animationKey, Modifier.fillMaxWidth()) },
                )
            }
        }
    }
}

/** Two cards side by side on wide screens, stacked on phones. */
@Composable
private fun AdaptivePair(
    wide: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    val gap = FinanceTheme.spacing.lg
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) { first() }
            Column(Modifier.weight(1f)) { second() }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            first()
            second()
        }
    }
}
