package com.esmohamed609.personalfinance.feature.transfers

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest
import com.esmohamed609.personalfinance.core.domain.transfer.TransferResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferUseCases
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountType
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
class TransfersViewModelTest {

    private val accountRepository = InMemoryAccountRepository()
    private val store = InMemoryTransfers(accountRepository)
    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private lateinit var accounts: AccountUseCases
    private lateinit var viewModel: TransfersViewModel
    private lateinit var transfers: TransferUseCases
    private var keyCounter = 0

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(TransferAccountHistorySource(store))),
            timeProvider = { now },
        )
        transfers = TransferUseCases.create(store, accountRepository, store.balances, store.runner, timeProvider = { now }, zone = { ZoneOffset.UTC })
        viewModel = TransfersViewModel(transfers, accounts, newIdempotencyKey = { "key-${keyCounter++}" })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private suspend fun account(name: String, opening: Long, currency: String = "EGP") =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = currency, openingBalance = opening)) as SaveAccountResult.Saved).id

    private fun editor() = viewModel.overlay.value.editor!!

    private fun success() = viewModel.uiState.value as TransfersUiState.Success

    @Test
    fun newTransferPrefillsTwoAccountsAndToday() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        collectState()

        viewModel.startCreate()

        assertEquals(cash, editor().fromAccountId)
        assertEquals(bank, editor().toAccountId)
        assertEquals(today, editor().date)
        assertEquals("key-0", editor().idempotencyKey)
        assertTrue(success().canTransfer)
    }

    @Test
    fun savingMovesMoneyAndShowsTheHistory() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        collectState()

        viewModel.startCreate()
        viewModel.onAmountChange("25.50")
        viewModel.onNotesChange("Rent")
        viewModel.save()

        assertNull(viewModel.overlay.value.editor)
        assertEquals(TransferMessage.Kind.CREATED, viewModel.overlay.value.message?.kind)
        val stored = store.all.single()
        assertEquals(25_50L, stored.amount)
        assertEquals(cash, stored.fromAccountId)
        assertEquals(bank, stored.toAccountId)
        assertEquals("Rent", success().transfers.single().transfer.notes)
        assertEquals(74_50L, store.balances.balanceOf(cash))
    }

    @Test
    fun aRepeatedSaveOfTheSameFormMovesMoneyOnce() = runTest {
        val cash = account("Cash", 100_00)
        account("Bank", 0)
        collectState()
        viewModel.startCreate()
        val form = editor()
        viewModel.onAmountChange("10")
        viewModel.save()

        // The same form submitted again (same key), e.g. a second tap that arrived late.
        val replay = transfers.engine.execute(TransferRequest(form.fromAccountId, form.toAccountId, 10_00, today, "", form.idempotencyKey))

        assertTrue(replay is TransferResult.Duplicate)
        assertEquals(1, store.all.size)
        assertEquals(90_00L, store.balances.balanceOf(cash))
    }

    @Test
    fun badAmountIsShownWithoutCallingTheEngine() = runTest {
        account("Cash", 100_00)
        account("Bank", 0)
        collectState()
        viewModel.startCreate()

        viewModel.onAmountChange("")
        viewModel.save()
        assertEquals(setOf(TransferValidationError.AMOUNT_BLANK), editor().errors)

        viewModel.onAmountChange("1.234")
        viewModel.save()
        assertTrue(TransferValidationError.AMOUNT_TOO_MANY_DECIMALS in editor().errors)
        assertTrue(store.all.isEmpty())
    }

    @Test
    fun insufficientBalanceKeepsTheFormOpenWithTheReason() = runTest {
        val cash = account("Cash", 10_00)
        account("Bank", 0)
        collectState()
        viewModel.startCreate()
        viewModel.onAmountChange("10.01")

        viewModel.save()

        assertEquals(InsufficientFundsInfo(cash, 10_00, 10_01), editor().insufficient)
        assertFalse(editor().isSaving)
        assertTrue(store.all.isEmpty())
        viewModel.onAmountChange("10")
        assertNull(editor().insufficient)
    }

    @Test
    fun storageFailureKeepsTheFormAndKeyForARetry() = runTest {
        account("Cash", 100_00)
        account("Bank", 0)
        collectState()
        viewModel.startCreate()
        val key = editor().idempotencyKey
        viewModel.onAmountChange("5")
        store.failWrites = true

        viewModel.save()

        assertTrue(editor().failed)
        assertEquals(key, editor().idempotencyKey)
        assertTrue(store.all.isEmpty())

        store.failWrites = false
        viewModel.save()
        assertEquals(key, store.all.single().idempotencyKey)
    }

    @Test
    fun pickingTheSameAccountOnBothSidesSwapsThem() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        collectState()
        viewModel.startCreate()

        viewModel.onToChange(cash)
        assertEquals(bank, editor().fromAccountId)
        assertEquals(cash, editor().toAccountId)

        viewModel.swapAccounts()
        assertEquals(cash, editor().fromAccountId)
        assertEquals(bank, editor().toAccountId)
    }

    @Test
    fun editChangesTheTransferAndKeepsItsKey() = runTest {
        val cash = account("Cash", 100_00)
        val bank = account("Bank", 0)
        collectState()
        viewModel.startCreate()
        viewModel.onAmountChange("10")
        viewModel.save()
        val original = store.all.single()

        viewModel.startEdit(original)
        assertEquals("10.00", editor().amountText)
        viewModel.onAmountChange("30")
        viewModel.save()

        assertEquals(TransferMessage.Kind.UPDATED, viewModel.overlay.value.message?.kind)
        assertEquals(30_00L, store.all.single().amount)
        assertEquals(original.idempotencyKey, store.all.single().idempotencyKey)
        assertEquals(70_00L, store.balances.balanceOf(cash))
        assertEquals(30_00L, store.balances.balanceOf(bank))
    }

    @Test
    fun deleteAndUndo() = runTest {
        val cash = account("Cash", 100_00)
        account("Bank", 0)
        collectState()
        viewModel.startCreate()
        viewModel.onAmountChange("40")
        viewModel.save()
        val stored = store.all.single()

        viewModel.requestDelete(stored.id)
        assertEquals(stored.id, viewModel.overlay.value.pendingDeleteId)
        viewModel.confirmDelete()

        val message = viewModel.overlay.value.message!!
        assertEquals(TransferMessage.Kind.DELETED, message.kind)
        assertTrue(store.all.isEmpty())
        assertEquals(100_00L, store.balances.balanceOf(cash))

        viewModel.undoDelete(message.deleted!!)
        assertEquals(listOf(stored), store.all)
        assertEquals(60_00L, store.balances.balanceOf(cash))
    }

    @Test
    fun oneAccountCannotTransfer() = runTest {
        account("Cash", 100_00)
        account("Dollars", 100_00, currency = "USD")
        collectState()
        assertFalse(success().canTransfer)
    }
}
