package com.esmohamed609.personalfinance.core.database.transfer

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esmohamed609.personalfinance.core.database.account.AccountEntity

/**
 * Row of `transfers`: money moved from one account to another. Amounts are positive minor units;
 * dates are epoch days; times are epoch milliseconds.
 *
 * Transfers live in their own table, never in incomes or expenses, so no income or spending total
 * can include them. Both account foreign keys use RESTRICT, so an account with transfers can only
 * be archived. [idempotencyKey] is unique: the same request can never be stored twice.
 */
@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["from_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["to_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["from_account_id"]),
        Index(value = ["to_account_id"]),
        Index(value = ["date"]),
        Index(value = ["idempotency_key"], unique = true),
    ],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "from_account_id")
    val fromAccountId: Long,
    @ColumnInfo(name = "to_account_id")
    val toAccountId: Long,
    /** Minor units of [currencyCode], always greater than zero. */
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    /** LocalDate.toEpochDay(). */
    @ColumnInfo(name = "date")
    val date: Long,
    @ColumnInfo(name = "notes")
    val notes: String,
    /** TransferPurpose name. */
    @ColumnInfo(name = "purpose")
    val purpose: String,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/** A transfer row joined with the names of both accounts. */
data class TransferDetailsRow(
    @Embedded val transfer: TransferEntity,
    @ColumnInfo(name = "from_account_name")
    val fromAccountName: String,
    @ColumnInfo(name = "from_account_is_active")
    val fromAccountIsActive: Boolean,
    @ColumnInfo(name = "to_account_name")
    val toAccountName: String,
    @ColumnInfo(name = "to_account_is_active")
    val toAccountIsActive: Boolean,
)
