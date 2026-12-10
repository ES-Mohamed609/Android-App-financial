package com.esmohamed609.personalfinance.core.data.expense

import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.income.OfflineIncomeRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Expense use cases, balances and the combined Activity list against an in-memory Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineExpenseRepositoryTest {

    private lateinit var database: FinanceDatabase
    private lateinit var expenseRepository: OfflineExpenseRepository
    private lateinit var incomeRepository: OfflineIncomeRepository
    private lateinit var expenses: ExpenseUseCases
    private lateinit var income: IncomeUseCases
    private lateinit var accounts: AccountUseCases
    private lateinit var activity: ObserveActivityUseCase
    private var now = Instant.parse("2026-12-10T12:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)

    private val noReceipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? = null
        override suspend fun prune(keep: Set<String>): Int = 0
    }

    @Before
    fun setUp() {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        expenseRepository = OfflineExpenseRepository(database.expenseDao(), database.expenseCategoryDao())
        incomeRepository = OfflineIncomeRepository(database.incomeDao(), database.incomeCategoryDao())
        val accountRepository = OfflineAccountRepository(database.accountDao())
        expenses = ExpenseUseCases.create(expenseRepository, accountRepository, noReceipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(
                listOf(IncomeAccountHistorySource(incomeRepository), ExpenseAccountHistorySource(expenseRepository)),
            ),
            timeProvider = { now },
        )
        activity = ObserveActivityUseCase(incomeRepository, expenseRepository, expenses.clock)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun account(name: String, opening: Long = 0) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = opening)) as SaveAccountResult.Saved).id

    private suspend fun category(key: DefaultExpenseCategory) =
        expenseRepository.getCategories().first { it.defaultKey == key }.id

    private suspend fun spend(
        amount: String,
        account: Long,
        key: DefaultExpenseCategory = DefaultExpenseCategory.FOOD,
        necessity: Necessity = Necessity.ESSENTIAL,
        id: Long? = null,
        receipt: String? = null,
    ) = (expenses.saveExpense(ExpenseDraft(id, amount, account, category(key), today, necessity, receiptUri = receipt)) as SaveExpenseResult.Saved).id

    private suspend fun balanceOf(accountId: Long) =
        accounts.observeOverview().first().let { it.activeAccounts + it.archivedAccounts }
            .first { it.account.id == accountId }.currentBalance

    @Test
    fun builtInCategoriesAreSeededOnceInOrder() = runTest {
        val categories = expenseRepository.getCategories()
        assertEquals(DefaultExpenseCategory.entries.toList(), categories.map { it.defaultKey })
        assertEquals(
            listOf("Food", "Transportation", "Shopping", "Bills", "Education", "Entertainment", "Health", "Family", "Subscriptions", "Other"),
            categories.map { it.name },
        )
        FinanceDatabase.SeedCallback.onOpen(database.openHelper.writableDatabase)
        assertEquals(10, expenseRepository.getCategories().size)
    }

    @Test
    fun roundTripsEveryExpenseField() = runTest {
        val wallet = account("Wallet", opening = 500_00)
        val id = (
            expenses.saveExpense(
                ExpenseDraft(
                    id = null,
                    amountText = "1,250.05",
                    accountId = wallet,
                    categoryId = category(DefaultExpenseCategory.BILLS),
                    date = LocalDate.of(2025, 1, 31),
                    necessity = Necessity.ESSENTIAL,
                    description = "  Electricity   bill ",
                    notes = "January\nPaid late",
                    receiptUri = "file:///data/receipts/a.jpg",
                ),
            ) as SaveExpenseResult.Saved
            ).id

        val stored = expenseRepository.getExpense(id)!!
        assertEquals(1_250_05L, stored.amount)
        assertEquals("EGP", stored.currencyCode)
        assertEquals(LocalDate.of(2025, 1, 31), stored.date)
        assertEquals(Necessity.ESSENTIAL, stored.necessity)
        assertEquals("Electricity bill", stored.description)
        assertEquals("January\nPaid late", stored.notes)
        assertEquals("file:///data/receipts/a.jpg", stored.receiptUri)
        assertEquals(now, stored.createdAt)
        assertEquals(setOf("file:///data/receipts/a.jpg"), expenseRepository.receiptUris())
    }

    @Test
    fun balancesSubtractExpensesAndAddIncomeExactly() = runTest {
        val wallet = account("Wallet", opening = 1_000_00)
        spend("0.10", wallet)
        spend("0.20", wallet)
        spend("250", wallet)
        (income.saveIncome(IncomeDraft(null, "100", wallet, incomeRepository.getCategories().first { it.defaultKey == DefaultIncomeCategory.SALARY }.id, today)) as SaveIncomeResult.Saved)

        assertEquals(1_000_00L - 10L - 20L - 250_00L + 100_00L, balanceOf(wallet))
    }

    @Test
    fun expensesMayTakeAnAccountBelowZero() = runTest {
        val wallet = account("Wallet", opening = 10_00)
        spend("25", wallet)
        assertEquals(-15_00L, balanceOf(wallet))
    }

    @Test
    fun editingMovesTheExpenseBetweenAccounts() = runTest {
        val wallet = account("Wallet", opening = 100_00)
        val bank = account("Bank", opening = 1_000_00)
        val id = spend("40", wallet)
        assertEquals(60_00L, balanceOf(wallet))

        now = Instant.parse("2026-12-11T08:00:00Z")
        spend("39.99", bank, id = id, necessity = Necessity.OPTIONAL)

        assertEquals(100_00L, balanceOf(wallet))
        assertEquals(960_01L, balanceOf(bank))
        val edited = expenseRepository.getExpense(id)!!
        assertEquals(Instant.parse("2026-12-10T12:00:00Z"), edited.createdAt)
        assertEquals(now, edited.updatedAt)
        assertEquals(Necessity.OPTIONAL, edited.necessity)
    }

    @Test
    fun deleteGivesMoneyBackAndUndoRestoresTheExactRecord() = runTest {
        val wallet = account("Wallet", opening = 100_00)
        val id = spend("30", wallet, receipt = "file:///r.jpg")
        val original = expenseRepository.getExpense(id)!!

        val deleted = expenses.deleteExpense(id)!!
        assertEquals(100_00L, balanceOf(wallet))
        assertNull(expenseRepository.getExpense(id))
        assertTrue(expenseRepository.receiptUris().isEmpty())

        assertTrue(expenses.restoreExpense(deleted))
        assertEquals(original, expenseRepository.getExpense(id))
        assertEquals(70_00L, balanceOf(wallet))
        assertFalse(expenses.restoreExpense(deleted))
    }

    @Test
    fun accountWithExpensesCanOnlyBeArchived() = runTest {
        val wallet = account("Wallet")
        spend("5", wallet)
        assertEquals(DeleteAccountResult.HasHistory, accounts.deleteAccount(wallet))
    }

    @Test
    fun customCategoryWithExpensesIsArchivedNotDeleted() = runTest {
        val wallet = account("Wallet")
        val gym = (expenses.saveCategory("Gym") as SaveCategoryResult.Saved).id
        val unused = (expenses.saveCategory("Pets") as SaveCategoryResult.Saved).id
        expenses.saveExpense(ExpenseDraft(null, "300", wallet, gym, today, Necessity.OPTIONAL))

        assertEquals(RemoveCategoryResult.Archived, expenses.removeCategory(gym))
        assertTrue(expenseRepository.getCategory(gym)!!.isArchived)
        assertEquals(RemoveCategoryResult.Deleted, expenses.removeCategory(unused))
        assertNull(expenseRepository.getCategory(unused))
        assertEquals(RemoveCategoryResult.BuiltIn, expenses.removeCategory(category(DefaultExpenseCategory.FOOD)))
    }

    @Test
    fun activityCombinesIncomeAndExpensesWithSpendingSummary() = runTest {
        val wallet = account("Wallet", opening = 0)
        spend("100", wallet, DefaultExpenseCategory.FOOD, Necessity.ESSENTIAL)
        spend("50", wallet, DefaultExpenseCategory.ENTERTAINMENT, Necessity.OPTIONAL)
        val salary = incomeRepository.getCategories().first { it.defaultKey == DefaultIncomeCategory.SALARY }.id
        income.saveIncome(IncomeDraft(null, "1000", wallet, salary, today))

        val result = activity(MutableStateFlow(TransactionFilter())).first()

        assertEquals(3, result.items.size)
        assertEquals(setOf(TransactionKind.INCOME, TransactionKind.EXPENSE), result.items.map { it.kind }.toSet())
        assertEquals(150_00L, result.summary.spent)
        assertEquals(1_000_00L, result.summary.earned)
        assertEquals(100_00L, result.summary.essential)
        assertEquals(50_00L, result.summary.optional)
        assertEquals(850_00L, result.summary.net)
        assertEquals("Food", result.summary.byCategory.first().categoryName)
    }
}
