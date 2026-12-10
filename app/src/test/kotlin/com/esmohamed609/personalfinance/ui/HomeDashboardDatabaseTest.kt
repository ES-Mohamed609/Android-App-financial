package com.esmohamed609.personalfinance.ui

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.IncomeDashboardSource
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.feature.home.HomeRoute
import com.esmohamed609.personalfinance.feature.home.HomeTestTags
import com.esmohamed609.personalfinance.feature.home.HomeViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The Home screen end to end: data seeded into Room, figures on screen compared with SQL sums over
 * the same tables.
 */
@RunWith(AndroidJUnit4::class)
class HomeDashboardDatabaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: FinanceDatabase
    private lateinit var dashboard: DashboardUseCases
    private val now = Instant.parse("2026-12-10T12:00:00Z")

    @Before
    fun setUp() = runBlocking {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val incomeRepository = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
        val accountRepository = OfflineAccountRepository(database.accountDao())
        val accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(IncomeAccountHistorySource(incomeRepository))),
            timeProvider = { now },
        )
        val income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        dashboard = DashboardUseCases.create(
            accountRepository,
            listOf(IncomeDashboardSource(incomeRepository)),
            timeProvider = { now },
            zone = { ZoneOffset.UTC },
        )

        suspend fun account(name: String, type: AccountType, opening: Long) =
            (accounts.saveAccount(AccountDraft(name = name, type = type, currencyCode = "EGP", openingBalance = opening)) as SaveAccountResult.Saved).id
        val wallet = account("Wallet", AccountType.CASH, 750_25)
        val savings = account("Savings", AccountType.SAVINGS_ACCOUNT, 10_000_00)
        val salary = income.observeCategories().first().first().id
        income.saveIncome(IncomeDraft(null, "12000", wallet, salary, LocalDate.of(2026, 12, 1), "Salary"))
        income.saveIncome(IncomeDraft(null, "333.33", savings, salary, LocalDate.of(2026, 12, 8), "Interest"))
        income.saveIncome(IncomeDraft(null, "9000", wallet, salary, LocalDate.of(2026, 11, 1), "Old salary"))
        Unit
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun sqlLong(sql: String, vararg args: Any): Long =
        database.openHelper.readableDatabase.query(sql, args).use { it.moveToFirst(); it.getLong(0) }

    private fun showHome(): MutableList<Boolean> {
        val saved = mutableListOf<Boolean>()
        val hidden = MutableStateFlow(false)
        val viewModel = HomeViewModel(dashboard, hidden) { value ->
            saved += value
            hidden.value = value
        }
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                HomeRoute(viewModel = viewModel, onOpenWallets = {}, onOpenActivity = {})
            }
        }
        return saved
    }

    private fun waitForText(text: String, insideTag: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(insideTag)))
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodes(hasText(text) and hasTestTag(insideTag)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun screenShowsTheDatabaseTotals() {
        val balance = sqlLong(
            """
            SELECT SUM(a.opening_balance + COALESCE((SELECT SUM(i.amount) FROM incomes i WHERE i.account_id = a.id), 0))
            FROM accounts a WHERE a.is_active = 1
            """,
        )
        val decemberIncome = sqlLong(
            "SELECT SUM(amount) FROM incomes WHERE date BETWEEN ? AND ?",
            LocalDate.of(2026, 12, 1).toEpochDay(),
            LocalDate.of(2026, 12, 31).toEpochDay(),
        )
        val savings = sqlLong(
            """
            SELECT SUM(a.opening_balance + COALESCE((SELECT SUM(i.amount) FROM incomes i WHERE i.account_id = a.id), 0))
            FROM accounts a WHERE a.type = 'SAVINGS_ACCOUNT' AND a.is_active = 1
            """,
        )
        // Hand-checked: 750.25 + 12000 + 9000 + 10000 + 333.33
        assertEquals(32_083_58L, balance)
        assertEquals(12_333_33L, decemberIncome)
        assertEquals(10_333_33L, savings)

        showHome()

        waitForText(Money.format(balance, "EGP"), HomeTestTags.TOTAL_BALANCE)
        composeRule.onNodeWithTag(HomeTestTags.LIST).performScrollToNode(hasTestTag(HomeTestTags.SAVINGS_RATE))
        waitForText(Money.format(decemberIncome, "EGP"), HomeTestTags.INCOME)
        waitForText(Money.format(savings, "EGP"), HomeTestTags.SAVINGS)
        // No expenses yet, so everything earned was kept.
        waitForText("100%", HomeTestTags.SAVINGS_RATE)
    }

    @Test
    fun previousMonthShowsItsOwnIncomeAndHideTogglePersists() {
        val saved = showHome()
        waitForText(Money.format(12_333_33, "EGP"), HomeTestTags.INCOME)

        composeRule.onNodeWithTag(HomeTestTags.PREVIOUS_MONTH).performClick()
        val november = sqlLong(
            "SELECT SUM(amount) FROM incomes WHERE date BETWEEN ? AND ?",
            LocalDate.of(2026, 11, 1).toEpochDay(),
            LocalDate.of(2026, 11, 30).toEpochDay(),
        )
        assertEquals(9_000_00L, november)
        waitForText(Money.format(november, "EGP"), HomeTestTags.INCOME)

        composeRule.onNodeWithTag(HomeTestTags.LIST).performScrollToNode(hasTestTag(HomeTestTags.HIDE_TOGGLE))
        composeRule.onNodeWithTag(HomeTestTags.HIDE_TOGGLE).performClick()
        waitForText("••••••", HomeTestTags.TOTAL_BALANCE)
        assertEquals(listOf(true), saved)
    }
}
