package com.esmohamed609.personalfinance.feature.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityCategories
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityListResult
import com.esmohamed609.personalfinance.core.domain.transaction.ObserveActivityUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.transaction.CategoryKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter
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
import java.time.LocalDate

/** What the Activity list shows. */
sealed interface ActivityUiState {
    data object Loading : ActivityUiState
    data object Error : ActivityUiState
    data class Success(
        val result: ActivityListResult,
        /** False when the user has no active account to record transactions in yet. */
        val hasActiveAccounts: Boolean,
    ) : ActivityUiState
}

/** Which filter sheet is open. */
enum class ActivityFilterSheet { TYPE, DATE, CATEGORY, ACCOUNT }

/** Sheets and dialogs layered over the list. */
data class ActivityOverlayState(
    val filterSheet: ActivityFilterSheet? = null,
    val showCustomRangePicker: Boolean = false,
    /** The transaction whose details are open. */
    val detailsKey: TransactionKey? = null,
    val showReceiptFullScreen: Boolean = false,
)

/** The combined income and expense list: search, filters, summary and details. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModel(
    private val observeActivity: ObserveActivityUseCase,
    private val accounts: AccountUseCases,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)
    private val _filter = MutableStateFlow(TransactionFilter())
    val filter: StateFlow<TransactionFilter> = _filter.asStateFlow()

    val uiState: StateFlow<ActivityUiState> = reloads
        .flatMapLatest {
            combine(observeActivity(_filter), accounts.observeOverview()) { result, overview ->
                ActivityUiState.Success(result, hasActiveAccounts = overview.activeAccounts.isNotEmpty()) as ActivityUiState
            }
                .onStart { emit(ActivityUiState.Loading) }
                .catch { emit(ActivityUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityUiState.Loading)

    /** Income and expense categories, archived included, for the category filter. */
    val categories: StateFlow<ActivityCategories> = observeActivity.categories()
        .catch { emit(ActivityCategories()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityCategories())

    /** Every account with its balance: active first, then archived. */
    val accountList: StateFlow<List<AccountWithBalance>> = accounts.observeOverview()
        .map { it.activeAccounts + it.archivedAccounts }
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _overlay = MutableStateFlow(ActivityOverlayState())
    val overlay: StateFlow<ActivityOverlayState> = _overlay.asStateFlow()

    fun retry() = reloads.update { it + 1 }

    // Search and filters

    fun onQueryChange(query: String) = _filter.update { it.copy(query = query) }

    fun openFilter(sheet: ActivityFilterSheet) = _overlay.update { it.copy(filterSheet = sheet) }

    fun closeFilter() = _overlay.update { it.copy(filterSheet = null) }

    fun selectType(type: TransactionTypeFilter) {
        _filter.update { current ->
            // Category filters of the kind no longer shown would hide everything, so drop them.
            val keep = current.categoryKeys.filterTo(mutableSetOf()) { key ->
                when (type) {
                    TransactionTypeFilter.ALL -> true
                    TransactionTypeFilter.INCOME -> key.kind == TransactionKind.INCOME
                    else -> key.kind == TransactionKind.EXPENSE
                }
            }
            current.copy(type = type, categoryKeys = keep)
        }
        closeFilter()
    }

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

    fun toggleCategoryFilter(key: CategoryKey) = _filter.update {
        it.copy(categoryKeys = if (key in it.categoryKeys) it.categoryKeys - key else it.categoryKeys + key)
    }

    fun toggleAccountFilter(id: Long) = _filter.update {
        it.copy(accountIds = if (id in it.accountIds) it.accountIds - id else it.accountIds + id)
    }

    fun clearCategoryFilter() = _filter.update { it.copy(categoryKeys = emptySet()) }

    fun clearAccountFilter() = _filter.update { it.copy(accountIds = emptySet()) }

    fun clearFilters() = _filter.update { TransactionFilter() }

    // Details

    fun openDetails(key: TransactionKey) = _overlay.update { it.copy(detailsKey = key, showReceiptFullScreen = false) }

    fun closeDetails() = _overlay.update { it.copy(detailsKey = null, showReceiptFullScreen = false) }

    fun showReceipt(show: Boolean) = _overlay.update { it.copy(showReceiptFullScreen = show) }

    /** Account to prefill in a new expense or income: the one the list is filtered to, if any. */
    fun prefillAccountId(): Long? = _filter.value.accountIds.singleOrNull()

    /** Expense category to prefill: the one the list is filtered to, if it is the only one. */
    fun prefillExpenseCategoryId(): Long? =
        _filter.value.categoryKeys.singleOrNull()?.takeIf { it.kind == TransactionKind.EXPENSE }?.id

    companion object {
        fun factory(observeActivity: ObserveActivityUseCase, accounts: AccountUseCases): ViewModelProvider.Factory =
            viewModelFactory { initializer { ActivityViewModel(observeActivity, accounts) } }
    }
}
