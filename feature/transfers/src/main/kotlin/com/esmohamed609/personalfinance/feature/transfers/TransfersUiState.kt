package com.esmohamed609.personalfinance.feature.transfers

import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import java.time.LocalDate

/** What the transfer history shows. */
sealed interface TransfersUiState {
    data object Loading : TransfersUiState
    data object Error : TransfersUiState
    data class Success(
        /** Newest date first. */
        val transfers: List<TransferDetails>,
        /** Every account, active first, with its current balance. */
        val accounts: List<AccountWithBalance>,
        val today: LocalDate,
    ) : TransfersUiState {
        /** A transfer needs two active accounts that share a currency. */
        val canTransfer: Boolean
            get() = accounts.filter { it.account.isActive }
                .groupBy { it.account.currencyCode }
                .any { it.value.size >= 2 }
    }
}

/** Sheets, dialogs and messages layered over the history. */
data class TransfersOverlayState(
    val editor: TransferEditorState? = null,
    /** Transfer shown in the details sheet. */
    val selectedId: Long? = null,
    /** Transfer waiting for delete confirmation. */
    val pendingDeleteId: Long? = null,
    val message: TransferMessage? = null,
)

/** Why the engine refused a change: [accountId] would drop below zero. */
data class InsufficientFundsInfo(val accountId: Long, val available: Long, val required: Long)

/**
 * The transfer form, for a new transfer ([transferId] null) or an edit.
 *
 * @property idempotencyKey created once when the form opens and reused for every Save tap, so a
 * double tap or a retry after an error can never move the money twice.
 */
data class TransferEditorState(
    val transferId: Long? = null,
    val idempotencyKey: String,
    val fromAccountId: Long? = null,
    val toAccountId: Long? = null,
    val amountText: String = "",
    val date: LocalDate,
    val notes: String = "",
    /** The saved accounts, which stay selectable even when archived. */
    val originalFromId: Long? = null,
    val originalToId: Long? = null,
    /** The saved amount, used to preview balances while editing. */
    val originalAmount: Long = 0,
    val errors: Set<TransferValidationError> = emptySet(),
    val insufficient: InsufficientFundsInfo? = null,
    val failed: Boolean = false,
    val isSaving: Boolean = false,
    val showDatePicker: Boolean = false,
) {
    val isNew: Boolean get() = transferId == null
}

/** One-off confirmation shown in a snackbar. */
data class TransferMessage(
    val kind: Kind,
    /** Set for [Kind.DELETED] so the snackbar can offer Undo. */
    val deleted: Transfer? = null,
    val accountName: String = "",
    val amountText: String = "",
) {
    enum class Kind { CREATED, UPDATED, DELETED, RESTORE_FAILED, NOT_FOUND, FAILED, DELETE_BLOCKED }
}

internal val AmountErrors = setOf(
    TransferValidationError.AMOUNT_BLANK,
    TransferValidationError.AMOUNT_INVALID,
    TransferValidationError.AMOUNT_NOT_POSITIVE,
    TransferValidationError.AMOUNT_TOO_LARGE,
    TransferValidationError.AMOUNT_TOO_MANY_DECIMALS,
)
internal val AccountErrors = setOf(
    TransferValidationError.SOURCE_MISSING,
    TransferValidationError.DESTINATION_MISSING,
    TransferValidationError.SAME_ACCOUNT,
    TransferValidationError.SOURCE_ARCHIVED,
    TransferValidationError.DESTINATION_ARCHIVED,
    TransferValidationError.CURRENCY_MISMATCH,
)
