package com.esmohamed609.personalfinance.core.model.income

import java.time.Instant
import java.time.LocalDate

/**
 * Money received into an account.
 *
 * @property amount positive, in minor units of [currencyCode] (piasters for EGP). Never a Double.
 * @property currencyCode the account's currency when the income was recorded. Account currencies are
 * locked once records exist, so this always matches the account.
 * @property categoryId the income source, such as Salary or Freelancing.
 * @property date the day the money was received, in the user's calendar.
 */
data class Income(
    val id: Long,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val categoryId: Long,
    val date: LocalDate,
    val description: String,
    val notes: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Where income comes from. Default categories are seeded and can't be removed. */
data class IncomeCategory(
    val id: Long,
    val name: String,
    /** Set for the built-in categories, null for categories the user created. */
    val defaultKey: DefaultIncomeCategory?,
    /** Archived categories keep their income but are hidden from the form's picker. */
    val isArchived: Boolean = false,
) {
    val isDefault: Boolean get() = defaultKey != null
}

/** Built-in income categories, in display order. Stored by name so the order can change safely. */
enum class DefaultIncomeCategory(val defaultName: String) {
    SALARY("Salary"),
    FREELANCING("Freelancing"),
    TEACHING("Teaching"),
    PROJECTS("Projects"),
    GIFTS("Gifts"),
    OTHER_INCOME("Other Income"),
    ;

    companion object {
        fun fromStorageKey(key: String?): DefaultIncomeCategory? = entries.firstOrNull { it.name == key }
    }
}

/** An income together with the names it points at, ready for display and search. */
data class IncomeDetails(
    val income: Income,
    val category: IncomeCategory,
    val accountName: String,
    val accountIsActive: Boolean,
)
