package com.esmohamed609.personalfinance.feature.expense

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseAccountHistorySource
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseValidationError
import com.esmohamed609.personalfinance.core.domain.expense.ReceiptStore
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModelTest {

    private val accountRepository = InMemoryAccountRepository()
    private val expenseRepository = FakeExpenseRepository(accountRepository)
    private val now = Instant.parse("2026-12-10T08:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private val receipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? =
            if (sourceUri == "content://broken") null else "file:///receipts/copy.jpg"

        override suspend fun prune(keep: Set<String>): Int = 0
    }
    private lateinit var accounts: AccountUseCases
    private lateinit var viewModel: ExpenseViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        accounts = AccountUseCases.create(
            accountRepository,
            AccountHistoryChecker(listOf(ExpenseAccountHistorySource(expenseRepository))),
            timeProvider = { now },
        )
        val expenses = ExpenseUseCases.create(expenseRepository, accountRepository, receipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
        viewModel = ExpenseViewModel(expenses, accounts)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun account(name: String, opening: Long = 0) =
        (accounts.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = opening)) as SaveAccountResult.Saved).id

    private fun editor() = viewModel.overlay.value.editor!!

    private fun category(key: DefaultExpenseCategory) = expenseRepository.categoryId(key)

    @Test
    fun newExpensePrefillsTodayAndTheOnlyAccount() = runTest {
        val wallet = account("Wallet")
        viewModel.startCreate()
        assertEquals(today, editor().date)
        assertEquals(wallet, editor().accountId)
        assertNull(editor().necessity)
    }

    @Test
    fun categorySuggestsNecessityUntilTheUserChooses() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.onCategoryChange(category(DefaultExpenseCategory.BILLS))
        assertEquals(Necessity.ESSENTIAL, editor().necessity)
        viewModel.onCategoryChange(category(DefaultExpenseCategory.ENTERTAINMENT))
        assertEquals(Necessity.OPTIONAL, editor().necessity)

        viewModel.onNecessityChange(Necessity.ESSENTIAL)
        viewModel.onCategoryChange(category(DefaultExpenseCategory.SHOPPING))
        assertEquals(Necessity.ESSENTIAL, editor().necessity)
    }

    @Test
    fun savingAValidExpenseClosesTheFormAndConfirms() = runTest {
        val wallet = account("Wallet")
        viewModel.startCreate()
        viewModel.onAmountChange("12.5x0")
        assertEquals("12.50", editor().amountText)
        viewModel.onCategoryChange(category(DefaultExpenseCategory.FOOD))
        viewModel.onDescriptionChange("Lunch")
        viewModel.save()

        assertNull(viewModel.overlay.value.editor)
        assertEquals(ExpenseMessage.Kind.ADDED, viewModel.overlay.value.message?.kind)
        val stored = expenseRepository.all.single()
        assertEquals(12_50L, stored.amount)
        assertEquals(wallet, stored.accountId)
        assertEquals(Necessity.ESSENTIAL, stored.necessity)
    }

    @Test
    fun invalidFormKeepsItOpenWithErrors() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.save()
        assertEquals(
            setOf(ExpenseValidationError.AMOUNT_BLANK, ExpenseValidationError.CATEGORY_MISSING, ExpenseValidationError.NECESSITY_MISSING),
            editor().errors,
        )
        viewModel.onAmountChange("5")
        assertEquals(setOf(ExpenseValidationError.CATEGORY_MISSING, ExpenseValidationError.NECESSITY_MISSING), editor().errors)
        assertTrue(expenseRepository.all.isEmpty())
    }

    @Test
    fun warnsWhenAnExpenseWouldOverdrawTheAccount() = runTest {
        val wallet = account("Wallet", opening = 100_00)
        viewModel.startCreate(accountId = wallet)
        viewModel.onAmountChange("150")
        assertEquals(-50_00L, viewModel.balanceAfterSave(editor(), viewModel.accountList.value))
        viewModel.onAmountChange("80")
        assertEquals(20_00L, viewModel.balanceAfterSave(editor(), viewModel.accountList.value))
    }

    @Test
    fun receiptIsCopiedAndAttached() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.onReceiptPicked("content://media/42")
        assertEquals("file:///receipts/copy.jpg", editor().receiptUri)

        viewModel.removeReceipt()
        assertNull(editor().receiptUri)

        viewModel.onReceiptPicked("content://broken")
        assertNull(editor().receiptUri)
        assertEquals(ExpenseMessage.Kind.RECEIPT_FAILED, viewModel.overlay.value.message?.kind)
    }

    @Test
    fun editLoadsTheExpenseAndDeleteOffersUndo() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.onAmountChange("40")
        viewModel.onCategoryChange(category(DefaultExpenseCategory.HEALTH))
        viewModel.save()
        val stored = expenseRepository.all.single()

        viewModel.startEdit(stored)
        assertEquals("40.00", editor().amountText)
        assertEquals(Necessity.ESSENTIAL, editor().necessity)
        viewModel.requestDelete()
        viewModel.confirmDelete()

        assertTrue(expenseRepository.all.isEmpty())
        val message = viewModel.overlay.value.message!!
        assertEquals(ExpenseMessage.Kind.DELETED, message.kind)
        viewModel.undoDelete(message.deleted!!)
        assertEquals(stored, expenseRepository.all.single())
    }

    @Test
    fun deleteFromDetailsNeedsConfirmation() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.onAmountChange("9")
        viewModel.onCategoryChange(category(DefaultExpenseCategory.FOOD))
        viewModel.save()
        val id = expenseRepository.all.single().id

        viewModel.requestDeleteById(id)
        assertEquals(id, viewModel.overlay.value.pendingDeleteId)
        viewModel.dismissDelete()
        assertEquals(1, expenseRepository.all.size)
    }

    @Test
    fun newCategoryFromTheFormIsSelected() = runTest {
        account("Wallet")
        viewModel.startCreate()
        viewModel.startAddCategory(selectInEditor = true)
        viewModel.onCategoryNameChange("Gym")
        viewModel.saveCategory()

        val gym = expenseRepository.getCategories().first { it.name == "Gym" }
        assertEquals(gym.id, editor().categoryId)
        assertNull(viewModel.overlay.value.categoryDialog)
    }
}
