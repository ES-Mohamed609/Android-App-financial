package com.esmohamed609.personalfinance.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.CurrencyTotal
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.saveScreenshot
import com.esmohamed609.personalfinance.core.screenshot.setScreenshotContent
import com.esmohamed609.personalfinance.feature.income.IncomeScreen
import com.esmohamed609.personalfinance.feature.income.IncomeUiState
import com.esmohamed609.personalfinance.feature.wallets.WalletsScreen
import com.esmohamed609.personalfinance.feature.wallets.WalletsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/**
 * Saves the whole app (top bar, tab content and bottom navigation) for each of the five tabs, plus
 * the theme picker, in light and dark, to build/screenshots/2-navigation.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class AppShellScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun showApp() = composeRule.setScreenshotContent(theme) {
        FinanceApp(
            themeMode = if (theme.isDark) ThemeMode.DARK else ThemeMode.LIGHT,
            onThemeModeChange = {},
            walletsContent = {
                WalletsScreen(
                    uiState = WalletsUiState.Success(SampleData.overview),
                    showArchived = false,
                    onAddAccount = {},
                    onAccountClick = {},
                    onToggleArchived = {},
                    onRetry = {},
                )
            },
            activityContent = {
                IncomeScreen(
                    uiState = IncomeUiState.Success(SampleData.incomeResult, hasActiveAccounts = true, today = SampleData.today),
                    filter = IncomeFilter(),
                    categories = SampleData.categories,
                    accounts = SampleData.accounts,
                    onQueryChange = {},
                    onOpenFilter = {},
                    onClearFilters = {},
                    onAddIncome = {},
                    onIncomeClick = {},
                    onOpenWallets = {},
                    onRetry = {},
                )
            },
        )
    }

    private fun tab(destination: TopLevelDestination, index: Int) {
        showApp()
        composeRule.onNodeWithTag(AppTestTags.navItem(destination)).performClick()
        composeRule.saveScreenshot(FEATURE, "0${index}-${destination.route}", theme)
    }

    @Test
    fun home() = tab(TopLevelDestination.HOME, 1)

    @Test
    fun activity() = tab(TopLevelDestination.ACTIVITY, 2)

    @Test
    fun wallets() = tab(TopLevelDestination.WALLETS, 3)

    @Test
    fun goals() = tab(TopLevelDestination.GOALS, 4)

    @Test
    fun reports() = tab(TopLevelDestination.REPORTS, 5)

    @Test
    fun themePicker() {
        showApp()
        composeRule.onNodeWithTag(AppTestTags.THEME_BUTTON).performClick()
        composeRule.saveScreenshot(FEATURE, "06-theme-picker", theme)
    }

    private companion object {
        const val FEATURE = "2-navigation"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}

/** A small, fixed data set so the Activity and Wallets tabs look like real use. */
private object SampleData {
    val today: LocalDate = LocalDate.of(2026, 12, 10)
    private val created = Instant.parse("2026-12-01T09:00:00Z")

    private fun account(id: Long, name: String, type: AccountType, balance: Long) = AccountWithBalance(
        account = Account(
            id = id,
            name = name,
            type = type,
            currencyCode = "EGP",
            openingBalance = 0,
            createdAt = created,
            icon = type.defaultIcon,
            color = type.defaultColor,
            isActive = true,
        ),
        currentBalance = balance,
    )

    val accounts = listOf(
        account(1, "Wallet", AccountType.CASH, 1_250_00),
        account(2, "CIB Payroll", AccountType.BANK_ACCOUNT, 48_300_50),
        account(3, "InstaPay", AccountType.INSTAPAY, 3_500_00),
    )

    val overview = AccountsOverview(
        activeAccounts = accounts,
        archivedAccounts = emptyList(),
        totals = listOf(CurrencyTotal("EGP", accounts.sumOf { it.currentBalance }, accounts.size)),
    )

    val categories = DefaultIncomeCategory.entries.mapIndexed { index, key -> IncomeCategory(index + 1L, key.defaultName, key) }

    private fun income(id: Long, amount: Long, categoryId: Long, accountId: Long, daysAgo: Long, description: String) =
        IncomeDetails(
            income = Income(
                id = id,
                amount = amount,
                currencyCode = "EGP",
                accountId = accountId,
                categoryId = categoryId,
                date = today.minusDays(daysAgo),
                description = description,
                notes = "",
                createdAt = created,
                updatedAt = created,
            ),
            category = categories.first { it.id == categoryId },
            accountName = accounts.first { it.account.id == accountId }.account.name,
            accountIsActive = true,
        )

    private val income = listOf(
        income(1, 2_000_00, 3, 1, 0, "Math lessons"),
        income(2, 3_500_00, 2, 3, 1, "Logo design"),
        income(3, 25_000_00, 1, 2, 9, "December salary"),
        income(4, 24_000_00, 1, 2, 39, "November salary"),
    )

    val incomeResult: IncomeListResult = run {
        val filtered = IncomeCalculator.filter(income, IncomeFilter(), today)
        IncomeListResult(filtered, IncomeCalculator.summarize(filtered, income, today), hasAnyIncome = true)
    }
}
