package com.esmohamed609.personalfinance.core.database.budget

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryEntity

/**
 * Row of `budgets`: one version of a category's monthly limit, in force from [effectiveMonth]
 * until the next version of the same category. A version with [isRemoved] ends the budget.
 *
 * The category key cascades: a budget is a plan, not history, so it must not stop the user from
 * removing an unused custom category. Categories with expenses are archived, never deleted, so
 * their budgets stay.
 */
@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["category_id", "effective_month"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    /** Year * 100 + month, e.g. 202612 for December 2026. */
    @ColumnInfo(name = "effective_month")
    val effectiveMonth: Int,
    /** Monthly limit in minor units of [currencyCode], greater than zero. */
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "is_removed", defaultValue = "0")
    val isRemoved: Boolean = false,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/** Expense total of one category in one currency. */
data class CategorySpendingRow(
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "total")
    val total: Long,
)
