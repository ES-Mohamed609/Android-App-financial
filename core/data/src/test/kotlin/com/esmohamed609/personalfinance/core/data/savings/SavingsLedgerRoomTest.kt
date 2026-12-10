package com.esmohamed609.personalfinance.core.data.savings

import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.RoomTransactionRunner
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.account.RoomAccountBalances
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.data.transfer.OfflineTransferRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.domain.savings.DeleteGoalResult
import com.esmohamed609.personalfinance.core.domain.savings.GoalDraft
import com.esmohamed609.personalfinance.core.domain.savings.SaveGoalResult
import com.esmohamed609.personalfinance.core.domain.savings.SavingsCalculator
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementDraft
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementResult
import com.esmohamed609.personalfinance.core.domain.savings.SavingsUseCases
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Savings against real SQLite (in-memory Room) and the real transfer engine: deposits and
 * withdrawals move money between accounts and goal funds, are never income or expenses, keep total
 * wealth unchanged, and the goal history and balances come straight from the transfers table.
 * See docs/financial-rules.md.
 */
@RunWith(RobolectricTestRunner::class)
class SavingsLedgerRoomTest {

    private lateinit var database: FinanceDatabase
    private lateinit var accounts: AccountUseCases
    private lateinit var income: IncomeUseCases
    private lateinit var expenses: ExpenseUseCases
    private lateinit var activity: ObserveActivityUseCase
    private lateinit var savings: SavingsUseCases
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private var keys = 0

