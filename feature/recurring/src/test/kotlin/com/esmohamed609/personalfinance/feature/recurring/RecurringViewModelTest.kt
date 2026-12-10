package com.esmohamed609.personalfinance.feature.recurring

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringValidationError
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RecurringViewModelTest {

    private val store = FakeRecurringStore()
    private val accountRepository = InMemoryAccountRepository()
    private val today = LocalDate.of(2026, 12, 10)
    private val time = TimeProvider { today.atTime(10, 0).toInstant(ZoneOffset.UTC) }
    private lateinit var useCases: RecurringUseCases
    private lateinit var viewModel: RecurringViewModel
    private var accountId = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accountId = runBlocking {
            accountRepository.createAccount(
                Account(0, "Bank", AccountType.BANK_ACCOUNT, "EGP", 0, time.now(), AccountType.BANK_ACCOUNT.defaultIcon, AccountType.BANK_ACCOUNT.defaultColor, true),
            )
        }
        store.incomeCategories.clear()
        store.incomeCategories[1L] = "Salary"
        store.expenseCategories.clear()
        store.expenseCategories[10L] = "Subscriptions"
        store.expenseCategories[11L] = "Bills"
        useCases = RecurringUseCases.create(store, accountRepository, store, store, store, timeProvider = time, zone = { ZoneOffset.UTC })
        viewModel = RecurringViewModel(
            recurring = useCases,
            accounts = AccountUseCases.create(accountRepository, AccountHistoryChecker(emptyList())),
            incomeCategories = flowOf(listOf(CategoryOption(1, "Salary", "SALARY", false))),
            expenseCategories = flowOf(
                listOf(CategoryOption(10, "Subscriptions", "SUBSCRIPTIONS", false), CategoryOption(11, "Bills", "BILLS", false)),
            ),
        )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.accountList.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.incomeCategories.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.expenseCategories.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.detailsOccurrences.collect {} }
    }

    @Test
    fun newSalaryRuleIsPrefilledAndSaved() = runTest {
        collectState()
        viewModel.startNew()
        val editor = viewModel.overlay.value.editor!!
        assertEquals("Salary", editor.name)
        assertEquals(accountId, editor.accountId)
        assertEquals(1L, editor.categoryId)
        assertEquals(today, editor.startDate)

        viewModel.onAmountChange("12000")
        viewModel.save()

        assertNull(viewModel.overlay.value.editor)
        assertEquals(RecurringMessage.SAVED, viewModel.overlay.value.message)
        val rule = (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule
        assertEquals(RecurringType.INCOME, rule.type)
        assertEquals(1_200_000L, rule.amount)
        assertEquals(today, rule.nextExecutionDate)
    }

    @Test
    fun choosingAKindSwitchesTypeAndSuggestsItsCategory() = runTest {
        collectState()
        viewModel.startNew()
        viewModel.onKindChange(RecurringKind.BILL)
        val editor = viewModel.overlay.value.editor!!
        assertEquals(RecurringType.EXPENSE, editor.type)
        assertEquals(11L, editor.categoryId)
        assertEquals("", editor.name)

        viewModel.onNameChange("Internet")
        viewModel.onKindChange(RecurringKind.SUBSCRIPTION)
        assertEquals("Internet", viewModel.overlay.value.editor!!.name)
        assertEquals(10L, viewModel.overlay.value.editor!!.categoryId)
    }

    @Test
    fun customScheduleAndValidationErrorsReachTheForm() = runTest {
        collectState()
        viewModel.startNew()
        viewModel.onKindChange(RecurringKind.SUBSCRIPTION)
        viewModel.onFrequencyChange(FrequencyChoice.CUSTOM)
        viewModel.onIntervalChange("0")
        viewModel.save()
        val errors = viewModel.overlay.value.editor!!.errors
        assertTrue(RecurringValidationError.NAME_BLANK in errors)
        assertTrue(RecurringValidationError.AMOUNT_BLANK in errors)
        assertTrue(RecurringValidationError.INTERVAL_INVALID in errors)

        viewModel.onNameChange("Car service")
        viewModel.onAmountChange("900")
        viewModel.onCustomUnitChange(FrequencyUnit.WEEK)
        viewModel.onIntervalChange("6")
        viewModel.save()
        val rule = (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule
        assertEquals(FrequencyUnit.WEEK, rule.schedule.unit)
        assertEquals(6, rule.schedule.interval)
    }

    @Test
    fun pauseResumeAndRetryFromTheDetailsSheet() = runTest {
        collectState()
        viewModel.startNew()
        viewModel.onKindChange(RecurringKind.BILL)
        viewModel.onNameChange("Rent")
        viewModel.onAmountChange("5000")
        viewModel.save()
        val ruleId = (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule.id

        useCases.processor.runDue()
        viewModel.openDetails(ruleId)
        val occurrence = viewModel.detailsOccurrences.value.single()
        assertEquals(OccurrenceStatus.INSUFFICIENT_BALANCE, occurrence.status)

        viewModel.retryOccurrence(occurrence.id)
        assertEquals(RecurringMessage.RETRY_INSUFFICIENT, viewModel.overlay.value.message)
        store.openingBalances[accountId] = 10_000_00
        viewModel.retryOccurrence(occurrence.id)
        assertEquals(RecurringMessage.RETRY_POSTED, viewModel.overlay.value.message)
        assertEquals(1, store.transactions.size)

        viewModel.setPaused(ruleId, paused = true)
        assertEquals(RecurringStatus.PAUSED, (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule.status)
        viewModel.setPaused(ruleId, paused = false)
        assertEquals(RecurringStatus.ACTIVE, (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule.status)

        viewModel.requestDelete(ruleId)
        viewModel.confirmDelete()
        assertEquals(RecurringMessage.HAS_HISTORY, viewModel.overlay.value.message)

        viewModel.requestEnd(ruleId)
        viewModel.confirmEnd()
        assertEquals(RecurringStatus.ENDED, (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule.status)
    }

    @Test
    fun editingLoadsTheRuleIntoTheForm() = runTest {
        collectState()
        viewModel.startNew()
        viewModel.onAmountChange("100.5")
        viewModel.save()
        val rule = (viewModel.uiState.value as RecurringUiState.Success).rules.single().rule
        viewModel.startEdit(rule)
        val editor = viewModel.overlay.value.editor!!
        assertEquals(rule.id, editor.id)
        assertEquals("100.50", editor.amountText)
        assertEquals(FrequencyChoice.MONTHLY, editor.frequency)
    }
}
