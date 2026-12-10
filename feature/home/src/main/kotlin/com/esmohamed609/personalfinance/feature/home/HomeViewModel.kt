package com.esmohamed609.personalfinance.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardUseCases
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** What the dashboard shows. */
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object Error : HomeUiState
    data class Success(val summary: DashboardSummary, val today: LocalDate) : HomeUiState
}

/**
 * @param hideBalances / [setHideBalances] the persisted "hide amounts" preference.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val dashboard: DashboardUseCases,
    hideBalances: Flow<Boolean>,
    private val setHideBalances: suspend (Boolean) -> Unit,
) : ViewModel() {

    private val _period = MutableStateFlow<DashboardPeriod>(DashboardPeriod.Month(YearMonth.from(dashboard.today())))
    val period: StateFlow<DashboardPeriod> = _period.asStateFlow()

    private val reloads = MutableStateFlow(0)

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** Bumped on every refresh so counters and charts replay their animation. */
    val animationKey: StateFlow<Int> = reloads

    private val _showRangePicker = MutableStateFlow(false)
    val showRangePicker: StateFlow<Boolean> = _showRangePicker.asStateFlow()

    val uiState: StateFlow<HomeUiState> = reloads
        .flatMapLatest { reload ->
            dashboard.observeDashboard(_period)
                .map { HomeUiState.Success(it, dashboard.today()) as HomeUiState }
                .onStart { if (reload == 0) emit(HomeUiState.Loading) }
                .onEach { _isRefreshing.value = false }
                .catch {
                    _isRefreshing.value = false
                    emit(HomeUiState.Error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    val hideBalances: StateFlow<Boolean> = hideBalances
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun toggleHideBalances() {
        val next = !hideBalances.value
        viewModelScope.launch { setHideBalances(next) }
    }

    /** Pull-to-refresh: re-reads the database, moves "this month" forward after midnight, replays animations. */
    fun refresh() {
        _isRefreshing.value = true
        val current = _period.value
        if (current is DashboardPeriod.Month && current.month == YearMonth.from(previousToday)) {
            _period.value = DashboardPeriod.Month(YearMonth.from(dashboard.today()))
        }
        previousToday = dashboard.today()
        reloads.update { it + 1 }
    }

    private var previousToday: LocalDate = dashboard.today()

    fun retry() = reloads.update { it + 1 }

    fun selectMonthly() {
        if (_period.value !is DashboardPeriod.Month) {
            _period.value = DashboardPeriod.Month(YearMonth.from(dashboard.today()))
        }
    }

    fun previousMonth() = shiftMonth(-1)

    fun nextMonth() = shiftMonth(1)

    /** True when [nextMonth] would move into the future. */
    fun isLatestMonth(period: DashboardPeriod): Boolean =
        period is DashboardPeriod.Month && !period.month.isBefore(YearMonth.from(dashboard.today()))

    private fun shiftMonth(by: Long) {
        val current = _period.value as? DashboardPeriod.Month ?: return
        val target = current.month.plusMonths(by)
        if (target.isAfter(YearMonth.from(dashboard.today()))) return
        _period.value = DashboardPeriod.Month(target)
    }

    fun showRangePicker(show: Boolean) = _showRangePicker.update { show }

    fun selectCustom(start: LocalDate, end: LocalDate) {
        val (from, to) = if (start.isAfter(end)) end to start else start to end
        _period.value = DashboardPeriod.Custom(from, to)
        _showRangePicker.value = false
    }

    companion object {
        fun factory(
            dashboard: DashboardUseCases,
            hideBalances: Flow<Boolean>,
            setHideBalances: suspend (Boolean) -> Unit,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(dashboard, hideBalances, setHideBalances) }
        }
    }
}
