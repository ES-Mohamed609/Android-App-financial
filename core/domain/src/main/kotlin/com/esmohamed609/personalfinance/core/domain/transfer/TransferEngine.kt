package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.TransactionRunner
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneId

/**
 * A request to move money between two of the user's accounts.
 *
 * @property amount positive, in minor units of the two accounts' shared currency.
 * @property idempotencyKey identifies this request. Executing the same key twice moves the money
 * once: the second call returns [TransferResult.Duplicate] with the first transfer. Screens create
 * one key per opened form; background jobs derive it from what they post, such as
 * "recurring:<ruleId>:<yyyy-MM-dd>".
 */
data class TransferRequest(
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val amount: Long,
    val date: LocalDate,
    val notes: String = "",
    val idempotencyKey: String,
    val purpose: TransferPurpose = TransferPurpose.TRANSFER,
)

/** New values for an existing transfer. Its idempotency key, purpose and creation time never change. */
data class TransferEdit(
    val id: Long,
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val amount: Long,
    val date: LocalDate,
    val notes: String = "",
)

enum class TransferValidationError {
    AMOUNT_BLANK,
    AMOUNT_INVALID,
    AMOUNT_NOT_POSITIVE,
    AMOUNT_TOO_LARGE,
    AMOUNT_TOO_MANY_DECIMALS,
    SOURCE_MISSING,
    DESTINATION_MISSING,

    /** The source and the destination are the same account. */
    SAME_ACCOUNT,

    /** New transfers can't use an archived account; an existing transfer may keep one. */
    SOURCE_ARCHIVED,
    DESTINATION_ARCHIVED,

    /** The two accounts hold different currencies. Transfers never convert currencies. */
    CURRENCY_MISMATCH,
    DATE_IN_FUTURE,
    NOTES_TOO_LONG,
    IDEMPOTENCY_KEY_INVALID,

    /**
     * The accounts don't fit the purpose: a savings goal's fund account only takes part in
     * [TransferPurpose.SAVINGS_DEPOSIT] (into the fund) and [TransferPurpose.SAVINGS_WITHDRAWAL] (out of
     * it), always paired with a user account. See docs/financial-rules.md.
     */
    PURPOSE_MISMATCH,
}

/** Outcome of every [TransferEngine] operation. Nothing is written unless the result says so. */
sealed interface TransferResult {
    /** The transfer was created, changed or restored, and balances moved with it. */
    data class Executed(val transfer: Transfer) : TransferResult

    /** The idempotency key (or, for Undo, the id) was already used; nothing changed. */
    data class Duplicate(val existing: Transfer) : TransferResult

    /** The transfer was removed and its effect on both balances reversed. */
    data class Deleted(val transfer: Transfer) : TransferResult

    data class Invalid(val errors: Set<TransferValidationError>) : TransferResult

    /**
     * The change would leave [accountId] below zero (see docs/financial-rules.md). Nothing changed.
     *
     * @property available the account's balance before the change.
     * @property required how much the change would take out of it.
     */
    data class InsufficientFunds(val accountId: Long, val available: Long, val required: Long) : TransferResult

    data object NotFound : TransferResult

    /** The database failed. The whole operation was rolled back, so no balance changed. */
    data class Failed(val cause: Throwable) : TransferResult
}

/**
 * The only writer of transfers. Every operation runs in one database transaction that
 *
 * 1. checks the idempotency key,
 * 2. validates the accounts, amount, date and notes,
 * 3. checks that no affected account would drop below zero,
 * 4. writes the transfer, and
 * 5. re-reads both balances and verifies each moved by exactly the expected amount.
 *
 * Any exception, including a failed verification, rolls the whole transaction back, so a transfer is
 * either fully applied (debit and credit) or not at all. See docs/financial-rules.md.
 *
 * Calling the engine inside a caller's own [TransactionRunner.inTransaction] block is allowed: the
 * transfer then commits or rolls back with the caller's work. A [TransferResult.Failed] in that case
 * means the caller's transaction will roll back as well.
 */
