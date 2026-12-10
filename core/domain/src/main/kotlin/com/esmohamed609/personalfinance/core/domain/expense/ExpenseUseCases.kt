package com.esmohamed609.personalfinance.core.domain.expense

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.income.AmountParseResult
import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.domain.income.IncomeAmount
import com.esmohamed609.personalfinance.core.domain.income.IncomeClock
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/** Expense use cases, grouped for manual dependency wiring. */
class ExpenseUseCases(
    val observeCategories: ObserveExpenseCategoriesUseCase,
    val getExpense: GetExpenseUseCase,
    val saveExpense: SaveExpenseUseCase,
    val deleteExpense: DeleteExpenseUseCase,
    val restoreExpense: RestoreExpenseUseCase,
    val saveCategory: SaveExpenseCategoryUseCase,
    val removeCategory: RemoveExpenseCategoryUseCase,
    val importReceipt: ImportReceiptUseCase,
    val clock: IncomeClock,
) {
    companion object {
        fun create(
            expenseRepository: ExpenseRepository,
            accountRepository: AccountRepository,
            receiptStore: ReceiptStore,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ): ExpenseUseCases {
            val clock = IncomeClock(timeProvider, zone)
            return ExpenseUseCases(
                observeCategories = ObserveExpenseCategoriesUseCase(expenseRepository),
                getExpense = GetExpenseUseCase(expenseRepository),
                saveExpense = SaveExpenseUseCase(expenseRepository, accountRepository, clock),
                deleteExpense = DeleteExpenseUseCase(expenseRepository),
                restoreExpense = RestoreExpenseUseCase(expenseRepository, accountRepository),
                saveCategory = SaveExpenseCategoryUseCase(expenseRepository),
                removeCategory = RemoveExpenseCategoryUseCase(expenseRepository),
                importReceipt = ImportReceiptUseCase(receiptStore),
                clock = clock,
            )
        }
    }
}

/** Counts expenses per account, so accounts with expenses can only be archived. */
class ExpenseAccountHistorySource(private val repository: ExpenseRepository) : AccountHistorySource {
    override suspend fun recordCount(accountId: Long): Int = repository.countForAccount(accountId)
}

class ObserveExpenseCategoriesUseCase(private val repository: ExpenseRepository) {
    operator fun invoke(): Flow<List<ExpenseCategory>> = repository.observeCategories()
}

class GetExpenseUseCase(private val repository: ExpenseRepository) {
    suspend operator fun invoke(id: Long): Expense? = repository.getExpense(id)
}

/** What the user entered in the expense form. [id] is null for a new expense. */
data class ExpenseDraft(
    val id: Long? = null,
    val amountText: String,
    val accountId: Long?,
    val categoryId: Long?,
    val date: LocalDate,
    val necessity: Necessity?,
    val description: String = "",
    val notes: String = "",
    val receiptUri: String? = null,
)

enum class ExpenseValidationError {
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_TOO_MANY_DECIMALS,
    ACCOUNT_MISSING,

    /** New spending can't come from an archived account. Existing expenses may stay in one. */
    ACCOUNT_ARCHIVED,
    CATEGORY_MISSING,
    CATEGORY_ARCHIVED,
    NECESSITY_MISSING,
    DATE_IN_FUTURE,
    DESCRIPTION_TOO_LONG,
    NOTES_TOO_LONG,
}

sealed interface SaveExpenseResult {
    data class Saved(val id: Long) : SaveExpenseResult
    data class Invalid(val errors: Set<ExpenseValidationError>) : SaveExpenseResult
    data object NotFound : SaveExpenseResult
}

/** Same strict rules as income: positive, at most the currency's decimals, at most 1 billion. */
object ExpenseAmount {
    fun parse(text: String, currencyCode: String): Pair<Long?, ExpenseValidationError?> =
        when (val result = IncomeAmount.parse(text, currencyCode)) {
            is AmountParseResult.Valid -> result.minorUnits to null
            is AmountParseResult.Invalid -> null to when (result.error) {
                IncomeValidationError.AMOUNT_BLANK -> ExpenseValidationError.AMOUNT_BLANK
                IncomeValidationError.AMOUNT_NOT_POSITIVE -> ExpenseValidationError.AMOUNT_NOT_POSITIVE
                IncomeValidationError.AMOUNT_TOO_LARGE -> ExpenseValidationError.AMOUNT_TOO_LARGE
                IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS -> ExpenseValidationError.AMOUNT_TOO_MANY_DECIMALS
                else -> ExpenseValidationError.AMOUNT_INVALID
            }
        }
}

