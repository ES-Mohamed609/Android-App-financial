package com.esmohamed609.personalfinance.core.data.transfer

import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.RoomTransactionRunner
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.account.RoomAccountBalances
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.account.AccountValidationError
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEdit
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRepository
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest
import com.esmohamed609.personalfinance.core.domain.transfer.TransferResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
 * Financial consistency suite against real SQLite (in-memory Room): transfers move money between
 * balances, never count as income or expenses, are atomic, roll back on database failure, and run
 * once per idempotency key. See docs/financial-rules.md.
 */
@RunWith(RobolectricTestRunner::class)
class TransferLedgerRoomTest {

    private lateinit var database: FinanceDatabase
    private lateinit var transferRepository: OfflineTransferRepository
    private lateinit var accounts: AccountUseCases
    private lateinit var income: IncomeUseCases
    private lateinit var expenses: ExpenseUseCases
    private lateinit var activity: ObserveActivityUseCase
    private lateinit var engine: TransferEngine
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
        transferRepository = OfflineTransferRepository(database.transferDao())
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(
                listOf(
                    IncomeAccountHistorySource(incomeRepository),
                    ExpenseAccountHistorySource(expenseRepository),
                    TransferAccountHistorySource(transferRepository),
                ),
            ),
            timeProvider = { now },
        )
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        expenses = ExpenseUseCases.create(expenseRepository, accountRepository, noReceipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        activity = ObserveActivityUseCase(incomeRepository, expenseRepository, income.clock)
        engine = engineWith(transferRepository, RoomTransactionRunner(database))
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun engineWith(repository: TransferRepository, runner: TransactionRunner) = TransferEngine(
        transfers = repository,
        accounts = OfflineAccountRepository(database.accountDao()),
        balances = RoomAccountBalances(database.accountDao()),
        runner = runner,
        timeProvider = { now },
        zone = { ZoneOffset.UTC },
    )

    private suspend fun account(name: String, opening: Long = 0, currency: String = "EGP") =
        (
            accounts.saveAccount(
                AccountDraft(name = name, type = AccountType.CASH, currencyCode = currency, openingBalance = opening),
            ) as SaveAccountResult.Saved
            ).id

    private suspend fun balance(id: Long): Long =
        accounts.observeOverview().first().let { it.activeAccounts + it.archivedAccounts }
            .first { it.account.id == id }.currentBalance

    private suspend fun total(): Long = accounts.observeOverview().first().totals.single().amount

    private fun request(from: Long, to: Long, amount: Long, key: String = "k${keys++}") =
        TransferRequest(from, to, amount, today, "", key)

    private suspend fun transfer(from: Long, to: Long, amount: Long): Transfer =
        (engine.execute(request(from, to, amount)) as TransferResult.Executed).transfer

    @Test
    fun transferMovesBalancesAndKeepsTheTotal() = runTest {
        val cash = account("Cash", 1_000_00)
        val bank = account("Bank", 200_00)

        transfer(cash, bank, 250_50)

        assertEquals(749_50L, balance(cash))
        assertEquals(450_50L, balance(bank))
        assertEquals(1_200_00L, total())
        // The single-account query and the list query use the same formula.
        assertEquals(749_50L, database.accountDao().balanceOf(cash))
        assertEquals(450_50L, database.accountDao().balanceOf(bank))
        assertNull(database.accountDao().balanceOf(999))
    }

    @Test
    fun transfersAreNeverIncomeOrExpenses() = runTest {
        val cash = account("Cash", 0)
        val bank = account("Bank", 0)
        val salary = income.observeCategories().first().first().id
        assertTrue(income.saveIncome(IncomeDraft(null, "1000", cash, salary, today)) is SaveIncomeResult.Saved)
        val food = expenses.observeCategories().first().first().id
        assertTrue(expenses.saveExpense(ExpenseDraft(null, "200", cash, food, today, Necessity.ESSENTIAL)) is SaveExpenseResult.Saved)
        val before = activity(MutableStateFlow(TransactionFilter())).first()

        transfer(cash, bank, 500_00)
        transfer(bank, cash, 100_00)

        val after = activity(MutableStateFlow(TransactionFilter())).first()
        assertEquals(before.items, after.items)
        assertEquals(1_000_00L, after.summary.earned)
        assertEquals(200_00L, after.summary.spent)
        assertEquals(800_00L, after.summary.net)
        assertEquals(400_00L, balance(cash))
        assertEquals(400_00L, balance(bank))
        assertEquals(800_00L, total())
    }

    @Test
    fun insufficientBalanceCountsIncomeAndExpenses() = runTest {
        val cash = account("Cash", 50_00)
        val bank = account("Bank", 0)
        val salary = income.observeCategories().first().first().id
        income.saveIncome(IncomeDraft(null, "30", cash, salary, today))
        val food = expenses.observeCategories().first().first().id
        expenses.saveExpense(ExpenseDraft(null, "20", cash, food, today, Necessity.ESSENTIAL))

        assertEquals(TransferResult.InsufficientFunds(cash, 60_00, 60_01), engine.execute(request(cash, bank, 60_01)))
        assertTrue(engine.execute(request(cash, bank, 60_00)) is TransferResult.Executed)
        assertEquals(0L, balance(cash))
    }

    @Test
    fun sameKeyIsStoredOnce() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)

        val first = engine.execute(request(cash, bank, 10_00, key = "recurring:4:2026-12-01")) as TransferResult.Executed
        val again = engine.execute(request(cash, bank, 10_00, key = "recurring:4:2026-12-01"))

        assertEquals(TransferResult.Duplicate(first.transfer), again)
        assertEquals(1, database.transferDao().getAll().size)
        assertEquals(90_00L, balance(cash))
    }

    @Test
    fun concurrentDoubleSubmitMovesMoneyOnce() = runBlocking {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)

        val results = (1..8).map { async { engine.execute(request(cash, bank, 30_00, key = "double-tap")) } }.awaitAll()

        assertEquals(1, results.count { it is TransferResult.Executed })
        assertEquals(7, results.count { it is TransferResult.Duplicate })
        assertEquals(1, database.transferDao().getAll().size)
        assertEquals(70_00L, balance(cash))
        assertEquals(30_00L, balance(bank))
    }

    @Test
    fun concurrentTransfersCannotOverdrawTogether() = runBlocking {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)

        // Each alone fits; together they don't. Serialized transactions let exactly one through.
        val results = (1..2).map { n -> async { engine.execute(request(cash, bank, 60_00, key = "parallel-$n")) } }.awaitAll()

        assertEquals(1, results.count { it is TransferResult.Executed })
        assertEquals(1, results.count { it is TransferResult.InsufficientFunds })
        assertEquals(40_00L, balance(cash))
    }

    @Test
    fun uniqueIndexBlocksADuplicateKeyEvenWithoutTheLookup() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        val stored = transfer(cash, bank, 10_00)
        // The first lookup misses, as if two requests raced past it; later lookups work.
        var lookups = 0
        val forgetful = object : TransferRepository by transferRepository {
            override suspend fun getByIdempotencyKey(key: String): Transfer? =
                if (lookups++ == 0) null else transferRepository.getByIdempotencyKey(key)
        }
        val racing = engineWith(forgetful, RoomTransactionRunner(database))

        val result = racing.execute(request(cash, bank, 10_00, key = stored.idempotencyKey))

        // The unique index rejected the insert, the transaction rolled back, and the engine
        // reported the transfer that already used the key.
        assertEquals(TransferResult.Duplicate(stored), result)
        assertEquals(1, database.transferDao().getAll().size)
        assertEquals(90_00L, balance(cash))
    }

    @Test
    fun databaseFailureAfterTheWriteRollsEverythingBack() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        val failing = object : TransferRepository by transferRepository {
            override suspend fun insert(transfer: Transfer): Long {
                transferRepository.insert(transfer) // the row is written inside the transaction…
                throw IllegalStateException("disk I/O error") // …and then the database fails
            }
        }

        val result = engineWith(failing, RoomTransactionRunner(database)).execute(request(cash, bank, 40_00, key = "fails"))

        assertTrue(result is TransferResult.Failed)
        assertTrue(database.transferDao().getAll().isEmpty())
        assertEquals(100_00L, balance(cash))
        assertEquals(0L, balance(bank))
        // The key was not burned: the same request succeeds once the database works again.
        assertTrue(engine.execute(request(cash, bank, 40_00, key = "fails")) is TransferResult.Executed)
        assertEquals(60_00L, balance(cash))
    }

    @Test
    fun failedEditAndDeleteLeaveTheTransferUntouched() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        val stored = transfer(cash, bank, 10_00)
        val failing = object : TransferRepository by transferRepository {
            override suspend fun update(transfer: Transfer): Boolean {
                transferRepository.update(transfer)
                throw IllegalStateException("disk full")
            }

            override suspend fun delete(id: Long): Boolean {
                transferRepository.delete(id)
                throw IllegalStateException("disk full")
            }
        }
        val broken = engineWith(failing, RoomTransactionRunner(database))

        assertTrue(broken.edit(TransferEdit(stored.id, cash, bank, 70_00, today)) is TransferResult.Failed)
        assertTrue(broken.delete(stored.id) is TransferResult.Failed)

        assertEquals(listOf(stored), database.transferDao().getAll().map { it.toModel() })
        assertEquals(90_00L, balance(cash))
        assertEquals(10_00L, balance(bank))
    }

    @Test
    fun editAndDeleteKeepBalancesConsistent() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        val wallet = account("Wallet", 0)
        val stored = transfer(cash, bank, 10_00)

        assertTrue(engine.edit(TransferEdit(stored.id, cash, wallet, 35_00, today.minusDays(2), "fixed")) is TransferResult.Executed)
        assertEquals(65_00L, balance(cash))
        assertEquals(0L, balance(bank))
        assertEquals(35_00L, balance(wallet))
        val edited = transferRepository.getTransfer(stored.id)!!
        assertEquals(stored.idempotencyKey, edited.idempotencyKey)
        assertEquals("fixed", edited.notes)

        val deleted = (engine.delete(stored.id) as TransferResult.Deleted).transfer
        assertEquals(100_00L, balance(cash))
        assertEquals(0L, balance(wallet))

        assertEquals(TransferResult.Executed(deleted), engine.restore(deleted))
        assertEquals(deleted, transferRepository.getTransfer(stored.id))
        assertEquals(100_00L, total())
    }

    @Test
    fun deletingIsRefusedWhenTheDestinationAlreadySpentTheMoney() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        val stored = transfer(cash, bank, 50_00)
        val food = expenses.observeCategories().first().first().id
        expenses.saveExpense(ExpenseDraft(null, "45", bank, food, today, Necessity.ESSENTIAL))

        assertEquals(TransferResult.InsufficientFunds(bank, 5_00, 50_00), engine.delete(stored.id))
        assertEquals(1, database.transferDao().getAll().size)
    }

    @Test
    fun historyListsTransfersWithAccountNamesNewestFirst() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        engine.execute(TransferRequest(cash, bank, 5_00, today.minusDays(3), "older", "a"))
        // Savings purposes need a goal fund on one side (see SavingsLedgerRoomTest), so this is a plain transfer.
        engine.execute(TransferRequest(bank, cash, 1_00, today, "newer", "b"))

        val history = transferRepository.observeTransferDetails().first()

        assertEquals(listOf("newer", "older"), history.map { it.transfer.notes })
        assertEquals("Bank", history[0].fromAccountName)
        assertEquals("Cash", history[0].toAccountName)
        assertEquals(TransferPurpose.TRANSFER, history[0].transfer.purpose)
    }

    @Test
    fun accountsWithTransfersCanOnlyBeArchivedAndKeepTheirCurrency() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        transfer(cash, bank, 1_00)

        assertEquals(DeleteAccountResult.HasHistory, accounts.deleteAccount(bank))
        val changeCurrency = accounts.saveAccount(
            AccountDraft(id = bank, name = "Bank", type = AccountType.CASH, currencyCode = "USD", openingBalance = 0),
        )
        assertEquals(SaveAccountResult.Invalid(setOf(AccountValidationError.CURRENCY_LOCKED)), changeCurrency)
        // Archived accounts keep their transfers in the balance, and in the history.
        accounts.archiveAccount(bank)
        assertEquals(1_00L, balance(bank))
        assertEquals(1, transferRepository.observeTransferDetails().first().size)
    }
}
