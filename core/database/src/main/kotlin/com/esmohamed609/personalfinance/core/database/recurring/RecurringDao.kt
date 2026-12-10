package com.esmohamed609.personalfinance.core.database.recurring

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecurringDao {

    @Query(
        """
        SELECT recurring_rules.*,
            accounts.name AS account_name,
            accounts.is_active AS account_is_active,
            CASE recurring_rules.type
                WHEN 'INCOME' THEN (SELECT name FROM income_categories WHERE id = recurring_rules.category_id)
                ELSE (SELECT name FROM expense_categories WHERE id = recurring_rules.category_id)
            END AS category_name,
            (SELECT COUNT(*) FROM recurring_occurrences
                WHERE rule_id = recurring_rules.id AND status = 'INSUFFICIENT_BALANCE') AS pending_retry_count
        FROM recurring_rules
        INNER JOIN accounts ON accounts.id = recurring_rules.account_id
        ORDER BY (recurring_rules.next_execution_date IS NULL) ASC,
            recurring_rules.next_execution_date ASC, recurring_rules.id ASC
        """,
    )
    fun observeRuleDetails(): Flow<List<RecurringRuleDetailsRow>>

    @Query("SELECT * FROM recurring_rules WHERE id = :id")
    suspend fun getRule(id: Long): RecurringRuleEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRule(rule: RecurringRuleEntity): Long

    @Update
    suspend fun updateRule(rule: RecurringRuleEntity): Int

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteRule(id: Long): Int

    @Query(
        """
        SELECT id FROM recurring_rules
        WHERE is_active = 1 AND next_execution_date IS NOT NULL AND next_execution_date <= :today
        ORDER BY next_execution_date ASC, id ASC
        """,
    )
    suspend fun dueRuleIds(today: Long): List<Long>

    @Query("SELECT COUNT(*) FROM recurring_rules WHERE account_id = :accountId")
    suspend fun countRulesForAccount(accountId: Long): Int

    @Query("SELECT * FROM recurring_occurrences WHERE rule_id = :ruleId ORDER BY occurrence_date DESC, id DESC")
    fun observeOccurrences(ruleId: Long): Flow<List<RecurringOccurrenceEntity>>

    @Query("SELECT * FROM recurring_occurrences WHERE rule_id = :ruleId AND occurrence_date = :date")
    suspend fun getOccurrence(ruleId: Long, date: Long): RecurringOccurrenceEntity?

    @Query("SELECT * FROM recurring_occurrences WHERE id = :id")
    suspend fun getOccurrenceById(id: Long): RecurringOccurrenceEntity?

    /** Fails on a second row for the same rule and date or the same key, rolling back the transaction. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOccurrence(occurrence: RecurringOccurrenceEntity): Long

    @Update
    suspend fun updateOccurrence(occurrence: RecurringOccurrenceEntity): Int

    @Query("SELECT MAX(occurrence_date) FROM recurring_occurrences WHERE rule_id = :ruleId")
    suspend fun lastOccurrenceDate(ruleId: Long): Long?

    @Query("SELECT COUNT(*) FROM recurring_occurrences WHERE rule_id = :ruleId")
    suspend fun occurrenceCount(ruleId: Long): Int
}
