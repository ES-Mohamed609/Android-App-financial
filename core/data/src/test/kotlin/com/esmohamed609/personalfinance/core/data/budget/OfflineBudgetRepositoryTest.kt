package com.esmohamed609.personalfinance.core.data.budget

import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.data.account.OfflineAccountRepository
import com.esmohamed609.personalfinance.core.data.expense.OfflineExpenseRepository
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.budget.BudgetDraft
import com.esmohamed609.personalfinance.core.domain.budget.BudgetUseCases
import com.esmohamed609.personalfinance.core.domain.budget.SaveBudgetResult
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseResult
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/** Budgets measured against real expenses in an in-memory Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineBudgetRepositoryTest {

    private lateinit var database: FinanceDatabase
    private lateinit var expenseRepository: OfflineExpenseRepository
    private lateinit var expenses: ExpenseUseCases
    private lateinit var budgets: BudgetUseCases
    private lateinit var accounts: AccountUseCases
    private var now = Instant.parse("2026-12-10T12:00:00Z")

    private val noReceipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? = null
        override suspend fun prune(keep: Set<String>): Int = 0
    }

    @Before
    fun setUp() {
        database = FinanceDatabase.inMemory(ApplicationProvider.getApplicationContext())
        expenseRepository = OfflineExpenseRepository(database.expenseDao(), database.expenseCategoryDao())
        val accountRepository = OfflineAccountRepository(database.accountDao())
        expenses = ExpenseUseCases.create(expenseRepository, accountRepository, noReceipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        accounts = AccountUseCases.create(accountRepository, AccountHistoryChecker(emptyList()), timeProvider = { now })
        budgets = BudgetUseCases.create(OfflineBudgetRepository(database.budgetDao()), timeProvider = { now }, zone = { ZoneOffset.UTC })
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun account(currency: String = "EGP") =
        (accounts.saveAccount(AccountDraft(name = "Wallet $currency", type = AccountType.CASH, currencyCode = currency, openingBalance = 0)) as SaveAccountResult.Saved).id

    private suspend fun category(key: DefaultExpenseCategory) =
        expenseRepository.getCategories().first { it.defaultKey == key }.id

    private suspend fun spend(amount: String, account: Long, categoryId: Long, date: LocalDate) {
        val result = expenses.saveExpense(
            ExpenseDraft(amountText = amount, accountId = account, categoryId = categoryId, date = date, necessity = Necessity.ESSENTIAL),
        )
        assertTrue(result.toString(), result is SaveExpenseResult.Saved)
    }

    @Test
    fun spending_comesFromExpensesWithinTheCalendarMonth() = runTest {
        val wallet = account()
        val food = category(DefaultExpenseCategory.FOOD)
        assertEquals(SaveBudgetResult.Saved(food), budgets.saveBudget(BudgetDraft(food, "4000")))

        spend("500", wallet, food, LocalDate.of(2026, 11, 30))
        spend("1000", wallet, food, LocalDate.of(2026, 12, 1))
        spend("2600", wallet, food, LocalDate.of(2026, 12, 10))

        val item = budgets.observeMonth(null).first().items.single()
        assertEquals(3_600_00L, item.spent)
        assertEquals(400_00L, item.remaining)
        assertEquals(90, item.percentUsed)
        assertEquals(BudgetAlertLevel.NINETY, item.alertLevel)
        assertEquals(500_00L, item.previousSpent)
    }

    @Test
    fun spending_inOtherCurrencyDoesNotCount() = runTest {
        val usd = account("USD")
        val shopping = category(DefaultExpenseCategory.SHOPPING)
        budgets.saveBudget(BudgetDraft(shopping, "1500"))
        spend("20", usd, shopping, LocalDate.of(2026, 12, 5))

        assertEquals(0L, budgets.observeMonth(null).first().items.single().spent)
    }

    @Test
    fun budgetVersions_persistAcrossMonths() = runTest {
        val food = category(DefaultExpenseCategory.FOOD)
        budgets.saveBudget(BudgetDraft(food, "4000"))
        now = Instant.parse("2027-01-02T09:00:00Z")
        budgets.saveBudget(BudgetDraft(food, "4500", isEdit = true))

        assertEquals(4_000_00L, budgets.observeMonth(YearMonth.of(2026, 12)).first().items.single().limit)
        assertEquals(4_500_00L, budgets.observeMonth(null).first().items.single().limit)

        val deletion = budgets.deleteBudget(food)!!
        assertTrue(budgets.observeMonth(null).first().items.isEmpty())
        assertEquals(4_000_00L, budgets.observeMonth(YearMonth.of(2026, 12)).first().items.single().limit)
        budgets.undoDeleteBudget(deletion)
        assertEquals(4_500_00L, budgets.observeMonth(null).first().items.single().limit)
    }

    @Test
    fun customCategory_canBeBudgetedAndRemovingItDropsItsBudget() = runTest {
        val gym = (expenses.saveCategory("Gym") as SaveCategoryResult.Saved).id
        budgets.saveBudget(BudgetDraft(gym, "800"))
        assertEquals("Gym", budgets.observeMonth(null).first().items.single().category.name)

        // Unused custom categories are deleted; the budget goes with them instead of blocking it.
        assertEquals(RemoveCategoryResult.Deleted, expenses.removeCategory(gym))
        assertTrue(budgets.observeMonth(null).first().items.isEmpty())
    }
}
