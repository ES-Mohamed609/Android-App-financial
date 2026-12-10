package com.esmohamed609.personalfinance.core.domain.transaction

import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.transaction.SpendingShare
import com.esmohamed609.personalfinance.core.model.transaction.SpendingSummary
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pure math for the combined Activity list: merging, filtering and spending summaries.
 *
 * Only [TransactionKind.EXPENSE] counts as spending and only [TransactionKind.INCOME] as earnings.
 * Transfers and savings movements can appear in the list but never in a total. Sums are exact
 * Long minor units with overflow checks; currencies are never added together.
 */
object TransactionCalculator {

    /** Newest day first; within a day the most recently created first. */
    val DisplayOrder: Comparator<TransactionItem> =
        compareByDescending<TransactionItem> { it.date }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.kind.ordinal }
            .thenByDescending { it.id }

    fun merge(income: List<IncomeDetails>, expenses: List<ExpenseDetails>): List<TransactionItem> =
        (income.map { it.toTransaction() } + expenses.map { it.toTransaction() }).sortedWith(DisplayOrder)

    /** Transactions that match [filter], keeping the input order. */
    fun filter(items: List<TransactionItem>, filter: TransactionFilter, today: LocalDate): List<TransactionItem> {
        val range = filter.dateRange(today)
        val terms = filter.query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return items.filter { item ->
            filter.type.matches(item) &&
                item.date in range &&
                (filter.categoryKeys.isEmpty() || item.categoryKey in filter.categoryKeys) &&
                (filter.accountIds.isEmpty() || item.accountId in filter.accountIds) &&
                terms.all { term -> item.searchText.contains(term) }
        }
    }

    private val TransactionItem.searchText: String
        get() = listOf(description, notes, categoryName, accountName).joinToString("\n").lowercase()

    /** Total spending in [currencyCode]. Transfers, savings and income are ignored. */
    fun totalSpent(items: List<TransactionItem>, currencyCode: String): Long =
        IncomeCalculator.sum(items.filter { it.kind.countsAsSpending && it.currencyCode == currencyCode }.map { it.amount })

    /** Total income in [currencyCode]. */
    fun totalEarned(items: List<TransactionItem>, currencyCode: String): Long =
        IncomeCalculator.sum(items.filter { it.kind.countsAsIncome && it.currencyCode == currencyCode }.map { it.amount })

    /**
     * The currency the summary reports in: the app default when present, otherwise the currency
     * with the most income and expense entries, ties broken by code. Null when nothing counts.
     */
    fun primaryCurrency(items: List<TransactionItem>): String? =
        items.filter { it.kind.countsAsSpending || it.kind.countsAsIncome }
            .groupingBy { it.currencyCode }
            .eachCount()
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.key == SupportedCurrencies.DEFAULT }
                    .thenByDescending { it.value }
                    .thenBy { it.key },
            )
            .firstOrNull()?.key

    /**
     * Summary of [filtered]. Month figures come from [all] so they stay meaningful while a filter is
     * applied, and use the same currency as the totals.
     */
    fun summarize(filtered: List<TransactionItem>, all: List<TransactionItem>, today: LocalDate): SpendingSummary {
        val currency = primaryCurrency(filtered) ?: primaryCurrency(all)
        val inCurrency = filtered.filter { it.currencyCode == currency }
        val expenses = inCurrency.filter { it.kind.countsAsSpending }
        val income = inCurrency.filter { it.kind.countsAsIncome }
        val spent = IncomeCalculator.sum(expenses.map { it.amount })
        val essential = IncomeCalculator.sum(expenses.filter { it.necessity == Necessity.ESSENTIAL }.map { it.amount })

        val byCategory = expenses
            .groupBy { it.categoryId }
            .map { (id, list) ->
                val amount = IncomeCalculator.sum(list.map { it.amount })
                SpendingShare(
                    categoryId = id,
                    categoryName = list.first().categoryName,
                    amount = amount,
                    count = list.size,
                    percent = IncomeCalculator.percent(amount, spent),
                )
            }
            .sortedWith(compareByDescending<SpendingShare> { it.amount }.thenBy { it.categoryName })

        val month = YearMonth.from(today)
        fun monthSpent(target: YearMonth): Long {
            val range = DateRange.month(target)
            return if (currency == null) 0L else totalSpent(all.filter { it.date in range }, currency)
        }

        return SpendingSummary(
            currencyCode = currency,
            expenseCount = expenses.size,
            incomeCount = income.size,
            spent = spent,
            earned = IncomeCalculator.sum(income.map { it.amount }),
            essential = essential,
            optional = spent - essential,
            essentialPercent = IncomeCalculator.percent(essential, spent),
            averageExpense = IncomeCalculator.average(expenses.map { it.amount }),
            byCategory = byCategory,
            thisMonthSpent = monthSpent(month),
            lastMonthSpent = monthSpent(month.minusMonths(1)),
            otherCurrencies = filtered
                .filter { (it.kind.countsAsSpending || it.kind.countsAsIncome) && it.currencyCode != currency }
                .map { it.currencyCode }
                .distinct()
                .sorted(),
        )
    }

    /**
     * Balance an account would have after saving an expense of [amount]: [currentBalance] already
     * includes the expense being edited ([previousAmount] when it stays in the same account), so
     * that amount is given back first. Overflow-checked.
     */
    fun balanceAfterExpense(currentBalance: Long, amount: Long, previousAmount: Long = 0L): Long =
        Math.subtractExact(Math.addExact(currentBalance, previousAmount), amount)
}

fun IncomeDetails.toTransaction() = TransactionItem(
    kind = TransactionKind.INCOME,
    id = income.id,
    amount = income.amount,
    currencyCode = income.currencyCode,
    accountId = income.accountId,
    accountName = accountName,
    accountIsActive = accountIsActive,
    categoryId = category.id,
    categoryName = category.name,
    categoryDefaultKey = category.defaultKey?.name,
    date = income.date,
    description = income.description,
    notes = income.notes,
    createdAt = income.createdAt,
    income = income,
)

fun ExpenseDetails.toTransaction() = TransactionItem(
    kind = TransactionKind.EXPENSE,
    id = expense.id,
    amount = expense.amount,
    currencyCode = expense.currencyCode,
    accountId = expense.accountId,
    accountName = accountName,
    accountIsActive = accountIsActive,
    categoryId = category.id,
    categoryName = category.name,
    categoryDefaultKey = category.defaultKey?.name,
    date = expense.date,
    description = expense.description,
    notes = expense.notes,
    createdAt = expense.createdAt,
    necessity = expense.necessity,
    receiptUri = expense.receiptUri,
    expense = expense,
)
