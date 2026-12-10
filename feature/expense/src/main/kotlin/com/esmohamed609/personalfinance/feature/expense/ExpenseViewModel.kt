package com.esmohamed609.personalfinance.feature.expense

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseDraft
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseUseCases
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseValidationError
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseResult
import com.esmohamed609.personalfinance.core.domain.income.RemoveCategoryResult
import com.esmohamed609.personalfinance.core.domain.income.SaveCategoryResult
import com.esmohamed609.personalfinance.core.domain.transaction.TransactionCalculator
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Adds, edits and deletes expenses and manages expense categories. Has no list of its own: the
 * Activity screen shows expenses and calls [startCreate], [startEdit] and [requestDeleteById].
 */
class ExpenseViewModel(
    private val expenses: ExpenseUseCases,
    private val accounts: AccountUseCases,
) : ViewModel() {

    /** Every category, archived included, for labelling old expenses. */
    val categories: StateFlow<List<ExpenseCategory>> = expenses.observeCategories()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Every account with its balance: active first, then archived. */
    val accountList: StateFlow<List<AccountWithBalance>> = accounts.observeOverview()
        .map { it.activeAccounts + it.archivedAccounts }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _overlay = MutableStateFlow(ExpenseOverlayState())
    val overlay: StateFlow<ExpenseOverlayState> = _overlay.asStateFlow()

    fun today(): LocalDate = expenses.clock.today()

    fun messageShown() = _overlay.update { it.copy(message = null) }

    // Editor

    /**
     * Opens an empty form. [accountId] and [categoryId] prefill it, e.g. from the list's filters;
     * otherwise the only active account is preselected.
     */
    fun startCreate(accountId: Long? = null, categoryId: Long? = null) {
        val active = accountList.value.filter { it.account.isActive }
        val account = accountId?.takeIf { id -> active.any { it.account.id == id } }
            ?: active.singleOrNull()?.account?.id
            ?: active.firstOrNull()?.account?.id
        val category = categoryId?.let { id -> categories.value.firstOrNull { it.id == id && !it.isArchived } }
        _overlay.update {
            it.copy(
                editor = ExpenseEditorState(
                    date = today(),
                    accountId = account,
                    categoryId = category?.id,
                    necessity = category?.suggestedNecessity,
                ),
            )
        }
    }

    fun startEdit(item: Expense) {
        _overlay.update {
            it.copy(
                editor = ExpenseEditorState(
                    expenseId = item.id,
                    amountText = Money.toInput(item.amount, item.currencyCode),
                    accountId = item.accountId,
                    categoryId = item.categoryId,
                    necessity = item.necessity,
                    necessityChosen = true,
                    date = item.date,
                    description = item.description,
                    notes = item.notes,
                    receiptUri = item.receiptUri,
                    originalAccountId = item.accountId,
                    originalCategoryId = item.categoryId,
                    originalAmount = item.amount,
                ),
            )
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    fun onAmountChange(text: String) = updateEditor {
        // Keep only what can be part of a number, so a stray letter never reaches validation.
        val filtered = text.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
        it.copy(amountText = filtered, errors = it.errors - AmountErrors)
    }

    fun onAccountChange(id: Long) = updateEditor { it.copy(accountId = id, errors = it.errors - AccountErrors - AmountErrors) }

    /** Picking a built-in category suggests its usual necessity until the user picks one themselves. */
    fun onCategoryChange(id: Long) = updateEditor { state ->
        val suggested = categories.value.firstOrNull { it.id == id }?.suggestedNecessity
        state.copy(
            categoryId = id,
            necessity = if (!state.necessityChosen && suggested != null) suggested else state.necessity,
            errors = state.errors - CategoryErrors -
                if (suggested != null) setOf(ExpenseValidationError.NECESSITY_MISSING) else emptySet(),
        )
    }

    fun onNecessityChange(necessity: Necessity) = updateEditor {
        it.copy(necessity = necessity, necessityChosen = true, errors = it.errors - ExpenseValidationError.NECESSITY_MISSING)
    }

    fun onDateChange(date: LocalDate) = updateEditor {
        it.copy(date = date, showDatePicker = false, errors = it.errors - ExpenseValidationError.DATE_IN_FUTURE)
    }

    fun showDatePicker(show: Boolean) = updateEditor { it.copy(showDatePicker = show) }

    fun onDescriptionChange(text: String) = updateEditor {
        it.copy(description = text, errors = it.errors - ExpenseValidationError.DESCRIPTION_TOO_LONG)
    }

    fun onNotesChange(text: String) = updateEditor { it.copy(notes = text, errors = it.errors - ExpenseValidationError.NOTES_TOO_LONG) }

    /** Copies the picked image into app storage, then attaches the copy. */
    fun onReceiptPicked(sourceUri: String) {
        if (_overlay.value.editor == null) return
        updateEditor { it.copy(isImportingReceipt = true) }
        viewModelScope.launch {
            val stored = expenses.importReceipt(sourceUri)
            _overlay.update { state ->
                val editor = state.editor ?: return@update state
                state.copy(
                    editor = editor.copy(
                        isImportingReceipt = false,
                        receiptUri = stored ?: editor.receiptUri,
                    ),
                    message = if (stored == null) ExpenseMessage(ExpenseMessage.Kind.RECEIPT_FAILED) else state.message,
                )
            }
        }
    }

    fun removeReceipt() = updateEditor { it.copy(receiptUri = null) }

    /**
     * Balance the selected account would have after saving, or null when the form has no valid
     * amount or account. Used to warn before an account goes below zero.
     */
    fun balanceAfterSave(state: ExpenseEditorState, accounts: List<AccountWithBalance>): Long? {
        val account = accounts.firstOrNull { it.account.id == state.accountId } ?: return null
        val amount = Money.parse(state.amountText, account.account.currencyCode)?.takeIf { it > 0 } ?: return null
        val previous = if (state.originalAccountId == account.account.id) state.originalAmount else 0L
        return runCatching { TransactionCalculator.balanceAfterExpense(account.currentBalance, amount, previous) }.getOrNull()
    }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving || editor.isImportingReceipt) return
        updateEditor { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = expenses.saveExpense(
                ExpenseDraft(
                    id = editor.expenseId,
                    amountText = editor.amountText,
                    accountId = editor.accountId,
                    categoryId = editor.categoryId,
                    date = editor.date,
                    necessity = editor.necessity,
                    description = editor.description,
                    notes = editor.notes,
                    receiptUri = editor.receiptUri,
                ),
            )
            when (result) {
                is SaveExpenseResult.Saved -> _overlay.update {
                    it.copy(
                        editor = null,
                        message = ExpenseMessage(if (editor.isNew) ExpenseMessage.Kind.ADDED else ExpenseMessage.Kind.UPDATED),
                    )
                }
                is SaveExpenseResult.Invalid -> updateEditor { it.copy(isSaving = false, errors = result.errors) }
                SaveExpenseResult.NotFound -> _overlay.update {
                    it.copy(editor = null, message = ExpenseMessage(ExpenseMessage.Kind.NOT_FOUND))
                }
            }
        }
    }

    // Delete

    /** Asks to confirm deleting the expense open in the form. */
    fun requestDelete() {
        val id = _overlay.value.editor?.expenseId ?: return
        _overlay.update { it.copy(pendingDeleteId = id) }
    }

    /** Asks to confirm deleting [id] without opening the form, e.g. from a details view. */
    fun requestDeleteById(id: Long) = _overlay.update { it.copy(pendingDeleteId = id) }

    fun dismissDelete() = _overlay.update { it.copy(pendingDeleteId = null) }

    fun confirmDelete() {
        val id = _overlay.value.pendingDeleteId ?: return
        _overlay.update { it.copy(pendingDeleteId = null) }
        viewModelScope.launch {
            val deleted = expenses.deleteExpense(id)
            _overlay.update {
                it.copy(
                    editor = if (it.editor?.expenseId == id) null else it.editor,
                    message = if (deleted != null) {
                        ExpenseMessage(ExpenseMessage.Kind.DELETED, deleted = deleted)
                    } else {
                        ExpenseMessage(ExpenseMessage.Kind.NOT_FOUND)
                    },
                )
            }
        }
    }

    /** Undo for the delete snackbar. */
    fun undoDelete(item: Expense) {
        viewModelScope.launch {
            if (!expenses.restoreExpense(item)) {
                _overlay.update { it.copy(message = ExpenseMessage(ExpenseMessage.Kind.RESTORE_FAILED)) }
            }
        }
    }

    // Categories

    fun openCategoryManager() = _overlay.update { it.copy(showCategoryManager = true) }

    fun closeCategoryManager() = _overlay.update { it.copy(showCategoryManager = false) }

    fun startAddCategory(selectInEditor: Boolean) =
        _overlay.update { it.copy(categoryDialog = ExpenseCategoryDialogState(selectInEditor = selectInEditor)) }

    fun startRenameCategory(category: ExpenseCategory) =
        _overlay.update { it.copy(categoryDialog = ExpenseCategoryDialogState(categoryId = category.id, name = category.name)) }

    fun onCategoryNameChange(name: String) =
        _overlay.update { state -> state.copy(categoryDialog = state.categoryDialog?.copy(name = name, error = null)) }

    fun closeCategoryDialog() = _overlay.update { it.copy(categoryDialog = null) }

    fun saveCategory() {
        val dialog = _overlay.value.categoryDialog ?: return
        viewModelScope.launch {
            when (val result = expenses.saveCategory(dialog.name, dialog.categoryId)) {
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

    fun removeCategory(category: ExpenseCategory) {
        viewModelScope.launch {
            val kind = when (expenses.removeCategory(category.id)) {
                RemoveCategoryResult.Deleted -> ExpenseMessage.Kind.CATEGORY_DELETED
                RemoveCategoryResult.Archived -> ExpenseMessage.Kind.CATEGORY_ARCHIVED
                RemoveCategoryResult.BuiltIn, RemoveCategoryResult.NotFound -> null
            }
            if (kind != null) {
                _overlay.update { state ->
                    val editor = state.editor
                    state.copy(
                        message = ExpenseMessage(kind, name = category.name),
                        // A category removed while selected in a new expense must be picked again.
                        editor = if (editor != null && editor.categoryId == category.id && editor.originalCategoryId != category.id) {
                            editor.copy(categoryId = null)
                        } else {
                            editor
                        },
                    )
                }
            }
        }
    }

    private fun updateEditor(transform: (ExpenseEditorState) -> ExpenseEditorState) =
        _overlay.update { state -> state.editor?.let { state.copy(editor = transform(it)) } ?: state }

    companion object {
        fun factory(expenses: ExpenseUseCases, accounts: AccountUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { ExpenseViewModel(expenses, accounts) }
        }
    }
}
