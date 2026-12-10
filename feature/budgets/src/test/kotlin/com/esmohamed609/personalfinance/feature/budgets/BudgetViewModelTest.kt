package com.esmohamed609.personalfinance.feature.budgets

import com.esmohamed609.personalfinance.core.domain.budget.BudgetDraft
import com.esmohamed609.personalfinance.core.domain.budget.BudgetUseCases
import com.esmohamed609.personalfinance.core.domain.budget.BudgetValidationError
import com.esmohamed609.personalfinance.feature.budgets.FakeBudgetRepository.Companion.Food
import com.esmohamed609.personalfinance.feature.budgets.FakeBudgetRepository.Companion.Gym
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
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModelTest {

    private val repository = FakeBudgetRepository()
    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private lateinit var budgets: BudgetUseCases
    private lateinit var viewModel: BudgetViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        budgets = BudgetUseCases.create(repository, timeProvider = { now }, zone = { ZoneOffset.UTC })
        viewModel = BudgetViewModel(budgets)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun overview() = (viewModel.uiState.value as BudgetUiState.Success).overview

    @Test
    fun createBudget_throughEditor() = runTest {
        collectState()
        assertTrue(overview().items.isEmpty())

        viewModel.startCreate()
        viewModel.save()
        assertEquals(
            setOf(BudgetValidationError.CATEGORY_MISSING, BudgetValidationError.AMOUNT_BLANK),
            viewModel.overlay.value.editor!!.errors,
        )

        viewModel.selectCategory(Food.id)
        viewModel.onAmountChange("4000")
        viewModel.save()

        assertNull(viewModel.overlay.value.editor)
        assertEquals(BudgetMessage(BudgetMessage.Kind.SAVED, "Food"), viewModel.overlay.value.message)
        assertEquals(4_000_00L, overview().items.single().limit)
    }

    @Test
    fun editBudget_prefillsAndUpdates() = runTest {
        collectState()
        budgets.saveBudget(BudgetDraft(Food.id, "4000"))
        viewModel.startEdit(overview().items.single())

        val editor = viewModel.overlay.value.editor!!
        assertTrue(editor.isEdit)
        assertEquals("4000.00", editor.amountText)

        viewModel.onAmountChange("4500")
        viewModel.save()
        assertEquals(4_500_00L, overview().items.single().limit)
    }

    @Test
    fun deleteBudget_confirmsAndOffersUndo() = runTest {
        collectState()
        budgets.saveBudget(BudgetDraft(Gym.id, "800"))
        val status = overview().items.single()

        viewModel.requestDelete(status)
        assertEquals(status, viewModel.overlay.value.pendingDelete)
        viewModel.confirmDelete()
        assertTrue(overview().items.isEmpty())

        val deletion = viewModel.overlay.value.message!!.deletion
        assertNotNull(deletion)
        viewModel.undoDelete(deletion!!)
        assertEquals(Gym, overview().items.single().category)
    }

    @Test
    fun monthNavigation_stopsAtCurrentMonthAndPastIsReadOnly() = runTest {
        collectState()
        budgets.saveBudget(BudgetDraft(Food.id, "4000"))
        assertEquals(YearMonth.of(2026, 12), overview().month)

        viewModel.showNextMonth()
        assertEquals(YearMonth.of(2026, 12), overview().month)

        viewModel.showPreviousMonth()
        assertEquals(YearMonth.of(2026, 11), overview().month)
        assertFalse(overview().isEditable)
        assertTrue(overview().items.isEmpty())

        viewModel.startCreate()
        assertNull(viewModel.overlay.value.editor)

        viewModel.showNextMonth()
        assertEquals(YearMonth.of(2026, 12), overview().month)
        assertTrue(overview().isEditable)
    }

    @Test
    fun spendingUpdatesLive() = runTest {
        collectState()
        budgets.saveBudget(BudgetDraft(Food.id, "1000"))
        repository.addExpense(Food.id, 900_00, LocalDate.of(2026, 12, 9))
        assertEquals(90, overview().items.single().percentUsed)
        assertEquals("Food", overview().alerts.single().category.name)
    }
}
