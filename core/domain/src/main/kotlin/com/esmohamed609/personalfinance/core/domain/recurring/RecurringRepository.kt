package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Storage for recurring rules and the log of their occurrences. */
interface RecurringRepository {
    fun observeRuleDetails(): Flow<List<RecurringRuleDetails>>

    /** A rule's occurrences, newest date first. */
    fun observeOccurrences(ruleId: Long): Flow<List<RecurringOccurrence>>

    suspend fun getRule(id: Long): RecurringRule?

    suspend fun createRule(rule: RecurringRule): Long

    suspend fun updateRule(rule: RecurringRule): Boolean

    /** Only succeeds for a rule without occurrences; history is never deleted. */
    suspend fun deleteRule(id: Long): Boolean

    /** Active rules whose next date is on or before [today]. */
    suspend fun dueRuleIds(today: LocalDate): List<Long>

    suspend fun getOccurrence(ruleId: Long, date: LocalDate): RecurringOccurrence?

    suspend fun getOccurrenceById(id: Long): RecurringOccurrence?

    /** Fails if the rule already has an occurrence on that date. */
    suspend fun insertOccurrence(occurrence: RecurringOccurrence): Long

    suspend fun updateOccurrence(occurrence: RecurringOccurrence): Boolean

    suspend fun lastOccurrenceDate(ruleId: Long): LocalDate?

    suspend fun occurrenceCount(ruleId: Long): Int

    suspend fun countRulesForAccount(accountId: Long): Int
}

/** Runs [block] in one database transaction: everything in it is saved, or nothing is. */
interface RecurringTransactionRunner {
    suspend fun <T> inTransaction(block: suspend () -> T): T
}

/** Answers whether a category id is valid for a rule type. */
fun interface RecurringCategoryLookup {
    /** The category's name, or null when it does not exist for [type]. */
    suspend fun categoryName(type: RecurringType, categoryId: Long): String?
}

/** What a rule asks to record on one date. */
data class RecurringPostRequest(
    val ruleId: Long,
    val type: RecurringType,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val categoryId: Long,
    val date: LocalDate,
    val description: String,
    val notes: String,
    val idempotencyKey: String,
)

sealed interface PostOutcome {
    data class Posted(val transactionId: Long) : PostOutcome

    /** Recording the expense would leave the account below zero. Nothing was written. */
    data class InsufficientBalance(val available: Long, val required: Long) : PostOutcome

    /** The account or category can't take records any more. Nothing was written. */
    data class Unavailable(val reason: UnavailableReason) : PostOutcome
}

enum class UnavailableReason { ACCOUNT_MISSING, ACCOUNT_ARCHIVED, CATEGORY_MISSING, CURRENCY_CHANGED }

/**
 * Writes the income or expense for one occurrence. Called inside a [RecurringTransactionRunner]
 * transaction together with the occurrence log entry, so both are saved or neither is.
 */
fun interface RecurringTransactionPoster {
    suspend fun post(request: RecurringPostRequest): PostOutcome
}

/** Asks the platform to run [RecurringTransactionProcessor] soon, in the background. */
fun interface RecurringRunRequester {
    fun requestRun()

    companion object {
        val None = RecurringRunRequester { }
    }
}
