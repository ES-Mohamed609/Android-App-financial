package com.esmohamed609.personalfinance.core.domain.expense

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ExpenseUseCasesTest {

    private val accounts = FakeAccountRepository()
    private val expenses = FakeExpenseRepository(accounts)
    private var now = Instant.parse("2026-12-10T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private val imported = mutableListOf<String>()
    private val receipts = object : ReceiptStore {
        override suspend fun import(sourceUri: String): String? =
            if (sourceUri.startsWith("content://")) "file:///receipts/${imported.size}.jpg".also { imported += sourceUri } else null

        override suspend fun prune(keep: Set<String>): Int = 0
    }
    private val useCases = ExpenseUseCases.create(expenses, accounts, receipts, timeProvider = { now }, zone = { ZoneOffset.UTC })
    private val accountUseCases = AccountUseCases.create(
        accounts,
        AccountHistoryChecker(listOf(ExpenseAccountHistorySource(expenses))),
        timeProvider = { now },
    )
    private val food get() = expenses.categoryId(DefaultExpenseCategory.FOOD)

    private suspend fun account(name: String, currency: String = "EGP"): Long =
        (accountUseCases.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = currency, openingBalance = 0)) as SaveAccountResult.Saved).id

    private fun draft(
        amount: String,
        accountId: Long?,
        categoryId: Long? = food,
        necessity: Necessity? = Necessity.ESSENTIAL,
        date: LocalDate = today,
        id: Long? = null,
        description: String = "",
        notes: String = "",
    ) = ExpenseDraft(id, amount, accountId, categoryId, date, necessity, description, notes)

    private suspend fun add(draft: ExpenseDraft) = (useCases.saveExpense(draft) as SaveExpenseResult.Saved).id

    private suspend fun invalid(draft: ExpenseDraft) = (useCases.saveExpense(draft) as SaveExpenseResult.Invalid).errors

    @Test
    fun addStoresExactAmountTrimmedTextNecessityAndTimestamps() = runTest {
        val wallet = account("Wallet")
        val id = add(draft("1,250.75", wallet, description = "  Weekly   groceries ", notes = " Carrefour \n"))

        val stored = expenses.getExpense(id)!!
        assertEquals(1_250_75L, stored.amount)
        assertEquals("EGP", stored.currencyCode)
        assertEquals("Weekly groceries", stored.description)
        assertEquals("Carrefour", stored.notes)
        assertEquals(Necessity.ESSENTIAL, stored.necessity)
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)
    }

    @Test
    fun rejectsInvalidAmounts() = runTest {
        val wallet = account("Wallet")
        assertEquals(setOf(ExpenseValidationError.AMOUNT_BLANK), invalid(draft("", wallet)))
        assertEquals(setOf(ExpenseValidationError.AMOUNT_INVALID), invalid(draft("12a", wallet)))
        assertEquals(setOf(ExpenseValidationError.AMOUNT_NOT_POSITIVE), invalid(draft("0", wallet)))
        assertEquals(setOf(ExpenseValidationError.AMOUNT_NOT_POSITIVE), invalid(draft("-5", wallet)))
        assertEquals(setOf(ExpenseValidationError.AMOUNT_TOO_MANY_DECIMALS), invalid(draft("1.234", wallet)))
        assertEquals(setOf(ExpenseValidationError.AMOUNT_TOO_LARGE), invalid(draft("1000000001", wallet)))
        assertTrue(expenses.all.isEmpty())
    }

    @Test
    fun decimalsFollowTheAccountCurrency() = runTest {
        val kwd = account("Kuwait", currency = "KWD")
        val id = add(draft("1.235", kwd))
        assertEquals(1_235L, expenses.getExpense(id)!!.amount)
        assertEquals("KWD", expenses.getExpense(id)!!.currencyCode)
    }

    @Test
    fun rejectsMissingFieldsFutureDatesAndLongText() = runTest {
        val wallet = account("Wallet")
        assertEquals(
            setOf(
                ExpenseValidationError.ACCOUNT_MISSING,
                ExpenseValidationError.CATEGORY_MISSING,
                ExpenseValidationError.NECESSITY_MISSING,
                ExpenseValidationError.DATE_IN_FUTURE,
            ),
            invalid(draft("10", accountId = null, categoryId = null, necessity = null, date = today.plusDays(1))),
        )
        assertEquals(
            setOf(ExpenseValidationError.DESCRIPTION_TOO_LONG, ExpenseValidationError.NOTES_TOO_LONG),
            invalid(draft("10", wallet, description = "x".repeat(81), notes = "y".repeat(501))),
        )
        assertEquals(setOf(ExpenseValidationError.ACCOUNT_MISSING), invalid(draft("10", accountId = 999)))
    }

    @Test
    fun historicalDatesAreAllowed() = runTest {
        val wallet = account("Wallet")
        val id = add(draft("10", wallet, date = LocalDate.of(2019, 2, 28)))
        assertEquals(LocalDate.of(2019, 2, 28), expenses.getExpense(id)!!.date)
    }

    @Test
    fun archivedAccountRejectsNewExpensesButKeepsExistingOnes() = runTest {
        val wallet = account("Wallet")
        val id = add(draft("10", wallet))
        accountUseCases.archiveAccount(wallet)

        assertEquals(setOf(ExpenseValidationError.ACCOUNT_ARCHIVED), invalid(draft("5", wallet)))
        // Editing an expense that already lives in the archived account is still allowed.
        assertTrue(useCases.saveExpense(draft("12", wallet, id = id)) is SaveExpenseResult.Saved)
        assertEquals(12_00L, expenses.getExpense(id)!!.amount)
    }

    @Test
    fun archivedCategoryRejectsNewExpensesButKeepsExistingOnes() = runTest {
        val wallet = account("Wallet")
        val gym = (useCases.saveCategory("Gym") as SaveCategoryResult.Saved).id
        val id = add(draft("300", wallet, categoryId = gym, necessity = Necessity.OPTIONAL))
        assertEquals(RemoveCategoryResult.Archived, useCases.removeCategory(gym))

        assertEquals(setOf(ExpenseValidationError.CATEGORY_ARCHIVED), invalid(draft("5", wallet, categoryId = gym)))
        assertTrue(useCases.saveExpense(draft("250", wallet, categoryId = gym, id = id)) is SaveExpenseResult.Saved)
    }

    @Test
    fun editKeepsCreationTimeAndUpdatesEverythingElse() = runTest {
        val wallet = account("Wallet")
        val bank = account("Bank")
        val id = add(draft("40", wallet))

        now = Instant.parse("2026-12-11T09:00:00Z")
        add(
            draft(
                "39.99",
                bank,
                categoryId = expenses.categoryId(DefaultExpenseCategory.ENTERTAINMENT),
                necessity = Necessity.OPTIONAL,
                date = today.minusDays(3),
                id = id,
            ).copy(receiptUri = "file:///r.jpg"),
        )

        val edited = expenses.getExpense(id)!!
        assertEquals(39_99L, edited.amount)
        assertEquals(bank, edited.accountId)
        assertEquals(Necessity.OPTIONAL, edited.necessity)
        assertEquals("file:///r.jpg", edited.receiptUri)
        assertEquals(Instant.parse("2026-12-10T10:00:00Z"), edited.createdAt)
        assertEquals(now, edited.updatedAt)
    }

    @Test
    fun editingAMissingExpenseReportsNotFound() = runTest {
        val wallet = account("Wallet")
        assertEquals(SaveExpenseResult.NotFound, useCases.saveExpense(draft("10", wallet, id = 42)))
    }

    @Test
    fun blankReceiptIsStoredAsNone() = runTest {
        val wallet = account("Wallet")
        val id = add(draft("10", wallet).copy(receiptUri = "  "))
        assertNull(expenses.getExpense(id)!!.receiptUri)
    }

    @Test
    fun deleteReturnsTheRecordAndRestorePutsItBackOnce() = runTest {
        val wallet = account("Wallet")
        val id = add(draft("10", wallet))
        val original = expenses.getExpense(id)!!

        val deleted = useCases.deleteExpense(id)
        assertEquals(original, deleted)
        assertNull(useCases.deleteExpense(id))

        assertTrue(useCases.restoreExpense(deleted!!))
        assertEquals(original, expenses.getExpense(id))
        assertFalse(useCases.restoreExpense(deleted))
    }

    @Test
    fun accountWithExpensesCanOnlyBeArchived() = runTest {
        val wallet = account("Wallet")
        add(draft("10", wallet))
        assertEquals(DeleteAccountResult.HasHistory, accountUseCases.deleteAccount(wallet))
    }

    @Test
    fun customCategoriesValidateNamesAndReviveArchivedOnes() = runTest {
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_BLANK), useCases.saveCategory("  "))
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_DUPLICATE), useCases.saveCategory("food"))
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_TOO_LONG), useCases.saveCategory("x".repeat(31)))
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.BUILT_IN), useCases.saveCategory("Meals", id = food))

        val wallet = account("Wallet")
        val pets = (useCases.saveCategory("  Pets ") as SaveCategoryResult.Saved).id
        assertEquals("Pets", expenses.getCategory(pets)!!.name)
        add(draft("10", wallet, categoryId = pets))
        useCases.removeCategory(pets)
        assertTrue(expenses.getCategory(pets)!!.isArchived)

        assertEquals(SaveCategoryResult.Saved(pets), useCases.saveCategory("PETS"))
        assertFalse(expenses.getCategory(pets)!!.isArchived)
    }

    @Test
    fun receiptsAreImportedThroughTheStore() = runTest {
        assertEquals("file:///receipts/0.jpg", useCases.importReceipt("content://media/1"))
        assertNull(useCases.importReceipt("https://example.com/x.jpg"))
    }

    @Test
    fun builtInCategoriesSuggestNecessity() {
        assertEquals(Necessity.ESSENTIAL, DefaultExpenseCategory.BILLS.suggestedNecessity)
        assertEquals(Necessity.OPTIONAL, DefaultExpenseCategory.ENTERTAINMENT.suggestedNecessity)
        assertEquals(
            listOf("Food", "Transportation", "Shopping", "Bills", "Education", "Entertainment", "Health", "Family", "Subscriptions", "Other"),
            DefaultExpenseCategory.entries.map { it.defaultName },
        )
    }
}