/** Creates or edits an expense after validating every field. */
class SaveExpenseUseCase(
    private val repository: ExpenseRepository,
    private val accounts: AccountRepository,
    private val clock: IncomeClock,
) {
    suspend operator fun invoke(draft: ExpenseDraft): SaveExpenseResult {
        val existing = draft.id?.let { repository.getExpense(it) ?: return SaveExpenseResult.NotFound }
        val errors = mutableSetOf<ExpenseValidationError>()

        // Savings fund accounts only move money by transfer, never pay expenses.
        val account = draft.accountId?.let { accounts.getAccount(it) }?.takeIf { it.type.isUserSelectable }
        when {
            account == null -> errors += ExpenseValidationError.ACCOUNT_MISSING
            !account.isActive && account.id != existing?.accountId -> errors += ExpenseValidationError.ACCOUNT_ARCHIVED
        }

        val category = draft.categoryId?.let { repository.getCategory(it) }
        when {
            category == null -> errors += ExpenseValidationError.CATEGORY_MISSING
            category.isArchived && category.id != existing?.categoryId -> errors += ExpenseValidationError.CATEGORY_ARCHIVED
        }

        if (draft.necessity == null) errors += ExpenseValidationError.NECESSITY_MISSING

        val (amount, amountError) = ExpenseAmount.parse(
            draft.amountText,
            account?.currencyCode ?: SupportedCurrencies.DEFAULT,
        )
        if (amountError != null) errors += amountError

        if (draft.date.isAfter(clock.today())) errors += ExpenseValidationError.DATE_IN_FUTURE

        val description = draft.description.trim().replace(Regex("\\s+"), " ")
        val notes = draft.notes.trim()
        if (description.length > MAX_DESCRIPTION_LENGTH) errors += ExpenseValidationError.DESCRIPTION_TOO_LONG
        if (notes.length > MAX_NOTES_LENGTH) errors += ExpenseValidationError.NOTES_TOO_LONG

        if (errors.isNotEmpty() || account == null || category == null || amount == null || draft.necessity == null) {
            return SaveExpenseResult.Invalid(errors)
        }

        val now = clock.now()
        val receipt = draft.receiptUri?.takeIf { it.isNotBlank() }
        return if (existing == null) {
            val id = repository.createExpense(
                Expense(
                    id = 0,
                    amount = amount,
                    currencyCode = account.currencyCode,
                    accountId = account.id,
                    categoryId = category.id,
                    date = draft.date,
                    necessity = draft.necessity,
                    description = description,
                    notes = notes,
                    receiptUri = receipt,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            SaveExpenseResult.Saved(id)
        } else {
            // The creation time is history and never changes through an edit.
            val updated = existing.copy(
                amount = amount,
                currencyCode = account.currencyCode,
                accountId = account.id,
                categoryId = category.id,
                date = draft.date,
                necessity = draft.necessity,
                description = description,
                notes = notes,
                receiptUri = receipt,
                updatedAt = now,
            )
            if (repository.updateExpense(updated)) SaveExpenseResult.Saved(existing.id) else SaveExpenseResult.NotFound
        }
    }

    companion object {
        const val MAX_DESCRIPTION_LENGTH = 80
        const val MAX_NOTES_LENGTH = 500
    }
}

/** Deletes an expense and returns it so the caller can offer Undo. Null when it was already gone. */
class DeleteExpenseUseCase(private val repository: ExpenseRepository) {
    suspend operator fun invoke(id: Long): Expense? {
        val expense = repository.getExpense(id) ?: return null
        return if (repository.deleteExpense(id)) expense else null
    }
}

/** Undo for [DeleteExpenseUseCase]: restores the exact record, id, receipt and timestamps included. */
class RestoreExpenseUseCase(
    private val repository: ExpenseRepository,
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(expense: Expense): Boolean {
        if (repository.getExpense(expense.id) != null) return false
        if (accounts.getAccount(expense.accountId) == null) return false
        if (repository.getCategory(expense.categoryId) == null) return false
        return repository.restoreExpense(expense)
    }
}

/**
 * Creates a custom category ([id] null) or renames one. Adding a name that matches an archived
 * category brings that category back instead of making a duplicate.
 */
class SaveExpenseCategoryUseCase(private val repository: ExpenseRepository) {
    suspend operator fun invoke(name: String, id: Long? = null): SaveCategoryResult {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        val existing = id?.let { repository.getCategory(it) ?: return SaveCategoryResult.NotFound }
        if (existing?.isDefault == true) return SaveCategoryResult.Invalid(CategoryValidationError.BUILT_IN)
        if (clean.isEmpty()) return SaveCategoryResult.Invalid(CategoryValidationError.NAME_BLANK)
        if (clean.length > MAX_NAME_LENGTH) return SaveCategoryResult.Invalid(CategoryValidationError.NAME_TOO_LONG)

        val sameName = repository.getCategories().firstOrNull { it.id != id && it.name.equals(clean, ignoreCase = true) }
        if (sameName != null) {
            if (existing == null && sameName.isArchived) {
                repository.updateCategory(sameName.copy(isArchived = false))
                return SaveCategoryResult.Saved(sameName.id)
            }
            return SaveCategoryResult.Invalid(CategoryValidationError.NAME_DUPLICATE)
        }

        return if (existing == null) {
            SaveCategoryResult.Saved(repository.createCategory(clean))
        } else {
            repository.updateCategory(existing.copy(name = clean))
            SaveCategoryResult.Saved(existing.id)
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 30
    }
}

/** Deletes an unused custom category, or archives it when expenses still use it. */
class RemoveExpenseCategoryUseCase(private val repository: ExpenseRepository) {
    suspend operator fun invoke(id: Long): RemoveCategoryResult {
        val category = repository.getCategory(id) ?: return RemoveCategoryResult.NotFound
        if (category.isDefault) return RemoveCategoryResult.BuiltIn
        return if (repository.countForCategory(id) > 0) {
            repository.updateCategory(category.copy(isArchived = true))
            RemoveCategoryResult.Archived
        } else if (repository.deleteCategory(id)) {
            RemoveCategoryResult.Deleted
        } else {
            RemoveCategoryResult.NotFound
        }
    }
}

/** Copies a picked receipt image into app storage. */
class ImportReceiptUseCase(private val store: ReceiptStore) {
    suspend operator fun invoke(sourceUri: String): String? = store.import(sourceUri)
}

/** Deletes receipt files that no expense points at, such as replaced or discarded ones. */
class PruneReceiptsUseCase(private val repository: ExpenseRepository, private val store: ReceiptStore) {
    suspend operator fun invoke(): Int = store.prune(repository.receiptUris())
}
