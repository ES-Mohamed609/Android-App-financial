package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The current instant and the user's current calendar day. */
class RecurringClock(private val timeProvider: TimeProvider, private val zone: () -> ZoneId) {
    fun now(): Instant = timeProvider.now()

    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()
}

/** Recurring rule use cases, grouped for manual dependency wiring. */
class RecurringUseCases(
    val observeRules: ObserveRecurringRulesUseCase,
    val observeOccurrences: ObserveRecurringOccurrencesUseCase,
    val saveRule: SaveRecurringRuleUseCase,
    val setPaused: SetRecurringRulePausedUseCase,
    val endRule: EndRecurringRuleUseCase,
    val deleteRule: DeleteRecurringRuleUseCase,
    val retryOccurrence: RetryRecurringOccurrenceUseCase,
    val processor: RecurringTransactionProcessor,
    val clock: RecurringClock,
) {
    companion object {
        fun create(
            repository: RecurringRepository,
            accounts: AccountRepository,
            categories: RecurringCategoryLookup,
            poster: RecurringTransactionPoster,
            runner: TransactionRunner,
            runRequester: RecurringRunRequester = RecurringRunRequester.None,
            timeProvider: TimeProvider = TimeProvider.System,
            zone: () -> ZoneId = { ZoneId.systemDefault() },
        ): RecurringUseCases {
            val clock = RecurringClock(timeProvider, zone)
            return RecurringUseCases(
                observeRules = ObserveRecurringRulesUseCase(repository),
                observeOccurrences = ObserveRecurringOccurrencesUseCase(repository),
                saveRule = SaveRecurringRuleUseCase(repository, accounts, categories, runner, runRequester, clock),
                setPaused = SetRecurringRulePausedUseCase(repository, runner, runRequester, clock),
                endRule = EndRecurringRuleUseCase(repository, runner, clock),
                deleteRule = DeleteRecurringRuleUseCase(repository, runner),
                retryOccurrence = RetryRecurringOccurrenceUseCase(repository, poster, runner, clock),
                processor = RecurringTransactionProcessor(repository, poster, runner, clock),
                clock = clock,
            )
        }
    }
}

/** Rules reference accounts, so an account used by a rule can only be archived, never deleted. */
class RecurringAccountHistorySource(private val repository: RecurringRepository) : AccountHistorySource {
    override suspend fun recordCount(accountId: Long): Int = repository.countRulesForAccount(accountId)
}

class ObserveRecurringRulesUseCase(private val repository: RecurringRepository) {
    operator fun invoke(): Flow<List<RecurringRuleDetails>> = repository.observeRuleDetails()
}

class ObserveRecurringOccurrencesUseCase(private val repository: RecurringRepository) {
    operator fun invoke(ruleId: Long): Flow<List<RecurringOccurrence>> = repository.observeOccurrences(ruleId)
}

/** What the user entered in the rule form. [id] is null for a new rule. */
data class RecurringRuleDraft(
    val id: Long? = null,
    val name: String,
    val kind: RecurringKind,
    val type: RecurringType,
    val amountText: String,
    val accountId: Long?,
    val categoryId: Long?,
    val unit: FrequencyUnit,
    /** Null when the "every N" field is not a whole number. */
    val interval: Int?,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val notes: String = "",
)

enum class RecurringValidationError {
    NAME_BLANK,
    NAME_TOO_LONG,
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    ACCOUNT_MISSING,

    /** A rule can't start using an archived account. A rule already on one may keep it. */
    ACCOUNT_ARCHIVED,
    CATEGORY_MISSING,
    INTERVAL_INVALID,
    END_BEFORE_START,

    /** Start dates more than a year back would record a long backlog at once, likely by mistake. */
    START_TOO_OLD,
    NOTES_TOO_LONG,
}

sealed interface SaveRecurringRuleResult {
    data class Saved(val id: Long) : SaveRecurringRuleResult
    data class Invalid(val errors: Set<RecurringValidationError>) : SaveRecurringRuleResult
    data object NotFound : SaveRecurringRuleResult
}

/**
 * Creates or edits a rule. Edits only change what happens from now on: recorded income and expenses
 * and the occurrence history keep their values, and no handled date is recorded again.
 */
