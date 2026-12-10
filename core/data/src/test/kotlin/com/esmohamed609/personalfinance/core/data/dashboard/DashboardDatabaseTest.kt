package com.esmohamed609.personalfinance.core.data.dashboard

import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.domain.dashboard.IncomeDashboardSource
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Dashboard figures against a seeded in-memory Room database. Every expected value is computed
 * with an independent SQL query over the same tables, not with the dashboard's own math.
 */
@RunWith(RobolectricTestRunner::class)
class DashboardDatabaseTest {

    private lateinit var database: FinanceDatabase
    private lateinit var income: IncomeUseCases
    private lateinit var accounts: AccountUseCases
    private lateinit var dashboard: DashboardUseCases
    private val now = Instant.parse("2026-12-10T12:00:00Z")

    @Before
    fun setUp() {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val incomeRepository = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
        val accountRepository = OfflineAccountRepository(database.accountDao())
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(IncomeAccountHistorySource(incomeRepository))),
            timeProvider = { now },
        )
        dashboard = DashboardUseCases.create(
            accountRepository,
            listOf(IncomeDashboardSource(incomeRepository)),
            timeProvider = { now },
            zone = { ZoneOffset.UTC },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun account(name: String, type: AccountType, opening: Long, currency: String = "EGP") =
        (accounts.saveAccount(AccountDraft(name = name, type = type, currencyCode = currency, openingBalance = opening)) as SaveAccountResult.Saved).id

    private suspend fun category(key: DefaultIncomeCategory) =
        income.observeCategories().first().first { it.defaultKey == key }.id

    private suspend fun addIncome(amount: String, accountId: Long, date: LocalDate, key: DefaultIncomeCategory = DefaultIncomeCategory.SALARY) {
        val result = income.saveIncome(IncomeDraft(null, amount, accountId, category(key), date, "Income $amount"))
        check(result is SaveIncomeResult.Saved) { "seed failed: $result" }
    }

    private fun sqlLong(sql: String, vararg args: Any): Long =
        database.openHelper.readableDatabase.query(sql, args).use { cursor ->
            cursor.moveToFirst()
            cursor.getLong(0)
        }

    private suspend fun summary(period: DashboardPeriod): DashboardSummary =
        dashboard.observeDashboard(MutableStateFlow(period)).first()

    /** The incomes.date column stores epoch days. */
    private fun epochDay(date: LocalDate) = date.toEpochDay()

    private suspend fun seed(): Map<String, Long> {
        val wallet = account("Wallet", AccountType.CASH, opening = 1_500_75)
        val bank = account("Bank", AccountType.BANK_ACCOUNT, opening = 20_000_00)
        val savings = account("Savings", AccountType.SAVINGS_ACCOUNT, opening = 50_000_00)
        val dollars = account("Dollars", AccountType.BANK_ACCOUNT, opening = 300_00, currency = "USD")
        val old = account("Old", AccountType.CASH, opening = 999_00)
        addIncome("100", old, LocalDate.of(2026, 12, 2))
        accounts.archiveAccount(old)

        addIncome("15000", bank, LocalDate.of(2026, 12, 1))
        addIncome("2,500.50", wallet, LocalDate.of(2026, 12, 9), DefaultIncomeCategory.FREELANCING)
        addIncome("0.05", wallet, LocalDate.of(2026, 12, 31))
        addIncome("1000", savings, LocalDate.of(2026, 12, 5), DefaultIncomeCategory.GIFTS)
        addIncome("12000", bank, LocalDate.of(2026, 11, 1))
        addIncome("40", dollars, LocalDate.of(2026, 12, 3))
        return mapOf("wallet" to wallet, "bank" to bank, "savings" to savings, "dollars" to dollars, "old" to old)
    }

    @Test
    fun monthlyFiguresMatchSql() = runTest {
        val ids = seed()
        val december = DashboardPeriod.Month(YearMonth.of(2026, 12))
        val result = summary(december)

        val incomeSql = """
            SELECT COALESCE(SUM(i.amount), 0) FROM incomes i
            WHERE i.currency_code = 'EGP' AND i.date BETWEEN ? AND ?
        """
        val expectedIncome = sqlLong(incomeSql, epochDay(LocalDate.of(2026, 12, 1)), epochDay(LocalDate.of(2026, 12, 31)))
        val expectedBalance = sqlLong(
            """
            SELECT SUM(a.opening_balance + COALESCE((SELECT SUM(i.amount) FROM incomes i WHERE i.account_id = a.id), 0))
            FROM accounts a WHERE a.is_active = 1 AND a.currency_code = 'EGP'
            """,
        )
        val expectedSavings = sqlLong(
            """
            SELECT a.opening_balance + COALESCE((SELECT SUM(i.amount) FROM incomes i WHERE i.account_id = a.id), 0)
            FROM accounts a WHERE a.id = ?
            """,
            ids.getValue("savings"),
        )

        assertEquals("EGP", result.currencyCode)
        // Hand-checked too: 15000 + 2500.50 + 0.05 + 1000 + 100 (archived account) = 18600.55
        assertEquals(18_600_55L, expectedIncome)
        assertEquals(expectedIncome, result.income)
        assertEquals(0L, result.expenses)
        assertEquals(expectedIncome, result.netSavings)
        assertEquals(100, result.savingsRate)
        // Archived account excluded: (1500.75 + 2500.55) + (20000 + 15000 + 12000) + (50000 + 1000)
        assertEquals(102_001_30L, expectedBalance)
        assertEquals(expectedBalance, result.totalBalance)
        assertEquals(51_000_00L, expectedSavings)
        assertEquals(expectedSavings, result.totalSavings)
        assertEquals(listOf("USD" to 340_00L), result.otherBalances.map { it.currencyCode to it.amount })
        // November had 12000 in EGP: (18600.55 - 12000) / 12000 = 55.0% -> 55
        assertEquals(55, result.incomeChange)
        assertEquals(result.income, result.cashFlow.sumOf { it.income })
        assertEquals(31, result.cashFlow.size)
        assertEquals(LocalDate.of(2026, 12, 31), result.recent.first().date)
        assertEquals(3, result.accounts.count { it.account.currencyCode == "EGP" })
        assertEquals(
            result.totalBalance,
            result.accounts.filter { it.account.currencyCode == "EGP" }.sumOf { it.currentBalance },
        )
    }

    @Test
    fun customRangeMatchesSql() = runTest {
        seed()
        val start = LocalDate.of(2026, 11, 1)
        val end = LocalDate.of(2026, 12, 5)
        val result = summary(DashboardPeriod.Custom(start, end))

        val expected = sqlLong(
            "SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE currency_code = 'EGP' AND date BETWEEN ? AND ?",
            epochDay(start),
            epochDay(end),
        )
        // 12000 + 100 + 15000 + 1000
        assertEquals(28_100_00L, expected)
        assertEquals(expected, result.income)
        assertEquals(35, result.cashFlow.size)
    }

    @Test
    fun emptyDatabaseShowsZeroes() = runTest {
        val result = summary(DashboardPeriod.Month(YearMonth.of(2026, 12)))
        assertEquals(0L, result.totalBalance)
        assertEquals(0L, result.income)
        assertEquals(null, result.savingsRate)
        assertEquals(emptyList<Any>(), result.recent)
    }
}
