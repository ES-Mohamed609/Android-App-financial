package com.esmohamed609.personalfinance.core.model.recurring

import java.time.Instant
import java.time.LocalDate

/** Whether a rule adds money to its account (income) or takes it out (expense). */
enum class RecurringType { INCOME, EXPENSE }

/**
 * What the rule is for. Only affects labels, icons and form defaults; scheduling works the same for
 * every kind.
 */
enum class RecurringKind(val defaultType: RecurringType) {
    SALARY(RecurringType.INCOME),
    SUBSCRIPTION(RecurringType.EXPENSE),
    BILL(RecurringType.EXPENSE),
    OTHER_INCOME(RecurringType.INCOME),
    OTHER_EXPENSE(RecurringType.EXPENSE),
    ;

    companion object {
        fun fromStorageKey(key: String?): RecurringKind? = entries.firstOrNull { it.name == key }
    }
}

enum class FrequencyUnit { DAY, WEEK, MONTH, YEAR }

/**
 * Repeats every [interval] [unit]s, counted from the rule's start date.
 *
 * Monthly and yearly dates are always computed from the start date, never from the previous
 * occurrence, so a rule that starts on 31 January runs on 28/29 February and then 31 March again.
 */
data class RecurrenceSchedule(val unit: FrequencyUnit, val interval: Int = 1) {
    init {
        require(interval in 1..MAX_INTERVAL) { "interval must be in 1..$MAX_INTERVAL, was $interval" }
    }

    companion object {
        const val MAX_INTERVAL = 999
        val Daily = RecurrenceSchedule(FrequencyUnit.DAY)
        val Weekly = RecurrenceSchedule(FrequencyUnit.WEEK)
        val Biweekly = RecurrenceSchedule(FrequencyUnit.WEEK, 2)
        val Monthly = RecurrenceSchedule(FrequencyUnit.MONTH)
        val Quarterly = RecurrenceSchedule(FrequencyUnit.MONTH, 3)
        val Yearly = RecurrenceSchedule(FrequencyUnit.YEAR)
    }
}

/**
 * A rule that records the same income or expense on a schedule.
 *
 * @property amount positive minor units of [currencyCode], the account's currency.
 * @property categoryId an income category for [RecurringType.INCOME], an expense category for
 * [RecurringType.EXPENSE].
 * @property nextExecutionDate the next date that will be recorded, or null once the rule has passed
 * its [endDate].
 * @property isActive false while the user has paused the rule. Dates that pass while paused are
 * skipped, not recorded on resume.
 */
data class RecurringRule(
    val id: Long,
    val name: String,
    val type: RecurringType,
    val kind: RecurringKind,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val categoryId: Long,
    val schedule: RecurrenceSchedule,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val nextExecutionDate: LocalDate?,
    val isActive: Boolean,
    val notes: String,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val status: RecurringStatus
        get() = when {
            nextExecutionDate == null -> RecurringStatus.ENDED
            !isActive -> RecurringStatus.PAUSED
            else -> RecurringStatus.ACTIVE
        }
}

enum class RecurringStatus { ACTIVE, PAUSED, ENDED }

/** What happened on one scheduled date of a rule. */
enum class OccurrenceStatus {
    /** The income or expense was recorded; [RecurringOccurrence.transactionId] points at it. */
    POSTED,

    /** The expense would have taken the account below zero, so nothing was recorded. Can be retried. */
    INSUFFICIENT_BALANCE,

    /** The account or category can no longer take records (archived or removed); the rule was paused. */
    FAILED,
}

/**
 * One scheduled date of a rule and its outcome. There is at most one per rule and date, which is
 * what guarantees a date is never recorded twice.
 *
 * @property idempotencyKey "recurring:<ruleId>:<yyyy-MM-dd>", unique across the app.
 * @property transactionId the generated income or expense, when [status] is POSTED. It may since have
 * been deleted by the user; the occurrence stays so the date is not recorded again.
 */
data class RecurringOccurrence(
    val id: Long,
    val ruleId: Long,
    val date: LocalDate,
    val status: OccurrenceStatus,
    val type: RecurringType,
    val amount: Long,
    val currencyCode: String,
    val transactionId: Long?,
    val idempotencyKey: String,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun idempotencyKey(ruleId: Long, date: LocalDate): String = "recurring:$ruleId:$date"
    }
}

/** A rule with the names it points at, for display. */
data class RecurringRuleDetails(
    val rule: RecurringRule,
    val accountName: String,
    val accountIsActive: Boolean,
    val categoryName: String?,
    /** Occurrences waiting for a retry because the balance was too low. */
    val pendingRetryCount: Int,
)
