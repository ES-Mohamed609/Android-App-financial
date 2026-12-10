package com.esmohamed609.personalfinance.feature.goals

import com.esmohamed609.personalfinance.core.domain.savings.SavingsCalculator
import com.esmohamed609.personalfinance.core.domain.savings.SavingsGoalDetails
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import java.time.Instant
import java.time.LocalDate

/** Sample data for previews and screenshots. Amounts are EGP piasters. */
internal val PreviewToday: LocalDate = LocalDate.of(2026, 12, 10)

internal fun previewGoal(
    id: Long,
    name: String,
    target: Long,
    icon: GoalIcon,
    color: AccountColor,
    start: LocalDate = PreviewToday.minusMonths(3),
    targetDate: LocalDate? = null,
    status: GoalStatus = GoalStatus.ACTIVE,
) = SavingsGoal(
    id = id,
    fundAccountId = 100 + id,
    name = name,
    targetAmount = target,
    currencyCode = "EGP",
    startDate = start,
    targetDate = targetDate,
    icon = icon,
    color = color,
    status = status,
    createdAt = Instant.ofEpochSecond(id),
    completedAt = if (status == GoalStatus.COMPLETED) Instant.ofEpochSecond(1_000 + id) else null,
    archivedAt = if (status == GoalStatus.ARCHIVED) Instant.ofEpochSecond(2_000 + id) else null,
)

internal fun previewGoals(): List<Pair<SavingsGoal, Long>> = listOf(
    previewGoal(1, "Emergency Fund", 60_000_00, GoalIcon.EMERGENCY, AccountColor.EMERALD, targetDate = PreviewToday.plusMonths(8)) to 27_500_00,
    previewGoal(2, "Travel Fund", 35_000_00, GoalIcon.TRAVEL, AccountColor.SKY, targetDate = PreviewToday.plusMonths(2)) to 9_800_00,
    previewGoal(3, "Laptop Fund", 45_000_00, GoalIcon.LAPTOP, AccountColor.INDIGO) to 12_000_00,
    previewGoal(4, "Investment Fund", 100_000_00, GoalIcon.INVESTMENT, AccountColor.VIOLET, start = PreviewToday) to 0,
    previewGoal(5, "Personal Savings", 10_000_00, GoalIcon.SAVINGS, AccountColor.AMBER, status = GoalStatus.COMPLETED) to 10_250_00,
)

internal fun previewOverview(): SavingsOverview =
    SavingsCalculator.overview(previewGoals().map { (goal, saved) -> SavingsCalculator.progress(goal, saved, PreviewToday) })

internal fun previewDetails(): SavingsGoalDetails {
    val (goal, saved) = previewGoals().first()
    fun movement(id: Long, type: SavingsMovementType, amount: Long, account: String, daysAgo: Long, note: String = "") =
        SavingsMovement(id, goal.id, type, amount, "EGP", 1, account, PreviewToday.minusDays(daysAgo), note, Instant.ofEpochSecond(id))
    return SavingsGoalDetails(
        progress = SavingsCalculator.progress(goal, saved, PreviewToday),
        movements = listOf(
            movement(4, SavingsMovementType.DEPOSIT, 7_500_00, "CIB Payroll", 2, "December"),
            movement(3, SavingsMovementType.WITHDRAWAL, 2_000_00, "Wallet", 20, "Car repair"),
            movement(2, SavingsMovementType.DEPOSIT, 10_000_00, "CIB Payroll", 33, "November"),
            movement(1, SavingsMovementType.DEPOSIT, 12_000_00, "CIB Payroll", 64, "October"),
        ),
    )
}

internal fun previewAccounts(): List<AccountWithBalance> = listOf(
    AccountWithBalance(previewAccount(1, "Wallet", AccountType.CASH), 2_350_00),
    AccountWithBalance(previewAccount(2, "CIB Payroll", AccountType.BANK_ACCOUNT), 48_300_50),
)

private fun previewAccount(id: Long, name: String, type: AccountType) = Account(
    id = id,
    name = name,
    type = type,
    currencyCode = "EGP",
    openingBalance = 0,
    createdAt = Instant.ofEpochSecond(id),
    icon = type.defaultIcon,
    color = type.defaultColor,
    isActive = true,
)
