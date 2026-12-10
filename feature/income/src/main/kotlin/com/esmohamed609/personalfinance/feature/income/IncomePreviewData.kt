package com.esmohamed609.personalfinance.feature.income

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.DefaultIncomeCategory
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import java.time.Instant
import java.time.LocalDate

// Sample data for previews and UI tests only; the app reads everything from Room.

internal val PreviewToday: LocalDate = LocalDate.of(2026, 12, 10)

internal fun previewCategories(): List<IncomeCategory> =
    DefaultIncomeCategory.entries.mapIndexed { index, key -> IncomeCategory(index + 1L, key.defaultName, key) } +
        IncomeCategory(100, "Tutoring", null)

internal fun previewAccounts(): List<AccountWithBalance> {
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
        item(1, "Wallet", AccountType.CASH, 1_250_00),
        item(2, "CIB Payroll", AccountType.BANK_ACCOUNT, 48_300_50),
        item(3, "InstaPay", AccountType.INSTAPAY, 3_500_00),
        item(4, "Old card", AccountType.CUSTOM, 0, active = false),
    )
}

internal fun previewIncome(): List<IncomeDetails> {
    val categories = previewCategories().associateBy { it.id }
    val accounts = previewAccounts().associateBy { it.account.id }
    fun item(id: Long, amount: Long, categoryId: Long, accountId: Long, daysAgo: Long, description: String, notes: String = "") =
        IncomeDetails(
            income = Income(
                id = id,
                amount = amount,
                currencyCode = "EGP",
                accountId = accountId,
                categoryId = categoryId,
                date = PreviewToday.minusDays(daysAgo),
                description = description,
                notes = notes,
                createdAt = Instant.parse("2026-12-01T09:00:00Z"),
                updatedAt = Instant.parse("2026-12-01T09:00:00Z"),
            ),
            category = categories.getValue(categoryId),
            accountName = accounts.getValue(accountId).account.name,
            accountIsActive = accounts.getValue(accountId).account.isActive,
        )
    return listOf(
        item(1, 2_000_00, 3, 1, 0, "Math lessons", "Two sessions"),
        item(2, 3_500_00, 2, 3, 1, "Logo design", "Client: Nile Bakery"),
        item(3, 25_000_00, 1, 2, 9, "December salary"),
        item(4, 500_00, 5, 1, 12, "", "Birthday"),
        item(5, 24_000_00, 1, 2, 39, "November salary"),
    )
}

internal fun previewResult(filter: IncomeFilter = IncomeFilter()): IncomeListResult {
    val all = previewIncome()
    val filtered = IncomeCalculator.filter(all, filter, PreviewToday)
    return IncomeListResult(filtered, IncomeCalculator.summarize(filtered, all, PreviewToday), hasAnyIncome = all.isNotEmpty())
}

@ThemePreviews
@Composable
private fun IncomeScreenPreview() {
    FinancePreviewSurface {
        IncomeScreen(
            uiState = IncomeUiState.Success(previewResult(), hasActiveAccounts = true, today = PreviewToday),
            filter = IncomeFilter(),
            categories = previewCategories(),
            accounts = previewAccounts(),
            onQueryChange = {},
            onOpenFilter = {},
            onClearFilters = {},
            onAddIncome = {},
            onIncomeClick = {},
            onOpenWallets = {},
            onRetry = {},
            modifier = Modifier.height(1200.dp),
        )
    }
}

@ThemePreviews
@Composable
private fun IncomeEmptyPreview() {
    FinancePreviewSurface {
        IncomeScreen(
            uiState = IncomeUiState.Success(
                IncomeListResult(emptyList(), IncomeCalculator.summarize(emptyList(), emptyList(), PreviewToday), false),
                hasActiveAccounts = true,
                today = PreviewToday,
            ),
            filter = IncomeFilter(),
            categories = previewCategories(),
            accounts = previewAccounts(),
            onQueryChange = {},
            onOpenFilter = {},
            onClearFilters = {},
            onAddIncome = {},
            onIncomeClick = {},
            onOpenWallets = {},
            onRetry = {},
        )
    }
}
