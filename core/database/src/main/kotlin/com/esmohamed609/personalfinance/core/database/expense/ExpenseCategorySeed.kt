package com.esmohamed609.personalfinance.core.database.expense

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The built-in expense categories, as (default_key, name) in display order. Keys match
 * DefaultExpenseCategory in core:model.
 */
internal val DefaultExpenseCategoryRows = listOf(
    "FOOD" to "Food",
    "TRANSPORTATION" to "Transportation",
    "SHOPPING" to "Shopping",
    "BILLS" to "Bills",
    "EDUCATION" to "Education",
    "ENTERTAINMENT" to "Entertainment",
    "HEALTH" to "Health",
    "FAMILY" to "Family",
    "SUBSCRIPTIONS" to "Subscriptions",
    "OTHER" to "Other",
)

/** Inserts any missing built-in category. Safe to run more than once thanks to the unique key. */
internal fun SupportSQLiteDatabase.seedDefaultExpenseCategories() {
    DefaultExpenseCategoryRows.forEach { (key, name) ->
        execSQL(
            "INSERT OR IGNORE INTO expense_categories (name, default_key, is_archived) VALUES (?, ?, 0)",
            arrayOf<Any>(name, key),
        )
    }
}