    private val noReceipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? = null
        override suspend fun prune(keep: Set<String>): Int = 0
    }

    @Before
    fun setUp() {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        val accountRepository = OfflineAccountRepository(database.accountDao())
        val incomeRepository = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
        val expenseRepository = OfflineExpenseRepository(database.expenseDao(), database.expenseCategoryDao())
        val balances = RoomAccountBalances(database.accountDao())
        val runner = RoomTransactionRunner(database)
        accounts = AccountUseCases.create(accountRepository, AccountHistoryChecker(emptyList()), timeProvider = { now })
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        expenses = ExpenseUseCases.create(expenseRepository, accountRepository, noReceipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        activity = ObserveActivityUseCase(incomeRepository, expenseRepository, income.clock)
        val engine = TransferEngine(
            transfers = OfflineTransferRepository(database.transferDao()),
            accounts = accountRepository,
            balances = balances,
            runner = runner,
            timeProvider = { now },
            zone = { ZoneOffset.UTC },
        )
        savings = SavingsUseCases.create(
            savingsRepository = OfflineSavingsRepository(database.savingsDao(), database.accountDao(), balances, runner),
            accountRepository = accountRepository,
            transferEngine = engine,
            timeProvider = { now },
            zone = { ZoneOffset.UTC },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun account(name: String, opening: Long = 0) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = opening)) as SaveAccountResult.Saved).id

    private suspend fun goal(name: String, target: String) =
        (savings.saveGoal(GoalDraft(name = name, targetAmountText = target, startDate = today.minusDays(10), targetDate = today.plusMonths(3))) as SaveGoalResult.Saved).id

    private suspend fun move(goalId: Long, type: SavingsMovementType, accountId: Long, amount: String, key: String = "k${keys++}") =
        savings.moveMoney(SavingsMovementDraft(goalId, type, accountId, amount, today, "", key))

    private suspend fun walletsTotal(): Long = accounts.observeOverview().first().totals.singleOrNull()?.amount ?: 0

    private suspend fun savedTotal(): Long = savings.observeOverview().first().totals.singleOrNull()?.saved ?: 0

    /** Sum of every account in the database, goal funds included. */
    private suspend fun ledgerTotal(): Long =
        database.accountDao().getAccounts().sumOf { database.accountDao().balanceOf(it.id)!! }

    @Test
    fun goalsKeepTheirMoneyInHiddenFundAccounts() = runTest {
        val id = goal("Emergency Fund", "10000")
        val stored = database.savingsDao().getGoal(id)!!
        val fund = database.accountDao().getAccount(stored.fundAccountId)!!
        assertEquals(AccountType.SAVINGS_FUND.name, fund.type)
        assertEquals("Emergency Fund", fund.name)
        assertTrue(accounts.observeOverview().first().activeAccounts.isEmpty())
    }

    @Test
    fun depositsAndWithdrawalsMoveMoneyAndKeepWealthUnchanged() = runTest {
        val cash = account("Cash", 5_000_00)
        val bank = account("Bank", 20_000_00)
        val emergency = goal("Emergency Fund", "10000")
        val laptop = goal("Laptop Fund", "30000")
        val wealth = walletsTotal() + savedTotal()
        assertEquals(25_000_00L, wealth)

        assertTrue(move(emergency, SavingsMovementType.DEPOSIT, cash, "1500.25") is SavingsMovementResult.Done)
        assertTrue(move(laptop, SavingsMovementType.DEPOSIT, bank, "8000") is SavingsMovementResult.Done)
        assertTrue(move(emergency, SavingsMovementType.WITHDRAWAL, bank, "500") is SavingsMovementResult.Done)

        assertEquals(3_499_75L, database.accountDao().balanceOf(cash))
        assertEquals(12_500_00L, database.accountDao().balanceOf(bank))
        val overview = savings.observeOverview().first()
        assertEquals(listOf(1_000_25L, 8_000_00L), overview.activeGoals.sortedBy { it.goal.id }.map { it.currentAmount })

        // Wallets show only spendable money; savings show the rest; together they are everything, once.
        assertEquals(15_999_75L, walletsTotal())
        assertEquals(9_000_25L, savedTotal())
        assertEquals(wealth, walletsTotal() + savedTotal())
        assertEquals(wealth, ledgerTotal())
    }

    @Test
    fun savingsAreNeverIncomeOrExpenses() = runTest {
        val cash = account("Cash")
        val salary = income.observeCategories().first().first().id
        assertTrue(income.saveIncome(IncomeDraft(null, "1000", cash, salary, today)) is SaveIncomeResult.Saved)
        val food = expenses.observeCategories().first().first().id
        assertTrue(expenses.saveExpense(ExpenseDraft(null, "200", cash, food, today, Necessity.ESSENTIAL)) is SaveExpenseResult.Saved)
        val before = activity(MutableStateFlow(TransactionFilter())).first()

        val id = goal("Travel Fund", "5000")
        move(id, SavingsMovementType.DEPOSIT, cash, "600")
        move(id, SavingsMovementType.WITHDRAWAL, cash, "100")

        val after = activity(MutableStateFlow(TransactionFilter())).first()
        assertEquals(before.items, after.items)
        assertEquals(1_000_00L, after.summary.earned)
        assertEquals(200_00L, after.summary.spent)
        assertEquals(300_00L, database.accountDao().balanceOf(cash))
        assertEquals(
            listOf(TransferPurpose.SAVINGS_DEPOSIT.name, TransferPurpose.SAVINGS_WITHDRAWAL.name),
            database.transferDao().getAll().map { it.purpose },
        )
    }

    @Test
    fun fundAccountsCantReceiveIncomeOrPayExpenses() = runTest {
        val id = goal("Investment Fund", "1000")
        val fund = database.savingsDao().getGoal(id)!!.fundAccountId
        val salary = income.observeCategories().first().first().id
        assertTrue(income.saveIncome(IncomeDraft(null, "10", fund, salary, today)) is SaveIncomeResult.Invalid)
        val food = expenses.observeCategories().first().first().id
        assertTrue(expenses.saveExpense(ExpenseDraft(null, "10", fund, food, today, Necessity.ESSENTIAL)) is SaveExpenseResult.Invalid)
        assertEquals(0L, database.accountDao().balanceOf(fund))
    }

    @Test
    fun overdraftsAreRefusedAndNothingIsWritten() = runTest {
        val cash = account("Cash", 100_00)
        val id = goal("Personal Savings", "1000")
        val deposit = move(id, SavingsMovementType.DEPOSIT, cash, "100.01") as SavingsMovementResult.Invalid
        assertEquals(setOf(SavingsMovementError.INSUFFICIENT_FUNDS), deposit.errors)
        assertEquals(100_00L, deposit.available)
        move(id, SavingsMovementType.DEPOSIT, cash, "40")
        val withdraw = move(id, SavingsMovementType.WITHDRAWAL, cash, "40.01") as SavingsMovementResult.Invalid
        assertEquals(setOf(SavingsMovementError.EXCEEDS_SAVED), withdraw.errors)
        assertEquals(40_00L, withdraw.available)
        assertEquals(1, database.transferDao().getAll().size)
    }

    @Test
    fun sameKeyMovesMoneyOnce() = runTest {
        val cash = account("Cash", 100_00)
        val id = goal("Emergency Fund", "1000")
        move(id, SavingsMovementType.DEPOSIT, cash, "10", key = "goal-form-1")
        move(id, SavingsMovementType.DEPOSIT, cash, "10", key = "goal-form-1")
        assertEquals(1, database.transferDao().getAll().size)
        assertEquals(90_00L, database.accountDao().balanceOf(cash))
    }

    @Test
    fun historyAndStatusComeFromTheLedger() = runTest {
        val cash = account("Cash", 1_000_00)
        val bank = account("Bank")
        val id = goal("Laptop Fund", "500")
        move(id, SavingsMovementType.DEPOSIT, cash, "300")
        move(id, SavingsMovementType.WITHDRAWAL, bank, "50")
        val done = move(id, SavingsMovementType.DEPOSIT, cash, "250") as SavingsMovementResult.Done
        assertTrue(done.justCompleted)
        assertEquals(GoalStatus.COMPLETED.name, database.savingsDao().getGoal(id)!!.status)

        val details = savings.observeGoalDetails(id).first()!!
        assertEquals(listOf(SavingsMovementType.DEPOSIT, SavingsMovementType.WITHDRAWAL, SavingsMovementType.DEPOSIT), details.movements.map { it.type })
        assertEquals(listOf(25_000L, 5_000L, 30_000L), details.movements.map { it.amount })
        assertEquals(listOf("Cash", "Bank", "Cash"), details.movements.map { it.accountName })
        assertEquals(50_000L, details.progress.currentAmount)
        assertEquals(100, details.progress.percent)
        assertEquals(SavingsCalculator.balanceOf(details.movements), details.progress.currentAmount)
        assertTrue(SavingsCalculator.neverOverdrawn(details.movements))
    }

    @Test
    fun deletingIsOnlyForUnusedGoalsAndRemovesTheFund() = runTest {
        val cash = account("Cash", 100_00)
        val unused = goal("Unused", "10")
        val unusedFund = database.savingsDao().getGoal(unused)!!.fundAccountId
        assertEquals(DeleteGoalResult.Deleted, savings.deleteGoal(unused))
        assertNull(database.savingsDao().getGoal(unused))
        assertNull(database.accountDao().getAccount(unusedFund))

        val used = goal("Used", "10")
        move(used, SavingsMovementType.DEPOSIT, cash, "5")
        move(used, SavingsMovementType.WITHDRAWAL, cash, "5")
        assertEquals(DeleteGoalResult.HasHistory, savings.deleteGoal(used))
        assertTrue(savings.archiveGoal(used))
        assertEquals(GoalStatus.ARCHIVED.name, database.savingsDao().getGoal(used)!!.status)
        assertEquals(100_00L, ledgerTotal())
    }
}
