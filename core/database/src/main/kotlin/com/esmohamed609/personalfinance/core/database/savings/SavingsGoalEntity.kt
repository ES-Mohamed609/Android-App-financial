package com.esmohamed609.personalfinance.core.database.savings

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esmohamed609.personalfinance.core.database.account.AccountEntity

/**
 * Row of `savings_goals`. The goal's money lives in its own account (type SAVINGS_FUND), referenced
 * by [fundAccountId]; deposits and withdrawals are rows of `transfers`. This table stores only what
 * the goal is: no balance is kept here, so it can never disagree with the ledger.
 *
 * The foreign key uses RESTRICT, and each fund account belongs to exactly one goal.
 */
@Entity(
    tableName = "savings_goals",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["fund_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["fund_account_id"], unique = true),
        Index(value = ["status"]),
    ],
)
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "fund_account_id")
    val fundAccountId: Long,
    @ColumnInfo(name = "name")
    val name: String,
    /** Minor units of [currencyCode], always greater than zero. */
    @ColumnInfo(name = "target_amount")
    val targetAmount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    /** LocalDate.toEpochDay(). */
    @ColumnInfo(name = "start_date")
    val startDate: Long,
    /** LocalDate.toEpochDay(), or null for no deadline. */
    @ColumnInfo(name = "target_date")
    val targetDate: Long?,
    /** GoalIcon name. */
    @ColumnInfo(name = "icon")
    val icon: String,
    /** 0xAARRGGBB. */
    @ColumnInfo(name = "color")
    val color: Long,
    /** GoalStatus name. */
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "completed_at")
    val completedAt: Long?,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long?,
)

/** A goal row with its fund account's current balance. */
data class SavingsGoalWithBalanceRow(
    @Embedded val goal: SavingsGoalEntity,
    @ColumnInfo(name = "balance")
    val balance: Long,
)

/** A transfer into or out of a goal's fund, with the user account on the other side. */
data class SavingsMovementRow(
    @ColumnInfo(name = "transfer_id")
    val transferId: Long,
    @ColumnInfo(name = "goal_id")
    val goalId: Long,
    @ColumnInfo(name = "is_deposit")
    val isDeposit: Boolean,
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "account_id")
    val accountId: Long,
    @ColumnInfo(name = "account_name")
    val accountName: String,
    @ColumnInfo(name = "date")
    val date: Long,
    @ColumnInfo(name = "notes")
    val notes: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
