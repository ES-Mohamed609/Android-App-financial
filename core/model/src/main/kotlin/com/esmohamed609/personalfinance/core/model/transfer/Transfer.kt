package com.esmohamed609.personalfinance.core.model.transfer

import java.time.Instant
import java.time.LocalDate

/**
 * Money moved from one of the user's accounts to another.
 *
 * A transfer is never income and never an expense: it only moves money between accounts, so the
 * total across all accounts is unchanged. See docs/financial-rules.md.
 *
 * @property amount positive, in minor units of [currencyCode]. Both accounts use this currency.
 * @property idempotencyKey unique per transfer. Executing a request whose key already exists returns
 * the existing transfer instead of moving the money twice.
 */
data class Transfer(
    val id: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amount: Long,
    val currencyCode: String,
    val date: LocalDate,
    val notes: String,
    val purpose: TransferPurpose,
    val idempotencyKey: String,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** Why the money moved. Stored by name, so the order can change safely. */
enum class TransferPurpose {
    /** A plain move between two of the user's accounts. */
    TRANSFER,

    /** Money put aside into a savings goal's account. */
    SAVINGS_DEPOSIT,

    /** Money taken back out of a savings goal's account. */
    SAVINGS_WITHDRAWAL,
    ;

    companion object {
        /** Reads a stored name, falling back to [TRANSFER] for values written by a newer version. */
        fun fromStorageKey(key: String?): TransferPurpose = entries.firstOrNull { it.name == key } ?: TRANSFER
    }
}

/** A transfer with the names of its two accounts, ready for display. */
data class TransferDetails(
    val transfer: Transfer,
    val fromAccountName: String,
    val fromAccountIsActive: Boolean,
    val toAccountName: String,
    val toAccountIsActive: Boolean,
)
