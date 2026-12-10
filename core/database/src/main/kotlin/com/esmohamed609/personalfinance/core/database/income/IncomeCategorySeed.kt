package com.esmohamed609.personalfinance.core.database.income

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The built-in income categories, as (default_key, name) in display order. Keys match
 * DefaultIncomeCategory in core:model.
 */
internal val DefaultIncomeCategoryRows = listOf(
    "SALARY" to "Salary",
    "FREELANCING" to "Freelancing",
    "TEACHING" to "Teaching",
    "PROJECTS" to "Projects",
    "GIFTS" to "Gifts",
    "OTHER_INCOME" to "Other Income",
)

/** Inserts any missing built-in category. Safe to run more than once thanks to the unique key. */
internal fun SupportSQLiteDatabase.seedDefaultIncomeCategories() {
    DefaultIncomeCategoryRows.forEach { (key, name) ->
        execSQL(
            "INSERT OR IGNORE INTO income_categories (name, default_key, is_archived) VALUES (?, ?, 0)",
            arrayOf<Any>(name, key),
        )
    }
}
