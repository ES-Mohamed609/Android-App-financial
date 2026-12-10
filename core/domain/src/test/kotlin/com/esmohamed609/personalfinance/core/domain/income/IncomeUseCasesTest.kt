package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class IncomeUseCasesTest {

    private val accounts = FakeAccountRepository()
    private val incomes = FakeIncomeRepository(accounts)
    private var now = Instant.parse("2026-12-10T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private val useCases = IncomeUseCases.create(incomes, accounts, timeProvider = { now }, zone = { ZoneOffset.UTC })
    private val accountUseCases = AccountUseCases.create(
        accounts,
        AccountHistoryChecker(listOf(IncomeAccountHistorySource(incomes))),
        timeProvider = { now },
    )
    private val salary get() = incomes.categoryId(DefaultIncomeCategory.SALARY)
    private val gifts get() = incomes.categoryId(DefaultIncomeCategory.GIFTS)

    private suspend fun account(name: String, currency: String = "EGP"): Long =
        (accountUseCases.saveAccount(AccountDraft(name = name, type = AccountType.CASH, currencyCode = currency, openingBalance = 0)) as SaveAccountResult.Saved).id

    private suspend fun add(
        amount: String,
        accountId: Long,
        categoryId: Long = salary,
        date: LocalDate = today,
        description: String = "",
    ): Long = (useCases.saveIncome(IncomeDraft(null, amount, accountId, categoryId, date, description)) as SaveIncomeResult.Saved).id

    private suspend fun invalid(draft: IncomeDraft) = (useCases.saveIncome(draft) as SaveIncomeResult.Invalid).errors

    @Test
    fun addStoresExactAmountTrimmedTextAndTimestamps() = runTest {
        val wallet = account("Wallet")

        val id = add("1,250.75", wallet, description = "  December   salary ")

        val stored = incomes.getIncome(id)!!
        assertEquals(1_250_75L, stored.amount)
        assertEquals("EGP", stored.currencyCode)
        assertEquals("December salary", stored.description)
        assertEquals(now, stored.createdAt)
        assertEquals(now, stored.updatedAt)
    }

    @Test
    fun validationReportsEveryProblem() = runTest {
        val errors = invalid(
            IncomeDraft(
                amountText = "abc",
                accountId = null,
                categoryId = 999,
                date = today.plusDays(1),
                description = "x".repeat(SaveIncomeUseCase.MAX_DESCRIPTION_LENGTH + 1),
                notes = "n".repeat(SaveIncomeUseCase.MAX_NOTES_LENGTH + 1),
            ),
        )

        assertEquals(
            setOf(
                IncomeValidationError.AMOUNT_INVALID,
                IncomeValidationError.ACCOUNT_MISSING,
                IncomeValidationError.CATEGORY_MISSING,
                IncomeValidationError.DATE_IN_FUTURE,
                IncomeValidationError.DESCRIPTION_TOO_LONG,
                IncomeValidationError.NOTES_TOO_LONG,
            ),
            errors,
        )
        assertTrue(incomes.all.isEmpty())
    }

    @Test
    fun decimalsFollowTheAccountCurrency() = runTest {
        val egp = account("EGP wallet")
        val kwd = account("KWD wallet", currency = "KWD")

        assertEquals(
            setOf(IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS),
            invalid(IncomeDraft(null, "10.125", egp, salary, today)),
        )
        val id = add("10.125", kwd)
        assertEquals(10_125L, incomes.getIncome(id)!!.amount)
        assertEquals("KWD", incomes.getIncome(id)!!.currencyCode)
    }

    @Test
    fun zeroAndNegativeAmountsAreRejected() = runTest {
        val wallet = account("Wallet")

        assertEquals(setOf(IncomeValidationError.AMOUNT_NOT_POSITIVE), invalid(IncomeDraft(null, "0", wallet, salary, today)))
        assertEquals(setOf(IncomeValidationError.AMOUNT_NOT_POSITIVE), invalid(IncomeDraft(null, "-10", wallet, salary, today)))
        assertEquals(setOf(IncomeValidationError.AMOUNT_BLANK), invalid(IncomeDraft(null, "", wallet, salary, today)))
    }

    @Test
    fun newIncomeCantUseAnArchivedAccountButExistingIncomeCanStay() = runTest {
        val wallet = account("Wallet")
        val id = add("100", wallet)
        accountUseCases.archiveAccount(wallet)

        assertEquals(setOf(IncomeValidationError.ACCOUNT_ARCHIVED), invalid(IncomeDraft(null, "5", wallet, salary, today)))
        val edit = useCases.saveIncome(IncomeDraft(id, "150", wallet, salary, today))

        assertEquals(SaveIncomeResult.Saved(id), edit)
        assertEquals(150_00L, incomes.getIncome(id)!!.amount)
    }

    @Test
    fun editChangesFieldsButKeepsCreationTime() = runTest {
        val wallet = account("Wallet")
        val bank = account("Bank")
        val created = now
        val id = add("100", wallet)
        now = Instant.parse("2026-12-11T09:00:00Z")

        val result = useCases.saveIncome(
            IncomeDraft(id, "99.99", bank, gifts, LocalDate.of(2026, 12, 1), "Birthday", "From grandma"),
        )

        assertEquals(SaveIncomeResult.Saved(id), result)
        val edited = incomes.getIncome(id)!!
        assertEquals(99_99L, edited.amount)
        assertEquals(bank, edited.accountId)
        assertEquals(gifts, edited.categoryId)
        assertEquals(LocalDate.of(2026, 12, 1), edited.date)
        assertEquals("Birthday", edited.description)
        assertEquals("From grandma", edited.notes)
        assertEquals(created, edited.createdAt)
        assertEquals(now, edited.updatedAt)
        assertEquals(1, incomes.all.size)
    }

    @Test
    fun editingAMissingIncomeReportsNotFound() = runTest {
        val wallet = account("Wallet")
        assertEquals(SaveIncomeResult.NotFound, useCases.saveIncome(IncomeDraft(42, "1", wallet, salary, today)))
    }

    @Test
    fun deleteReturnsTheRecordAndUndoRestoresItExactly() = runTest {
        val wallet = account("Wallet")
        val id = add("300", wallet, description = "Bonus")
        val original = incomes.getIncome(id)!!

        val deleted = useCases.deleteIncome(id)

        assertEquals(original, deleted)
        assertNull(incomes.getIncome(id))
        assertNull(useCases.deleteIncome(id))

        assertTrue(useCases.restoreIncome(deleted!!))
        assertEquals(original, incomes.getIncome(id))
        assertFalse("Restoring twice must not duplicate", useCases.restoreIncome(deleted))
        assertEquals(1, incomes.all.size)
    }

    @Test
    fun accountWithIncomeCanOnlyBeArchivedAndKeepsItsCurrency() = runTest {
        val wallet = account("Wallet")
        val id = add("10", wallet)

        assertEquals(DeleteAccountResult.HasHistory, accountUseCases.deleteAccount(wallet))
        val currencyChange = accountUseCases.saveAccount(
            AccountDraft(id = wallet, name = "Wallet", type = AccountType.CASH, currencyCode = "USD", openingBalance = 0),
        )
        assertTrue(currencyChange is SaveAccountResult.Invalid)

        useCases.deleteIncome(id)
        assertEquals(DeleteAccountResult.Deleted, accountUseCases.deleteAccount(wallet))
    }

    @Test
    fun observeAppliesTheFilterAndSummarizes() = runTest {
        val wallet = account("Wallet")
        val bank = account("Bank")
        add("1000", bank, salary, LocalDate.of(2026, 12, 1), "Payroll")
        add("250.50", wallet, gifts, LocalDate.of(2026, 12, 5), "Eid gift")
        add("900", bank, salary, LocalDate.of(2026, 11, 1), "Payroll")
        val filter = MutableStateFlow(IncomeFilter())

        val everything = useCases.observeIncome(filter).first()
        assertEquals(3, everything.items.size)
        assertEquals(2_150_50L, everything.summary.primaryTotal)
        assertEquals(1_250_50L, everything.summary.thisMonth)
        assertEquals(900_00L, everything.summary.lastMonth)

        filter.value = IncomeFilter(accountIds = setOf(wallet))
        val walletOnly = useCases.observeIncome(filter).first()
        assertEquals(listOf("Eid gift"), walletOnly.items.map { it.income.description })
        assertEquals(250_50L, walletOnly.summary.primaryTotal)
        assertTrue(walletOnly.hasAnyIncome)

        filter.value = IncomeFilter(query = "nothing matches")
        val none = useCases.observeIncome(filter).first()
        assertTrue(none.items.isEmpty())
        assertTrue(none.hasAnyIncome)
    }

    @Test
    fun customCategoriesCanBeAddedRenamedAndRemoved() = runTest {
        val wallet = account("Wallet")
        val id = (useCases.saveCategory("  Tutoring ") as SaveCategoryResult.Saved).id
        assertEquals("Tutoring", incomes.getCategory(id)!!.name)

        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_DUPLICATE), useCases.saveCategory("tutoring"))
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_DUPLICATE), useCases.saveCategory("SALARY"))
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.NAME_BLANK), useCases.saveCategory("  "))
        assertEquals(
            SaveCategoryResult.Invalid(CategoryValidationError.NAME_TOO_LONG),
            useCases.saveCategory("x".repeat(SaveIncomeCategoryUseCase.MAX_NAME_LENGTH + 1)),
        )
        assertEquals(SaveCategoryResult.Invalid(CategoryValidationError.BUILT_IN), useCases.saveCategory("Pay", salary))

        assertEquals(SaveCategoryResult.Saved(id), useCases.saveCategory("Private lessons", id))
        assertEquals("Private lessons", incomes.getCategory(id)!!.name)

        add("50", wallet, categoryId = id)
        assertEquals(RemoveCategoryResult.Archived, useCases.removeCategory(id))
        assertTrue(incomes.getCategory(id)!!.isArchived)
        // Archived categories can't take new income, and adding the name again brings it back.
        assertEquals(setOf(IncomeValidationError.CATEGORY_ARCHIVED), invalid(IncomeDraft(null, "5", wallet, id, today)))
        assertEquals(SaveCategoryResult.Saved(id), useCases.saveCategory("private LESSONS".lowercase()))
        assertFalse(incomes.getCategory(id)!!.isArchived)

        val unused = (useCases.saveCategory("Rent") as SaveCategoryResult.Saved).id
        assertEquals(RemoveCategoryResult.Deleted, useCases.removeCategory(unused))
        assertNull(incomes.getCategory(unused))
        assertEquals(RemoveCategoryResult.BuiltIn, useCases.removeCategory(salary))
        assertNotNull(incomes.getCategory(salary))
    }
}
