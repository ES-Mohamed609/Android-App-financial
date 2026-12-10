package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.budget.BudgetMonthOverview
import com.esmohamed609.personalfinance.core.model.budget.BudgetPeriod
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Budget use cases, grouped for manual dependency wiring. */
class BudgetUseCases(
    val observeMonth: ObserveBudgetMonthUseCase,
    val saveBudget: SaveBudgetUseCase,
    val deleteBudget: DeleteBudgetUseCase,
    val undoDeleteBudget: UndoDeleteBudgetUseCase,
    val clock: BudgetClock,
) {
    companion object {
        fun create(
            repository: BudgetRepository,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ): BudgetUseCases {
            val clock = BudgetClock(timeProvider, zone)
            return BudgetUseCases(
                observeMonth = ObserveBudgetMonthUseCase(repository, clock),
                saveBudget = SaveBudgetUseCase(repository, clock),
                deleteBudget = DeleteBudgetUseCase(repository, clock),
                undoDeleteBudget = UndoDeleteBudgetUseCase(repository),
                clock = clock,
            )
        }
    }
}

/**
 * The user's calendar. Budget periods are calendar months in the device's current time zone, so a
 * month starts at local midnight on its first day.
 */
class BudgetClock(private val timeProvider: TimeProvider, private val zone: () -> ZoneId) {
    fun now() = timeProvider.now()

    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()

    fun currentMonth(): YearMonth = YearMonth.from(today())

    /** Today, emitted again just after each local midnight, so open screens roll into a new month. */
    fun observeToday(): Flow<LocalDate> = flow {
        while (true) {
            val today = today()
            emit(today)
            val nextMidnight = today.plusDays(1).atStartOfDay(zone()).toInstant()
            val wait = Duration.between(timeProvider.now(), nextMidnight).toMillis()
            delay(wait.coerceIn(1_000L, Duration.ofDays(1).toMillis()))
        }
    }.distinctUntilChanged()
}

/**
 * The dashboard for a month. A null month follows the current month, so the dashboard moves on by
 * itself when a new month starts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveBudgetMonthUseCase(
    private val repository: BudgetRepository,
    private val clock: BudgetClock,
) {
    operator fun invoke(month: YearMonth?): Flow<BudgetMonthOverview> =
        clock.observeToday().flatMapLatest { today -> observe(month ?: YearMonth.from(today), today) }

    /** Convenience for a fixed month, such as a Home card. */
    fun forMonth(month: YearMonth): Flow<BudgetMonthOverview> = invoke(month)

    private fun observe(month: YearMonth, today: LocalDate): Flow<BudgetMonthOverview> {
        val period = BudgetPeriod(month)
        val previous = period.previous
        return combine(
            repository.observePlans(),
            repository.observeCategories(),
            repository.observeSpending(period.start, period.end),
            repository.observeSpending(previous.start, previous.end),
        ) { plans, categories, spending, previousSpending ->
            BudgetCalculator.overview(month, today, plans, categories, spending, previousSpending)
        }
    }
}

/** What the user entered in the budget form. */
data class BudgetDraft(
    val categoryId: Long?,
    val amountText: String,
    val currencyCode: String = SupportedCurrencies.DEFAULT,
    /** True when editing the category's existing budget rather than adding one. */
    val isEdit: Boolean = false,
)

enum class BudgetValidationError {
    CATEGORY_MISSING,
    CATEGORY_ARCHIVED,

    /** The category already has a budget this month; edit it instead. */
    ALREADY_BUDGETED,
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    CURRENCY_UNSUPPORTED,
}

sealed interface SaveBudgetResult {
    data class Saved(val categoryId: Long) : SaveBudgetResult
    data class Invalid(val errors: Set<BudgetValidationError>) : SaveBudgetResult

    /** Editing a budget that no longer exists this month. */
    data object NotFound : SaveBudgetResult
}

/**
 * Creates or edits a category's budget from the current month on. Past months keep the limit they
 * had, because the change is stored as a new version for the current month.
 */
