package com.esmohamed609.personalfinance.core.model.expense

import java.time.Instant
import java.time.LocalDate

/**
 * Money spent from an account.
 *
 * Every row is real spending. Transfers between accounts and savings movements are stored
 * elsewhere and never become an [Expense], so they can't inflate spending totals.
 *
 * @property amount positive, in minor units of [currencyCode]. Never a Double.
 * @property currencyCode the account's currency when the expense was recorded.
 * @property date the day the money was spent, in the user's calendar. Any past day is allowed.
 * @property receiptUri `file:` URI of the app's private copy of a receipt photo, or null.
 */
data class Expense(
    val id: Long,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val categoryId: Long,
    val date: LocalDate,
    val necessity: Necessity,
    val description: String,
    val notes: String,
    val receiptUri: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Whether an expense was needed or a choice. Stored by name. */
enum class Necessity {
    ESSENTIAL,
    OPTIONAL,
    ;

    companion object {
        /** Unknown values written by a newer version read as [OPTIONAL]. */
        fun fromStorageKey(key: String?): Necessity = entries.firstOrNull { it.name == key } ?: OPTIONAL
    }
}

/** What an expense was for. Default categories are seeded and can't be removed. */
data class ExpenseCategory(
    val id: Long,
    val name: String,
    /** Set for the built-in categories, null for categories the user created. */
    val defaultKey: DefaultExpenseCategory?,
    /** Archived categories keep their expenses but are hidden from the form's picker. */
    val isArchived: Boolean = false,
) {
    val isDefault: Boolean get() = defaultKey != null

    /** Necessity the form suggests when this category is picked; null for custom categories. */
    val suggestedNecessity: Necessity? get() = defaultKey?.suggestedNecessity
}

/** Built-in expense categories, in display order. Stored by name so the order can change safely. */
enum class DefaultExpenseCategory(val defaultName: String, val suggestedNecessity: Necessity) {
    FOOD("Food", Necessity.ESSENTIAL),
    TRANSPORTATION("Transportation", Necessity.ESSENTIAL),
    SHOPPING("Shopping", Necessity.OPTIONAL),
    BILLS("Bills", Necessity.ESSENTIAL),
    EDUCATION("Education", Necessity.ESSENTIAL),
    ENTERTAINMENT("Entertainment", Necessity.OPTIONAL),
    HEALTH("Health", Necessity.ESSENTIAL),
    FAMILY("Family", Necessity.ESSENTIAL),
    SUBSCRIPTIONS("Subscriptions", Necessity.OPTIONAL),
    OTHER("Other", Necessity.OPTIONAL),
    ;

    companion object {
        fun fromStorageKey(key: String?): DefaultExpenseCategory? = entries.firstOrNull { it.name == key }
    }
}

/** An expense together with the names it points at, ready for display and search. */
data class ExpenseDetails(
    val expense: Expense,
    val category: ExpenseCategory,
    val accountName: String,
    val accountIsActive: Boolean,
)
