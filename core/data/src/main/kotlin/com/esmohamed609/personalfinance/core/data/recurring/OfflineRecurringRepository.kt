package com.esmohamed609.personalfinance.core.data.recurring

import com.esmohamed609.personalfinance.core.database.recurring.RecurringDao
import com.esmohamed609.personalfinance.core.database.recurring.RecurringOccurrenceEntity
import com.esmohamed609.personalfinance.core.database.recurring.RecurringRuleDetailsRow
import com.esmohamed609.personalfinance.core.database.recurring.RecurringRuleEntity
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRepository
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/** [RecurringRepository] backed by Room. */
class OfflineRecurringRepository(private val dao: RecurringDao) : RecurringRepository {

    override fun observeRuleDetails(): Flow<List<RecurringRuleDetails>> =
        dao.observeRuleDetails().map { rows -> rows.map(RecurringRuleDetailsRow::toModel) }

    override fun observeOccurrences(ruleId: Long): Flow<List<RecurringOccurrence>> =
        dao.observeOccurrences(ruleId).map { rows -> rows.map(RecurringOccurrenceEntity::toModel) }

    override suspend fun getRule(id: Long): RecurringRule? = dao.getRule(id)?.toModel()

    override suspend fun createRule(rule: RecurringRule): Long = dao.insertRule(rule.toEntity().copy(id = 0))

    override suspend fun updateRule(rule: RecurringRule): Boolean = dao.updateRule(rule.toEntity()) > 0

    override suspend fun deleteRule(id: Long): Boolean = dao.occurrenceCount(id) == 0 && dao.deleteRule(id) > 0

    override suspend fun dueRuleIds(today: LocalDate): List<Long> = dao.dueRuleIds(today.toEpochDay())

    override suspend fun getOccurrence(ruleId: Long, date: LocalDate): RecurringOccurrence? =
        dao.getOccurrence(ruleId, date.toEpochDay())?.toModel()

    override suspend fun getOccurrenceById(id: Long): RecurringOccurrence? = dao.getOccurrenceById(id)?.toModel()

    override suspend fun insertOccurrence(occurrence: RecurringOccurrence): Long =
        dao.insertOccurrence(occurrence.toEntity().copy(id = 0))

    override suspend fun updateOccurrence(occurrence: RecurringOccurrence): Boolean =
        dao.updateOccurrence(occurrence.toEntity()) > 0

    override suspend fun lastOccurrenceDate(ruleId: Long): LocalDate? =
        dao.lastOccurrenceDate(ruleId)?.let(LocalDate::ofEpochDay)

    override suspend fun occurrenceCount(ruleId: Long): Int = dao.occurrenceCount(ruleId)

    override suspend fun countRulesForAccount(accountId: Long): Int = dao.countRulesForAccount(accountId)
}

internal fun RecurringRuleEntity.toModel() = RecurringRule(
    id = id,
    name = name,
    type = RecurringType.valueOf(type),
    kind = RecurringKind.fromStorageKey(kind)
        ?: if (type == RecurringType.INCOME.name) RecurringKind.OTHER_INCOME else RecurringKind.OTHER_EXPENSE,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    schedule = RecurrenceSchedule(FrequencyUnit.valueOf(frequencyUnit), frequencyInterval),
    startDate = LocalDate.ofEpochDay(startDate),
    endDate = endDate?.let(LocalDate::ofEpochDay),
    nextExecutionDate = nextExecutionDate?.let(LocalDate::ofEpochDay),
    isActive = isActive,
    notes = notes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun RecurringRule.toEntity() = RecurringRuleEntity(
    id = id,
    name = name,
    type = type.name,
    kind = kind.name,
    amount = amount,
    currencyCode = currencyCode,
    accountId = accountId,
    categoryId = categoryId,
    frequencyUnit = schedule.unit.name,
    frequencyInterval = schedule.interval,
    startDate = startDate.toEpochDay(),
    endDate = endDate?.toEpochDay(),
    nextExecutionDate = nextExecutionDate?.toEpochDay(),
    isActive = isActive,
    notes = notes,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun RecurringOccurrenceEntity.toModel() = RecurringOccurrence(
    id = id,
    ruleId = ruleId,
    date = LocalDate.ofEpochDay(occurrenceDate),
    status = OccurrenceStatus.entries.firstOrNull { it.name == status } ?: OccurrenceStatus.FAILED,
    type = RecurringType.valueOf(type),
    amount = amount,
    currencyCode = currencyCode,
    transactionId = transactionId,
    idempotencyKey = idempotencyKey,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun RecurringOccurrence.toEntity() = RecurringOccurrenceEntity(
    id = id,
    ruleId = ruleId,
    occurrenceDate = date.toEpochDay(),
    status = status.name,
    type = type.name,
    amount = amount,
    currencyCode = currencyCode,
    transactionId = transactionId,
    idempotencyKey = idempotencyKey,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

private fun RecurringRuleDetailsRow.toModel() = RecurringRuleDetails(
    rule = rule.toModel(),
    accountName = accountName,
    accountIsActive = accountIsActive,
    categoryName = categoryName,
    pendingRetryCount = pendingRetryCount,
)
