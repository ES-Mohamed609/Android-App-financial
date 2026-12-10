package com.esmohamed609.personalfinance.feature.income

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class IncomeViewModelTest {

    private val accountRepository = InMemoryAccountRepository()
    private val incomeRepository = FakeIncomeRepository(accountRepository)
    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private lateinit var accounts: AccountUseCases
    private lateinit var viewModel: IncomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(IncomeAccountHistorySource(incomeRepository))),
            timeProvider = { now },
        )
        val income = IncomeUseCases.create(incomeRepository, accountRepository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        viewModel = IncomeViewModel(income, accounts)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.accountList.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.categories.collect {} }
    }

    private suspend fun account(name: String) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0)) as SaveAccountResult.Saved).id

    private fun success() = viewModel.uiState.value as IncomeUiState.Success

    private fun editor() = viewModel.overlay.value.editor!!

    private val salary get() = incomeRepository.categoryId(DefaultIncomeCategory.SALARY)

    private fun addIncome(amount: String, categoryId: Long = salary, accountId: Long? = null, description: String = "") {
        viewModel.startCreate()
        accountId?.let(viewModel::onAccountChange)
        viewModel.onAmountChange(amount)
        viewModel.onCategoryChange(categoryId)
        viewModel.onDescriptionChange(description)
        viewModel.save()
    }

    @Test
    fun startsWithNoIncomeAndKnowsWhetherAccountsExist() = runTest {
        collectState()
        assertFalse(success().hasActiveAccounts)
        assertFalse(success().result.hasAnyIncome)

        account("Wallet")

        assertTrue(success().hasActiveAccounts)
    }

    @Test
    fun newIncomeFormIsPrefilledWithTodayAndTheOnlyAccount() = runTest {
        collectState()
        val wallet = account("Wallet")

        viewModel.startCreate()

        assertEquals(today, editor().date)
        assertEquals(wallet, editor().accountId)
        assertNull(editor().categoryId)
        assertTrue(editor().isNew)
    }

    @Test
    fun addingIncomeSavesItAndUpdatesTheSummary() = runTest {
        collectState()
        account("Wallet")

        addIncome("1,500.25", description = "Bonus")

        assertNull(viewModel.overlay.value.editor)
        assertEquals(IncomeMessage.Kind.ADDED, viewModel.overlay.value.message?.kind)
        val stored = incomeRepository.all.single()
        assertEquals(1_500_25L, stored.amount)
        assertEquals("Bonus", stored.description)
        assertEquals(1_500_25L, success().result.summary.primaryTotal)
        assertEquals(1, success().result.items.size)
    }

    @Test
    fun invalidInputKeepsTheFormOpenWithErrors() = runTest {
        collectState()
        account("Wallet")

        viewModel.startCreate()
        viewModel.onAmountChange("0")
        viewModel.save()

        assertEquals(
            setOf(IncomeValidationError.AMOUNT_NOT_POSITIVE, IncomeValidationError.CATEGORY_MISSING),
            editor().errors,
        )
        assertFalse(editor().isSaving)
        assertTrue(incomeRepository.all.isEmpty())

        // Editing a field clears only that field's error.
        viewModel.onAmountChange("10")
        assertEquals(setOf(IncomeValidationError.CATEGORY_MISSING), editor().errors)
    }

    @Test
    fun amountFieldDropsCharactersThatCantBeANumber() = runTest {
        collectState()
        account("Wallet")
        viewModel.startCreate()

        viewModel.onAmountChange("12a3.4-5 EGP")

        assertEquals("123.45", editor().amountText)
    }

    @Test
    fun editingLoadsTheIncomeAndSavesChanges() = runTest {
        collectState()
        val wallet = account("Wallet")
        val bank = account("Bank")
        addIncome("200", accountId = wallet, description = "Gift")
        val original = incomeRepository.all.single()

        viewModel.startEdit(original)
        assertEquals("200.00", editor().amountText)
        assertEquals(wallet, editor().accountId)
        assertFalse(editor().isNew)

        viewModel.onAmountChange("250.5")
        viewModel.onAccountChange(bank)
        viewModel.onDateChange(today.minusDays(3))
        viewModel.onNotesChange("Corrected")
        viewModel.save()

        val edited = incomeRepository.all.single()
        assertEquals(original.id, edited.id)
        assertEquals(250_50L, edited.amount)
        assertEquals(bank, edited.accountId)
        assertEquals(today.minusDays(3), edited.date)
        assertEquals("Corrected", edited.notes)
        assertEquals(original.createdAt, edited.createdAt)
        assertEquals(IncomeMessage.Kind.UPDATED, viewModel.overlay.value.message?.kind)
    }

    @Test
    fun deleteAsksFirstThenOffersUndo() = runTest {
        collectState()
        account("Wallet")
        addIncome("80")
        val original = incomeRepository.all.single()

        viewModel.startEdit(original)
        viewModel.requestDelete()
        assertEquals(original.id, viewModel.overlay.value.pendingDeleteId)
        assertEquals(1, incomeRepository.all.size)

        viewModel.confirmDelete()

        assertTrue(incomeRepository.all.isEmpty())
        assertNull(viewModel.overlay.value.editor)
        val message = viewModel.overlay.value.message!!
        assertEquals(IncomeMessage.Kind.DELETED, message.kind)
        assertEquals(0, success().result.items.size)

        viewModel.undoDelete(message.deleted!!)

        assertEquals(listOf(original), incomeRepository.all)
        assertEquals(80_00L, success().result.summary.primaryTotal)
    }

    @Test
    fun dismissingDeleteKeepsTheIncome() = runTest {
        collectState()
        account("Wallet")
        addIncome("80")

        viewModel.startEdit(incomeRepository.all.single())
        viewModel.requestDelete()
        viewModel.dismissDelete()

        assertNull(viewModel.overlay.value.pendingDeleteId)
        assertNotNull(viewModel.overlay.value.editor)
        assertEquals(1, incomeRepository.all.size)
    }

    @Test
    fun searchAndFiltersNarrowTheList() = runTest {
        collectState()
        val wallet = account("Wallet")
        val bank = account("Bank")
        val gifts = incomeRepository.categoryId(DefaultIncomeCategory.GIFTS)
        addIncome("1000", salary, bank, "Payroll")
        addIncome("50", gifts, wallet, "Eid")

        viewModel.onQueryChange("eid")
        assertEquals(listOf("Eid"), success().result.items.map { it.income.description })

        viewModel.onQueryChange("")
        viewModel.toggleAccountFilter(bank)
        assertEquals(listOf("Payroll"), success().result.items.map { it.income.description })

        viewModel.toggleAccountFilter(bank)
        viewModel.toggleCategoryFilter(gifts)
        assertEquals(listOf("Eid"), success().result.items.map { it.income.description })

        viewModel.selectDatePreset(DatePreset.LAST_MONTH)
        assertTrue(success().result.items.isEmpty())
        assertTrue(success().result.hasAnyIncome)

        viewModel.clearFilters()
        assertEquals(2, success().result.items.size)
    }

    @Test
    fun customRangeIsOrderedAndApplied() = runTest {
        collectState()
        account("Wallet")
        viewModel.selectDatePreset(DatePreset.CUSTOM)
        assertTrue(viewModel.overlay.value.showCustomRangePicker)

        viewModel.setCustomRange(today, today.minusDays(7))

        assertEquals(DatePreset.CUSTOM, viewModel.filter.value.datePreset)
        assertEquals(today.minusDays(7), viewModel.filter.value.customRange.start)
        assertEquals(today, viewModel.filter.value.customRange.end)
        assertFalse(viewModel.overlay.value.showCustomRangePicker)
    }

    @Test
    fun newSourceFromTheFormIsCreatedAndSelected() = runTest {
        collectState()
        account("Wallet")
        viewModel.startCreate()

        viewModel.startAddCategory(selectInEditor = true)
        viewModel.onCategoryNameChange("Tutoring")
        viewModel.saveCategory()

        assertNull(viewModel.overlay.value.categoryDialog)
        val created = viewModel.categories.value.single { it.name == "Tutoring" }
        assertEquals(created.id, editor().categoryId)
    }

    @Test
    fun duplicateSourceNameShowsAnError() = runTest {
        collectState()
        viewModel.startAddCategory(selectInEditor = false)
        viewModel.onCategoryNameChange("salary")
        viewModel.saveCategory()

        assertNotNull(viewModel.overlay.value.categoryDialog?.error)
    }
}
