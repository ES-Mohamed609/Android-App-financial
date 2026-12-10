package com.esmohamed609.personalfinance.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardCalculator
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.CurrencyTotal
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 10)
    private val december = DashboardPeriod.Month(YearMonth.of(2026, 12))

    private fun account(id: Long, name: String, type: AccountType, balance: Long) = AccountWithBalance(
        Account(id, name, type, "EGP", balance, Instant.EPOCH, type.defaultIcon, type.defaultColor, isActive = true),
        balance,
    )

    private fun summary(withAccounts: Boolean = true): DashboardSummary {
        val accounts = if (withAccounts) {
            listOf(
                account(1, "Wallet", AccountType.CASH, 4_001_30),
                account(2, "Savings", AccountType.SAVINGS_ACCOUNT, 51_000_00),
            )
        } else {
            emptyList()
        }
        val overview = AccountsOverview(
            activeAccounts = accounts,
            archivedAccounts = emptyList(),
            totals = if (withAccounts) listOf(CurrencyTotal("EGP", 55_001_30, 2)) else emptyList(),
        )
        val entries = listOf(
            DashboardEntry("income:1", DashboardEntryKind.INCOME, 15_000_00, "EGP", LocalDate.of(2026, 12, 1), "December salary", "Salary", "Wallet", Instant.EPOCH),
            DashboardEntry("expense:1", DashboardEntryKind.EXPENSE, 3_250_75, "EGP", LocalDate.of(2026, 12, 4), "Groceries", "Food", "Wallet", Instant.EPOCH),
        )
        return DashboardCalculator.summarize(december, overview, entries)
    }

    private fun show(
        state: HomeUiState,
        hidden: Boolean = false,
        canGoForward: Boolean = false,
        period: DashboardPeriod = december,
        events: MutableList<String> = mutableListOf(),
    ) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                HomeScreen(
                    state = state,
                    period = period,
                    hidden = hidden,
                    isRefreshing = false,
                    animationKey = 0,
                    canGoForward = canGoForward,
                    onRefresh = { events += "refresh" },
                    onRetry = { events += "retry" },
                    actions = HomeActions(
                        onToggleHide = { events += "hide" },
                        onSelectMonthly = { events += "monthly" },
                        onSelectCustom = { events += "custom" },
                        onPreviousMonth = { events += "previous" },
                        onNextMonth = { events += "next" },
                        onOpenWallets = { events += "wallets" },
                        onOpenActivity = { events += "activity" },
                    ),
                )
            }
        }
    }

    private fun scrollTo(tag: String) {
        composeRule.onNodeWithTag(HomeTestTags.LIST).performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun countersSettleOnTheExactSummaryValues() {
        val s = summary()
        show(HomeUiState.Success(s, today))
        val balance = formatMoney(55_001_30, "EGP")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(balance).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag(HomeTestTags.TOTAL_BALANCE).assertTextEquals(formatMoney(55_001_30, "EGP"))
        composeRule.onNodeWithTag(HomeTestTags.PERIOD_LABEL).assertTextEquals("December 2026")
        scrollTo(HomeTestTags.SAVINGS_RATE)
        composeRule.onNode(hasText(formatMoney(15_000_00, "EGP")) and hasAnyAncestor(hasTestTag(HomeTestTags.INCOME))).assertExists()
        composeRule.onNode(hasText(formatMoney(3_250_75, "EGP")) and hasAnyAncestor(hasTestTag(HomeTestTags.EXPENSES))).assertExists()
        composeRule.onNode(hasText(formatMoney(51_000_00, "EGP")) and hasAnyAncestor(hasTestTag(HomeTestTags.SAVINGS))).assertExists()
        // (15000 - 3250.75) / 15000 = 78.33% -> 78
        assertEquals(78, s.savingsRate)
        composeRule.onNode(hasText("78%") and hasAnyAncestor(hasTestTag(HomeTestTags.SAVINGS_RATE))).assertExists()
    }

    @Test
    fun hiddenBalancesShowDotsAndToggleReportsBack() {
        val events = mutableListOf<String>()
        show(HomeUiState.Success(summary(), today), hidden = true, events = events)

        composeRule.onNodeWithTag(HomeTestTags.TOTAL_BALANCE).assertTextEquals("••••••")
        assertEquals(0, composeRule.onAllNodesWithText(formatMoney(55_001_30, "EGP")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag(HomeTestTags.HIDE_TOGGLE).performClick()
        assertEquals(listOf("hide"), events)
    }

    @Test
    fun periodControlsReportBackAndBlockFutureMonths() {
        val events = mutableListOf<String>()
        show(HomeUiState.Success(summary(), today), canGoForward = false, events = events)

        composeRule.onNodeWithTag(HomeTestTags.NEXT_MONTH).assertIsNotEnabled()
        composeRule.onNodeWithTag(HomeTestTags.PREVIOUS_MONTH).performClick()
        composeRule.onNodeWithTag(HomeTestTags.PERIOD_CUSTOM).performClick()
        assertEquals(listOf("previous", "custom"), events)
    }

    @Test
    fun recentTransactionsListThePeriodsEntries() {
        val events = mutableListOf<String>()
        show(HomeUiState.Success(summary(), today), events = events)

        scrollTo(HomeTestTags.RECENT)
        composeRule.onNodeWithTag(HomeTestTags.recentItem("expense:1")).assertExists()
        composeRule.onNodeWithText("+" + formatMoney(15_000_00, "EGP")).assertExists()
        composeRule.onNodeWithText("See all").performClick()
        assertEquals(listOf("activity"), events)
    }

    @Test
    fun withoutAccountsWelcomesAndPointsToWallets() {
        val events = mutableListOf<String>()
        show(HomeUiState.Success(summary(withAccounts = false), today), events = events)

        composeRule.onNodeWithTag(HomeTestTags.LIST).performScrollToNode(hasText("Welcome! Add your first account"))
        composeRule.onNodeWithText("Welcome! Add your first account").assertIsDisplayed()
        composeRule.onNodeWithTag(HomeTestTags.LIST).performScrollToNode(hasText("Go to Wallets"))
        composeRule.onNodeWithText("Go to Wallets").performClick()
        assertEquals(listOf("wallets"), events)
    }

    @Test
    fun errorOffersRetry() {
        val events = mutableListOf<String>()
        show(HomeUiState.Error, events = events)
        composeRule.onNodeWithText("Couldn't load your dashboard").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), events)
    }
}
