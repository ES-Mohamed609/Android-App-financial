package com.esmohamed609.personalfinance.feature.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.DeleteRecurringRuleResult
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRuleDraft
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringUseCases
import com.esmohamed609.personalfinance.core.domain.recurring.RetryOccurrenceResult
import com.esmohamed609.personalfinance.core.domain.recurring.SaveRecurringRuleResult
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class RecurringViewModel(
    private val recurring: RecurringUseCases,
    accounts: AccountUseCases,
    incomeCategories: Flow<List<CategoryOption>>,
    expenseCategories: Flow<List<CategoryOption>>,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    val uiState: StateFlow<RecurringUiState> = reloads
        .flatMapLatest {
            combine(recurring.observeRules(), accounts.observeOverview()) { rules, overview ->
                RecurringUiState.Success(
                    rules = rules,
                    hasActiveAccounts = overview.activeAccounts.isNotEmpty(),
                    today = recurring.clock.today(),
                ) as RecurringUiState
            }
                .onStart { emit(RecurringUiState.Loading) }
                .catch { emit(RecurringUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecurringUiState.Loading)

    val accountList: StateFlow<List<AccountWithBalance>> = accounts.observeOverview()
        .map { it.activeAccounts + it.archivedAccounts }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val incomeCategories: StateFlow<List<CategoryOption>> = incomeCategories
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val expenseCategories: StateFlow<List<CategoryOption>> = expenseCategories
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _overlay = MutableStateFlow(RecurringOverlayState())
    val overlay: StateFlow<RecurringOverlayState> = _overlay.asStateFlow()

    /** History of the rule open in the details sheet. */
    val detailsOccurrences: StateFlow<List<RecurringOccurrence>> = _overlay
        .map { it.detailsRuleId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else recurring.observeOccurrences(id) }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val today: LocalDate get() = recurring.clock.today()

    fun retry() = reloads.update { it + 1 }

    fun messageShown() = _overlay.update { it.copy(message = null) }

    // Details

    fun openDetails(ruleId: Long) = _overlay.update { it.copy(detailsRuleId = ruleId) }

    fun closeDetails() = _overlay.update { it.copy(detailsRuleId = null) }

    fun setPaused(ruleId: Long, paused: Boolean) = launchSafely {
        if (recurring.setPaused(ruleId, paused)) {
            show(if (paused) RecurringMessage.PAUSED else RecurringMessage.RESUMED)
        }
    }

    fun requestEnd(ruleId: Long) = _overlay.update { it.copy(confirmEndId = ruleId) }

    fun dismissEnd() = _overlay.update { it.copy(confirmEndId = null) }

    fun confirmEnd() {
        val id = _overlay.value.confirmEndId ?: return
        _overlay.update { it.copy(confirmEndId = null) }
        launchSafely { if (recurring.endRule(id)) show(RecurringMessage.ENDED) }
    }

    fun requestDelete(ruleId: Long) = _overlay.update { it.copy(confirmDeleteId = ruleId) }

    fun dismissDelete() = _overlay.update { it.copy(confirmDeleteId = null) }

    fun confirmDelete() {
        val id = _overlay.value.confirmDeleteId ?: return
        _overlay.update { it.copy(confirmDeleteId = null) }
        launchSafely {
            when (recurring.deleteRule(id)) {
                DeleteRecurringRuleResult.Deleted -> {
                    _overlay.update { it.copy(detailsRuleId = null) }
                    show(RecurringMessage.DELETED)
                }
                DeleteRecurringRuleResult.HasHistory -> show(RecurringMessage.HAS_HISTORY)
                DeleteRecurringRuleResult.NotFound -> _overlay.update { it.copy(detailsRuleId = null) }
            }
        }
    }

    fun retryOccurrence(occurrenceId: Long) = launchSafely {
        show(
            when (recurring.retryOccurrence(occurrenceId)) {
                is RetryOccurrenceResult.Posted, RetryOccurrenceResult.AlreadyPosted -> RecurringMessage.RETRY_POSTED
                is RetryOccurrenceResult.StillInsufficient -> RecurringMessage.RETRY_INSUFFICIENT
                is RetryOccurrenceResult.Unavailable -> RecurringMessage.RETRY_UNAVAILABLE
                RetryOccurrenceResult.NotFound -> RecurringMessage.ERROR
            },
        )
    }

    // Editor

    fun startNew() {
        val today = recurring.clock.today()
        val firstAccount = accountList.value.firstOrNull { it.account.isActive }?.account?.id
        val editor = RecurringEditorState(startDate = today, accountId = firstAccount)
        _overlay.update { it.copy(editor = editor.withKindDefaults(RecurringKind.SALARY, nameWasDefault = true)) }
    }

    fun startEdit(rule: RecurringRule) {
        val frequency = when {
            rule.schedule.interval != 1 -> FrequencyChoice.CUSTOM
            rule.schedule.unit == FrequencyUnit.DAY -> FrequencyChoice.DAILY
            rule.schedule.unit == FrequencyUnit.WEEK -> FrequencyChoice.WEEKLY
            rule.schedule.unit == FrequencyUnit.MONTH -> FrequencyChoice.MONTHLY
            else -> FrequencyChoice.YEARLY
        }
        _overlay.update {
            it.copy(
                detailsRuleId = null,
                editor = RecurringEditorState(
                    id = rule.id,
                    name = rule.name,
                    kind = rule.kind,
                    amountText = Money.toInput(rule.amount, rule.currencyCode),
                    accountId = rule.accountId,
                    originalAccountId = rule.accountId,
                    categoryId = rule.categoryId,
                    frequency = frequency,
                    customUnit = rule.schedule.unit,
                    intervalText = rule.schedule.interval.toString(),
                    startDate = rule.startDate,
                    endDate = rule.endDate,
                    notes = rule.notes,
                ),
            )
        }
    }

    fun closeEditor() = _overlay.update { it.copy(editor = null) }

    private fun updateEditor(block: (RecurringEditorState) -> RecurringEditorState) =
        _overlay.update { state -> state.copy(editor = state.editor?.let(block)) }

    fun onKindChange(kind: RecurringKind) = updateEditor { editor ->
        val nameWasDefault = editor.name.isBlank() || editor.name == defaultNames[editor.kind]
        editor.withKindDefaults(kind, nameWasDefault)
    }

    fun onNameChange(name: String) = updateEditor { it.copy(name = name, errors = it.errors - NameErrors) }

    fun onAmountChange(text: String) = updateEditor { it.copy(amountText = text, errors = it.errors - AmountErrors) }

    fun onAccountChange(id: Long) = updateEditor { it.copy(accountId = id, errors = it.errors - AccountErrors) }

    fun onCategoryChange(id: Long) = updateEditor { it.copy(categoryId = id, errors = it.errors - CategoryErrors) }

    fun onFrequencyChange(choice: FrequencyChoice) = updateEditor { it.copy(frequency = choice, errors = it.errors - IntervalErrors) }

    fun onCustomUnitChange(unit: FrequencyUnit) = updateEditor { it.copy(customUnit = unit) }

    fun onIntervalChange(text: String) = updateEditor {
        it.copy(intervalText = text.filter(Char::isDigit).take(3), errors = it.errors - IntervalErrors)
    }

    fun onShowDatePicker(target: DatePickerTarget?) = updateEditor { it.copy(datePicker = target) }

    fun onStartDateChange(date: LocalDate) = updateEditor { it.copy(startDate = date, datePicker = null, errors = it.errors - DateErrors) }

    fun onEndDateChange(date: LocalDate?) = updateEditor { it.copy(endDate = date, datePicker = null, errors = it.errors - DateErrors) }

    fun onNotesChange(notes: String) = updateEditor { it.copy(notes = notes) }

    fun save() {
        val editor = _overlay.value.editor ?: return
        if (editor.isSaving) return
        updateEditor { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = runCatching {
                recurring.saveRule(
                    RecurringRuleDraft(
                        id = editor.id,
                        name = editor.name,
                        kind = editor.kind,
                        type = editor.type,
                        amountText = editor.amountText,
                        accountId = editor.accountId,
                        categoryId = editor.categoryId,
                        unit = editor.unit,
                        interval = editor.interval,
                        startDate = editor.startDate,
                        endDate = editor.endDate,
                        notes = editor.notes,
                    ),
                )
            }.getOrNull()
            when (result) {
                is SaveRecurringRuleResult.Saved -> _overlay.update { it.copy(editor = null, message = RecurringMessage.SAVED) }
                is SaveRecurringRuleResult.Invalid -> updateEditor { it.copy(isSaving = false, errors = result.errors) }
                SaveRecurringRuleResult.NotFound, null -> _overlay.update {
                    it.copy(editor = it.editor?.copy(isSaving = false), message = RecurringMessage.ERROR)
                }
            }
        }
    }

    private fun RecurringEditorState.withKindDefaults(kind: RecurringKind, nameWasDefault: Boolean): RecurringEditorState {
        val categories = if (kind.defaultType == RecurringType.INCOME) incomeCategories.value else expenseCategories.value
        val sameType = kind.defaultType == type && categoryId != null && categories.any { it.id == categoryId }
        val suggested = categories.firstOrNull { it.defaultKey == suggestedCategoryKey[kind] && !it.isArchived }
        val category = if (id != null && sameType) {
            categoryId
        } else {
            suggested?.id ?: if (sameType) categoryId else categories.firstOrNull { !it.isArchived }?.id
        }
        return copy(
            kind = kind,
            name = if (nameWasDefault) defaultNames[kind].orEmpty() else name,
            categoryId = category,
            errors = errors - CategoryErrors - NameErrors,
        )
    }

    private fun show(message: RecurringMessage) = _overlay.update { it.copy(message = message) }

    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { show(RecurringMessage.ERROR) }
        }
    }

    companion object {
        /** Filled in for new rules and replaced while the user hasn't typed their own name. */
        private val defaultNames = mapOf(
            RecurringKind.SALARY to "Salary",
            RecurringKind.SUBSCRIPTION to "",
            RecurringKind.BILL to "",
            RecurringKind.OTHER_INCOME to "",
            RecurringKind.OTHER_EXPENSE to "",
        )

        /** Built-in category keys (see the income and expense seeds) suggested for each kind. */
        private val suggestedCategoryKey = mapOf(
            RecurringKind.SALARY to "SALARY",
            RecurringKind.SUBSCRIPTION to "SUBSCRIPTIONS",
            RecurringKind.BILL to "BILLS",
            RecurringKind.OTHER_INCOME to "OTHER_INCOME",
            RecurringKind.OTHER_EXPENSE to "OTHER",
        )

        fun factory(
            recurring: RecurringUseCases,
            accounts: AccountUseCases,
            incomeCategories: Flow<List<CategoryOption>>,
            expenseCategories: Flow<List<CategoryOption>>,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { RecurringViewModel(recurring, accounts, incomeCategories, expenseCategories) }
        }
    }
}
