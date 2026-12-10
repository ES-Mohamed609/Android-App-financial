package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.runtime.Composable
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import java.time.Instant
import java.time.LocalDate

// Sample data for previews, screenshots and UI tests only; the app reads everything from Room.

internal val PreviewToday: LocalDate = LocalDate.of(2026, 12, 10)
private val PreviewInstant: Instant = Instant.parse("2026-11-01T09:00:00Z")

internal fun previewAccounts(): List<AccountWithBalance> = listOf(
    AccountWithBalance(
        Account(1, "CIB Bank", AccountType.BANK_ACCOUNT, "EGP", 0, PreviewInstant, AccountType.BANK_ACCOUNT.defaultIcon, AccountType.BANK_ACCOUNT.defaultColor, true),
        2_450_000,
    ),
    AccountWithBalance(
        Account(2, "Wallet", AccountType.CASH, "EGP", 0, PreviewInstant, AccountType.CASH.defaultIcon, AccountType.CASH.defaultColor, true),
        85_000,
    ),
)

internal fun previewExpenseCategories(): List<CategoryOption> = listOf(
    CategoryOption(1, "Bills", "BILLS", false),
    CategoryOption(2, "Subscriptions", "SUBSCRIPTIONS", false),
    CategoryOption(3, "Entertainment", "ENTERTAINMENT", false),
    CategoryOption(4, "Other", "OTHER", false),
)

internal fun previewIncomeCategories(): List<CategoryOption> = listOf(
    CategoryOption(11, "Salary", "SALARY", false),
    CategoryOption(12, "Freelancing", "FREELANCING", false),
    CategoryOption(13, "Other Income", "OTHER_INCOME", false),
)

private fun rule(
    id: Long,
    name: String,
    kind: RecurringKind,
    amount: Long,
    schedule: RecurrenceSchedule,
    start: LocalDate,
    next: LocalDate?,
    active: Boolean = true,
    accountId: Long = 1,
    categoryId: Long = 1,
) = RecurringRule(
    id = id, name = name, type = kind.defaultType, kind = kind, amount = amount, currencyCode = "EGP",
    accountId = accountId, categoryId = categoryId, schedule = schedule, startDate = start, endDate = null,
    nextExecutionDate = next, isActive = active, notes = "", createdAt = PreviewInstant, updatedAt = PreviewInstant,
)

internal fun previewRules(): List<RecurringRuleDetails> = listOf(
    RecurringRuleDetails(
        rule(1, "Salary", RecurringKind.SALARY, 3_500_000, RecurrenceSchedule.Monthly, LocalDate.of(2026, 1, 25), LocalDate.of(2026, 12, 25), categoryId = 11),
        "CIB Bank", true, "Salary", 0,
    ),
    RecurringRuleDetails(
        rule(2, "Netflix", RecurringKind.SUBSCRIPTION, 24_000, RecurrenceSchedule.Monthly, LocalDate.of(2026, 3, 14), LocalDate.of(2026, 12, 14), categoryId = 2),
        "CIB Bank", true, "Subscriptions", 0,
    ),
    RecurringRuleDetails(
        rule(3, "Electricity", RecurringKind.BILL, 65_000, RecurrenceSchedule.Monthly, LocalDate.of(2026, 1, 5), LocalDate.of(2027, 1, 5), accountId = 2),
        "Wallet", true, "Bills", 1,
    ),
    RecurringRuleDetails(
        rule(4, "Gym", RecurringKind.SUBSCRIPTION, 90_000, RecurrenceSchedule.Quarterly, LocalDate.of(2026, 2, 1), LocalDate.of(2027, 2, 1), active = false, categoryId = 2),
        "CIB Bank", true, "Subscriptions", 0,
    ),
)

internal fun previewOccurrences(): List<RecurringOccurrence> = listOf(
    RecurringOccurrence(3, 3, LocalDate.of(2026, 12, 5), OccurrenceStatus.INSUFFICIENT_BALANCE, previewRules()[2].rule.type, 65_000, "EGP", null, "recurring:3:2026-12-05", PreviewInstant, PreviewInstant),
    RecurringOccurrence(2, 3, LocalDate.of(2026, 11, 5), OccurrenceStatus.POSTED, previewRules()[2].rule.type, 65_000, "EGP", 41, "recurring:3:2026-11-05", PreviewInstant, PreviewInstant),
    RecurringOccurrence(1, 3, LocalDate.of(2026, 10, 5), OccurrenceStatus.POSTED, previewRules()[2].rule.type, 62_000, "EGP", 30, "recurring:3:2026-10-05", PreviewInstant, PreviewInstant),
)

internal fun previewEditorState() = RecurringEditorState(
    name = "Netflix",
    kind = RecurringKind.SUBSCRIPTION,
    amountText = "240",
    accountId = 1,
    categoryId = 2,
    startDate = PreviewToday.minusMonths(2),
)

@ThemePreviews
@Composable
private fun RecurringScreenPreview() {
    FinancePreviewSurface {
        RecurringScreen(
            state = RecurringUiState.Success(previewRules(), hasActiveAccounts = true, today = PreviewToday),
            onAdd = {}, onOpenRule = {}, onOpenWallets = {}, onRetry = {},
        )
    }
}

@ThemePreviews
@Composable
private fun RecurringDetailsPreview() {
    FinancePreviewSurface {
        RecurringDetailsContent(previewRules()[2], previewOccurrences(), {}, {}, {}, {}, {})
    }
}

@ThemePreviews
@Composable
private fun RecurringEditorPreview() {
    FinancePreviewSurface {
        RecurringEditorContent(previewEditorState(), previewAccounts(), previewExpenseCategories(), PreviewToday, RecurringEditorActions())
    }
}