class SaveRecurringRuleUseCase(
    private val repository: RecurringRepository,
    private val accounts: AccountRepository,
    private val categories: RecurringCategoryLookup,
    private val runner: TransactionRunner,
    private val runRequester: RecurringRunRequester,
    private val clock: RecurringClock,
) {
    suspend operator fun invoke(draft: RecurringRuleDraft): SaveRecurringRuleResult {
        val result = runner.inTransaction { save(draft) }
        if (result is SaveRecurringRuleResult.Saved) runRequester.requestRun()
        return result
    }

    private suspend fun save(draft: RecurringRuleDraft): SaveRecurringRuleResult {
        val existing = draft.id?.let { repository.getRule(it) ?: return SaveRecurringRuleResult.NotFound }
        val today = clock.today()
        val errors = mutableSetOf<RecurringValidationError>()

        val name = draft.name.trim()
        if (name.isEmpty()) errors += RecurringValidationError.NAME_BLANK
        if (name.length > MAX_NAME_LENGTH) errors += RecurringValidationError.NAME_TOO_LONG

        val account = draft.accountId?.let { accounts.getAccount(it) }
        when {
            account == null -> errors += RecurringValidationError.ACCOUNT_MISSING
            !account.isActive && account.id != existing?.accountId -> errors += RecurringValidationError.ACCOUNT_ARCHIVED
        }

        if (draft.categoryId == null || categories.categoryName(draft.type, draft.categoryId) == null) {
            errors += RecurringValidationError.CATEGORY_MISSING
        }

        val currency = account?.currencyCode ?: SupportedCurrencies.DEFAULT
        val amount = parseAmount(draft.amountText, currency)
        amount.error?.let { errors += it }

        val interval = draft.interval
        if (interval == null || interval !in 1..RecurrenceSchedule.MAX_INTERVAL) {
            errors += RecurringValidationError.INTERVAL_INVALID
        }
        if (draft.endDate != null && draft.endDate.isBefore(draft.startDate)) {
            errors += RecurringValidationError.END_BEFORE_START
        }
        // Existing rules may keep an old start date; only moving it further back is checked.
        val startChangedBack = existing == null || draft.startDate.isBefore(existing.startDate)
        if (startChangedBack && draft.startDate.isBefore(today.minusYears(1))) {
            errors += RecurringValidationError.START_TOO_OLD
        }
        if (draft.notes.trim().length > MAX_NOTES_LENGTH) errors += RecurringValidationError.NOTES_TOO_LONG

        if (errors.isNotEmpty()) return SaveRecurringRuleResult.Invalid(errors)

        val schedule = RecurrenceSchedule(draft.unit, interval!!)
        val now = clock.now()
        val rule = RecurringRule(
            id = existing?.id ?: 0,
            name = name,
            type = draft.type,
            kind = draft.kind,
            amount = amount.minorUnits!!,
            currencyCode = account!!.currencyCode,
            accountId = account.id,
            categoryId = draft.categoryId!!,
            schedule = schedule,
            startDate = draft.startDate,
            endDate = draft.endDate,
            nextExecutionDate = null,
            isActive = existing?.isActive ?: true,
            notes = draft.notes.trim(),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        return if (existing == null) {
            val next = RecurrenceCalculator.firstOnOrAfter(schedule, draft.startDate, draft.startDate, draft.endDate)
            SaveRecurringRuleResult.Saved(repository.createRule(rule.copy(nextExecutionDate = next)))
        } else {
            val timingChanged = existing.schedule != schedule ||
                existing.startDate != draft.startDate ||
                existing.endDate != draft.endDate
            val next = if (!timingChanged) {
                existing.nextExecutionDate
            } else {
                RecurrenceCalculator.nextAfterEdit(
                    schedule = schedule,
                    start = draft.startDate,
                    endDate = draft.endDate,
                    lastHandledDate = repository.lastOccurrenceDate(existing.id),
                    previousNext = existing.nextExecutionDate,
                    today = today,
                )
            }
            repository.updateRule(rule.copy(nextExecutionDate = next))
            SaveRecurringRuleResult.Saved(existing.id)
        }
    }

    private data class ParsedAmount(val minorUnits: Long?, val error: RecurringValidationError?)

    private fun parseAmount(text: String, currency: String): ParsedAmount {
        if (text.isBlank()) return ParsedAmount(null, RecurringValidationError.AMOUNT_BLANK)
        val value = Money.parse(text, currency) ?: return ParsedAmount(null, RecurringValidationError.AMOUNT_INVALID)
        if (value <= 0) return ParsedAmount(null, RecurringValidationError.AMOUNT_NOT_POSITIVE)
        return ParsedAmount(value, null)
    }

    companion object {
        const val MAX_NAME_LENGTH = 60
        const val MAX_NOTES_LENGTH = 500
    }
}

/**
 * Pauses or resumes a rule. Dates that pass while a rule is paused are skipped; on resume the rule
 * continues from its next date on or after today.
 */
class SetRecurringRulePausedUseCase(
    private val repository: RecurringRepository,
    private val runner: TransactionRunner,
    private val runRequester: RecurringRunRequester,
    private val clock: RecurringClock,
) {
    suspend operator fun invoke(id: Long, paused: Boolean): Boolean {
        val changed = runner.inTransaction {
            val rule = repository.getRule(id) ?: return@inTransaction false
            if (rule.nextExecutionDate == null || rule.isActive == !paused) return@inTransaction false
            val next = if (paused) {
                rule.nextExecutionDate
            } else {
                RecurrenceCalculator.nextAfterResume(
                    rule.schedule, rule.startDate, rule.endDate, rule.nextExecutionDate, clock.today(),
                )
            }
            repository.updateRule(rule.copy(isActive = !paused, nextExecutionDate = next, updatedAt = clock.now()))
        }
        if (changed && !paused) runRequester.requestRun()
        return changed
    }
}

/**
 * Stops a rule for good while keeping it and its history: the end date becomes yesterday (or the
 * start date), so nothing new is recorded from today on.
 */
class EndRecurringRuleUseCase(
    private val repository: RecurringRepository,
    private val runner: TransactionRunner,
    private val clock: RecurringClock,
) {
    suspend operator fun invoke(id: Long): Boolean = runner.inTransaction {
        val rule = repository.getRule(id) ?: return@inTransaction false
        val currentNext = rule.nextExecutionDate ?: return@inTransaction false
        val end = maxOf(clock.today().minusDays(1), rule.startDate)
        val next = currentNext.takeIf { !it.isAfter(end) && rule.isActive }
        repository.updateRule(
            rule.copy(endDate = minOf(end, rule.endDate ?: end), nextExecutionDate = next, updatedAt = clock.now()),
        )
    }
}

sealed interface DeleteRecurringRuleResult {
    data object Deleted : DeleteRecurringRuleResult

    /** The rule has recorded dates; end it instead so the history stays. */
    data object HasHistory : DeleteRecurringRuleResult
    data object NotFound : DeleteRecurringRuleResult
}

/** Deletes a rule that never recorded anything. */
class DeleteRecurringRuleUseCase(
    private val repository: RecurringRepository,
    private val runner: TransactionRunner,
) {
    suspend operator fun invoke(id: Long): DeleteRecurringRuleResult = runner.inTransaction {
        when {
            repository.getRule(id) == null -> DeleteRecurringRuleResult.NotFound
            repository.occurrenceCount(id) > 0 -> DeleteRecurringRuleResult.HasHistory
            repository.deleteRule(id) -> DeleteRecurringRuleResult.Deleted
            else -> DeleteRecurringRuleResult.NotFound
        }
    }
}

sealed interface RetryOccurrenceResult {
    data class Posted(val transactionId: Long) : RetryOccurrenceResult
    data class StillInsufficient(val available: Long, val required: Long) : RetryOccurrenceResult
    data class Unavailable(val reason: UnavailableReason) : RetryOccurrenceResult
    data object AlreadyPosted : RetryOccurrenceResult
    data object NotFound : RetryOccurrenceResult
}

/**
 * Tries again to record an occurrence that was not posted, with the rule's current amount, account
 * and category but the occurrence's original date. Runs in one transaction and checks the status
 * first, so a double tap can't record it twice.
 */
class RetryRecurringOccurrenceUseCase(
    private val repository: RecurringRepository,
    private val poster: RecurringTransactionPoster,
    private val runner: TransactionRunner,
    private val clock: RecurringClock,
) {
    suspend operator fun invoke(occurrenceId: Long): RetryOccurrenceResult = runner.inTransaction {
        val occurrence = repository.getOccurrenceById(occurrenceId) ?: return@inTransaction RetryOccurrenceResult.NotFound
        if (occurrence.status == OccurrenceStatus.POSTED) return@inTransaction RetryOccurrenceResult.AlreadyPosted
        val rule = repository.getRule(occurrence.ruleId) ?: return@inTransaction RetryOccurrenceResult.NotFound
        when (val outcome = poster.post(rule.postRequest(occurrence.date, occurrence.idempotencyKey))) {
            is PostOutcome.Posted -> {
                repository.updateOccurrence(
                    occurrence.copy(
                        status = OccurrenceStatus.POSTED,
                        type = rule.type,
                        amount = rule.amount,
                        currencyCode = rule.currencyCode,
                        transactionId = outcome.transactionId,
                        updatedAt = clock.now(),
                    ),
                )
                RetryOccurrenceResult.Posted(outcome.transactionId)
            }
            is PostOutcome.InsufficientBalance -> RetryOccurrenceResult.StillInsufficient(outcome.available, outcome.required)
            is PostOutcome.Unavailable -> RetryOccurrenceResult.Unavailable(outcome.reason)
        }
    }
}
