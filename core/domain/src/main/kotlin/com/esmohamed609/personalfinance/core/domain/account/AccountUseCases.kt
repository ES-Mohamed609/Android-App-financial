package com.esmohamed609.personalfinance.core.domain.account

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.CurrencyTotal
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Account use cases, grouped for manual dependency wiring. */
class AccountUseCases(
    val observeOverview: ObserveAccountsOverviewUseCase,
    val saveAccount: SaveAccountUseCase,
    val archiveAccount: ArchiveAccountUseCase,
    val restoreAccount: RestoreAccountUseCase,
    val deleteAccount: DeleteAccountUseCase,
    val checkHistory: AccountHistoryChecker,
) {
    companion object {
        fun create(
            repository: AccountRepository,
            historyChecker: AccountHistoryChecker,
            timeProvider: TimeProvider = TimeProvider.System,
        ) = AccountUseCases(
            observeOverview = ObserveAccountsOverviewUseCase(repository),
            saveAccount = SaveAccountUseCase(repository, historyChecker, timeProvider),
            archiveAccount = ArchiveAccountUseCase(repository, timeProvider),
            restoreAccount = RestoreAccountUseCase(repository),
            deleteAccount = DeleteAccountUseCase(repository, historyChecker),
            checkHistory = historyChecker,
        )
    }
}

/**
 * Splits accounts into active and archived, and totals the active ones per currency.
 *
 * Savings fund accounts are left out entirely: their money is shown in Goals, and total wealth is
 * this total plus the savings total (see docs/financial-rules.md), so nothing is counted twice.
 */
class ObserveAccountsOverviewUseCase(private val repository: AccountRepository) {
    operator fun invoke(): Flow<AccountsOverview> =
        repository.observeAccountsWithBalance().map(::buildOverview)

    internal fun buildOverview(accounts: List<AccountWithBalance>): AccountsOverview {
        val (userAccounts, funds) = accounts.partition { it.account.type.isUserSelectable }
        val (active, archived) = userAccounts.partition { it.account.isActive }
        val fundTotals = funds.filter { it.account.isActive }
            .groupBy { it.account.currencyCode }
            .map { (code, items) ->
                CurrencyTotal(code, items.fold(0L) { sum, item -> Math.addExact(sum, item.currentBalance) }, items.size)
            }
            .sortedBy { it.currencyCode }
        val totals = active
            .groupBy { it.account.currencyCode }
            .map { (code, items) ->
                CurrencyTotal(
                    currencyCode = code,
                    amount = items.sumOf { it.currentBalance },
                    accountCount = items.size,
                )
            }
            .sortedWith(
                compareByDescending<CurrencyTotal> { it.currencyCode == SupportedCurrencies.DEFAULT }
                    .thenByDescending { it.accountCount }
                    .thenBy { it.currencyCode },
            )
        return AccountsOverview(
            activeAccounts = active.sortedWith(accountOrder),
            archivedAccounts = archived.sortedByDescending { it.account.archivedAt },
            totals = totals,
            savingsFundTotals = fundTotals,
        )
    }

    private val accountOrder = compareBy<AccountWithBalance>({ it.account.createdAt }, { it.account.id })
}

/** What the user entered in the account form. [id] is null for a new account. */
data class AccountDraft(
    val id: Long? = null,
    val name: String,
    val type: AccountType,
    val currencyCode: String,
    val openingBalance: Long,
    val icon: AccountIcon = type.defaultIcon,
    val color: AccountColor = type.defaultColor,
)

enum class AccountValidationError {
    NAME_BLANK,
    NAME_TOO_LONG,
    NAME_DUPLICATE,
    UNSUPPORTED_CURRENCY,

    /** The currency can't change once records exist, because they were written in the old one. */
    CURRENCY_LOCKED,

    /** The type is managed by the app (a savings fund) and can't be chosen or edited here. */
    TYPE_RESERVED,
}

sealed interface SaveAccountResult {
    data class Saved(val id: Long) : SaveAccountResult
    data class Invalid(val errors: Set<AccountValidationError>) : SaveAccountResult
    data object NotFound : SaveAccountResult
}

/** Creates or edits an account after validating it. */
class SaveAccountUseCase(
    private val repository: AccountRepository,
    private val historyChecker: AccountHistoryChecker,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(draft: AccountDraft): SaveAccountResult {
        val name = draft.name.trim().replace(Regex("\\s+"), " ")
        val existing = draft.id?.let { repository.getAccount(it) ?: return SaveAccountResult.NotFound }

        val errors = mutableSetOf<AccountValidationError>()
        when {
            name.isEmpty() -> errors += AccountValidationError.NAME_BLANK
            name.length > MAX_NAME_LENGTH -> errors += AccountValidationError.NAME_TOO_LONG
            repository.getAccounts().any {
                it.id != draft.id && it.isActive && it.type.isUserSelectable && it.name.equals(name, ignoreCase = true)
            } -> errors += AccountValidationError.NAME_DUPLICATE
        }
        if (!SupportedCurrencies.isSupported(draft.currencyCode)) {
            errors += AccountValidationError.UNSUPPORTED_CURRENCY
        }
        if (!draft.type.isUserSelectable || existing?.type?.isUserSelectable == false) {
            errors += AccountValidationError.TYPE_RESERVED
        }
        if (existing != null &&
            existing.currencyCode != draft.currencyCode &&
            historyChecker.hasHistory(existing.id)
        ) {
            errors += AccountValidationError.CURRENCY_LOCKED
        }
        if (errors.isNotEmpty()) return SaveAccountResult.Invalid(errors)

        return if (existing == null) {
            val id = repository.createAccount(
                Account(
                    id = 0,
                    name = name,
                    type = draft.type,
                    currencyCode = draft.currencyCode,
                    openingBalance = draft.openingBalance,
                    createdAt = timeProvider.now(),
                    icon = draft.icon,
                    color = draft.color,
                    isActive = true,
                ),
            )
            SaveAccountResult.Saved(id)
        } else {
            // Creation date and archive status are history and never change through an edit.
            repository.updateAccount(
                existing.copy(
                    name = name,
                    type = draft.type,
                    currencyCode = draft.currencyCode,
                    openingBalance = draft.openingBalance,
                    icon = draft.icon,
                    color = draft.color,
                ),
            )
            SaveAccountResult.Saved(existing.id)
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 40
    }
}

/** Hides an account while keeping it and its records. */
class ArchiveAccountUseCase(
    private val repository: AccountRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(id: Long): Boolean = repository.setArchived(id, timeProvider.now())
}

/** Brings an archived account back. */
class RestoreAccountUseCase(private val repository: AccountRepository) {
    suspend operator fun invoke(id: Long): Boolean = repository.setArchived(id, archivedAt = null)
}

sealed interface DeleteAccountResult {
    data object Deleted : DeleteAccountResult

    /** The account has records; archive it instead so history is preserved. */
    data object HasHistory : DeleteAccountResult
    data object NotFound : DeleteAccountResult
}

/** Deletes an account only when nothing refers to it. */
class DeleteAccountUseCase(
    private val repository: AccountRepository,
    private val historyChecker: AccountHistoryChecker,
) {
    suspend operator fun invoke(id: Long): DeleteAccountResult {
        if (repository.getAccount(id) == null) return DeleteAccountResult.NotFound
        if (historyChecker.hasHistory(id)) return DeleteAccountResult.HasHistory
        return if (repository.deleteAccount(id)) DeleteAccountResult.Deleted else DeleteAccountResult.NotFound
    }
}
