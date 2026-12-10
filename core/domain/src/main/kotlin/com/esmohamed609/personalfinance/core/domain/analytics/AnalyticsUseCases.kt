package com.esmohamed609.personalfinance.core.domain.analytics

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsAccount
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowEntry
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowKind
import com.esmohamed609.personalfinance.core.model.analytics.FinancialReport
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * One feature's persisted records, mapped into the shared analytics types.
 *
 * Every feature that stores income, spending, transfers, accounts or budgets registers one source
 * in the app container. Each emits only its own part of the snapshot; the parts are merged.
 */
fun interface AnalyticsSource {
    fun observe(): Flow<AnalyticsSnapshot>
}

/** The user's calendar: today's date in the device time zone and the locale's first day of week. */
class AnalyticsClock(
    private val timeProvider: TimeProvider = TimeProvider.System,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    private val locale: () -> Locale = { Locale.getDefault() },
) {
    val zoneId: ZoneId get() = zone()

    // atZone instead of LocalDate.ofInstant, which needs API 34.
    fun today(): LocalDate = timeProvider.now().atZone(zone()).toLocalDate()

    fun firstDayOfWeek(): DayOfWeek = WeekFields.of(locale()).firstDayOfWeek

    /** The calendar period of [type] that contains today. */
    fun currentPeriod(type: ReportPeriodType): ReportPeriod =
        ReportPeriod.containing(type, today(), firstDayOfWeek())
}

/** Merges every source into one snapshot that updates whenever any of them changes. */
class ObserveAnalyticsSnapshotUseCase(private val sources: List<AnalyticsSource>) {
    operator fun invoke(): Flow<AnalyticsSnapshot> {
        if (sources.isEmpty()) return flowOf(AnalyticsSnapshot.EMPTY)
        return combine(sources.map { it.observe() }) { parts ->
            AnalyticsSnapshot(
                entries = parts.flatMap { it.entries },
                movements = parts.flatMap { it.movements },
                accounts = parts.flatMap { it.accounts },
                budgets = parts.flatMap { it.budgets },
            )
        }
    }
}

/** What the user asked to see: a period and, optionally, a currency. */
data class ReportRequest(
    val period: ReportPeriod,
    val currencyCode: String? = null,
)

/** Recomputes the report whenever the records or the request change. */
class ObserveFinancialReportUseCase(
    private val observeSnapshot: ObserveAnalyticsSnapshotUseCase,
    private val clock: AnalyticsClock,
) {
    operator fun invoke(request: Flow<ReportRequest>): Flow<FinancialReport> =
        combine(observeSnapshot(), request) { snapshot, req ->
            AnalyticsCalculator.report(snapshot, req.period, clock.today(), req.currencyCode)
        }
}

/** Analytics use cases, grouped for manual dependency wiring. */
class AnalyticsUseCases(
    val observeSnapshot: ObserveAnalyticsSnapshotUseCase,
    val observeReport: ObserveFinancialReportUseCase,
    val clock: AnalyticsClock,
) {
    companion object {
        fun create(sources: List<AnalyticsSource>, clock: AnalyticsClock = AnalyticsClock()): AnalyticsUseCases {
            val snapshot = ObserveAnalyticsSnapshotUseCase(sources)
            return AnalyticsUseCases(
                observeSnapshot = snapshot,
                observeReport = ObserveFinancialReportUseCase(snapshot, clock),
                clock = clock,
            )
        }
    }
}

/** Accounts, active and archived, with the days they were opened and archived. */
class AccountAnalyticsSource(
    private val repository: AccountRepository,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : AnalyticsSource {
    override fun observe(): Flow<AnalyticsSnapshot> = repository.observeAccountsWithBalance().map { list ->
        val zoneId = zone()
        AnalyticsSnapshot(
            accounts = list.map { (account, _) ->
                AnalyticsAccount(
                    id = account.id,
                    name = account.name,
                    currencyCode = account.currencyCode,
                    openingBalance = account.openingBalance,
                    openedOn = AnalyticsSnapshot.localDate(account.createdAt, zoneId),
                    archivedOn = account.archivedAt?.let { AnalyticsSnapshot.localDate(it, zoneId) },
                    colorArgb = account.color.argb,
                )
            },
        )
    }
}

/** Every income record as cash flow. */
class IncomeAnalyticsSource(private val repository: IncomeRepository) : AnalyticsSource {
    override fun observe(): Flow<AnalyticsSnapshot> = repository.observeIncomeDetails().map { list ->
        AnalyticsSnapshot(
            entries = list.map { details ->
                val income = details.income
                CashFlowEntry(
                    id = "income:${income.id}",
                    kind = CashFlowKind.INCOME,
                    amount = income.amount,
                    currencyCode = income.currencyCode,
                    date = income.date,
                    accountId = income.accountId,
                    accountName = details.accountName,
                    categoryKey = "income:${details.category.id}",
                    categoryName = details.category.name,
                    title = income.description.ifBlank { details.category.name },
                )
            },
        )
    }
}
