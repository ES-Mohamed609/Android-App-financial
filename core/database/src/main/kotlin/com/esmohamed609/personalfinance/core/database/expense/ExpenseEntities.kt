package com.esmohamed609.personalfinance.core.database.expense

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esmohamed609.personalfinance.core.database.account.AccountEntity

/**
 * Row of `expense_categories`. Built-in categories carry a unique [defaultKey] so seeding never
 * duplicates them; custom categories have none.
 */
@Entity(
    tableName = "expense_categories",
    indices = [Index(value = ["default_key"], unique = true)],
)
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "default_key")
    val defaultKey: String? = null,
    @ColumnInfo(name = "is_archived", defaultValue = "0")
    val isArchived: Boolean = false,
)

/**
 * Row of `expenses`. Amounts are positive minor units; dates are epoch days; times are epoch
 * milliseconds. Every row is real spending: transfers and savings movements live in their own
 * tables.
 *
 * Both foreign keys use RESTRICT: an account or category that has expenses can't be deleted, only
 * archived, so history is never lost.
 */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = ExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["category_id"]),
        Index(value = ["date"]),
    ],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    /** Minor units of [currencyCode], always greater than zero. */
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "account_id")
    val accountId: Long,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    /** LocalDate.toEpochDay(). */
    @ColumnInfo(name = "date")
    val date: Long,
    /** Necessity name: ESSENTIAL or OPTIONAL. */
    @ColumnInfo(name = "necessity", defaultValue = "'OPTIONAL'")
    val necessity: String,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "notes")
    val notes: String,
    /** `file:` URI of the app's private copy of the receipt image, or null. */
    @ColumnInfo(name = "receipt_uri")
    val receiptUri: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/** An expense row joined with the names of its category and account. */
data class ExpenseDetailsRow(
    @Embedded val expense: ExpenseEntity,
    @ColumnInfo(name = "category_name")
    val categoryName: String,
    @ColumnInfo(name = "category_default_key")
    val categoryDefaultKey: String?,
    @ColumnInfo(name = "category_is_archived")
    val categoryIsArchived: Boolean,
    @ColumnInfo(name = "account_name")
    val accountName: String,
    @ColumnInfo(name = "account_is_active")
    val accountIsActive: Boolean,
)
