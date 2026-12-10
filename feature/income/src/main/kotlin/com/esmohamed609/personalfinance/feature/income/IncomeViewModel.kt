package com.esmohamed609.personalfinance.feature.income

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.income.IncomeDraft
import com.esmohamed609.personalfinance.core.domain.income.IncomeUseCases
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeResult
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class IncomeViewModel(
    private val income: IncomeUseCases,
    private val accounts: AccountUseCases,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)
    private val _filter = MutableStateFlow(IncomeFilter())
    val filter: StateFlow<IncomeFilter> = _filter.asStateFlow()

    val uiState: StateFlow<IncomeUiState> = reloads
        .flatMapLatest {
            combine(income.observeIncome(_filter), accounts.observeOverview()) { result, overview ->
                IncomeUiState.Success(
                    result = result,
                    hasActiveAccounts = overview.activeAccounts.isNotEmpty(),
                    today = income.clock.today(),
                ) as IncomeUiState
            }
                .onStart { emit(IncomeUiState.Loading) }
                .catch { emit(IncomeUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IncomeUiState.Loading)

    /** Every category, archived included, for filters and for labelling old income. */
    val categories: StateFlow<List<IncomeCategory>> = income.observeCategories()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every account with its balance: active first, then archived. */
    val accountList: StateFlow<List<AccountWithBalance>> = accounts.observeOverview()
        .map { it.activeAccounts + it.archivedAccounts }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _overlay = MutableStateFlow(IncomeOverlayState())
    val overlay: StateFlow<IncomeOverlayState> = _overlay.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    // Search and filters

    fun onQueryChange(query: String) = _filter.update { it.copy(query = query) }

    fun openFilter(sheet: IncomeFilterSheet) = _overlay.update { it.copy(filterSheet = sheet) }

    fun closeFilter() = _overlay.update { it.copy(filterSheet = null) }

    fun selectDatePreset(preset: DatePreset) {
        if (preset == DatePreset.CUSTOM) {
            _overlay.update { it.copy(filterSheet = null, showCustomRangePicker = true) }
        } else {
            _filter.update { it.copy(datePreset = preset) }
            closeFilter()
        }
    }

    fun setCustomRange(start: LocalDate, end: LocalDate) {
        val range = if (start.isAfter(end)) DateRange(end, start) else DateRange(start, end)
        _filter.update { it.copy(datePreset = DatePreset.CUSTOM, customRange = range) }
        closeCustomRange()
    }

    fun closeCustomRange() = _overlay.update { it.copy(showCustomRangePicker = false) }

    fun toggleCategoryFilter(id: Long) = _filter.update {
        it.copy(categoryIds = if (id in it.categoryIds) it.categoryIds - id else it.categoryIds + id)
    }

    fun toggleAccountFilter(id: Long) = _filter.update {
        it.copy(accountIds = if (id in it.accountIds) it.accountIds - id else it.accountIds + id)
    }

    fun clearCategoryFilter() = _filter.update { it.copy(categoryIds = emptySet()) }

    fun clearAccountFilter() = _filter.update { it.copy(accountIds = emptySet()) }

    fun clearFilters() = _filter.update { IncomeFilter() }

    // Editor

    fun startCreate() {
        val activeAccounts = accountList.value.filter { it.account.isActive }
        // Prefill the account when the list is filtered to one, or when there is only one.
        val preferred = _filter.value.accountIds.singleOrNull()?.takeIf { id -> activeAccounts.any { it.account.id == id } }
            ?: activeAccounts.singleOrNull()?.account?.id
        val preferredCategory = _filter.value.categoryIds.singleOrNull()
            ?.takeIf { id -> categories.value.any { it.id == id && !it.isArchived } }
        _overlay.update {
            it.copy(
                editor = IncomeEditorState(
                    date = income.clock.today(),
                    accountId = preferred ?: activeAccounts.firstOrNull()?.account?.id,
                    categoryId = preferredCategory,
                ),
            )
        }
    }

    fun startEdit(item: Income) {
        _overlay.update {
            it.copy(
                editor = IncomeEditorState(
                    incomeId = item.id,
                    amountText = Money.toInput(item.amount, item.currencyCode),
                    accountId = item.accountId,
                    categoryId = item.categoryId,
                    date = item.date,
                    description = item.description,
                    notes = item.notes,
                    originalAccountId = item.accountId,
                    originalCategoryId = item.categoryId,
                ),
            )
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null, pendingDeleteId = null) }

    fun onAmountChange(text: String) = updateEditor {
        // Keep only what can be part of a number, so a stray letter never reaches validation.
        val filtered = text.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
        it.copy(amountText = filtered, errors = it.errors - AmountErrors)
    }

    fun onAccountChange(id: Long) = updateEditor { it.copy(accountId = id, errors = it.errors - AccountErrors - AmountErrors) }

    fun onCategoryChange(id: Long) = updateEditor { it.copy(categoryId = id, errors = it.errors - CategoryErrors) }

    fun onDateChange(date: LocalDate) = updateEditor {
        it.copy(date = date, showDatePicker = false, errors = it.errors - DateErrors)
    }

    fun showDatePicker(show: Boolean) = updateEditor { it.copy(showDatePicker = show) }

    fun onDescriptionChange(text: String) = updateEditor { it.copy(description = text, errors = it.errors - DescriptionErrors) }

    fun onNotesChange(text: String) = updateEditor { it.copy(notes = text, errors = it.errors - NotesErrors) }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving) return
        updateEditor { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = income.saveIncome(
                IncomeDraft(
                    id = editor.incomeId,
                    amountText = editor.amountText,
                    accountId = editor.accountId,
                    categoryId = editor.categoryId,
                    date = editor.date,
                    description = editor.description,
                    notes = editor.notes,
                ),
            )
            when (result) {
                is SaveIncomeResult.Saved -> _overlay.update {
                    it.copy(
                        editor = null,
                        message = IncomeMessage(if (editor.isNew) IncomeMessage.Kind.ADDED else IncomeMessage.Kind.UPDATED),
                    )
                }
                is SaveIncomeResult.Invalid -> updateEditor { it.copy(isSaving = false, errors = result.errors) }
                SaveIncomeResult.NotFound -> _overlay.update {
                    it.copy(editor = null, message = IncomeMessage(IncomeMessage.Kind.NOT_FOUND))
                }
            }
        }
    }

    // Delete

    fun requestDelete() {
        val id = _overlay.value.editor?.incomeId ?: return
        _overlay.update { it.copy(pendingDeleteId = id) }
    }

    /** Asks to confirm deleting [id] without opening the form, e.g. from a details view. */
    fun requestDeleteById(id: Long) = _overlay.update { it.copy(pendingDeleteId = id) }

    /** The user's current calendar day. */
    fun today(): LocalDate = income.clock.today()

    fun dismissDelete() = _overlay.update { it.copy(pendingDeleteId = null) }

    fun confirmDelete() {
        val id = _overlay.value.pendingDeleteId ?: return
        _overlay.update { it.copy(pendingDeleteId = null) }
        viewModelScope.launch {
            val deleted = income.deleteIncome(id)
            _overlay.update {
                it.copy(
                    editor = null,
                    message = if (deleted != null) {
                        IncomeMessage(IncomeMessage.Kind.DELETED, deleted = deleted)
                    } else {
                        IncomeMessage(IncomeMessage.Kind.NOT_FOUND)
                    },
                )
            }
        }
    }

    /** Undo for the delete snackbar. */
    fun undoDelete(item: Income) {
        viewModelScope.launch {
            if (!income.restoreIncome(item)) {
                _overlay.update { it.copy(message = IncomeMessage(IncomeMessage.Kind.RESTORE_FAILED)) }
            }
        }
    }

    // Categories

    fun openCategoryManager() = _overlay.update { it.copy(showCategoryManager = true) }

    fun closeCategoryManager() = _overlay.update { it.copy(showCategoryManager = false) }

    fun startAddCategory(selectInEditor: Boolean) =
        _overlay.update { it.copy(categoryDialog = CategoryDialogState(selectInEditor = selectInEditor)) }

    fun startRenameCategory(category: IncomeCategory) =
        _overlay.update { it.copy(categoryDialog = CategoryDialogState(categoryId = category.id, name = category.name)) }

    fun onCategoryNameChange(name: String) =
        _overlay.update { state -> state.copy(categoryDialog = state.categoryDialog?.copy(name = name, error = null)) }

    fun closeCategoryDialog() = _overlay.update { it.copy(categoryDialog = null) }

    fun saveCategory() {
        val dialog = _overlay.value.categoryDialog ?: return
        viewModelScope.launch {
            when (val result = income.saveCategory(dialog.name, dialog.categoryId)) {
                is SaveCategoryResult.Saved -> _overlay.update { state ->
                    val editor = state.editor
                    state.copy(
                        categoryDialog = null,
                        editor = if (dialog.selectInEditor && editor != null) {
                            editor.copy(categoryId = result.id, errors = editor.errors - CategoryErrors)
                        } else {
                            editor
                        },
                    )
                }
                is SaveCategoryResult.Invalid -> _overlay.update { state ->
                    state.copy(categoryDialog = state.categoryDialog?.copy(error = result.error))
                }
                SaveCategoryResult.NotFound -> closeCategoryDialog()
            }
        }
    }

    fun removeCategory(category: IncomeCategory) {
        viewModelScope.launch {
            val kind = when (income.removeCategory(category.id)) {
                RemoveCategoryResult.Deleted -> IncomeMessage.Kind.CATEGORY_DELETED
                RemoveCategoryResult.Archived -> IncomeMessage.Kind.CATEGORY_ARCHIVED
                RemoveCategoryResult.BuiltIn, RemoveCategoryResult.NotFound -> null
            }
            if (kind != null) {
                _overlay.update { state ->
                    val editor = state.editor
                    state.copy(
                        message = IncomeMessage(kind, name = category.name),
                        // A category removed while selected in a new income must be picked again.
                        editor = if (editor != null && editor.categoryId == category.id && editor.originalCategoryId != category.id) {
                            editor.copy(categoryId = null)
                        } else {
                            editor
                        },
                    )
                }
                _filter.update { it.copy(categoryIds = it.categoryIds - category.id) }
            }
        }
    }

    private fun updateEditor(transform: (IncomeEditorState) -> IncomeEditorState) =
        _overlay.update { state -> state.editor?.let { state.copy(editor = transform(it)) } ?: state }

    companion object {
        fun factory(income: IncomeUseCases, accounts: AccountUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { IncomeViewModel(income, accounts) }
        }
    }
}
