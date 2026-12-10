package com.esmohamed609.personalfinance.feature.reports

import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsClock
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsSource
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsUseCases
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModelTest {

    private val records = MutableStateFlow(ReportsTestData.snapshot)
    private val clock = AnalyticsClock({ Instant.parse("2026-12-10T08:00:00Z") }, { ZoneOffset.UTC }, { Locale.UK })
    private lateinit var viewModel: ReportsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = ReportsViewModel(AnalyticsUseCases.create(listOf(AnalyticsSource { records }), clock))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collect() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun success() = viewModel.uiState.value as ReportsUiState.Success

    @Test
    fun startsOnTheCurrentMonth() = runTest {
        collect()
        val report = success().report
        assertEquals(LocalDate.of(2026, 12, 1), report.period.start)
        assertEquals(2_800_000, report.metrics.totalIncome)
        assertFalse(success().canGoForward)
    }

    @Test
    fun navigatesBackAndForwardButNotIntoTheFuture() = runTest {
        collect()
        viewModel.previousPeriod()
        assertEquals(LocalDate.of(2026, 11, 1), success().report.period.start)
        assertTrue(success().canGoForward)
        viewModel.nextPeriod()
        viewModel.nextPeriod()
        assertEquals(LocalDate.of(2026, 12, 1), success().report.period.start)
    }

    @Test
    fun switchingTypeKeepsTheSelectedPlaceInHistory() = runTest {
        collect()
        repeat(12) { viewModel.previousPeriod() } // December 2025
        viewModel.selectPeriodType(ReportPeriodType.YEAR)
        assertEquals(LocalDate.of(2025, 1, 1), success().report.period.start)
        viewModel.selectPeriodType(ReportPeriodType.QUARTER)
        assertEquals(LocalDate.of(2025, 10, 1), success().report.period.start)
    }

    @Test
    fun customRangeOpensThePickerThenApplies() = runTest {
        collect()
        viewModel.selectPeriodType(ReportPeriodType.CUSTOM)
        assertTrue(viewModel.showCustomRange.value)
        viewModel.setCustomRange(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 11, 1))
        assertFalse(viewModel.showCustomRange.value)
        val period = success().report.period
        assertEquals(ReportPeriodType.CUSTOM, period.type)
        assertEquals(LocalDate.of(2026, 11, 1), period.start)
        assertEquals(LocalDate.of(2026, 12, 5), period.end)
    }

    @Test
    fun updatesWhenRecordsChange() = runTest {
        collect()
        records.value = AnalyticsSnapshot.EMPTY
        assertTrue(success().hasNoData)
    }

    @Test
    fun failureShowsErrorAndRetryRecovers() = runTest {
        var fail = true
        val vm = ReportsViewModel(
            AnalyticsUseCases.create(
                listOf(AnalyticsSource { flow { if (fail) error("disk") else emit(ReportsTestData.snapshot) } }),
                clock,
            ),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertEquals(ReportsUiState.Error, vm.uiState.value)
        fail = false
        vm.retry()
        assertTrue(vm.uiState.value is ReportsUiState.Success)
    }
}
