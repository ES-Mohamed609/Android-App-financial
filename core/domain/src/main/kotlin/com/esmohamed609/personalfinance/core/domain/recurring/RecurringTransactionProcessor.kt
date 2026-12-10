package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** What one run did. */
data class RecurringRunSummary(
    val posted: Int = 0,
    val insufficientBalance: Int = 0,
    val failed: Int = 0,
    /** Dates that already had an occurrence (an earlier run was interrupted); only the rule moved on. */
    val alreadyHandled: Int = 0,
    /** True when the run stopped at its limit and more dates are still due. */
    val hasMore: Boolean = false,
) {
    val handled: Int get() = posted + insufficientBalance + failed + alreadyHandled
}

/**
 * Records every due date of every active rule, including dates missed while the app was closed.
 *
 * Duplicate protection, from strongest to weakest:
 * 1. Each date is handled in one database transaction that writes the income or expense, the
 *    occurrence log row and the rule's new next date together. A crash leaves all or none.
 * 2. The occurrence table is unique on (rule, date) and on the idempotency key, so a second insert
 *    for the same date fails and rolls the whole transaction back.
 * 3. Before posting, the processor looks for an existing occurrence and, if found, only advances
 *    the rule.
 * 4. Runs in this process are serialized by a mutex, so the periodic worker and the app-start
 *    catch-up never race each other.
 *
 * Occurrence dates are a pure function of the schedule ([RecurrenceCalculator]), so re-running or
 * reopening the app always computes the same dates and keys.
 */
class RecurringTransactionProcessor(
    private val repository: RecurringRepository,
    private val poster: RecurringTransactionPoster,
    private val runner: TransactionRunner,
    private val clock: RecurringClock,
    private val maxOccurrencesPerRun: Int = DEFAULT_MAX_PER_RUN,
) {
    private val mutex = Mutex()

    suspend fun runDue(): RecurringRunSummary = mutex.withLock {
        val today = clock.today()
        var summary = RecurringRunSummary()
        for (ruleId in repository.dueRuleIds(today)) {
            while (true) {
                if (summary.handled >= maxOccurrencesPerRun) return@withLock summary.copy(hasMore = true)
                val step = runner.inTransaction { processNext(ruleId, today) } ?: break
                summary = when (step) {
                    Step.Posted -> summary.copy(posted = summary.posted + 1)
                    Step.InsufficientBalance -> summary.copy(insufficientBalance = summary.insufficientBalance + 1)
                    Step.Failed -> summary.copy(failed = summary.failed + 1)
                    Step.AlreadyHandled -> summary.copy(alreadyHandled = summary.alreadyHandled + 1)
                }
            }
        }
        summary
    }

    private enum class Step { Posted, InsufficientBalance, Failed, AlreadyHandled }

    /** Handles the rule's next date if it is due. Returns null when nothing is due. */
    private suspend fun processNext(ruleId: Long, today: LocalDate): Step? {
        // Re-read inside the transaction: the user may have paused or edited the rule meanwhile.
        val rule = repository.getRule(ruleId) ?: return null
        val date = rule.nextExecutionDate ?: return null
        if (!rule.isActive || date.isAfter(today)) return null
        val now = clock.now()

        val endDate = rule.endDate
        if (endDate != null && date.isAfter(endDate)) {
            repository.updateRule(rule.copy(nextExecutionDate = null, updatedAt = now))
            return null
        }

        val step: Step
        var pause = false
        if (repository.getOccurrence(rule.id, date) != null) {
            step = Step.AlreadyHandled
        } else {
            val key = RecurringOccurrence.idempotencyKey(rule.id, date)
            val outcome = poster.post(rule.postRequest(date, key))
            val status = when (outcome) {
                is PostOutcome.Posted -> OccurrenceStatus.POSTED
                is PostOutcome.InsufficientBalance -> OccurrenceStatus.INSUFFICIENT_BALANCE
                is PostOutcome.Unavailable -> OccurrenceStatus.FAILED
            }
            repository.insertOccurrence(
                RecurringOccurrence(
                    id = 0,
                    ruleId = rule.id,
                    date = date,
                    status = status,
                    type = rule.type,
                    amount = rule.amount,
                    currencyCode = rule.currencyCode,
                    transactionId = (outcome as? PostOutcome.Posted)?.transactionId,
                    idempotencyKey = key,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            step = when (status) {
                OccurrenceStatus.POSTED -> Step.Posted
                OccurrenceStatus.INSUFFICIENT_BALANCE -> Step.InsufficientBalance
                OccurrenceStatus.FAILED -> Step.Failed
            }
            // The account or category is gone: every later date would fail the same way, so the rule
            // waits for the user to fix it instead of filling the log with failures.
            pause = status == OccurrenceStatus.FAILED
        }

        val next = RecurrenceCalculator.nextAfter(rule.schedule, rule.startDate, date, rule.endDate)
        repository.updateRule(
            rule.copy(nextExecutionDate = next, isActive = rule.isActive && !pause, updatedAt = now),
        )
        return step
    }

    companion object {
        /** A daily rule left alone for three years still finishes in a few runs. */
        const val DEFAULT_MAX_PER_RUN = 1000
    }
}

internal fun RecurringRule.postRequest(date: LocalDate, key: String) = RecurringPostRequest(
    ruleId = id,
    type = type,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    date = date,
    description = name,
    notes = notes,
    idempotencyKey = key,
)
