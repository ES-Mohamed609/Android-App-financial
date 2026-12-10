package com.esmohamed609.personalfinance.core.database.recurring

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esmohamed609.personalfinance.core.database.account.AccountEntity

/**
 * Row of `recurring_rules`. Dates are epoch days, times epoch milliseconds, amounts positive minor
 * units of [currencyCode].
 *
 * [categoryId] points at `income_categories` or `expense_categories` depending on [type], so it has
 * no foreign key; a missing category is detected when the rule runs. The account uses RESTRICT like
 * every other record.
 */
@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["is_active", "next_execution_date"]),
    ],
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    /** RecurringType name: INCOME or EXPENSE. */
    @ColumnInfo(name = "type")
    val type: String,
    /** RecurringKind name, such as SALARY or SUBSCRIPTION. */
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "account_id")
    val accountId: Long,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
    /** FrequencyUnit name: DAY, WEEK, MONTH or YEAR. */
    @ColumnInfo(name = "frequency_unit")
    val frequencyUnit: String,
    @ColumnInfo(name = "frequency_interval")
    val frequencyInterval: Int,
    @ColumnInfo(name = "start_date")
    val startDate: Long,
    @ColumnInfo(name = "end_date")
    val endDate: Long?,
    /** Null once the rule has passed its end date. */
    @ColumnInfo(name = "next_execution_date")
    val nextExecutionDate: Long?,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "notes")
    val notes: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/**
 * Row of `recurring_occurrences`: one per rule and date, whatever the outcome. The two unique
 * indexes are the database's guarantee that a date is never recorded twice.
 *
 * [transactionId] points at `incomes` or `expenses` depending on [type]; it has no foreign key so the
 * user can still delete a generated record, and the occurrence then keeps the date from being
 * recorded again.
 */
@Entity(
    tableName = "recurring_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = RecurringRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["rule_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["rule_id", "occurrence_date"], unique = true),
        Index(value = ["idempotency_key"], unique = true),
    ],
)
data class RecurringOccurrenceEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "rule_id")
    val ruleId: Long,
    @ColumnInfo(name = "occurrence_date")
    val occurrenceDate: Long,
    /** OccurrenceStatus name. */
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "amount")
    val amount: Long,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    @ColumnInfo(name = "transaction_id")
    val transactionId: Long?,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/** A rule with the names it points at. */
data class RecurringRuleDetailsRow(
    @Embedded val rule: RecurringRuleEntity,
    @ColumnInfo(name = "account_name")
    val accountName: String,
    @ColumnInfo(name = "account_is_active")
    val accountIsActive: Boolean,
    @ColumnInfo(name = "category_name")
    val categoryName: String?,
    @ColumnInfo(name = "pending_retry_count")
    val pendingRetryCount: Int,
)
