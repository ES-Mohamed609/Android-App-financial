package com.esmohamed609.personalfinance.feature.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAmount
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAmountResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEdit
import com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest
import com.esmohamed609.personalfinance.core.domain.transfer.TransferResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferUseCases
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/**
 * Transfer history and the transfer form. All money movement goes through the transfer engine;
 * this class only collects input and shows results.
 *
 * @param newIdempotencyKey creates one key per opened form (replaceable in tests).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransfersViewModel(
    private val transfers: TransferUseCases,
    private val accounts: AccountUseCases,
    private val newIdempotencyKey: () -> String = { "ui:" + UUID.randomUUID() },
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<TransfersUiState> = reloads
        .flatMapLatest {
            combine(transfers.observeHistory(), accounts.observeOverview()) { history, overview ->
                TransfersUiState.Success(
                    transfers = history,
                    accounts = overview.activeAccounts + overview.archivedAccounts,
                    today = transfers.today(),
                ) as TransfersUiState
            }
                .onStart { emit(TransfersUiState.Loading) }
                .catch { emit(TransfersUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransfersUiState.Loading)

    private val _overlay = MutableStateFlow(TransfersOverlayState())
    val overlay: StateFlow<TransfersOverlayState> = _overlay.asStateFlow()

    private val loaded: TransfersUiState.Success? get() = uiState.value as? TransfersUiState.Success

    fun retry() = reloads.update { it + 1 }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    // Details

    fun openDetails(id: Long) = _overlay.update { it.copy(selectedId = id) }

    fun closeDetails() = _overlay.update { it.copy(selectedId = null) }

    // Editor

    fun startCreate() {
        val active = pickable(null, null)
        val from = active.firstOrNull()
        val to = active.firstOrNull { it.account.id != from?.account?.id && it.account.currencyCode == from?.account?.currencyCode }
        _overlay.update {
            it.copy(
                selectedId = null,
                editor = TransferEditorState(
                    idempotencyKey = newIdempotencyKey(),
                    fromAccountId = from?.account?.id,
                    toAccountId = to?.account?.id,
                    date = transfers.today(),
                ),
            )
        }
    }

    fun startEdit(transfer: Transfer) {
        _overlay.update {
            it.copy(
                selectedId = null,
                editor = TransferEditorState(
                    transferId = transfer.id,
                    idempotencyKey = transfer.idempotencyKey,
                    fromAccountId = transfer.fromAccountId,
                    toAccountId = transfer.toAccountId,
                    amountText = Money.toInput(transfer.amount, transfer.currencyCode),
                    date = transfer.date,
                    notes = transfer.notes,
                    originalFromId = transfer.fromAccountId,
                    originalToId = transfer.toAccountId,
                    originalAmount = transfer.amount,
                ),
            )
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    fun onAmountChange(text: String) = updateEditor {
        // Keep only what can be part of a number, so a stray letter never reaches validation.
        val filtered = text.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
        it.copy(amountText = filtered, errors = it.errors - AmountErrors).clearOutcome()
    }

    fun onFromChange(id: Long) = updateEditor {
        // Picking the destination as the source swaps them, which is what the user means.
        val to = if (it.toAccountId == id) it.fromAccountId else it.toAccountId
        it.copy(fromAccountId = id, toAccountId = to, errors = it.errors - AccountErrors - AmountErrors).clearOutcome()
    }

    fun onToChange(id: Long) = updateEditor {
        val from = if (it.fromAccountId == id) it.toAccountId else it.fromAccountId
        it.copy(fromAccountId = from, toAccountId = id, errors = it.errors - AccountErrors).clearOutcome()
    }

    fun swapAccounts() = updateEditor {
        it.copy(fromAccountId = it.toAccountId, toAccountId = it.fromAccountId, errors = it.errors - AccountErrors).clearOutcome()
    }

    fun onDateChange(date: LocalDate) = updateEditor {
        it.copy(date = date, showDatePicker = false, errors = it.errors - TransferValidationError.DATE_IN_FUTURE).clearOutcome()
    }

    fun showDatePicker(show: Boolean) = updateEditor { it.copy(showDatePicker = show) }

    fun onNotesChange(text: String) = updateEditor {
        it.copy(notes = text, errors = it.errors - TransferValidationError.NOTES_TOO_LONG)
    }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving) return
        val currency = accountById(editor.fromAccountId)?.account?.currencyCode ?: SupportedCurrencies.DEFAULT
        val amount = when (val parsed = TransferAmount.parse(editor.amountText, currency)) {
            is TransferAmountResult.Valid -> parsed.minorUnits
            is TransferAmountResult.Invalid -> {
                updateEditor { it.copy(errors = it.errors + parsed.error) }
                return
            }
        }
        updateEditor { it.copy(isSaving = true, insufficient = null, failed = false) }
        viewModelScope.launch {
            val result = if (editor.transferId == null) {
                transfers.engine.execute(
                    TransferRequest(
                        fromAccountId = editor.fromAccountId,
                        toAccountId = editor.toAccountId,
                        amount = amount,
                        date = editor.date,
                        notes = editor.notes,
                        idempotencyKey = editor.idempotencyKey,
                    ),
                )
            } else {
                transfers.engine.edit(
                    TransferEdit(editor.transferId, editor.fromAccountId, editor.toAccountId, amount, editor.date, editor.notes),
                )
            }
            when (result) {
                // A duplicate means an earlier tap already saved this form: the money moved once.
                is TransferResult.Executed, is TransferResult.Duplicate -> _overlay.update {
                    it.copy(
                        editor = null,
                        message = TransferMessage(if (editor.isNew) TransferMessage.Kind.CREATED else TransferMessage.Kind.UPDATED),
                    )
                }
                is TransferResult.Invalid -> updateEditor { it.copy(isSaving = false, errors = result.errors) }
                is TransferResult.InsufficientFunds -> updateEditor {
                    it.copy(isSaving = false, insufficient = InsufficientFundsInfo(result.accountId, result.available, result.required))
                }
                is TransferResult.Failed -> updateEditor { it.copy(isSaving = false, failed = true) }
                TransferResult.NotFound -> _overlay.update {
                    it.copy(editor = null, message = TransferMessage(TransferMessage.Kind.NOT_FOUND))
                }
                is TransferResult.Deleted -> Unit // not returned by execute or edit
            }
        }
    }

    // Delete

    fun requestDelete(id: Long) = _overlay.update { it.copy(selectedId = null, pendingDeleteId = id) }

    fun dismissDelete() = _overlay.update { it.copy(pendingDeleteId = null) }

    fun confirmDelete() {
        val id = _overlay.value.pendingDeleteId ?: return
        _overlay.update { it.copy(pendingDeleteId = null, editor = null) }
        viewModelScope.launch {
            val message = when (val result = transfers.engine.delete(id)) {
                is TransferResult.Deleted -> TransferMessage(TransferMessage.Kind.DELETED, deleted = result.transfer)
                is TransferResult.InsufficientFunds -> {
                    val account = accountById(result.accountId)
                    TransferMessage(
                        TransferMessage.Kind.DELETE_BLOCKED,
                        accountName = account?.account?.name.orEmpty(),
                        amountText = account?.let { Money.format(result.available, it.account.currencyCode) }.orEmpty(),
                    )
                }
                is TransferResult.Failed -> TransferMessage(TransferMessage.Kind.FAILED)
                else -> TransferMessage(TransferMessage.Kind.NOT_FOUND)
            }
            _overlay.update { it.copy(message = message) }
        }
    }

    /** Undo for the delete snackbar: puts back the exact transfer. */
    fun undoDelete(transfer: Transfer) {
        viewModelScope.launch {
            val result = transfers.engine.restore(transfer)
            if (result !is TransferResult.Executed && result !is TransferResult.Duplicate) {
                _overlay.update { it.copy(message = TransferMessage(TransferMessage.Kind.RESTORE_FAILED)) }
            }
        }
    }

    fun details(id: Long?): TransferDetails? = id?.let { wanted -> loaded?.transfers?.firstOrNull { it.transfer.id == wanted } }

    /**
     * Accounts the form offers: active ones, plus archived ones the transfer already uses.
     * Hidden-purpose accounts (such as savings goal funds) should be filtered out here too.
     */
    internal fun pickable(originalFrom: Long?, originalTo: Long?): List<AccountWithBalance> =
        pickableAccounts(loaded?.accounts.orEmpty(), originalFrom, originalTo)

    private fun accountById(id: Long?): AccountWithBalance? = loaded?.accounts?.firstOrNull { it.account.id == id }

    private fun TransferEditorState.clearOutcome() = copy(insufficient = null, failed = false)

    private fun updateEditor(transform: (TransferEditorState) -> TransferEditorState) =
        _overlay.update { state -> state.editor?.let { state.copy(editor = transform(it)) } ?: state }

    companion object {
        fun factory(transfers: TransferUseCases, accounts: AccountUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { TransfersViewModel(transfers, accounts) }
        }
    }
}

/**
 * Active accounts, plus archived ones that the transfer being edited already uses. Savings goal
 * funds are never offered: money moves into and out of goals only from the Goals tab.
 */
internal fun pickableAccounts(all: List<AccountWithBalance>, originalFrom: Long?, originalTo: Long?): List<AccountWithBalance> =
    all.filter { it.account.type.isUserSelectable }
        .filter { it.account.isActive || it.account.id == originalFrom || it.account.id == originalTo }
