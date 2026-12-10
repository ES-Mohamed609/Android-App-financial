package com.esmohamed609.personalfinance.feature.activity

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.transaction.CategoryKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelTest {

    private val accountRepository = InMemoryAccountRepository()
    private val incomeRepository = FakeIncomeRepository(accountRepository)
    private val expenseRepository = FakeExpenseRepository(accountRepository)
    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private val noReceipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? = null
        override suspend fun prune(keep: Set<String>): Int = 0
    }
    private lateinit var accounts: AccountUseCases
    private lateinit var expenses: ExpenseUseCases
    private lateinit var income: IncomeUseCases
    private lateinit var viewModel: ActivityViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accounts = AccountUseCases.create(accountRepository, AccountHistoryChecker(emptyList()), timeProvider = { now })
        expenses = ExpenseUseCases.create(expenseRepository, accountRepository, noReceipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        viewModel = ActivityViewModel(ObserveActivityUseCase(incomeRepository, expenseRepository, expenses.clock), accounts)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.categories.collect {} }
    }

    private suspend fun account(name: String) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0)) as SaveAccountResult.Saved).id

    private suspend fun spend(amount: String, accountId: Long, key: DefaultExpenseCategory, necessity: Necessity, date: LocalDate = today) =
        expenses.saveExpense(ExpenseDraft(null, amount, accountId, expenseRepository.categoryId(key), date, necessity))

    private fun success() = viewModel.uiState.value as ActivityUiState.Success

    @Test
    fun combinesIncomeAndExpensesNewestFirstWithSummary() = runTest {
        collect()
        val wallet = account("Wallet")
        spend("100", wallet, DefaultExpenseCategory.FOOD, Necessity.ESSENTIAL, today.minusDays(1))
        income.saveIncome(IncomeDraft(null, "1000", wallet, incomeRepository.categoryId(DefaultIncomeCategory.SALARY), today))

        val result = success().result
        assertEquals(listOf(TransactionKind.INCOME, TransactionKind.EXPENSE), result.items.map { it.kind })
        assertEquals(100_00L, result.summary.spent)
        assertEquals(1_000_00L, result.summary.earned)
        assertTrue(success().hasActiveAccounts)
    }

    @Test
    fun typeFilterDropsCategoriesOfHiddenKinds() = runTest {
        collect()
        val wallet = account("Wallet")
        spend("50", wallet, DefaultExpenseCategory.ENTERTAINMENT, Necessity.OPTIONAL)
        spend("70", wallet, DefaultExpenseCategory.BILLS, Necessity.ESSENTIAL)
        val salaryKey = CategoryKey(TransactionKind.INCOME, incomeRepository.categoryId(DefaultIncomeCategory.SALARY))
        val billsKey = CategoryKey(TransactionKind.EXPENSE, expenseRepository.categoryId(DefaultExpenseCategory.BILLS))

        viewModel.toggleCategoryFilter(salaryKey)
        viewModel.toggleCategoryFilter(billsKey)
        viewModel.selectType(TransactionTypeFilter.EXPENSES)

        assertEquals(setOf(billsKey), viewModel.filter.value.categoryKeys)
        assertEquals(listOf(70_00L), success().result.items.map { it.amount })

        viewModel.clearFilters()
        viewModel.selectType(TransactionTypeFilter.OPTIONAL)
        assertEquals(listOf(50_00L), success().result.items.map { it.amount })
        assertEquals(50_00L, success().result.summary.optional)
    }

    @Test
    fun searchAndDateFilters() = runTest {
        collect()
        val wallet = account("Wallet")
        expenses.saveExpense(
            ExpenseDraft(null, "30", wallet, expenseRepository.categoryId(DefaultExpenseCategory.FOOD), today, Necessity.ESSENTIAL, "Pizza night"),
        )
        spend("40", wallet, DefaultExpenseCategory.HEALTH, Necessity.ESSENTIAL, LocalDate.of(2026, 10, 3))

        viewModel.onQueryChange("pizza")
        assertEquals(listOf("Pizza night"), success().result.items.map { it.description })

        viewModel.onQueryChange("")
        viewModel.selectDatePreset(DatePreset.THIS_MONTH)
        assertEquals(listOf(30_00L), success().result.items.map { it.amount })

        viewModel.setCustomRange(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 10, 1))
        assertEquals(DatePreset.CUSTOM, viewModel.filter.value.datePreset)
        assertEquals(listOf(40_00L), success().result.items.map { it.amount })
        assertTrue(success().result.hasAnyTransaction)
    }

    @Test
    fun prefillsFollowSingleFilters() = runTest {
        collect()
        val wallet = account("Wallet")
        account("Bank")
        assertNull(viewModel.prefillAccountId())
        viewModel.toggleAccountFilter(wallet)
        assertEquals(wallet, viewModel.prefillAccountId())

        val food = expenseRepository.categoryId(DefaultExpenseCategory.FOOD)
        viewModel.toggleCategoryFilter(CategoryKey(TransactionKind.EXPENSE, food))
        assertEquals(food, viewModel.prefillExpenseCategoryId())
        viewModel.toggleCategoryFilter(CategoryKey(TransactionKind.INCOME, 1))
        assertNull(viewModel.prefillExpenseCategoryId())
    }

    @Test
    fun detailsOpenAndClose() = runTest {
        collect()
        val wallet = account("Wallet")
        spend("10", wallet, DefaultExpenseCategory.FOOD, Necessity.ESSENTIAL)
        val key = success().result.items.single().key

        viewModel.openDetails(key)
        assertEquals(key, viewModel.overlay.value.detailsKey)
        viewModel.showReceipt(true)
        assertTrue(viewModel.overlay.value.showReceiptFullScreen)
        viewModel.closeDetails()
        assertNull(viewModel.overlay.value.detailsKey)
        assertFalse(viewModel.overlay.value.showReceiptFullScreen)
    }
}
