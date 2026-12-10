package com.esmohamed609.personalfinance.feature.reports

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsCalculator
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Saves every Reports section and state, in light and dark, to build/screenshots/11-reports. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ReportsScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) {
        Locale.setDefault(Locale.US)
        composeRule.screenshot(FEATURE, name, theme, content)
    }

    private fun success(type: ReportPeriodType = ReportPeriodType.MONTH) =
        ReportsUiState.Success(ReportsTestData.report(type), ReportsTestData.today, canGoForward = false)

    /** The report scrolled so that list item [firstItem] is at the top. */
    @Composable
    private fun Screen(state: ReportsUiState = success(), firstItem: Int = 0) = ReportsScreen(
        uiState = state,
        onSelectPeriodType = {},
        onPreviousPeriod = {},
        onNextPeriod = {},
        onSelectCurrency = {},
        onOpenWallets = {},
        onRetry = {},
        listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem),
    )

    // List items: 0 period, 1 net worth, 2 metrics, 3 income vs expenses, 4 categories,
    // 5 monthly spending, 6 savings growth, 7 savings rate, 8 accounts, 9 budgets.

    @Test
    fun overview() = shoot("01-overview") { Screen() }

    @Test
    fun metrics() = shoot("02-metrics") { Screen(firstItem = 2) }

    @Test
    fun incomeVsExpensesAndCategories() = shoot("03-income-expenses-categories") { Screen(firstItem = 3) }

    @Test
    fun trends() = shoot("04-monthly-and-savings") { Screen(firstItem = 5) }

    @Test
    fun savingsRateAndAccounts() = shoot("05-savings-rate-accounts") { Screen(firstItem = 7) }

    @Test
    fun budgets() = shoot("06-budgets") { Screen(firstItem = 8) }

    @Test
    fun yearly() = shoot("07-yearly") { Screen(success(ReportPeriodType.YEAR), firstItem = 3) }

    @Test
    fun weekly() = shoot("08-weekly") { Screen(success(ReportPeriodType.WEEK), firstItem = 3) }

    @Test
    fun empty() = shoot("09-empty") {
        val report = AnalyticsCalculator.report(
            AnalyticsSnapshot.EMPTY,
            ReportPeriod.containing(ReportPeriodType.MONTH, ReportsTestData.today),
            ReportsTestData.today,
        )
        Screen(ReportsUiState.Success(report, ReportsTestData.today, canGoForward = false))
    }

    @Test
    fun loading() = shoot("10-loading") { Screen(ReportsUiState.Loading) }

    @Test
    fun error() = shoot("11-error") { Screen(ReportsUiState.Error) }

    private companion object {
        const val FEATURE = "11-reports"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
