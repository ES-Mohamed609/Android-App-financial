package com.esmohamed609.personalfinance.core.data.recurring

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.RoomTransactionRunner
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.account.RoomAccountBalances
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRuleDraft
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RepositoryRecurringPoster
import com.esmohamed609.personalfinance.core.domain.recurring.RetryOccurrenceResult
import com.esmohamed609.personalfinance.core.domain.recurring.SaveRecurringRuleResult
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Recurring rules against a real Room database on disk: closing and reopening it, like reopening
 * the app, must never record a date twice.
 */
@RunWith(RobolectricTestRunner::class)
class RecurringRoomTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "recurring-test.db"
    private var today = LocalDate.of(2026, 12, 10)
    private val timeProvider = TimeProvider { today.atTime(8, 0).toInstant(ZoneOffset.UTC) }
    private lateinit var database: FinanceDatabase
    private lateinit var useCases: RecurringUseCases

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
        open()
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(dbName)
    }

    /** Opens the database and builds everything on top of it, as a fresh app process would. */
    private fun open() {
        database = Room.databaseBuilder(context, FinanceDatabase::class.java, dbName)
            .addCallback(FinanceDatabase.SeedCallback)
            .allowMainThreadQueries()
            .build()
        val accounts = OfflineAccountRepository(database.accountDao())
        val poster = RepositoryRecurringPoster(
            accounts = accounts,
            income = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao()),
            expenses = OfflineExpenseRepository(database.expenseDao(), database.expenseCategoryDao()),
            balances = RoomAccountBalances(database.accountDao()),
            timeProvider = timeProvider,
        )
        useCases = RecurringUseCases.create(
            repository = OfflineRecurringRepository(database.recurringDao()),
            accounts = accounts,
            categories = poster,
            poster = poster,
            runner = RoomTransactionRunner(database),
            timeProvider = timeProvider,
            zone = { ZoneOffset.UTC },
        )
    }

    private fun reopen() {
        database.close()
        open()
    }

    private suspend fun createAccount(opening: Long): Long = OfflineAccountRepository(database.accountDao()).createAccount(
        Account(
            id = 0, name = "Bank", type = AccountType.BANK_ACCOUNT, currencyCode = "EGP", openingBalance = opening,
            createdAt = timeProvider.now(), icon = AccountType.BANK_ACCOUNT.defaultIcon,
            color = AccountType.BANK_ACCOUNT.defaultColor, isActive = true,
        ),
    )

    private suspend fun createRule(type: RecurringType, accountId: Long, amount: String, start: LocalDate): Long {
        val categoryId = if (type == RecurringType.INCOME) {
            database.incomeCategoryDao().getCategories().first().id
        } else {
            database.expenseCategoryDao().getCategories().first { it.defaultKey == "SUBSCRIPTIONS" }.id
        }
        val result = useCases.saveRule(
            RecurringRuleDraft(
                name = if (type == RecurringType.INCOME) "Salary" else "Streaming",
                kind = if (type == RecurringType.INCOME) RecurringKind.SALARY else RecurringKind.SUBSCRIPTION,
                type = type, amountText = amount, accountId = accountId, categoryId = categoryId,
                unit = FrequencyUnit.MONTH, interval = 1, startDate = start, endDate = null,
            ),
        )
        return (result as SaveRecurringRuleResult.Saved).id
    }

    private suspend fun balance(accountId: Long) = database.accountDao().observeAccountsWithBalance().first()
        .first { it.account.id == accountId }.currentBalance

    @Test
    fun reopeningTheAppNeverDuplicatesRecords() = runTest {
        val accountId = createAccount(opening = 0)
        createRule(RecurringType.INCOME, accountId, "10000", start = LocalDate.of(2026, 10, 1))

        useCases.processor.runDue()
        repeat(3) {
            reopen()
            useCases.processor.runDue()
        }

        val incomes = database.incomeDao().observeIncomeDetails().first()
        assertEquals(3, incomes.size)
        assertEquals(
            listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 10, 1)).map { it.toEpochDay() },
            incomes.map { it.income.date },
        )
        assertEquals(3_000_000L, balance(accountId))

        today = LocalDate.of(2027, 1, 1)
        reopen()
        useCases.processor.runDue()
        useCases.processor.runDue()
        assertEquals(4, database.incomeDao().observeIncomeDetails().first().size)
    }

    @Test
    fun insufficientBalanceSkipsTheExpenseUntilRetried() = runTest {
        val accountId = createAccount(opening = 100_00)
        val ruleId = createRule(RecurringType.EXPENSE, accountId, "150", start = today)

        useCases.processor.runDue()
        assertEquals(0, database.expenseDao().countForAccount(accountId))
        assertEquals(100_00L, balance(accountId))
        val occurrence = useCases.observeOccurrences(ruleId).first().single()
        assertEquals(OccurrenceStatus.INSUFFICIENT_BALANCE, occurrence.status)
        assertEquals(1, useCases.observeRules().first().single().pendingRetryCount)

        createRule(RecurringType.INCOME, accountId, "100", start = today)
        useCases.processor.runDue()
        assertEquals(200_00L, balance(accountId))

        val retried = useCases.retryOccurrence(occurrence.id)
        assertEquals(RetryOccurrenceResult.Posted::class, retried::class)
        assertEquals(RetryOccurrenceResult.AlreadyPosted, useCases.retryOccurrence(occurrence.id))
        assertEquals(1, database.expenseDao().countForAccount(accountId))
        assertEquals(50_00L, balance(accountId))
    }

    @Test
    fun generatedRecordsMakeTheAccountArchiveOnlyAndCarryTheRuleName() = runTest {
        val accountId = createAccount(opening = 0)
        createRule(RecurringType.INCOME, accountId, "10", start = today)
        useCases.processor.runDue()
        val income = database.incomeDao().observeIncomeDetails().first().single().income
        assertEquals("Salary", income.description)
        assertEquals(1, database.recurringDao().countRulesForAccount(accountId))
    }
}
