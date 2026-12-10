package com.esmohamed609.personalfinance.core.domain.transaction

import com.esmohamed609.personalfinance.core.domain.expense.ExpenseRepository
import com.esmohamed609.personalfinance.core.domain.income.IncomeClock
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.transaction.SpendingSummary
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** The filtered Activity list and its summary. */
data class ActivityListResult(
    val items: List<TransactionItem>,
    val summary: SpendingSummary,
    /** True when there is no transaction at all, as opposed to none matching the filter. */
    val hasAnyTransaction: Boolean,
    val today: LocalDate,
)

/** Income and expense categories together, archived included, for filters. */
data class ActivityCategories(
    val income: List<IncomeCategory> = emptyList(),
    val expense: List<ExpenseCategory> = emptyList(),
)

/** Combined income and expense list for the Activity tab. */
class ObserveActivityUseCase(
    private val income: IncomeRepository,
    private val expenses: ExpenseRepository,
    private val clock: IncomeClock,
) {
    operator fun invoke(filter: Flow<TransactionFilter>): Flow<ActivityListResult> =
        combine(income.observeIncomeDetails(), expenses.observeExpenseDetails(), filter) { incomeList, expenseList, current ->
            val today = clock.today()
            val all = TransactionCalculator.merge(incomeList, expenseList)
            val filtered = TransactionCalculator.filter(all, current, today)
            ActivityListResult(
                items = filtered,
                summary = TransactionCalculator.summarize(filtered, all, today),
                hasAnyTransaction = all.isNotEmpty(),
                today = today,
            )
        }

    fun categories(): Flow<ActivityCategories> =
        combine(income.observeCategories(), expenses.observeCategories()) { i, e -> ActivityCategories(i, e) }
}
