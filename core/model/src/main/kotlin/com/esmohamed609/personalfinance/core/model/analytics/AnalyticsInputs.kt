package com.esmohamed609.personalfinance.core.model.analytics

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** Whether a cash-flow entry brings money in or sends it out. */
enum class CashFlowKind { INCOME, EXPENSE }

/**
 * One income or expense, in a shape every feature can map its records into. Reports, the Home
 * dashboard and any other summary read these instead of each feature's own tables, so they all
 * apply the same math.
 *
 * Transfers between the user's own accounts are not cash flow and must not be mapped into this
 * type; they move balances only, see [BalanceMovement].
 *
 * @property id unique across sources, e.g. "income:12" or "expense:7".
 * @property amount always positive, in minor units of [currencyCode]. [kind] gives the direction.
 * @property categoryKey stable across sources, e.g. "income:3" or "expense:5"; budgets refer to it.
 * @property excludedFromReports true for records that change a balance but are not real income or
 * spending, such as a balance adjustment. They still move [BalanceMovement]s.
 */
data class CashFlowEntry(
    val id: String,
    val kind: CashFlowKind,
    val amount: Long,
    val currencyCode: String,
    val date: LocalDate,
    val accountId: Long,
    val accountName: String,
    val categoryKey: String,
    val categoryName: String,
    val title: String,
    val excludedFromReports: Boolean = false,
) {
    init {
        require(amount >= 0) { "amount must not be negative; use kind for direction" }
    }

    /** Effect on the account balance: positive for income, negative for expenses. */
    val signedAmount: Long get() = if (kind == CashFlowKind.INCOME) amount else -amount
}

/**
 * A change to one account's balance that is not income or spending, such as one side of a transfer
 * between the user's own accounts.
 *
 * @property amount signed, in minor units of the account's currency.
 */
data class BalanceMovement(
    val accountId: Long,
    val date: LocalDate,
    val amount: Long,
)

/** An account as the reports need it, independent of the accounts feature's own types. */
data class AnalyticsAccount(
    val id: Long,
    val name: String,
    val currencyCode: String,
    val openingBalance: Long,
    /** The day the account was opened, in the user's time zone. */
    val openedOn: LocalDate,
    /** The day the account was archived, or null while active. */
    val archivedOn: LocalDate?,
    /** Accent color as 0xAARRGGBB, for charts. */
    val colorArgb: Long,
)

/** A monthly spending limit for one expense category. */
data class BudgetLimit(
    val categoryKey: String,
    val categoryName: String,
    val month: YearMonth,
    val limit: Long,
    val currencyCode: String,
)

/** Everything a report is computed from: the persisted records of every feature. */
data class AnalyticsSnapshot(
    val entries: List<CashFlowEntry> = emptyList(),
    val movements: List<BalanceMovement> = emptyList(),
    val accounts: List<AnalyticsAccount> = emptyList(),
    val budgets: List<BudgetLimit> = emptyList(),
) {
    companion object {
        val EMPTY = AnalyticsSnapshot()

        /** Day [instant] falls on in the user's time zone. Kept here so every source converts alike. */
        fun localDate(instant: Instant, zone: java.time.ZoneId): LocalDate = instant.atZone(zone).toLocalDate()
    }
}