class SaveBudgetUseCase(
    private val repository: BudgetRepository,
    private val clock: BudgetClock,
) {
    suspend operator fun invoke(draft: BudgetDraft): SaveBudgetResult {
        val month = clock.currentMonth()
        val errors = mutableSetOf<BudgetValidationError>()

        val category = draft.categoryId?.let { repository.getCategory(it) }
        val versions = category?.let { repository.getPlans(it.id) }.orEmpty()
        val active = BudgetCalculator.plansFor(versions, month)[category?.id]
        when {
            category == null -> errors += BudgetValidationError.CATEGORY_MISSING
            draft.isEdit && active == null -> return SaveBudgetResult.NotFound
            !draft.isEdit && active != null -> errors += BudgetValidationError.ALREADY_BUDGETED
            !draft.isEdit && category.isArchived -> errors += BudgetValidationError.CATEGORY_ARCHIVED
        }

        val currencyOk = SupportedCurrencies.isSupported(draft.currencyCode)
        if (!currencyOk) errors += BudgetValidationError.CURRENCY_UNSUPPORTED
        val amount = when {
            draft.amountText.isBlank() -> null.also { errors += BudgetValidationError.AMOUNT_BLANK }
            else -> Money.parse(draft.amountText, if (currencyOk) draft.currencyCode else SupportedCurrencies.DEFAULT)
                .also { if (it == null) errors += BudgetValidationError.AMOUNT_INVALID }
        }
        if (amount != null && amount <= 0) errors += BudgetValidationError.AMOUNT_NOT_POSITIVE

        if (errors.isNotEmpty() || category == null || amount == null) return SaveBudgetResult.Invalid(errors)

        val now = clock.now()
        val sameMonth = versions.firstOrNull { it.effectiveMonth == month }
        repository.upsertPlan(
            BudgetPlan(
                id = sameMonth?.id ?: 0,
                categoryId = category.id,
                effectiveMonth = month,
                amount = amount,
                currencyCode = draft.currencyCode,
                isRemoved = false,
                createdAt = sameMonth?.createdAt ?: now,
                updatedAt = now,
            ),
        )
        return SaveBudgetResult.Saved(category.id)
    }
}

/** What a delete changed, so it can be undone exactly. */
data class BudgetDeletion(
    val categoryId: Long,
    val month: YearMonth,
    /** The current month's version before the delete, or null when the budget came from an earlier month. */
    val replacedVersion: BudgetPlan?,
)

/**
 * Removes a category's budget from the current month on. Earlier months keep their budget: when
 * one exists a removal marker is stored for this month; otherwise the rows are simply deleted.
 */
class DeleteBudgetUseCase(
    private val repository: BudgetRepository,
    private val clock: BudgetClock,
) {
    suspend operator fun invoke(categoryId: Long): BudgetDeletion? {
        val month = clock.currentMonth()
        val versions = repository.getPlans(categoryId)
        BudgetCalculator.plansFor(versions, month)[categoryId] ?: return null
        val sameMonth = versions.firstOrNull { it.effectiveMonth == month }
        val earlier = BudgetCalculator.plansFor(versions, month.minusMonths(1))[categoryId]

        if (earlier == null) {
            // Nothing before this month to hide, so no marker is needed.
            repository.deletePlan(categoryId, month)
        } else {
            val now = clock.now()
            repository.upsertPlan(
                earlier.copy(
                    id = sameMonth?.id ?: 0,
                    effectiveMonth = month,
                    isRemoved = true,
                    createdAt = sameMonth?.createdAt ?: now,
                    updatedAt = now,
                ),
            )
        }
        return BudgetDeletion(categoryId, month, sameMonth)
    }
}

/** Puts the current month's version back to what it was before [DeleteBudgetUseCase]. */
class UndoDeleteBudgetUseCase(private val repository: BudgetRepository) {
    suspend operator fun invoke(deletion: BudgetDeletion): Boolean {
        repository.getCategory(deletion.categoryId) ?: return false
        val replaced = deletion.replacedVersion
        return if (replaced != null) {
            repository.upsertPlan(replaced)
            true
        } else {
            repository.deletePlan(deletion.categoryId, deletion.month)
            true
        }
    }
}
