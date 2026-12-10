package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountBalances
import com.esmohamed609.personalfinance.core.domain.account.AccountRepository
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseRepository
import com.esmohamed609.personalfinance.core.domain.income.IncomeRepository
import com.esmohamed609.personalfinance.core.domain.transfer.BalanceRule
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType

/**
 * Records recurring income and expenses through the income and expense repositories, so generated
 * records are ordinary records: they show in Activity, count in balances and can be edited.
 *
 * Insufficient balance policy: an expense is not recorded when it would take the account below zero
 * ([BalanceRule], the same rule the transfer engine applies). Income is always recorded.
 *
 * Must run inside [com.esmohamed609.personalfinance.core.domain.TransactionRunner.inTransaction], so the balance check, the insert and
 * the occurrence log are one atomic step.
 *
 */
class RepositoryRecurringPoster(
    private val accounts: AccountRepository,
    private val income: IncomeRepository,
    private val expenses: ExpenseRepository,
    private val balances: AccountBalances,
    private val timeProvider: TimeProvider,
) : RecurringTransactionPoster, RecurringCategoryLookup {

    override suspend fun categoryName(type: RecurringType, categoryId: Long): String? = when (type) {
        RecurringType.INCOME -> income.getCategory(categoryId)?.name
        RecurringType.EXPENSE -> expenses.getCategory(categoryId)?.name
    }

    override suspend fun post(request: RecurringPostRequest): PostOutcome {
        val account = accounts.getAccount(request.accountId)
            ?: return PostOutcome.Unavailable(UnavailableReason.ACCOUNT_MISSING)
        if (!account.isActive) return PostOutcome.Unavailable(UnavailableReason.ACCOUNT_ARCHIVED)
        if (account.currencyCode != request.currencyCode) {
            return PostOutcome.Unavailable(UnavailableReason.CURRENCY_CHANGED)
        }
        val now = timeProvider.now()
        val description = request.description.take(MAX_DESCRIPTION_LENGTH)
        return when (request.type) {
            RecurringType.INCOME -> {
                income.getCategory(request.categoryId)
                    ?: return PostOutcome.Unavailable(UnavailableReason.CATEGORY_MISSING)
                val id = income.createIncome(
                    Income(
                        id = 0, amount = request.amount, currencyCode = request.currencyCode,
                        accountId = request.accountId, categoryId = request.categoryId, date = request.date,
                        description = description, notes = request.notes, createdAt = now, updatedAt = now,
                    ),
                )
                PostOutcome.Posted(id)
            }
            RecurringType.EXPENSE -> {
                val category = expenses.getCategory(request.categoryId)
                    ?: return PostOutcome.Unavailable(UnavailableReason.CATEGORY_MISSING)
                val available = balances.balanceOf(request.accountId)
                    ?: return PostOutcome.Unavailable(UnavailableReason.ACCOUNT_MISSING)
                if (!BalanceRule.allows(before = available, after = available - request.amount)) {
                    return PostOutcome.InsufficientBalance(available = available, required = request.amount)
                }
                val id = expenses.createExpense(
                    Expense(
                        id = 0, amount = request.amount, currencyCode = request.currencyCode,
                        accountId = request.accountId, categoryId = request.categoryId, date = request.date,
                        necessity = category.suggestedNecessity ?: Necessity.OPTIONAL,
                        description = description, notes = request.notes, receiptUri = null,
                        createdAt = now, updatedAt = now,
                    ),
                )
                PostOutcome.Posted(id)
            }
        }
    }

    private companion object {
        const val MAX_DESCRIPTION_LENGTH = 60
    }
}
