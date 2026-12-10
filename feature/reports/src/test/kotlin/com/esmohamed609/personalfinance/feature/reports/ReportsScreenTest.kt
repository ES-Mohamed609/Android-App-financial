package com.esmohamed609.personalfinance.feature.reports

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsCalculator
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class ReportsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: ReportsUiState, onEvent: (String) -> Unit = {}) {
        Locale.setDefault(Locale.US)
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                ReportsScreen(
                    uiState = state,
                    onSelectPeriodType = { onEvent("type:$it") },
                    onPreviousPeriod = { onEvent("previous") },
                    onNextPeriod = { onEvent("next") },
                    onSelectCurrency = { onEvent("currency:$it") },
                    onOpenWallets = { onEvent("wallets") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    private fun success(type: ReportPeriodType = ReportPeriodType.MONTH) =
        ReportsUiState.Success(ReportsTestData.report(type), ReportsTestData.today, canGoForward = false)

    private fun scrollTo(tag: String) {
        composeRule.onNodeWithTag(ReportsTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun emptyStateSendsTheUserToWallets() {
        val events = mutableListOf<String>()
        val empty = AnalyticsCalculator.report(
            AnalyticsSnapshot.EMPTY,
            ReportPeriod.containing(ReportPeriodType.MONTH, ReportsTestData.today),
            ReportsTestData.today,
        )
        show(ReportsUiState.Success(empty, ReportsTestData.today, canGoForward = false)) { events += it }

        composeRule.onNodeWithText("Nothing to report yet").assertIsDisplayed()
        composeRule.onNodeWithText("Go to Wallets").performClick()
        assertEquals(listOf("wallets"), events)
    }

    @Test
    fun showsPeriodNetWorthAndMetrics() {
        val events = mutableListOf<String>()
        show(success()) { events += it }

        composeRule.onNodeWithTag(ReportsTestTags.PERIOD_TITLE).assertIsDisplayed().assertTextEquals("December 2026")
        composeRule.onNodeWithTag(ReportsTestTags.PERIOD_NEXT).assertIsNotEnabled()
        composeRule.onNodeWithTag(ReportsTestTags.NET_WORTH).assertIsDisplayed()
        scrollTo(ReportsTestTags.metric("income"))
        composeRule.onNodeWithText("Total income").assertIsDisplayed()

        composeRule.onNodeWithTag(ReportsTestTags.PERIOD_PREVIOUS).performClick()
        composeRule.onNodeWithTag(ReportsTestTags.periodType(ReportPeriodType.YEAR)).performClick()
        assertEquals(listOf("previous", "type:YEAR"), events)
    }

    @Test
    fun tappingABarShowsThatBucketsDetails() {
        show(success())
        scrollTo(ReportsTestTags.CHART_INCOME_EXPENSES)
        val detail = hasAnyAncestor(hasTestTag(ReportsTestTags.detail(ReportsTestTags.CHART_INCOME_EXPENSES)))
        composeRule.onNode(hasText("Total") and detail).assertIsDisplayed()

        // The first of five weekly bars is December 1 (a Tuesday) to Sunday the 6th.
        val plot = ReportsTestTags.plot(ReportsTestTags.CHART_INCOME_EXPENSES)
        scrollTo(plot)
        composeRule.onNodeWithTag(plot).performTouchInput { click(Offset(width * 0.1f, height * 0.4f)) }
        composeRule.waitForIdle()
        composeRule.onNode(hasText("1 – 6 Dec 2026") and detail).assertIsDisplayed()
    }

    @Test
    fun everyChartIsPresent() {
        show(success(ReportPeriodType.YEAR))
        listOf(
            ReportsTestTags.CHART_INCOME_EXPENSES,
            ReportsTestTags.CHART_CATEGORIES,
            ReportsTestTags.CHART_MONTHLY,
            ReportsTestTags.CHART_SAVINGS,
            ReportsTestTags.CHART_SAVINGS_RATE,
            ReportsTestTags.CHART_ACCOUNTS,
            ReportsTestTags.CHART_BUDGETS,
        ).forEach { tag ->
            scrollTo(tag)
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun errorOffersRetry() {
        val events = mutableListOf<String>()
        show(ReportsUiState.Error) { events += it }
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), events)
    }
}
