package com.esmohamed609.personalfinance.feature.wallets

import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class WalletsViewModelTest {

    private val repository = InMemoryAccountRepository()
    private val history = mutableMapOf<Long, Int>()
    private lateinit var viewModel: WalletsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val useCases = AccountUseCases.create(
            repository = repository,
            historyChecker = AccountHistoryChecker(listOf(AccountHistorySource { history[it] ?: 0 })),
            timeProvider = { Instant.parse("2026-12-10T08:00:00Z") },
        )
        viewModel = WalletsViewModel(useCases)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun overview() = (viewModel.uiState.value as WalletsUiState.Success).overview

    private fun createAccount(name: String, type: AccountType = AccountType.CASH, balance: String = "") {
        viewModel.startCreate()
        viewModel.onTypeChange(type)
        viewModel.onNameChange(name)
        viewModel.onOpeningBalanceChange(balance)
        viewModel.save()
    }

    @Test
    fun `starts empty once the database answers`() = runTest {
        collectState()

        assertTrue(overview().isEmpty)
    }

    @Test
    fun `creating an account closes the editor and shows it with its balance`() = runTest {
        collectState()

        createAccount("Vodafone", AccountType.VODAFONE_CASH, "1,500.25")

        assertNull(viewModel.overlay.value.editor)
        assertEquals(WalletsMessage.Kind.CREATED, viewModel.overlay.value.message?.kind)
        val item = overview().activeAccounts.single()
        assertEquals("Vodafone", item.account.name)
        assertEquals(1_500_25L, item.currentBalance)
        assertEquals(AccountIcon.PHONE, item.account.icon)
        assertEquals(1_500_25L, overview().totals.single().amount)
    }

    @Test
    fun `picking a type applies its icon and color, which can then be changed`() = runTest {
        viewModel.startCreate()
        viewModel.onTypeChange(AccountType.SAVINGS_ACCOUNT)
        assertEquals(AccountIcon.SAVINGS, viewModel.overlay.value.editor!!.icon)
        assertEquals(AccountColor.AMBER, viewModel.overlay.value.editor!!.color)

        viewModel.onIconChange(AccountIcon.STAR)
        viewModel.onColorChange(AccountColor.SKY)

        assertEquals(AccountIcon.STAR, viewModel.overlay.value.editor!!.icon)
        assertEquals(AccountColor.SKY, viewModel.overlay.value.editor!!.color)
    }

    @Test
    fun `invalid input keeps the editor open with errors`() = runTest {
        viewModel.startCreate()
        viewModel.onNameChange("Cash")
        viewModel.onOpeningBalanceChange("12.345")
        viewModel.save()
        assertTrue(viewModel.overlay.value.editor!!.balanceError)

        viewModel.onOpeningBalanceChange("12")
        viewModel.onNameChange(" ")
        viewModel.save()
        val editor = viewModel.overlay.value.editor!!
        assertEquals(AccountEditorState.NameError.BLANK, editor.nameError)
        assertFalse(editor.isSaving)
        assertTrue(repository.all.isEmpty())
    }

    @Test
    fun `duplicate names are reported`() = runTest {
        createAccount("Cash")
        createAccount("cash")

        assertEquals(AccountEditorState.NameError.DUPLICATE, viewModel.overlay.value.editor!!.nameError)
    }

    @Test
    fun `editing prefills the form and saves changes`() = runTest {
        collectState()
        createAccount("Bank", AccountType.BANK_ACCOUNT, "100")
        val account = overview().activeAccounts.single().account

        viewModel.startEdit(account)
        val editor = viewModel.overlay.value.editor!!
        assertEquals("Bank", editor.name)
        assertEquals("100.00", editor.openingBalanceText)
        assertFalse(editor.currencyLocked)

        viewModel.onNameChange("CIB")
        viewModel.onCurrencyChange("USD")
        viewModel.save()

        val updated = overview().activeAccounts.single()
        assertEquals("CIB", updated.account.name)
        assertEquals("USD", updated.account.currencyCode)
        assertEquals(10_000L, updated.currentBalance)
        assertEquals(WalletsMessage.Kind.UPDATED, viewModel.overlay.value.message?.kind)
    }

    @Test
    fun `currency is locked in the editor when the account has history`() = runTest {
        collectState()
        createAccount("Bank")
        val account = overview().activeAccounts.single().account
        history[account.id] = 2

        viewModel.startEdit(account)
        viewModel.onCurrencyChange("USD")

        val editor = viewModel.overlay.value.editor!!
        assertTrue(editor.currencyLocked)
        assertEquals("EGP", editor.currencyCode)
    }

    @Test
    fun `archive moves the account to the archived list and undo restores it`() = runTest {
        collectState()
        createAccount("Cash", balance = "50")
        createAccount("Bank", AccountType.BANK_ACCOUNT, "25")
        val cash = overview().activeAccounts.first { it.account.name == "Cash" }.account

        viewModel.openDetails(cash.id)
        viewModel.archive(cash)

        assertNull(viewModel.overlay.value.selectedAccountId)
        assertEquals(listOf("Bank"), overview().activeAccounts.map { it.account.name })
        assertEquals(listOf("Cash"), overview().archivedAccounts.map { it.account.name })
        assertEquals(25_00L, overview().totals.single().amount)
        val message = viewModel.overlay.value.message!!
        assertEquals(WalletsMessage.Kind.ARCHIVED, message.kind)

        viewModel.undoArchive(message.accountId!!)

        assertEquals(2, overview().activeAccounts.size)
        assertTrue(overview().archivedAccounts.isEmpty())
    }

    @Test
    fun `delete without history asks for confirmation then removes`() = runTest {
        collectState()
        createAccount("Cash")
        val cash = overview().activeAccounts.single().account

        viewModel.requestDelete(cash)
        assertEquals(cash, viewModel.overlay.value.pendingDelete)
        assertNull(viewModel.overlay.value.deleteBlocked)

        viewModel.confirmDelete()

        assertTrue(overview().isEmpty)
        assertEquals(WalletsMessage.Kind.DELETED, viewModel.overlay.value.message?.kind)
    }

    @Test
    fun `delete with history offers archive instead and keeps the account`() = runTest {
        collectState()
        createAccount("Cash")
        val cash = overview().activeAccounts.single().account
        history[cash.id] = 5

        viewModel.requestDelete(cash)

        assertNull(viewModel.overlay.value.pendingDelete)
        assertEquals(cash, viewModel.overlay.value.deleteBlocked)
        assertNotNull(repository.getAccount(cash.id))

        viewModel.archive(cash)

        assertNull(viewModel.overlay.value.deleteBlocked)
        assertFalse(repository.getAccount(cash.id)!!.isActive)
    }

    @Test
    fun `toggles archived section and clears shown messages`() = runTest {
        createAccount("Cash")
        assertFalse(viewModel.overlay.value.showArchived)
        viewModel.toggleArchived()
        assertTrue(viewModel.overlay.value.showArchived)

        viewModel.messageShown()
        assertNull(viewModel.overlay.value.message)
    }
}
