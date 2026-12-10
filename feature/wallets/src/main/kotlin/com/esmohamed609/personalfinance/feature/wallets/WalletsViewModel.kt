package com.esmohamed609.personalfinance.feature.wallets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.AccountValidationError
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.Money
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class WalletsViewModel(private val useCases: AccountUseCases) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<WalletsUiState> = reloads
        .flatMapLatest {
            useCases.observeOverview()
                .map<_, WalletsUiState> { WalletsUiState.Success(it) }
                .onStart { emit(WalletsUiState.Loading) }
                .catch { emit(WalletsUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletsUiState.Loading)

    private val _overlay = MutableStateFlow(WalletsOverlayState())
    val overlay: StateFlow<WalletsOverlayState> = _overlay.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    fun toggleArchived() = _overlay.update { it.copy(showArchived = !it.showArchived) }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    // Details

    fun openDetails(accountId: Long) = _overlay.update { it.copy(selectedAccountId = accountId) }

    fun closeDetails() = _overlay.update { it.copy(selectedAccountId = null) }

    // Editor

    fun startCreate() = _overlay.update { it.copy(selectedAccountId = null, editor = AccountEditorState()) }

    fun startEdit(account: Account) {
        _overlay.update {
            it.copy(
                selectedAccountId = null,
                editor = AccountEditorState(
                    accountId = account.id,
                    name = account.name,
                    type = account.type,
                    currencyCode = account.currencyCode,
                    openingBalanceText = Money.toInput(account.openingBalance, account.currencyCode),
                    icon = account.icon,
                    color = account.color,
                ),
            )
        }
        viewModelScope.launch {
            val locked = useCases.checkHistory.hasHistory(account.id)
            updateEditor { if (it.accountId == account.id) it.copy(currencyLocked = locked) else it }
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    fun onNameChange(name: String) = updateEditor { it.copy(name = name, nameError = null) }

    /** Picking a type also applies its icon and color; the user can still change them after. */
    fun onTypeChange(type: AccountType) = updateEditor {
        it.copy(type = type, icon = type.defaultIcon, color = type.defaultColor)
    }

    fun onCurrencyChange(code: String) = updateEditor {
        if (it.currencyLocked) it else it.copy(currencyCode = code, balanceError = false)
    }

    fun onOpeningBalanceChange(text: String) = updateEditor { it.copy(openingBalanceText = text, balanceError = false) }

    fun onIconChange(icon: AccountIcon) = updateEditor { it.copy(icon = icon) }

    fun onColorChange(color: AccountColor) = updateEditor { it.copy(color = color) }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving) return
        val opening = Money.parse(editor.openingBalanceText, editor.currencyCode)
        if (opening == null) {
            updateEditor { it.copy(balanceError = true) }
            return
        }
        updateEditor { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = useCases.saveAccount(
                AccountDraft(
                    id = editor.accountId,
                    name = editor.name,
                    type = editor.type,
                    currencyCode = editor.currencyCode,
                    openingBalance = opening,
                    icon = editor.icon,
                    color = editor.color,
                ),
            )
            when (result) {
                is SaveAccountResult.Saved -> _overlay.update {
                    it.copy(
                        editor = null,
                        message = WalletsMessage(
                            kind = if (editor.isNew) WalletsMessage.Kind.CREATED else WalletsMessage.Kind.UPDATED,
                            accountName = editor.name.trim(),
                        ),
                    )
                }
                is SaveAccountResult.Invalid -> updateEditor { it.withErrors(result.errors) }
                SaveAccountResult.NotFound -> _overlay.update {
                    it.copy(editor = null, message = WalletsMessage(WalletsMessage.Kind.FAILED, editor.name))
                }
            }
        }
    }

    // Archive and delete

    fun archive(account: Account) {
        _overlay.update { it.copy(selectedAccountId = null, deleteBlocked = null) }
        viewModelScope.launch {
            if (useCases.archiveAccount(account.id)) {
                showMessage(WalletsMessage(WalletsMessage.Kind.ARCHIVED, account.name, account.id))
            }
        }
    }

    fun restore(account: Account) {
        _overlay.update { it.copy(selectedAccountId = null) }
        viewModelScope.launch {
            if (useCases.restoreAccount(account.id)) {
                showMessage(WalletsMessage(WalletsMessage.Kind.RESTORED, account.name))
            }
        }
    }

    /** Undo for the archive snackbar. */
    fun undoArchive(accountId: Long) {
        viewModelScope.launch { useCases.restoreAccount(accountId) }
    }

    /** Asks for confirmation, or explains that the account must be archived instead. */
    fun requestDelete(account: Account) {
        viewModelScope.launch {
            val hasHistory = useCases.checkHistory.hasHistory(account.id)
            _overlay.update {
                it.copy(
                    selectedAccountId = null,
                    pendingDelete = if (hasHistory) null else account,
                    deleteBlocked = if (hasHistory) account else null,
                )
            }
        }
    }

    fun dismissDeleteDialogs() = _overlay.update { it.copy(pendingDelete = null, deleteBlocked = null) }

    fun confirmDelete() {
        val account = _overlay.value.pendingDelete ?: return
        _overlay.update { it.copy(pendingDelete = null) }
        viewModelScope.launch {
            when (useCases.deleteAccount(account.id)) {
                DeleteAccountResult.Deleted ->
                    showMessage(WalletsMessage(WalletsMessage.Kind.DELETED, account.name))
                // History appeared between the check and the delete: fall back to the archive offer.
                DeleteAccountResult.HasHistory -> _overlay.update { it.copy(deleteBlocked = account) }
                DeleteAccountResult.NotFound -> Unit
            }
        }
    }

    private fun showMessage(message: WalletsMessage) = _overlay.update { it.copy(message = message) }

    private fun updateEditor(transform: (AccountEditorState) -> AccountEditorState) =
        _overlay.update { state -> state.editor?.let { state.copy(editor = transform(it)) } ?: state }

    private fun AccountEditorState.withErrors(errors: Set<AccountValidationError>) = copy(
        isSaving = false,
        nameError = when {
            AccountValidationError.NAME_BLANK in errors -> AccountEditorState.NameError.BLANK
            AccountValidationError.NAME_TOO_LONG in errors -> AccountEditorState.NameError.TOO_LONG
            AccountValidationError.NAME_DUPLICATE in errors -> AccountEditorState.NameError.DUPLICATE
            else -> null
        },
        currencyLocked = currencyLocked || AccountValidationError.CURRENCY_LOCKED in errors,
    )

    companion object {
        fun factory(useCases: AccountUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { WalletsViewModel(useCases) }
        }
    }
}
