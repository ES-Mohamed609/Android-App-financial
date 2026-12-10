package com.esmohamed609.personalfinance.core.domain.income

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import com.esmohamed609.personalfinance.core.model.income.IncomeSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.ZoneId

/** Income use cases, grouped for manual dependency wiring. */
class IncomeUseCases(
    val observeIncome: ObserveIncomeUseCase,
    val observeCategories: ObserveIncomeCategoriesUseCase,
    val saveIncome: SaveIncomeUseCase,
    val deleteIncome: DeleteIncomeUseCase,
    val restoreIncome: RestoreIncomeUseCase,
    val saveCategory: SaveIncomeCategoryUseCase,
    val removeCategory: RemoveIncomeCategoryUseCase,
    val clock: IncomeClock,
) {
    companion object {
        fun create(
            incomeRepository: IncomeRepository,
            accountRepository: AccountRepository,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ): IncomeUseCases {
            val clock = IncomeClock(timeProvider, zone)
            return IncomeUseCases(
                observeIncome = ObserveIncomeUseCase(incomeRepository, clock),
                observeCategories = ObserveIncomeCategoriesUseCase(incomeRepository),
                saveIncome = SaveIncomeUseCase(incomeRepository, accountRepository, clock),
                deleteIncome = DeleteIncomeUseCase(incomeRepository),
                restoreIncome = RestoreIncomeUseCase(incomeRepository, accountRepository),
                saveCategory = SaveIncomeCategoryUseCase(incomeRepository),
                removeCategory = RemoveIncomeCategoryUseCase(incomeRepository),
                clock = clock,
            )
        }
    }
}

/** The current instant and the user's current calendar day. */
class IncomeClock(private val timeProvider: TimeProvider, private val zone: () -> ZoneId) {
    fun now() = timeProvider.now()
    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()
}

/** Counts income per account, so accounts with income can only be archived. */
class IncomeAccountHistorySource(private val repository: IncomeRepository) : AccountHistorySource {
    override suspend fun recordCount(accountId: Long): Int = repository.countForAccount(accountId)
}

/** The filtered income list and its summary. */
data class IncomeListResult(
    val items: List<IncomeDetails>,
    val summary: IncomeSummary,
    /** True when there is no income at all, as opposed to none matching the filter. */
    val hasAnyIncome: Boolean,
)

class ObserveIncomeUseCase(
    private val repository: IncomeRepository,
    private val clock: IncomeClock,
) {
    operator fun invoke(filter: Flow<IncomeFilter>): Flow<IncomeListResult> =
        combine(repository.observeIncomeDetails(), filter) { all, currentFilter ->
            val today = clock.today()
            val filtered = IncomeCalculator.filter(all, currentFilter, today)
            IncomeListResult(
                items = filtered,
                summary = IncomeCalculator.summarize(filtered, all, today),
                hasAnyIncome = all.isNotEmpty(),
            )
        }
}

class ObserveIncomeCategoriesUseCase(private val repository: IncomeRepository) {
    operator fun invoke(): Flow<List<IncomeCategory>> = repository.observeCategories()
}

/** What the user entered in the income form. [id] is null for a new income. */
data class IncomeDraft(
    val id: Long? = null,
    val amountText: String,
    val accountId: Long?,
    val categoryId: Long?,
    val date: LocalDate,
    val description: String = "",
    val notes: String = "",
)

enum class IncomeValidationError {
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_TOO_MANY_DECIMALS,
    ACCOUNT_MISSING,

    /** New income can't go into an archived account. Existing income may stay in one. */
    ACCOUNT_ARCHIVED,
    CATEGORY_MISSING,
    CATEGORY_ARCHIVED,
    DATE_IN_FUTURE,
    DESCRIPTION_TOO_LONG,
    NOTES_TOO_LONG,
}

sealed interface SaveIncomeResult {
    data class Saved(val id: Long) : SaveIncomeResult
    data class Invalid(val errors: Set<IncomeValidationError>) : SaveIncomeResult
    data object NotFound : SaveIncomeResult
}