class TransferEngine(
    private val transfers: TransferRepository,
    private val accounts: AccountRepository,
    private val balances: AccountBalances,
    private val runner: TransactionRunner,
    private val timeProvider: TimeProvider = TimeProvider.System,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /** Moves money from one account to another, once per idempotency key. */
    suspend fun execute(request: TransferRequest): TransferResult {
        val key = request.idempotencyKey.trim()
        // Inside a caller's transaction a failure dooms the caller's transaction too, so a row seen
        // after the failure may still be rolled back: never report it as a duplicate then.
        val nested = runner.isInTransaction
        val result = guarded {
            transfers.getByIdempotencyKey(key)?.let { return@guarded TransferResult.Duplicate(it) }

            val errors = mutableSetOf<TransferValidationError>()
            if (key.isEmpty() || key.length > MAX_KEY_LENGTH) errors += TransferValidationError.IDEMPOTENCY_KEY_INVALID
            val checked = validate(request.fromAccountId, request.toAccountId, request.amount, request.date, request.notes, request.purpose, existing = null, errors)
                ?: return@guarded TransferResult.Invalid(errors)
            if (errors.isNotEmpty()) return@guarded TransferResult.Invalid(errors)

            val deltas = effectOf(checked.from.id, checked.to.id, checked.amount)
            applyChecked(deltas) {
                val now = timeProvider.now()
                val transfer = Transfer(
                    id = 0,
                    fromAccountId = checked.from.id,
                    toAccountId = checked.to.id,
                    amount = checked.amount,
                    currencyCode = checked.from.currencyCode,
                    date = request.date,
                    notes = checked.notes,
                    purpose = request.purpose,
                    idempotencyKey = key,
                    createdAt = now,
                    updatedAt = now,
                )
                val id = transfers.insert(transfer)
                TransferResult.Executed(transfer.copy(id = id))
            }
        }
        // Two callers raced on one key: the loser's insert hit the unique index and rolled back.
        if (result is TransferResult.Failed && key.isNotEmpty() && !nested) {
            runCatchingDb { transfers.getByIdempotencyKey(key) }?.let { return TransferResult.Duplicate(it) }
        }
        return result
    }

    /**
     * Changes an existing transfer. The old movement is reversed and the new one applied in the same
     * transaction, and the balance rule is checked against the combined effect.
     */
    suspend fun edit(edit: TransferEdit): TransferResult = guarded {
        val existing = transfers.getTransfer(edit.id) ?: return@guarded TransferResult.NotFound
        val errors = mutableSetOf<TransferValidationError>()
        val checked = validate(edit.fromAccountId, edit.toAccountId, edit.amount, edit.date, edit.notes, existing.purpose, existing, errors)
            ?: return@guarded TransferResult.Invalid(errors)
        if (errors.isNotEmpty()) return@guarded TransferResult.Invalid(errors)

        val deltas = combine(
            effectOf(existing.fromAccountId, existing.toAccountId, -existing.amount),
            effectOf(checked.from.id, checked.to.id, checked.amount),
        )
        applyChecked(deltas) {
            val updated = existing.copy(
                fromAccountId = checked.from.id,
                toAccountId = checked.to.id,
                amount = checked.amount,
                currencyCode = checked.from.currencyCode,
                date = edit.date,
                notes = checked.notes,
                updatedAt = timeProvider.now(),
            )
            check(transfers.update(updated)) { "Transfer ${existing.id} vanished during the edit" }
            TransferResult.Executed(updated)
        }
    }

    /** Removes a transfer, giving the money back to the source and taking it from the destination. */
    suspend fun delete(id: Long): TransferResult = guarded {
        val existing = transfers.getTransfer(id) ?: return@guarded TransferResult.NotFound
        val deltas = effectOf(existing.fromAccountId, existing.toAccountId, -existing.amount)
        applyChecked(deltas) {
            check(transfers.delete(id)) { "Transfer $id vanished during the delete" }
            TransferResult.Deleted(existing)
        }
    }

    /**
     * Undo for [delete]: puts the exact transfer back, id, key and timestamps included. Archived
     * accounts are allowed here because this restores history rather than creating a new movement.
     */
    suspend fun restore(transfer: Transfer): TransferResult = guarded {
        transfers.getTransfer(transfer.id)?.let { return@guarded TransferResult.Duplicate(it) }
        transfers.getByIdempotencyKey(transfer.idempotencyKey)?.let { return@guarded TransferResult.Duplicate(it) }

        val errors = mutableSetOf<TransferValidationError>()
        val from = accounts.getAccount(transfer.fromAccountId)
        val to = accounts.getAccount(transfer.toAccountId)
        if (from == null) errors += TransferValidationError.SOURCE_MISSING
        if (to == null) errors += TransferValidationError.DESTINATION_MISSING
        if (from != null && to != null &&
            (from.currencyCode != transfer.currencyCode || to.currencyCode != transfer.currencyCode)
        ) {
            errors += TransferValidationError.CURRENCY_MISMATCH
        }
        if (errors.isNotEmpty()) return@guarded TransferResult.Invalid(errors)

        val deltas = effectOf(transfer.fromAccountId, transfer.toAccountId, transfer.amount)
        applyChecked(deltas) {
            val id = transfers.insert(transfer)
            check(id == transfer.id) { "Restored transfer got id $id instead of ${transfer.id}" }
            TransferResult.Executed(transfer)
        }
    }

    // Internals

    private class Checked(val from: Account, val to: Account, val amount: Long, val notes: String)

    /** Adds every problem to [errors]; returns the resolved accounts when both exist. */
    private suspend fun validate(
        fromId: Long?,
        toId: Long?,
        amount: Long,
        date: LocalDate,
        notes: String,
        purpose: TransferPurpose,
        existing: Transfer?,
        errors: MutableSet<TransferValidationError>,
    ): Checked? {
        val from = fromId?.let { accounts.getAccount(it) }
        val to = toId?.let { accounts.getAccount(it) }
        if (from == null) errors += TransferValidationError.SOURCE_MISSING
        if (to == null) errors += TransferValidationError.DESTINATION_MISSING
        if (from != null && to != null) {
            if (from.id == to.id) errors += TransferValidationError.SAME_ACCOUNT
            if (from.currencyCode != to.currencyCode) errors += TransferValidationError.CURRENCY_MISMATCH
            if (!purposeFits(purpose, from, to)) errors += TransferValidationError.PURPOSE_MISMATCH
        }
        // An account archived after the transfer was made may stay on it, but can't be newly chosen.
        val allowedArchived = setOfNotNull(existing?.fromAccountId, existing?.toAccountId)
        if (from != null && !from.isActive && from.id !in allowedArchived) errors += TransferValidationError.SOURCE_ARCHIVED
        if (to != null && !to.isActive && to.id !in allowedArchived) errors += TransferValidationError.DESTINATION_ARCHIVED

        when {
            amount <= 0 -> errors += TransferValidationError.AMOUNT_NOT_POSITIVE
            from != null && amount > TransferAmount.maxMinorUnits(from.currencyCode) ->
                errors += TransferValidationError.AMOUNT_TOO_LARGE
        }
        if (date.isAfter(today())) errors += TransferValidationError.DATE_IN_FUTURE
        val cleanNotes = notes.trim()
        if (cleanNotes.length > MAX_NOTES_LENGTH) errors += TransferValidationError.NOTES_TOO_LONG

        return if (from != null && to != null) Checked(from, to, amount, cleanNotes) else null
    }

    /** Savings money only moves between one user account and one goal fund, in the purpose's direction. */
    private fun purposeFits(purpose: TransferPurpose, from: Account, to: Account): Boolean {
        val fromFund = from.type == AccountType.SAVINGS_FUND
        val toFund = to.type == AccountType.SAVINGS_FUND
        return when (purpose) {
            TransferPurpose.TRANSFER -> !fromFund && !toFund
            TransferPurpose.SAVINGS_DEPOSIT -> !fromFund && toFund
            TransferPurpose.SAVINGS_WITHDRAWAL -> fromFund && !toFund
        }
    }

    /** Signed balance change per account for moving [amount] from [fromId] to [toId]. */
    private fun effectOf(fromId: Long, toId: Long, amount: Long): Map<Long, Long> =
        combine(mapOf(fromId to -amount), mapOf(toId to amount))

    private fun combine(a: Map<Long, Long>, b: Map<Long, Long>): Map<Long, Long> =
        (a.keys + b.keys).associateWith { Math.addExact(a[it] ?: 0L, b[it] ?: 0L) }

    /**
     * Checks the balance rule for [deltas], runs [write], then verifies every balance moved by exactly
     * its delta. A failed verification throws, which rolls the transaction back.
     */
    private suspend fun applyChecked(deltas: Map<Long, Long>, write: suspend () -> TransferResult): TransferResult {
        check(deltas.values.fold(0L) { sum, delta -> Math.addExact(sum, delta) } == 0L) { "A transfer must not create or destroy money: $deltas" }
        val before = deltas.keys.associateWith { id ->
            balances.balanceOf(id) ?: error("Account $id has no balance")
        }
        for ((id, delta) in deltas) {
            val old = before.getValue(id)
            val new = Math.addExact(old, delta)
            if (!BalanceRule.allows(old, new)) {
                return TransferResult.InsufficientFunds(accountId = id, available = old, required = -delta)
            }
        }
        val result = write()
        for ((id, delta) in deltas) {
            val expected = Math.addExact(before.getValue(id), delta)
            val actual = balances.balanceOf(id)
            if (actual != expected) {
                throw LedgerInconsistencyException("Account $id: expected balance $expected after the write, found $actual")
            }
        }
        return result
    }

    private suspend fun guarded(block: suspend () -> TransferResult): TransferResult = try {
        runner.inTransaction { block() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        TransferResult.Failed(failure)
    }

    private suspend fun <T> runCatchingDb(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        null
    }

    // atZone instead of LocalDate.ofInstant, which needs API 34.
    private fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()

    companion object {
        const val MAX_NOTES_LENGTH = 500
        const val MAX_KEY_LENGTH = 120
    }
}

/**
 * The insufficient-balance policy shared by every money movement: a change may not leave an account
 * below zero, unless the account ends no lower than it started (so an account that is already
 * negative, for example from a negative opening balance, can still receive money).
 */
object BalanceRule {
    fun allows(before: Long, after: Long): Boolean = after >= 0 || after >= before
}

/** A write did not move balances as expected. Thrown inside the transaction to roll it back. */
class LedgerInconsistencyException(message: String) : IllegalStateException(message)
