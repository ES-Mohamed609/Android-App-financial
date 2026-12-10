package com.esmohamed609.personalfinance.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.savings.DeleteGoalResult
import com.esmohamed609.personalfinance.core.domain.savings.GoalDraft
import com.esmohamed609.personalfinance.core.domain.savings.SaveGoalResult
import com.esmohamed609.personalfinance.core.domain.savings.SavingsGoalDetails
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementDraft
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementResult
import com.esmohamed609.personalfinance.core.domain.savings.SavingsUseCases
import com.esmohamed609.personalfinance.core.domain.savings.SavingsValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModel(
    private val savings: SavingsUseCases,
    accounts: AccountUseCases,
    private val newIdempotencyKey: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<GoalsUiState> = reloads
        .flatMapLatest {
            savings.observeOverview()
                .map<_, GoalsUiState> { GoalsUiState.Success(it) }
                .onStart { emit(GoalsUiState.Loading) }
                .catch { emit(GoalsUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsUiState.Loading)

    /** User accounts with balances, for the deposit and withdrawal pickers. */
    val accounts: StateFlow<List<AccountWithBalance>> = accounts.observeOverview()
        .map { it.activeAccounts }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _overlay = MutableStateFlow(GoalsOverlayState())
    val overlay: StateFlow<GoalsOverlayState> = _overlay.asStateFlow()

    /** The open goal with its history, or null when no details sheet is open. */
    val details: StateFlow<SavingsGoalDetails?> = _overlay
        .map { it.selectedGoalId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else savings.observeGoalDetails(id) }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val today: LocalDate get() = savings.clock.today()

    fun retry() = reloads.update { it + 1 }

    fun toggleArchived() = _overlay.update { it.copy(showArchived = !it.showArchived) }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    fun celebrationShown() = _overlay.update { it.copy(celebration = null) }

    // Details

    fun openDetails(goalId: Long) = _overlay.update { it.copy(selectedGoalId = goalId) }

    fun closeDetails() = _overlay.update { it.copy(selectedGoalId = null) }

    // Editor

    fun startCreate() = _overlay.update {
        it.copy(selectedGoalId = null, editor = GoalEditorState(startDate = today))
    }

    fun startEdit(goal: SavingsGoal, hasHistory: Boolean) = _overlay.update {
        it.copy(
            editor = GoalEditorState(
                goalId = goal.id,
                name = goal.name,
                targetText = Money.toInput(goal.targetAmount, goal.currencyCode),
                currencyCode = goal.currencyCode,
                startDate = goal.startDate,
                targetDate = goal.targetDate,
                icon = goal.icon,
                color = goal.color,
                currencyLocked = hasHistory,
            ),
        )
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    fun onNameChange(value: String) = updateEditor { it.copy(name = value, errors = it.errors - nameErrors) }

    fun onTargetChange(value: String) = updateEditor { it.copy(targetText = value, errors = it.errors - amountErrors) }

    fun onCurrencyChange(code: String) = updateEditor { if (it.currencyLocked) it else it.copy(currencyCode = code) }

    fun onIconChange(icon: GoalIcon) = updateEditor { it.copy(icon = icon) }

    fun onColorChange(color: AccountColor) = updateEditor { it.copy(color = color) }

    fun showDatePicker(field: GoalEditorState.DateField?) = updateEditor { it.copy(datePicker = field) }

    fun onStartDateChange(date: LocalDate) = updateEditor { it.copy(startDate = date, datePicker = null, errors = it.errors - dateErrors) }

    fun onTargetDateChange(date: LocalDate?) = updateEditor { it.copy(targetDate = date, datePicker = null, errors = it.errors - dateErrors) }

    fun saveGoal() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving) return
        updateEditor { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = savings.saveGoal(
                GoalDraft(
                    id = editor.goalId,
                    name = editor.name,
                    targetAmountText = editor.targetText,
                    currencyCode = editor.currencyCode,
                    startDate = editor.startDate,
                    targetDate = editor.targetDate,
                    icon = editor.icon,
                    color = editor.color,
                ),
            )
            when (result) {
                is SaveGoalResult.Saved -> _overlay.update {
                    it.copy(
                        editor = null,
                        selectedGoalId = if (editor.isNew) result.id else it.selectedGoalId,
                        celebration = if (result.justCompleted) editor.name.trim() else it.celebration,
                        message = GoalsMessage(
                            if (editor.isNew) GoalsMessage.Kind.CREATED else GoalsMessage.Kind.UPDATED,
                            editor.name.trim(),
                        ),
                    )
                }
                is SaveGoalResult.Invalid -> updateEditor { it.copy(isSaving = false, errors = result.errors) }
                SaveGoalResult.NotFound -> _overlay.update { it.copy(editor = null) }
            }
        }
    }

    // Deposit and withdraw

    fun startMovement(goal: SavingsGoal, saved: Long, type: SavingsMovementType) {
        val eligible = accounts.value.eligibleFor(goal.currencyCode)
        _overlay.update {
            it.copy(
                movement = MovementFormState(
                    goalId = goal.id,
                    goalName = goal.name,
                    currencyCode = goal.currencyCode,
                    type = type,
                    saved = saved,
                    // Preselect when there is only one choice.
                    accountId = eligible.singleOrNull()?.account?.id,
                    date = today,
                    idempotencyKey = newIdempotencyKey(),
                ),
            )
        }
    }

    fun closeMovement() = _overlay.update { it.copy(movement = null) }

    fun onMovementAccountChange(id: Long) = updateMovement { it.copy(accountId = id, errors = emptySet(), available = null) }

    fun onMovementAmountChange(value: String) = updateMovement { it.copy(amountText = value, errors = emptySet(), available = null) }

    fun onMovementNoteChange(value: String) = updateMovement { it.copy(note = value) }

    fun showMovementDatePicker(show: Boolean) = updateMovement { it.copy(showDatePicker = show) }

    fun onMovementDateChange(date: LocalDate) = updateMovement { it.copy(date = date, showDatePicker = false, errors = emptySet()) }

    /** Fills in everything that is saved, for "withdraw all". */
    fun withdrawAll() = updateMovement { Money.toInput(it.saved, it.currencyCode).let { all -> it.copy(amountText = all, errors = emptySet()) } }

    fun submitMovement() {
        val form = _overlay.value.movement ?: return
        if (form.isSaving) return
        updateMovement { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = savings.moveMoney(
                SavingsMovementDraft(
                    goalId = form.goalId,
                    type = form.type,
                    accountId = form.accountId,
                    amountText = form.amountText,
                    date = form.date,
                    note = form.note,
                    idempotencyKey = form.idempotencyKey,
                ),
            )
            when (result) {
                is SavingsMovementResult.Done -> _overlay.update {
                    it.copy(
                        movement = null,
                        celebration = if (result.justCompleted) form.goalName else it.celebration,
                        message = GoalsMessage(
                            if (form.type == SavingsMovementType.DEPOSIT) GoalsMessage.Kind.DEPOSITED else GoalsMessage.Kind.WITHDRAWN,
                            form.goalName,
                        ),
                    )
                }
                is SavingsMovementResult.Invalid ->
                    updateMovement { it.copy(isSaving = false, errors = result.errors, available = result.available) }
                SavingsMovementResult.GoalNotFound -> _overlay.update { it.copy(movement = null, selectedGoalId = null) }
                // Keep the form and its key: retrying can't move the money twice.
                is SavingsMovementResult.Failed -> _overlay.update {
                    it.copy(
                        movement = it.movement?.copy(isSaving = false),
                        message = GoalsMessage(GoalsMessage.Kind.FAILED, form.goalName),
                    )
                }
            }
        }
    }

    // Archive, restore, delete

    fun archive(goal: SavingsGoal) {
        viewModelScope.launch {
            if (savings.archiveGoal(goal.id)) {
                _overlay.update {
                    it.copy(
                        selectedGoalId = null,
                        deleteBlocked = null,
                        message = GoalsMessage(GoalsMessage.Kind.ARCHIVED, goal.name, goal.id),
                    )
                }
            }
        }
    }

    fun restore(goal: SavingsGoal) {
        viewModelScope.launch {
            if (savings.restoreGoal(goal.id)) {
                _overlay.update { it.copy(message = GoalsMessage(GoalsMessage.Kind.RESTORED, goal.name)) }
            }
        }
    }

    /** Undo for the archive snackbar. */
    fun undoArchive(goalId: Long) {
        viewModelScope.launch { savings.restoreGoal(goalId) }
    }

    fun requestDelete(goal: SavingsGoal, hasHistory: Boolean) = _overlay.update {
        if (hasHistory) it.copy(deleteBlocked = goal) else it.copy(pendingDelete = goal)
    }

    fun dismissDelete() = _overlay.update { it.copy(pendingDelete = null, deleteBlocked = null) }

    fun confirmDelete() {
        val goal = _overlay.value.pendingDelete ?: return
        _overlay.update { it.copy(pendingDelete = null) }
        viewModelScope.launch {
            when (savings.deleteGoal(goal.id)) {
                DeleteGoalResult.Deleted -> _overlay.update {
                    it.copy(selectedGoalId = null, message = GoalsMessage(GoalsMessage.Kind.DELETED, goal.name))
                }
                DeleteGoalResult.HasHistory -> _overlay.update { it.copy(deleteBlocked = goal) }
                DeleteGoalResult.NotFound -> _overlay.update { it.copy(selectedGoalId = null) }
            }
        }
    }

    private fun updateEditor(transform: (GoalEditorState) -> GoalEditorState) =
        _overlay.update { state -> state.editor?.let { state.copy(editor = transform(it)) } ?: state }

    private fun updateMovement(transform: (MovementFormState) -> MovementFormState) =
        _overlay.update { state -> state.movement?.let { state.copy(movement = transform(it)) } ?: state }

    companion object {
        fun factory(savings: SavingsUseCases, accounts: AccountUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { GoalsViewModel(savings, accounts) }
        }
    }
}

private val nameErrors = setOf(
    SavingsValidationError.NAME_BLANK,
    SavingsValidationError.NAME_TOO_LONG,
    SavingsValidationError.NAME_DUPLICATE,
)
private val amountErrors = setOf(
    SavingsValidationError.AMOUNT_BLANK,
    SavingsValidationError.AMOUNT_INVALID,
    SavingsValidationError.AMOUNT_NOT_POSITIVE,
    SavingsValidationError.AMOUNT_TOO_LARGE,
    SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS,
)
private val dateErrors = setOf(
    SavingsValidationError.START_DATE_IN_FUTURE,
    SavingsValidationError.TARGET_DATE_BEFORE_START,
)