/** Creates or edits an income after validating every field. */
class SaveIncomeUseCase(
    private val repository: IncomeRepository,
    private val accounts: AccountRepository,
    private val clock: IncomeClock,
) {
    suspend operator fun invoke(draft: IncomeDraft): SaveIncomeResult {
        val existing = draft.id?.let { repository.getIncome(it) ?: return SaveIncomeResult.NotFound }
        val errors = mutableSetOf<IncomeValidationError>()

        // Savings fund accounts only receive money by transfer, never income.
        val account = draft.accountId?.let { accounts.getAccount(it) }?.takeIf { it.type.isUserSelectable }
        when {
            account == null -> errors += IncomeValidationError.ACCOUNT_MISSING
            !account.isActive && account.id != existing?.accountId -> errors += IncomeValidationError.ACCOUNT_ARCHIVED
        }

        val category = draft.categoryId?.let { repository.getCategory(it) }
        when {
            category == null -> errors += IncomeValidationError.CATEGORY_MISSING
            category.isArchived && category.id != existing?.categoryId -> errors += IncomeValidationError.CATEGORY_ARCHIVED
        }

        // The account decides how many decimals are allowed; without one, check against the default.
        val amount = IncomeAmount.parse(draft.amountText, account?.currencyCode ?: SupportedCurrencies.DEFAULT)
        if (amount is AmountParseResult.Invalid) errors += amount.error

        if (draft.date.isAfter(clock.today())) errors += IncomeValidationError.DATE_IN_FUTURE

        val description = draft.description.trim().replace(Regex("\\s+"), " ")
        val notes = draft.notes.trim()
        if (description.length > MAX_DESCRIPTION_LENGTH) errors += IncomeValidationError.DESCRIPTION_TOO_LONG
        if (notes.length > MAX_NOTES_LENGTH) errors += IncomeValidationError.NOTES_TOO_LONG

        if (errors.isNotEmpty() || account == null || category == null || amount !is AmountParseResult.Valid) {
            return SaveIncomeResult.Invalid(errors)
        }

        val now = clock.now()
        return if (existing == null) {
            val id = repository.createIncome(
                Income(
                    id = 0,
                    amount = amount.minorUnits,
                    currencyCode = account.currencyCode,
                    accountId = account.id,
                    categoryId = category.id,
                    date = draft.date,
                    description = description,
                    notes = notes,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            SaveIncomeResult.Saved(id)
        } else {
            // The creation time is history and never changes through an edit.
            val updated = existing.copy(
                amount = amount.minorUnits,
                currencyCode = account.currencyCode,
                accountId = account.id,
                categoryId = category.id,
                date = draft.date,
                description = description,
                notes = notes,
                updatedAt = now,
            )
            if (repository.updateIncome(updated)) SaveIncomeResult.Saved(existing.id) else SaveIncomeResult.NotFound
        }
    }

    companion object {
        const val MAX_DESCRIPTION_LENGTH = 80
        const val MAX_NOTES_LENGTH = 500
    }
}

/** Deletes an income and returns it so the caller can offer Undo. Null when it was already gone. */
class DeleteIncomeUseCase(private val repository: IncomeRepository) {
    suspend operator fun invoke(id: Long): Income? {
        val income = repository.getIncome(id) ?: return null
        return if (repository.deleteIncome(id)) income else null
    }
}

/** Undo for [DeleteIncomeUseCase]: restores the exact record, id and timestamps included. */
class RestoreIncomeUseCase(
    private val repository: IncomeRepository,
    private val accounts: AccountRepository,
) {
    suspend operator fun invoke(income: Income): Boolean {
        if (repository.getIncome(income.id) != null) return false
        if (accounts.getAccount(income.accountId) == null) return false
        if (repository.getCategory(income.categoryId) == null) return false
        return repository.restoreIncome(income)
    }
}

enum class CategoryValidationError { NAME_BLANK, NAME_TOO_LONG, NAME_DUPLICATE, BUILT_IN }

sealed interface SaveCategoryResult {
    data class Saved(val id: Long) : SaveCategoryResult
    data class Invalid(val error: CategoryValidationError) : SaveCategoryResult
    data object NotFound : SaveCategoryResult
}

/**
 * Creates a custom category ([id] null) or renames one. Adding a name that matches an archived
 * category brings that category back instead of making a duplicate.
 */
class SaveIncomeCategoryUseCase(private val repository: IncomeRepository) {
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

sealed interface RemoveCategoryResult {
    data object Deleted : RemoveCategoryResult

    /** The category has income, so it was hidden from the picker and its records were kept. */
    data object Archived : RemoveCategoryResult

    /** Built-in categories can't be removed. */
    data object BuiltIn : RemoveCategoryResult
    data object NotFound : RemoveCategoryResult
}

class RemoveIncomeCategoryUseCase(private val repository: IncomeRepository) {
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
