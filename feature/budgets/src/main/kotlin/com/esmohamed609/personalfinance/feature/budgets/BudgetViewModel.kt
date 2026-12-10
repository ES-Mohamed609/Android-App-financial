package com.esmohamed609.personalfinance.feature.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.budget.BudgetDeletion
import com.esmohamed609.personalfinance.core.domain.budget.BudgetDraft
import com.esmohamed609.personalfinance.core.domain.budget.BudgetUseCases
import com.esmohamed609.personalfinance.core.domain.budget.SaveBudgetResult
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.budget.CategoryBudgetStatus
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
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModel(private val budgets: BudgetUseCases) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    /** The month on screen; null follows the current month, also across a month change. */
    private val selectedMonth = MutableStateFlow<YearMonth?>(null)

    val uiState: StateFlow<BudgetUiState> = combine(reloads, selectedMonth) { _, month -> month }
        .flatMapLatest { month ->
            budgets.observeMonth(month)
                .map { BudgetUiState.Success(it) as BudgetUiState }
                .onStart { emit(BudgetUiState.Loading) }
                .catch { emit(BudgetUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetUiState.Loading)

    private val _overlay = MutableStateFlow(BudgetOverlayState())
    val overlay: StateFlow<BudgetOverlayState> = _overlay.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    private fun shownMonth(): YearMonth = selectedMonth.value ?: budgets.clock.currentMonth()

    fun showPreviousMonth() {
        selectedMonth.value = shownMonth().minusMonths(1)
    }

    /** Moves forward, but never past the current month. */
    fun showNextMonth() {
        val next = shownMonth().plusMonths(1)
        selectedMonth.value = if (next.isBefore(budgets.clock.currentMonth())) next else null
    }

    // Editor

    fun startCreate(categoryId: Long? = null) {
        val overview = (uiState.value as? BudgetUiState.Success)?.overview ?: return
        if (!overview.isEditable) return
        val choices = overview.availableCategories
        val preselected = choices.firstOrNull { it.id == categoryId } ?: choices.singleOrNull()
        _overlay.update {
            it.copy(
                editor = BudgetEditorState(
                    categoryId = preselected?.id,
                    categoryName = preselected?.name.orEmpty(),
                    currencyCode = overview.totals.firstOrNull()?.currencyCode ?: BudgetEditorState().currencyCode,
                    choices = choices,
                ),
            )
        }
    }

    fun startEdit(status: CategoryBudgetStatus) {
        val overview = (uiState.value as? BudgetUiState.Success)?.overview ?: return
        if (!overview.isEditable) return
        _overlay.update {
            it.copy(
                editor = BudgetEditorState(
                    isEdit = true,
                    categoryId = status.category.id,
                    categoryName = status.category.name,
                    amountText = Money.toInput(status.limit, status.currencyCode),
                    currencyCode = status.currencyCode,
                ),
            )
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    private fun updateEditor(block: (BudgetEditorState) -> BudgetEditorState) =
        _overlay.update { state -> state.copy(editor = state.editor?.let(block)) }

    fun selectCategory(id: Long) = updateEditor { editor ->
        val category = editor.choices.firstOrNull { it.id == id } ?: return@updateEditor editor
        editor.copy(categoryId = id, categoryName = category.name, errors = emptySet())
    }

    fun onAmountChange(text: String) = updateEditor { it.copy(amountText = text, errors = emptySet()) }

    fun onCurrencyChange(code: String) = updateEditor { it.copy(currencyCode = code, errors = emptySet()) }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.saving) return
        updateEditor { it.copy(saving = true) }
        viewModelScope.launch {
            val result = budgets.saveBudget(
                BudgetDraft(
                    categoryId = editor.categoryId,
                    amountText = editor.amountText,
                    currencyCode = editor.currencyCode,
                    isEdit = editor.isEdit,
                ),
            )
            when (result) {
                is SaveBudgetResult.Saved -> _overlay.update {
                    it.copy(editor = null, message = BudgetMessage(BudgetMessage.Kind.SAVED, editor.categoryName))
                }
                is SaveBudgetResult.Invalid -> updateEditor { it.copy(saving = false, errors = result.errors) }
                SaveBudgetResult.NotFound -> updateEditor { it.copy(saving = false, notFound = true) }
            }
        }
    }

    // Delete

    fun requestDelete(status: CategoryBudgetStatus) = _overlay.update { it.copy(pendingDelete = status) }

    /** Asks to delete the budget open in the editor. */
    fun requestDeleteFromEditor() {
        val editor = _overlay.value.editor ?: return
        val overview = (uiState.value as? BudgetUiState.Success)?.overview ?: return
        val status = overview.items.firstOrNull { it.category.id == editor.categoryId } ?: return
        _overlay.update { it.copy(pendingDelete = status) }
    }

    fun cancelDelete() = _overlay.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val status = _overlay.value.pendingDelete ?: return
        _overlay.update { it.copy(pendingDelete = null, editor = null) }
        viewModelScope.launch {
            val deletion = budgets.deleteBudget(status.category.id) ?: return@launch
            _overlay.update {
                it.copy(message = BudgetMessage(BudgetMessage.Kind.DELETED, status.category.name, deletion))
            }
        }
    }

    fun undoDelete(deletion: BudgetDeletion) {
        viewModelScope.launch { budgets.undoDeleteBudget(deletion) }
    }

    companion object {
        fun factory(budgets: BudgetUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { BudgetViewModel(budgets) }
        }
    }
}
