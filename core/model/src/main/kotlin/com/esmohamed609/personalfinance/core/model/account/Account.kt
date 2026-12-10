package com.esmohamed609.personalfinance.core.model.account

import java.time.Instant

/**
 * A place where the user keeps money, such as a wallet, a bank account or a mobile wallet.
 *
 * Amounts are in the currency's minor units (piasters for EGP, cents for USD) to avoid floating
 * point errors.
 *
 * @property isActive false once the account is archived. Archived accounts keep their records and
 * can be restored; they are hidden from pickers and excluded from the total balance.
 */
data class Account(
    val id: Long,
    val name: String,
    val type: AccountType,
    val currencyCode: String,
    val openingBalance: Long,
    val createdAt: Instant,
    val icon: AccountIcon,
    val color: AccountColor,
    val isActive: Boolean,
    val archivedAt: Instant? = null,
)

/** An account with its current balance: the opening balance plus every recorded movement. */
data class AccountWithBalance(
    val account: Account,
    val currentBalance: Long,
)

/** Sum of the active accounts that share one currency. */
data class CurrencyTotal(
    val currencyCode: String,
    val amount: Long,
    val accountCount: Int,
)

/** Everything the Wallets screen shows. */
data class AccountsOverview(
    val activeAccounts: List<AccountWithBalance>,
    val archivedAccounts: List<AccountWithBalance>,
    /** One entry per currency, the currency with the most active accounts first. */
    val totals: List<CurrencyTotal>,
    /**
     * Money held in savings goal funds (active SAVINGS_FUND accounts), per currency. These accounts
     * are not listed and not in [totals]; total wealth is [totals] plus this, each counted once.
     */
    val savingsFundTotals: List<CurrencyTotal> = emptyList(),
) {
    /** Wallets total plus savings goal funds in [currencyCode]: every account once. */
    fun wealthIn(currencyCode: String): Long =
        Math.addExact(
            totals.firstOrNull { it.currencyCode == currencyCode }?.amount ?: 0L,
            savingsFundIn(currencyCode),
        )

    fun savingsFundIn(currencyCode: String): Long =
        savingsFundTotals.firstOrNull { it.currencyCode == currencyCode }?.amount ?: 0L

    val isEmpty: Boolean get() = activeAccounts.isEmpty() && archivedAccounts.isEmpty()
}
