package com.esmohamed609.personalfinance.feature.recurring

import com.esmohamed609.personalfinance.core.domain.recurring.PostOutcome
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringCategoryLookup
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringPostRequest
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRepository
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringTransactionPoster
import com.esmohamed609.personalfinance.core.domain.recurring.UnavailableReason
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** A posted income (+) or expense (-) in the fake ledger. */
data class FakeTransaction(val id: Long, val request: RecurringPostRequest)

/**
 * In-memory rules, occurrences and a ledger, with all-or-nothing transactions like Room's: a block
 * that throws leaves the store exactly as it was. Enforces the same uniqueness as the real tables.
 */
class FakeRecurringStore : RecurringRepository, RecurringTransactionPoster, TransactionRunner,
    RecurringCategoryLookup {

    private data class State(
        val rules: Map<Long, RecurringRule> = emptyMap(),
        val occurrences: Map<Long, RecurringOccurrence> = emptyMap(),
        val transactions: List<FakeTransaction> = emptyList(),
        val nextId: Long = 1,
    )

    private val state = MutableStateFlow(State())

    /** Balance per account before any posted transaction. */
    val openingBalances = mutableMapOf<Long, Long>()
    val unavailableAccounts = mutableSetOf<Long>()
    val incomeCategories = mutableMapOf(1L to "Salary", 2L to "Freelancing")
    val expenseCategories = mutableMapOf(10L to "Subscriptions", 11L to "Bills")

    /** Throws inside [post] after writing the transaction, to simulate a crash mid-transaction. */
    var crashAfterPostOnce = false

    val transactions: List<FakeTransaction> get() = state.value.transactions
    val occurrences: List<RecurringOccurrence> get() = state.value.occurrences.values.sortedBy { it.date }

    fun balance(accountId: Long): Long =
        (openingBalances[accountId] ?: 0) + state.value.transactions
            .filter { it.request.accountId == accountId }
            .sumOf { if (it.request.type == RecurringType.INCOME) it.request.amount else -it.request.amount }

    private fun newId(): Long {
        val s = state.value
        state.value = s.copy(nextId = s.nextId + 1)
        return s.nextId
    }

    override suspend fun <T> inTransaction(block: suspend () -> T): T {
        val snapshot = state.value
        return try {
            block()
        } catch (t: Throwable) {
            state.value = snapshot
            throw t
        }
    }

    override suspend fun post(request: RecurringPostRequest): PostOutcome {
        if (request.accountId in unavailableAccounts) return PostOutcome.Unavailable(UnavailableReason.ACCOUNT_ARCHIVED)
        if (request.type == RecurringType.EXPENSE) {
            val available = balance(request.accountId)
            if (available - request.amount < 0) return PostOutcome.InsufficientBalance(available, request.amount)
        }
        val id = newId()
        state.value = state.value.copy(transactions = state.value.transactions + FakeTransaction(id, request))
        if (crashAfterPostOnce) {
            crashAfterPostOnce = false
            throw IllegalStateException("simulated crash")
        }
        return PostOutcome.Posted(id)
    }

    override suspend fun categoryName(type: RecurringType, categoryId: Long): String? =
        if (type == RecurringType.INCOME) incomeCategories[categoryId] else expenseCategories[categoryId]

    override fun observeRuleDetails(): Flow<List<RecurringRuleDetails>> = state.map { s ->
        s.rules.values.map { rule ->
            RecurringRuleDetails(
                rule = rule,
                accountName = "Account ${rule.accountId}",
                accountIsActive = true,
                categoryName = null,
                pendingRetryCount = 0,
            )
        }
    }

    override fun observeOccurrences(ruleId: Long): Flow<List<RecurringOccurrence>> =
        state.map { s -> s.occurrences.values.filter { it.ruleId == ruleId }.sortedByDescending { it.date } }

    override suspend fun getRule(id: Long): RecurringRule? = state.value.rules[id]

    override suspend fun createRule(rule: RecurringRule): Long {
        val id = newId()
        state.value = state.value.copy(rules = state.value.rules + (id to rule.copy(id = id)))
        return id
    }

    override suspend fun updateRule(rule: RecurringRule): Boolean {
        if (rule.id !in state.value.rules) return false
        state.value = state.value.copy(rules = state.value.rules + (rule.id to rule))
        return true
    }

    override suspend fun deleteRule(id: Long): Boolean {
        if (id !in state.value.rules || occurrenceCount(id) > 0) return false
        state.value = state.value.copy(rules = state.value.rules - id)
        return true
    }

    override suspend fun dueRuleIds(today: LocalDate): List<Long> = state.value.rules.values
        .filter { it.isActive && it.nextExecutionDate?.isAfter(today) == false }
        .map { it.id }

    override suspend fun getOccurrence(ruleId: Long, date: LocalDate): RecurringOccurrence? =
        state.value.occurrences.values.firstOrNull { it.ruleId == ruleId && it.date == date }

    override suspend fun getOccurrenceById(id: Long): RecurringOccurrence? = state.value.occurrences[id]

    override suspend fun insertOccurrence(occurrence: RecurringOccurrence): Long {
        val clash = state.value.occurrences.values.any {
            (it.ruleId == occurrence.ruleId && it.date == occurrence.date) || it.idempotencyKey == occurrence.idempotencyKey
        }
        check(!clash) { "UNIQUE constraint failed: recurring_occurrences" }
        val id = newId()
        state.value = state.value.copy(occurrences = state.value.occurrences + (id to occurrence.copy(id = id)))
        return id
    }

    override suspend fun updateOccurrence(occurrence: RecurringOccurrence): Boolean {
        if (occurrence.id !in state.value.occurrences) return false
        state.value = state.value.copy(occurrences = state.value.occurrences + (occurrence.id to occurrence))
        return true
    }

    override suspend fun lastOccurrenceDate(ruleId: Long): LocalDate? =
        state.value.occurrences.values.filter { it.ruleId == ruleId }.maxOfOrNull { it.date }

    override suspend fun occurrenceCount(ruleId: Long): Int =
        state.value.occurrences.values.count { it.ruleId == ruleId }

    override suspend fun countRulesForAccount(accountId: Long): Int =
        state.value.rules.values.count { it.accountId == accountId }
}
