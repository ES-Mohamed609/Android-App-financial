package com.esmohamed609.personalfinance.core.data.transfer

import com.esmohamed609.personalfinance.core.database.transfer.TransferDao
import com.esmohamed609.personalfinance.core.database.transfer.TransferDetailsRow
import com.esmohamed609.personalfinance.core.database.transfer.TransferEntity
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRepository
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/**
 * [TransferRepository] backed by Room. Constraint failures are left to propagate so the engine's
 * transaction rolls back and reports them.
 */
class OfflineTransferRepository(private val dao: TransferDao) : TransferRepository {

    override fun observeTransferDetails(): Flow<List<TransferDetails>> =
        dao.observeTransferDetails().map { rows -> rows.map(TransferDetailsRow::toModel) }

    override suspend fun getTransfer(id: Long): Transfer? = dao.getTransfer(id)?.toModel()

    override suspend fun getByIdempotencyKey(key: String): Transfer? = dao.getByIdempotencyKey(key)?.toModel()

    override suspend fun insert(transfer: Transfer): Long = dao.insert(transfer.toEntity())

    override suspend fun update(transfer: Transfer): Boolean = dao.update(transfer.toEntity()) > 0

    override suspend fun delete(id: Long): Boolean = dao.delete(id) > 0

    override suspend fun countForAccount(accountId: Long): Int = dao.countForAccount(accountId)
}

internal fun TransferEntity.toModel() = Transfer(
    id = id,
    fromAccountId = fromAccountId,
    toAccountId = toAccountId,
    amount = amount,
    currencyCode = currencyCode,
    date = LocalDate.ofEpochDay(date),
    notes = notes,
    purpose = TransferPurpose.fromStorageKey(purpose),
    idempotencyKey = idempotencyKey,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun Transfer.toEntity() = TransferEntity(
    id = id,
    fromAccountId = fromAccountId,
    toAccountId = toAccountId,
    amount = amount,
    currencyCode = currencyCode,
    date = date.toEpochDay(),
    notes = notes,
    purpose = purpose.name,
    idempotencyKey = idempotencyKey,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

internal fun TransferDetailsRow.toModel() = TransferDetails(
    transfer = transfer.toModel(),
    fromAccountName = fromAccountName,
    fromAccountIsActive = fromAccountIsActive,
    toAccountName = toAccountName,
    toAccountIsActive = toAccountIsActive,
)
