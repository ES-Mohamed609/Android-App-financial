package com.esmohamed609.personalfinance.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsUseCases
import com.esmohamed609.personalfinance.core.domain.analytics.ReportRequest
import com.esmohamed609.personalfinance.core.model.analytics.FinancialReport
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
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
import java.time.LocalDate

/** What the user picked: the period shown and, optionally, a currency. */
data class ReportSelection(
    val period: ReportPeriod,
    val currencyCode: String? = null,
)

sealed interface ReportsUiState {
    data object Loading : ReportsUiState
    data object Error : ReportsUiState

    /**
     * @property canGoForward false when the next period would start after today.
     */
    data class Success(
        val report: FinancialReport,
        val today: LocalDate,
        val canGoForward: Boolean,
    ) : ReportsUiState {
        /** No accounts and no records in any currency yet. */
        val hasNoData: Boolean get() = report.availableCurrencies.isEmpty()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(private val analytics: AnalyticsUseCases) : ViewModel() {

    private val clock = analytics.clock
    private val reloads = MutableStateFlow(0)

    private val _selection = MutableStateFlow(ReportSelection(clock.currentPeriod(ReportPeriodType.MONTH)))
    val selection: StateFlow<ReportSelection> = _selection.asStateFlow()

    private val _showCustomRange = MutableStateFlow(false)
    val showCustomRange: StateFlow<Boolean> = _showCustomRange.asStateFlow()

    val uiState: StateFlow<ReportsUiState> = reloads
        .flatMapLatest {
            analytics.observeReport(_selection.map { ReportRequest(it.period, it.currencyCode) })
                .map { report ->
                    val today = clock.today()
                    ReportsUiState.Success(
                        report = report,
                        today = today,
                        canGoForward = !report.period.next().start.isAfter(today),
                    ) as ReportsUiState
                }
                .onStart { emit(ReportsUiState.Loading) }
                .catch { emit(ReportsUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState.Loading)

    fun retry() = reloads.update { it + 1 }

    /** Switches to the current week, month, quarter or year, or opens the custom range picker. */
    fun selectPeriodType(type: ReportPeriodType) {
        if (type == ReportPeriodType.CUSTOM) {
            _showCustomRange.value = true
            return
        }
        // Keep the user's place in history: switching from March 2025 to Year shows 2025.
        val anchor = _selection.value.period.end.coerceAtMost(clock.today())
        _selection.update { it.copy(period = ReportPeriod.containing(type, anchor, clock.firstDayOfWeek())) }
    }

    fun setCustomRange(start: LocalDate, end: LocalDate) {
        _showCustomRange.value = false
        _selection.update { it.copy(period = ReportPeriod.custom(start, end, clock.firstDayOfWeek())) }
    }

    fun dismissCustomRange() {
        _showCustomRange.value = false
    }

    fun previousPeriod() = _selection.update { it.copy(period = it.period.previous()) }

    fun nextPeriod() {
        val next = _selection.value.period.next()
        if (!next.start.isAfter(clock.today())) _selection.update { it.copy(period = next) }
    }

    fun selectCurrency(code: String) = _selection.update { it.copy(currencyCode = code) }

    companion object {
        fun factory(analytics: AnalyticsUseCases): ViewModelProvider.Factory = viewModelFactory {
            initializer { ReportsViewModel(analytics) }
        }
    }
}
