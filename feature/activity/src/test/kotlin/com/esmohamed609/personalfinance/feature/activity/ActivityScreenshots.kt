package com.esmohamed609.personalfinance.feature.activity

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.transaction.CategoryKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.saveScreenshot
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import com.esmohamed609.personalfinance.core.screenshot.setScreenshotContent
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Saves the combined Activity list, its summary, filters, details and states, in light and dark, to
 * build/screenshots/5-expenses. The expense form is in feature:expense's ExpenseScreenshots.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ActivityScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    /** For content with a receipt photo, which decodes off the main thread. */
    private fun shootWithImage(name: String, content: @Composable () -> Unit) {
        composeRule.setScreenshotContent(theme, content)
        Thread.sleep(1_500)
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.saveScreenshot(FEATURE, name, theme)
    }

    @Composable
    private fun Screen(
        state: ActivityUiState = ActivityUiState.Success(sampleResult(), hasActiveAccounts = true),
        filter: TransactionFilter = TransactionFilter(),
    ) = ActivityScreen(
        uiState = state,
        filter = filter,
        categories = sampleCategories(),
        accounts = sampleAccounts(),
        onQueryChange = {},
        onOpenFilter = {},
        onClearFilters = {},
        onAddExpense = {},
        onAddIncome = {},
        onItemClick = {},
        onOpenWallets = {},
        onRetry = {},
    )

    private fun filtered(filter: TransactionFilter) =
        ActivityUiState.Success(sampleResult(filter), hasActiveAccounts = true)

    @Test
    fun transactionList() = shoot("01-transactions") { Screen() }

    @Test
    fun expensesThisMonth() = shoot("02-expenses-this-month") {
        val filter = TransactionFilter(type = TransactionTypeFilter.EXPENSES, datePreset = DatePreset.THIS_MONTH)
        Screen(filtered(filter), filter)
    }

    @Test
    fun optionalSpending() = shoot("03-optional-spending") {
        val filter = TransactionFilter(type = TransactionTypeFilter.OPTIONAL)
        Screen(filtered(filter), filter)
    }

    @Test
    fun searchResults() = shoot("04-search") {
        val filter = TransactionFilter(query = "groceries")
        Screen(filtered(filter), filter)
    }

    @Test
    fun noResults() = shoot("05-no-results") {
        val filter = TransactionFilter(query = "airport", accountIds = setOf(3))
        Screen(filtered(filter), filter)
    }

    @Test
    fun empty() = shoot("06-empty") { Screen(ActivityUiState.Success(emptyResult(), hasActiveAccounts = true)) }

    @Test
    fun noAccounts() = shoot("07-no-accounts") { Screen(ActivityUiState.Success(emptyResult(), hasActiveAccounts = false)) }

    @Test
    fun loading() = shoot("08-loading") { Screen(ActivityUiState.Loading) }

    @Test
    fun error() = shoot("09-error") { Screen(ActivityUiState.Error) }

    @Test
    fun typeFilter() = shoot("10-type-filter") {
        Screen()
        TypeFilterSheet(selected = TransactionTypeFilter.EXPENSES, onSelect = {}, onDismissRequest = {})
    }

    @Test
    fun dateFilter() = shoot("11-date-filter") {
        Screen()
        DateFilterSheet(selected = DatePreset.THIS_MONTH, onSelect = {}, onDismissRequest = {})
    }

    @Test
    fun categoryFilter() = shoot("12-category-filter") {
        Screen()
        CategoryFilterSheet(
            categories = sampleCategories(),
            type = TransactionTypeFilter.ALL,
            selected = setOf(CategoryKey(TransactionKind.EXPENSE, 1), CategoryKey(TransactionKind.EXPENSE, 4)),
            onToggle = {},
            onClear = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun accountFilter() = shoot("13-account-filter") {
        Screen()
        AccountFilterSheet(accounts = sampleAccounts(), selected = setOf(2L), onToggle = {}, onClear = {}, onDismissRequest = {})
    }

    @Test
    fun expenseDetails() {
        val receipt = writeSampleReceipt(folder.root)
        val item = sampleTransactions(receipt).first { it.kind == TransactionKind.EXPENSE && it.id == 1L }
        shootWithImage("14-expense-details") {
            Screen()
            TransactionDetailsSheet(
                item = item,
                today = SampleToday,
                showReceiptFullScreen = false,
                onShowReceipt = {},
                onEdit = {},
                onDelete = {},
                onDismissRequest = {},
            )
        }
    }

    @Test
    fun receiptFullScreen() {
        val receipt = writeSampleReceipt(folder.root)
        val item = sampleTransactions(receipt).first { it.kind == TransactionKind.EXPENSE && it.id == 1L }
        shootWithImage("15-receipt") {
            Screen()
            TransactionDetailsSheet(
                item = item,
                today = SampleToday,
                showReceiptFullScreen = true,
                onShowReceipt = {},
                onEdit = {},
                onDelete = {},
                onDismissRequest = {},
            )
        }
    }

    @Test
    fun incomeDetails() = shoot("16-income-details") {
        val item = sampleTransactions().first { it.kind == TransactionKind.INCOME }
        Screen()
        TransactionDetailsSheet(
            item = item,
            today = SampleToday,
            showReceiptFullScreen = false,
            onShowReceipt = {},
            onEdit = {},
            onDelete = {},
            onDismissRequest = {},
        )
    }

    private companion object {
        const val FEATURE = "5-expenses"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
