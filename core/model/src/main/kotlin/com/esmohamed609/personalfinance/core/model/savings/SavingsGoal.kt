package com.esmohamed609.personalfinance.core.model.savings

import com.esmohamed609.personalfinance.core.model.account.AccountColor
import java.time.Instant
import java.time.LocalDate

/**
 * A savings fund the user is building towards a target, such as an Emergency Fund or a Laptop Fund.
 *
 * Money in a goal is held in the goal's own fund account ([fundAccountId]). Deposits and withdrawals
 * are transfers between that fund account and one of the user's accounts, so money is never created
 * or destroyed: it only changes place. That is what keeps savings out of expenses and stops total
 * wealth from counting the same money twice.
 *
 * @property targetAmount positive, in minor units of [currencyCode].
 * @property currencyCode fixed at creation; deposits must come from an account in the same currency.
 * @property targetDate optional deadline, never before [startDate].
 * @property completedAt when the balance first reached the target in the current completion. Cleared
 * if a withdrawal or a higher target takes the goal below its target again.
 */
data class SavingsGoal(
    val id: Long,
    val fundAccountId: Long,
    val name: String,
    val targetAmount: Long,
    val currencyCode: String,
    val startDate: LocalDate,
    val targetDate: LocalDate?,
    val icon: GoalIcon,
    val color: AccountColor,
    val status: GoalStatus,
    val createdAt: Instant,
    val completedAt: Instant? = null,
    val archivedAt: Instant? = null,
)

/**
 * Lifecycle of a goal. [COMPLETED] is reached automatically when the balance meets the target and
 * left automatically when it drops below. [ARCHIVED] is the user's choice and keeps all history.
 */
enum class GoalStatus {
    ACTIVE,
    COMPLETED,
    ARCHIVED,
    ;

    companion object {
        fun fromStorageKey(key: String): GoalStatus = entries.firstOrNull { it.name == key } ?: ACTIVE
    }
}

/** Icon chosen for a goal. Stored by name so the order can change safely. */
enum class GoalIcon {
    SAVINGS,
    EMERGENCY,
    TRAVEL,
    LAPTOP,
    INVESTMENT,
    HOME,
    CAR,
    EDUCATION,
    GIFT,
    HEALTH,
    WEDDING,
    STAR,
    ;

    companion object {
        fun fromStorageKey(key: String): GoalIcon = entries.firstOrNull { it.name == key } ?: SAVINGS
    }
}

/** Direction of money between a user account and a goal's fund. */
enum class SavingsMovementType {
    /** From a user account into the goal. */
    DEPOSIT,

    /** From the goal back to a user account. */
    WITHDRAWAL,
}

/**
 * One deposit or withdrawal, as seen from the goal.
 *
 * @property amount always positive; [type] gives the direction.
 * @property accountId the user account on the other side of the movement.
 * @property transferId the underlying transfer that moved the money.
 */
data class SavingsMovement(
    val transferId: Long,
    val goalId: Long,
    val type: SavingsMovementType,
    val amount: Long,
    val currencyCode: String,
    val accountId: Long,
    val accountName: String,
    val date: LocalDate,
    val note: String,
    val createdAt: Instant,
) {
    /** Effect on the goal's balance: positive for deposits, negative for withdrawals. */
    val signedAmount: Long get() = if (type == SavingsMovementType.DEPOSIT) amount else -amount
}

/** When a goal is expected to reach its target at the current pace. */
sealed interface CompletionEstimate {
    /** The target is already reached. */
    data object Reached : CompletionEstimate

    /** Expected on [date] if the user keeps saving at the average pace since the start date. */
    data class OnDate(val date: LocalDate) : CompletionEstimate

    /** Nothing saved yet (or no time has passed), so there is no pace to project from. */
    data object NotEnoughData : CompletionEstimate
}

/** A goal with everything derived from its balance and history. */
data class SavingsGoalProgress(
    val goal: SavingsGoal,
    /** The fund account's balance, in minor units. Never negative. */
    val currentAmount: Long,
    /** Progress from 0 to 10,000 (hundredths of a percent), capped at 10,000. */
    val progressBasisPoints: Int,
    /** Whole percent, rounded half-up, capped at 100. */
    val percent: Int,
    /** What is still missing to reach the target; zero once reached. */
    val remainingAmount: Long,
    val estimate: CompletionEstimate,
    /** Monthly saving needed to hit the target date, or null without a future target date. */
    val requiredPerMonth: Long?,
    /** True when the estimate lands after the target date. */
    val isBehindSchedule: Boolean,
) {
    val progressFraction: Float get() = progressBasisPoints / 10_000f
    val isReached: Boolean get() = currentAmount >= goal.targetAmount
}

/** Totals across goals in one currency. Fund balances are part of total wealth, counted once. */
data class SavingsTotal(
    val currencyCode: String,
    val saved: Long,
    val target: Long,
    val goalCount: Int,
)

/** Everything the Goals tab shows. */
data class SavingsOverview(
    val activeGoals: List<SavingsGoalProgress>,
    val completedGoals: List<SavingsGoalProgress>,
    val archivedGoals: List<SavingsGoalProgress>,
    val totals: List<SavingsTotal>,
) {
    val isEmpty: Boolean get() = activeGoals.isEmpty() && completedGoals.isEmpty() && archivedGoals.isEmpty()
}
