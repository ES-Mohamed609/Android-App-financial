package com.esmohamed609.personalfinance.feature.reports

import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsCalculator
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsAccount
import com.esmohamed609.personalfinance.core.model.analytics.AnalyticsSnapshot
import com.esmohamed609.personalfinance.core.model.analytics.BudgetLimit
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowEntry
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowKind
import com.esmohamed609.personalfinance.core.model.analytics.FinancialReport
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriod
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import java.time.LocalDate
import java.time.YearMonth

/** Realistic records for Reports tests: two EGP accounts and a few months of activity. */
internal object ReportsTestData {
    val today: LocalDate = LocalDate.of(2026, 12, 10)

    private var id = 0
    private fun entry(kind: CashFlowKind, amount: Long, date: LocalDate, key: String, name: String, account: Long = 1) =
        CashFlowEntry(
            id = "${kind.name}:${id++}",
            kind = kind,
            amount = amount,
            currencyCode = "EGP",
            date = date,
            accountId = account,
            accountName = if (account == 1L) "CIB Payroll" else "Wallet",
            categoryKey = key,
            categoryName = name,
            title = name,
        )

    val snapshot = AnalyticsSnapshot(
        accounts = listOf(
            AnalyticsAccount(1, "CIB Payroll", "EGP", 500_000, LocalDate.of(2026, 1, 1), null, 0xFF6366F1),
            AnalyticsAccount(2, "Wallet", "EGP", 50_000, LocalDate.of(2026, 1, 1), null, 0xFF10B981),
        ),
        entries = buildList {
            for (m in 7..12) {
                add(entry(CashFlowKind.INCOME, 2_500_000, LocalDate.of(2026, m, 1), "income:1", "Salary"))
                if (m < 12) {
                    add(entry(CashFlowKind.EXPENSE, 900_000 + m * 10_000L, LocalDate.of(2026, m, 3), "expense:rent", "Rent"))
                }
            }
            add(entry(CashFlowKind.EXPENSE, 800_000, LocalDate.of(2026, 12, 2), "expense:rent", "Rent"))
            add(entry(CashFlowKind.EXPENSE, 120_000, LocalDate.of(2026, 12, 5), "expense:food", "Food", account = 2))
            add(entry(CashFlowKind.EXPENSE, 45_000, LocalDate.of(2026, 12, 8), "expense:transport", "Transport", account = 2))
            add(entry(CashFlowKind.INCOME, 300_000, LocalDate.of(2026, 12, 9), "income:2", "Freelancing"))
        },
        budgets = listOf(
            BudgetLimit("expense:food", "Food", YearMonth.of(2026, 12), 100_000, "EGP"),
            BudgetLimit("expense:transport", "Transport", YearMonth.of(2026, 12), 100_000, "EGP"),
        ),
    )

    fun report(type: ReportPeriodType = ReportPeriodType.MONTH): FinancialReport =
        AnalyticsCalculator.report(snapshot, ReportPeriod.containing(type, today), today)
}
