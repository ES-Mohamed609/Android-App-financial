package com.esmohamed609.personalfinance.feature.goals

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.domain.savings.SavingsUseCases
import com.esmohamed609.personalfinance.core.domain.savings.SavingsValidationError
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModelTest {

    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private val ledger = InMemoryGoalsLedger()
    private lateinit var accounts: AccountUseCases
    private lateinit var viewModel: GoalsViewModel
    private var keys = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accounts = AccountUseCases.create(ledger.accountRepository, AccountHistoryChecker(emptyList()), timeProvider = { now })
        val engine = TransferEngine(ledger.transferRepository, ledger.accountRepository, ledger.balances, ledger.runner, { now }, { ZoneOffset.UTC })
        val savings = SavingsUseCases.create(ledger.savingsRepository, ledger.accountRepository, engine, { now }, { ZoneOffset.UTC })
        viewModel = GoalsViewModel(savings, accounts) { "key-${keys++}" }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.accounts.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.details.collect {} }
    }

    private suspend fun account(name: String, opening: Long) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = opening)) as SaveAccountResult.Saved).id

    private fun overview() = (viewModel.uiState.value as GoalsUiState.Success).overview

    private fun createGoal(name: String, target: String) {
        viewModel.startCreate()
        viewModel.onNameChange(name)
        viewModel.onTargetChange(target)
        viewModel.saveGoal()
    }

    private fun deposit(goalIndex: Int = 0, accountId: Long, amount: String, type: SavingsMovementType = SavingsMovementType.DEPOSIT) {
        val goal = (overview().activeGoals + overview().completedGoals)[goalIndex]
        viewModel.startMovement(goal.goal, goal.currentAmount, type)
        viewModel.onMovementAccountChange(accountId)
        viewModel.onMovementAmountChange(amount)
        viewModel.submitMovement()
    }

    @Test
    fun startsEmptyThenListsACreatedGoalAndOpensIt() = runTest {
        collectState()
        assertTrue(overview().isEmpty)

        createGoal("Emergency Fund", "1000")

        val goal = overview().activeGoals.single().goal
        assertEquals("Emergency Fund", goal.name)
        assertNull(viewModel.overlay.value.editor)
        assertEquals(goal.id, viewModel.overlay.value.selectedGoalId)
        assertEquals(goal.id, viewModel.details.value!!.progress.goal.id)
        assertEquals(GoalsMessage.Kind.CREATED, viewModel.overlay.value.message!!.kind)
    }

    @Test
    fun invalidGoalKeepsTheEditorWithErrors() = runTest {
        collectState()
        createGoal("", "abc")
        val editor = viewModel.overlay.value.editor!!
        assertEquals(setOf(SavingsValidationError.NAME_BLANK, SavingsValidationError.AMOUNT_INVALID), editor.errors)
        viewModel.onNameChange("Trip")
        assertEquals(setOf(SavingsValidationError.AMOUNT_INVALID), viewModel.overlay.value.editor!!.errors)
    }

    @Test
    fun depositPreselectsTheOnlyAccountMovesMoneyAndCelebratesCompletion() = runTest {
        collectState()
        val cash = account("Cash", 2_000_00)
        createGoal("Laptop Fund", "1000")
        val goal = overview().activeGoals.single()

        viewModel.startMovement(goal.goal, goal.currentAmount, SavingsMovementType.DEPOSIT)
        assertEquals(cash, viewModel.overlay.value.movement!!.accountId)
        viewModel.onMovementAmountChange("400")
        viewModel.submitMovement()
        assertNull(viewModel.overlay.value.movement)
        assertNull(viewModel.overlay.value.celebration)
        assertEquals(400_00L, overview().activeGoals.single().currentAmount)
        assertEquals(1_600_00L, ledger.balance(cash))

        deposit(accountId = cash, amount = "600")
        assertEquals("Laptop Fund", viewModel.overlay.value.celebration)
        assertEquals(GoalStatus.COMPLETED, overview().completedGoals.single().goal.status)
        viewModel.celebrationShown()
        assertNull(viewModel.overlay.value.celebration)
    }

    @Test
    fun insufficientFundsStaysOnTheFormWithTheAvailableAmount() = runTest {
        collectState()
        val cash = account("Cash", 50_00)
        createGoal("Travel Fund", "1000")
        deposit(accountId = cash, amount = "60")
        val form = viewModel.overlay.value.movement!!
        assertEquals(setOf(SavingsMovementError.INSUFFICIENT_FUNDS), form.errors)
        assertEquals(50_00L, form.available)
        assertTrue(ledger.allTransfers.isEmpty())
    }

    @Test
    fun aFailedSaveKeepsTheFormAndItsKeySoARetryMovesMoneyOnce() = runTest {
        collectState()
        val cash = account("Cash", 500_00)
        createGoal("Travel Fund", "1000")
        ledger.failNextInsert = true
        deposit(accountId = cash, amount = "100")
        val form = viewModel.overlay.value.movement!!
        assertEquals(GoalsMessage.Kind.FAILED, viewModel.overlay.value.message!!.kind)
        assertTrue(ledger.allTransfers.isEmpty())

        viewModel.submitMovement()
        viewModel.submitMovement() // a double tap after success does nothing
        assertNull(viewModel.overlay.value.movement)
        assertEquals(form.idempotencyKey, ledger.allTransfers.single().idempotencyKey)
        assertEquals(400_00L, ledger.balance(cash))
    }

    @Test
    fun withdrawAllEmptiesTheGoalBackIntoTheAccount() = runTest {
        collectState()
        val cash = account("Cash", 500_00)
        createGoal("Personal Savings", "1000")
        deposit(accountId = cash, amount = "123.45")
        val goal = overview().activeGoals.single()
        viewModel.startMovement(goal.goal, goal.currentAmount, SavingsMovementType.WITHDRAWAL)
        viewModel.withdrawAll()
        assertEquals("123.45", viewModel.overlay.value.movement!!.amountText)
        viewModel.submitMovement()
        assertEquals(0L, overview().activeGoals.single().currentAmount)
        assertEquals(500_00L, ledger.balance(cash))
        assertEquals(2, viewModel.details.value!!.movements.size)
    }

    @Test
    fun deletingAGoalWithHistoryOffersArchiveInstead() = runTest {
        collectState()
        val cash = account("Cash", 500_00)
        createGoal("Investment Fund", "1000")
        deposit(accountId = cash, amount = "10")
        val goal = overview().activeGoals.single().goal

        viewModel.requestDelete(goal, hasHistory = viewModel.details.value!!.movements.isNotEmpty())
        assertNotNull(viewModel.overlay.value.deleteBlocked)
        viewModel.archive(goal)
        assertNull(viewModel.overlay.value.deleteBlocked)
        assertEquals(goal.id, overview().archivedGoals.single().goal.id)
        assertEquals(GoalsMessage.Kind.ARCHIVED, viewModel.overlay.value.message!!.kind)

        viewModel.undoArchive(goal.id)
        assertEquals(goal.id, overview().activeGoals.single().goal.id)
    }

    @Test
    fun deletingAnUnusedGoalAsksThenRemovesIt() = runTest {
        collectState()
        createGoal("Wedding", "1000")
        val goal = overview().activeGoals.single().goal
        viewModel.requestDelete(goal, hasHistory = false)
        assertEquals(goal, viewModel.overlay.value.pendingDelete)
        viewModel.confirmDelete()
        assertTrue(overview().isEmpty)
        assertNull(viewModel.overlay.value.selectedGoalId)
    }

    @Test
    fun fundAccountsNeverAppearAsMovementAccounts() = runTest {
        collectState()
        account("Cash", 100_00)
        createGoal("A", "10")
        createGoal("B", "10")
        assertEquals(listOf("Cash"), viewModel.accounts.value.eligibleFor("EGP").map { it.account.name })
    }
}
