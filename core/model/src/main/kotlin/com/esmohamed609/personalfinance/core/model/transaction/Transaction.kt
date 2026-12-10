package com.esmohamed609.personalfinance.core.model.transaction

import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.Income
import java.time.Instant
import java.time.LocalDate

/**
 * What a money movement is. Only [EXPENSE] counts as spending and only [INCOME] as earnings:
 * transfers between the user's own accounts and savings movements change where money sits, not
 * how much the user has, so every summary leaves them out.
 */
enum class TransactionKind {
    INCOME,
    EXPENSE,
    TRANSFER,
    SAVINGS,
    ;

    val countsAsSpending: Boolean get() = this == EXPENSE
    val countsAsIncome: Boolean get() = this == INCOME
}

/** Identifies a category across kinds, since income and expense categories have separate ids. */
data class CategoryKey(val kind: TransactionKind, val id: Long)

/** Identifies a transaction across kinds. */
data class TransactionKey(val kind: TransactionKind, val id: Long)

/**
 * One row of the combined Activity list, flattened from an income, an expense or (later) a
 * transfer. [amount] is always positive; [kind] says which way the money went.
 *
 * @property income / [expense] the source record, set for the matching kind, for editing.
 */
data class TransactionItem(
    val kind: TransactionKind,
    val id: Long,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val accountName: String,
    val accountIsActive: Boolean,
    val categoryId: Long,
    val categoryName: String,
    /** Storage key of a built-in category (e.g. "FOOD" or "SALARY"), null for custom ones. */
    val categoryDefaultKey: String? = null,
    val date: LocalDate,
    val description: String,
    val notes: String,
    val createdAt: Instant,
    val necessity: Necessity? = null,
    val receiptUri: String? = null,
    val income: Income? = null,
    val expense: Expense? = null,
) {
    val key: TransactionKey get() = TransactionKey(kind, id)
    val categoryKey: CategoryKey get() = CategoryKey(kind, categoryId)
}

/** Which kinds of transaction the Activity list shows. */
enum class TransactionTypeFilter {
    ALL,
    EXPENSES,
    ESSENTIAL,
    OPTIONAL,
    INCOME,
    ;

    fun matches(item: TransactionItem): Boolean = when (this) {
        ALL -> true
        EXPENSES -> item.kind == TransactionKind.EXPENSE
        ESSENTIAL -> item.kind == TransactionKind.EXPENSE && item.necessity == Necessity.ESSENTIAL
        OPTIONAL -> item.kind == TransactionKind.EXPENSE && item.necessity == Necessity.OPTIONAL
        INCOME -> item.kind == TransactionKind.INCOME
    }
}

/**
 * What the Activity list shows. Empty sets mean "any".
 *
 * @property query matched case-insensitively against description, notes, category and account.
 */
data class TransactionFilter(
    val query: String = "",
    val type: TransactionTypeFilter = TransactionTypeFilter.ALL,
    val datePreset: DatePreset = DatePreset.ALL_TIME,
    val customRange: DateRange = DateRange.ALL,
    val categoryKeys: Set<CategoryKey> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
) {
    fun dateRange(today: LocalDate): DateRange = datePreset.rangeFor(today) ?: customRange

    val isActive: Boolean
        get() = query.isNotBlank() || type != TransactionTypeFilter.ALL || datePreset != DatePreset.ALL_TIME ||
            categoryKeys.isNotEmpty() || accountIds.isNotEmpty()
}

/** Spending in one category of the primary currency. */
data class SpendingShare(
    val categoryId: Long,
    val categoryName: String,
    val amount: Long,
    val count: Int,
    /** 0..100 of the primary currency's spending, rounded half up. */
    val percent: Int,
)

/**
 * Figures shown above the Activity list, computed from the filtered transactions in the primary
 * currency. Transfers and savings are never included.
 *
 * @property spent / [earned] totals of expenses and income; [net] is earned minus spent.
 * @property thisMonthSpent / [lastMonthSpent] spending in the calendar months around today, over
 * every expense regardless of the filter.
 */
data class SpendingSummary(
    val currencyCode: String?,
    val expenseCount: Int,
    val incomeCount: Int,
    val spent: Long,
    val earned: Long,
    val essential: Long,
    val optional: Long,
    /** Share of [spent] that was essential, 0..100, rounded half up. */
    val essentialPercent: Int,
    val averageExpense: Long,
    val byCategory: List<SpendingShare>,
    val thisMonthSpent: Long,
    val lastMonthSpent: Long,
    /** Other currencies present in the filtered list; their amounts are not mixed into the totals. */
    val otherCurrencies: List<String>,
) {
    val net: Long get() = earned - spent
}
