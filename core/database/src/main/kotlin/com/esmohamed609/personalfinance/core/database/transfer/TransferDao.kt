package com.esmohamed609.personalfinance.core.database.transfer

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferDao {

    @Query(
        """
        SELECT transfers.*,
            source.name AS from_account_name,
            source.is_active AS from_account_is_active,
            destination.name AS to_account_name,
            destination.is_active AS to_account_is_active
        FROM transfers
        INNER JOIN accounts AS source ON source.id = transfers.from_account_id
        INNER JOIN accounts AS destination ON destination.id = transfers.to_account_id
        ORDER BY transfers.date DESC, transfers.created_at DESC, transfers.id DESC
        """,
    )
    fun observeTransferDetails(): Flow<List<TransferDetailsRow>>

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getTransfer(id: Long): TransferEntity?

    @Query("SELECT * FROM transfers WHERE idempotency_key = :key")
    suspend fun getByIdempotencyKey(key: String): TransferEntity?

    /** Fails on an existing id or idempotency key, so nothing is ever overwritten or doubled. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transfer: TransferEntity): Long

    @Update
    suspend fun update(transfer: TransferEntity): Int

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT COUNT(*) FROM transfers WHERE from_account_id = :accountId OR to_account_id = :accountId")
    suspend fun countForAccount(accountId: Long): Int

    @Query("SELECT * FROM transfers ORDER BY id ASC")
    suspend fun getAll(): List<TransferEntity>
}
