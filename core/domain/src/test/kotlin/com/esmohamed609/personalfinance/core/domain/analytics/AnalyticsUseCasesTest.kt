package com.esmohamed609.personalfinance.core.domain.analytics

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.domain.income.FakeIncomeRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.BalanceMovement
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class AnalyticsUseCasesTest {

    // 23:30 UTC on 31 Dec 2026 is already 1 Jan 2027 in Cairo (UTC+2).
    private val instant = Instant.parse("2026-12-31T23:30:00Z")
    private val cairo = ZoneId.of("Africa/Cairo")

    @Test
    fun clock_usesTheDeviceTimeZoneAndLocaleWeekStart() {
        val clock = AnalyticsClock(TimeProvider { instant }, { cairo }, { Locale.forLanguageTag("ar-EG") })
        assertEquals(LocalDate.of(2027, 1, 1), clock.today())
        assertEquals(DayOfWeek.SATURDAY, clock.firstDayOfWeek())
        assertEquals(LocalDate.of(2027, 1, 1), clock.currentPeriod(ReportPeriodType.YEAR).start)

        val utc = AnalyticsClock(TimeProvider { instant }, { ZoneId.of("UTC") }, { Locale.US })
        assertEquals(LocalDate.of(2026, 12, 31), utc.today())
        assertEquals(DayOfWeek.SUNDAY, utc.firstDayOfWeek())
    }

    @Test
    fun report_readsPersistedIncomeAndAccountsThroughSources() = runTest {
        val accounts = FakeAccountRepository()
        val incomes = FakeIncomeRepository(accounts)
        val accountId = accounts.createAccount(
            Account(
                id = 0,
                name = "Cash",
                type = AccountType.CASH,
                currencyCode = "EGP",
                openingBalance = 1_000,
                createdAt = Instant.parse("2026-01-01T10:00:00Z"),
                icon = AccountType.CASH.defaultIcon,
                color = AccountType.CASH.defaultColor,
                isActive = true,
            ),
        )
        incomes.createIncome(
            Income(
                id = 0,
                amount = 5_000,
                currencyCode = "EGP",
                accountId = accountId,
                categoryId = incomes.categoryId(DefaultIncomeCategory.SALARY),
                date = LocalDate.of(2026, 12, 5),
                description = "",
                notes = "",
                createdAt = instant,
                updatedAt = instant,
            ),
        )
        val transfers = AnalyticsSource {
            flowOf(AnalyticsSnapshot(movements = listOf(BalanceMovement(accountId, LocalDate.of(2026, 12, 6), -200))))
        }
        val clock = AnalyticsClock(TimeProvider { instant }, { ZoneId.of("UTC") }, { Locale.UK })
        val useCases = AnalyticsUseCases.create(
            sources = listOf(AccountAnalyticsSource(accounts) { ZoneId.of("UTC") }, IncomeAnalyticsSource(incomes), transfers),
            clock = clock,
        )

        val report = useCases.observeReport(flowOf(ReportRequest(clock.currentPeriod(ReportPeriodType.MONTH)))).first()

        assertEquals(5_000, report.metrics.totalIncome)
        assertEquals(0, report.metrics.totalExpenses)
        assertEquals(5_800, report.metrics.netWorth)
        assertEquals(5_000L, report.monthlyTrend.last().totals.income)
        assertEquals(1, report.accountBalances.size)
    }

    @Test
    fun snapshot_withoutSourcesIsEmpty() = runTest {
        assertEquals(AnalyticsSnapshot.EMPTY, ObserveAnalyticsSnapshotUseCase(emptyList())().first())
    }
}
