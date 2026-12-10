package com.esmohamed609.personalfinance.feature.activity

import com.esmohamed609.personalfinance.core.domain.transaction.ActivityCategories
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityListResult
import com.esmohamed609.personalfinance.core.domain.transaction.TransactionCalculator
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseDetails
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import java.time.Instant
import java.time.LocalDate

// Sample data for UI tests and screenshots.

internal val SampleToday: LocalDate = LocalDate.of(2026, 12, 10)

internal fun sampleExpenseCategories(): List<ExpenseCategory> =
    DefaultExpenseCategory.entries.mapIndexed { index, key -> ExpenseCategory(index + 1L, key.defaultName, key) } +
        ExpenseCategory(100, "Gym", null)

internal fun sampleIncomeCategories(): List<IncomeCategory> =
    DefaultIncomeCategory.entries.mapIndexed { index, key -> IncomeCategory(index + 1L, key.defaultName, key) }

internal fun sampleCategories() = ActivityCategories(income = sampleIncomeCategories(), expense = sampleExpenseCategories())

internal fun sampleAccounts(): List<AccountWithBalance> {
    fun item(id: Long, name: String, type: AccountType, balance: Long, active: Boolean = true) = AccountWithBalance(
        account = Account(
            id = id,
            name = name,
            type = type,
            currencyCode = "EGP",
            openingBalance = 0,
            createdAt = Instant.parse("2026-12-01T09:00:00Z"),
            icon = type.defaultIcon,
            color = type.defaultColor,
            isActive = active,
        ),
        currentBalance = balance,
    )
    return listOf(
        item(1, "Wallet", AccountType.CASH, 850_00),
        item(2, "CIB Payroll", AccountType.BANK_ACCOUNT, 41_220_50),
        item(3, "Vodafone Cash", AccountType.VODAFONE_CASH, 600_00),
    )
}

internal fun sampleTransactions(receiptUri: String? = null): List<TransactionItem> {
    val expenseCategories = sampleExpenseCategories().associateBy { it.id }
    val incomeCategories = sampleIncomeCategories().associateBy { it.id }
    val accounts = sampleAccounts().associateBy { it.account.id }
    fun created(daysAgo: Long, hour: Int) = SampleToday.minusDays(daysAgo).atTime(hour, 0).toInstant(java.time.ZoneOffset.UTC)
    fun expense(
        id: Long,
        amount: Long,
        categoryId: Long,
        accountId: Long,
        daysAgo: Long,
        necessity: Necessity,
        description: String,
        notes: String = "",
        receipt: String? = null,
        hour: Int = 12,
    ) = ExpenseDetails(
        Expense(
            id, amount, "EGP", accountId, categoryId, SampleToday.minusDays(daysAgo), necessity, description, notes, receipt,
            created(daysAgo, hour), created(daysAgo, hour),
        ),
        expenseCategories.getValue(categoryId),
        accounts.getValue(accountId).account.name,
        accountIsActive = true,
    )
    fun income(id: Long, amount: Long, categoryId: Long, accountId: Long, daysAgo: Long, description: String) = IncomeDetails(
        Income(id, amount, "EGP", accountId, categoryId, SampleToday.minusDays(daysAgo), description, "", created(daysAgo, 9), created(daysAgo, 9)),
        incomeCategories.getValue(categoryId),
        accounts.getValue(accountId).account.name,
        accountIsActive = true,
    )
    val expenses = listOf(
        expense(1, 420_75, 1, 1, 0, Necessity.ESSENTIAL, "Weekly groceries", "Carrefour Maadi", receipt = receiptUri, hour = 18),
        expense(2, 185_00, 6, 3, 0, Necessity.OPTIONAL, "Cinema with friends", hour = 21),
        expense(3, 65_00, 2, 1, 1, Necessity.ESSENTIAL, "Uber to work"),
        expense(4, 1_150_00, 4, 2, 2, Necessity.ESSENTIAL, "Electricity bill", "November reading"),
        expense(5, 199_99, 9, 2, 3, Necessity.OPTIONAL, "Streaming plan"),
        expense(6, 2_400_00, 3, 2, 5, Necessity.OPTIONAL, "Winter jacket"),
        expense(7, 350_00, 100, 3, 6, Necessity.OPTIONAL, "Gym membership"),
        expense(8, 900_00, 1, 2, 15, Necessity.ESSENTIAL, "Monthly groceries"),
    )
    val income = listOf(
        income(1, 18_000_00, 1, 2, 9, "December salary"),
        income(2, 2_500_00, 2, 3, 4, "Logo design"),
    )
    return TransactionCalculator.merge(income, expenses)
}

internal fun sampleResult(filter: TransactionFilter = TransactionFilter(), receiptUri: String? = null): ActivityListResult {
    val all = sampleTransactions(receiptUri)
    val filtered = TransactionCalculator.filter(all, filter, SampleToday)
    return ActivityListResult(filtered, TransactionCalculator.summarize(filtered, all, SampleToday), all.isNotEmpty(), SampleToday)
}

internal fun emptyResult() = ActivityListResult(
    emptyList(),
    TransactionCalculator.summarize(emptyList(), emptyList(), SampleToday),
    hasAnyTransaction = false,
    today = SampleToday,
)
