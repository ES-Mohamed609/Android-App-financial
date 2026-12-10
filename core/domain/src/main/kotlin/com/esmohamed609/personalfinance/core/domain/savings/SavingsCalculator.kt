package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.savings.CompletionEstimate
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoalProgress
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import com.esmohamed609.personalfinance.core.model.savings.SavingsTotal
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure savings math. Amounts are `Long` minor units; anything that multiplies or divides goes through
 * `BigDecimal`/`BigInteger`, so there is no floating point and no silent overflow.
 */
object SavingsCalculator {

    /** Projections further out than this are treated as "not enough data" rather than a date. */
    const val MAX_ESTIMATE_DAYS = 365L * 100

    /** Progress in hundredths of a percent, rounded down so 100% only shows once truly reached. */
    fun progressBasisPoints(current: Long, target: Long): Int {
        require(target > 0) { "target must be positive" }
        if (current <= 0) return 0
        if (current >= target) return 10_000
        return BigInteger.valueOf(current).multiply(BigInteger.valueOf(10_000))
            .divide(BigInteger.valueOf(target)).toInt()
    }

    /**
     * Whole percent rounded half-up, but never 100 before the target is reached and never 0 once
     * something is saved, so the label always agrees with the state.
     */
    fun percent(current: Long, target: Long): Int {
        require(target > 0) { "target must be positive" }
        if (current <= 0) return 0
        if (current >= target) return 100
        val rounded = BigDecimal.valueOf(current).multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(target), 0, RoundingMode.HALF_UP).toInt()
        return rounded.coerceIn(1, 99)
    }

    fun remaining(current: Long, target: Long): Long = (target - current.coerceAtLeast(0)).coerceAtLeast(0)

    /**
     * Projects the completion date from the average pace since [startDate]: if `current` was saved in
     * `elapsed` days, the rest takes `remaining * elapsed / current` days, rounded up.
     */
    fun estimateCompletion(current: Long, target: Long, startDate: LocalDate, today: LocalDate): CompletionEstimate {
        if (current >= target) return CompletionEstimate.Reached
        if (current <= 0) return CompletionEstimate.NotEnoughData
        val elapsed = ChronoUnit.DAYS.between(startDate, today).coerceAtLeast(1)
        val days = ceilDiv(
            BigInteger.valueOf(remaining(current, target)).multiply(BigInteger.valueOf(elapsed)),
            BigInteger.valueOf(current),
        )
        if (days > BigInteger.valueOf(MAX_ESTIMATE_DAYS)) return CompletionEstimate.NotEnoughData
        return CompletionEstimate.OnDate(today.plusDays(days.toLong()))
    }

    /**
     * Monthly amount needed to reach the target by [targetDate], rounded up to the minor unit. The
     * current, partly elapsed month counts, so a target later this month needs everything now. When
     * the date has passed, everything remaining is due now.
     */
    fun requiredPerMonth(current: Long, target: Long, targetDate: LocalDate?, today: LocalDate): Long? {
        if (targetDate == null) return null
        val remaining = remaining(current, target)
        if (remaining == 0L) return 0L
        if (!targetDate.isAfter(today)) return remaining
        val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), targetDate.withDayOfMonth(1)) +
            if (targetDate.dayOfMonth >= today.dayOfMonth) 1 else 0
        return ceilDiv(BigInteger.valueOf(remaining), BigInteger.valueOf(months.coerceAtLeast(1))).toLong()
    }

    fun progress(goal: SavingsGoal, currentAmount: Long, today: LocalDate): SavingsGoalProgress {
        val current = currentAmount.coerceAtLeast(0)
        val estimate = estimateCompletion(current, goal.targetAmount, goal.startDate, today)
        val targetDate = goal.targetDate
        val behind = targetDate != null && current < goal.targetAmount && when (estimate) {
            is CompletionEstimate.OnDate -> estimate.date.isAfter(targetDate)
            CompletionEstimate.NotEnoughData -> !targetDate.isAfter(today)
            CompletionEstimate.Reached -> false
        }
        return SavingsGoalProgress(
            goal = goal,
            currentAmount = current,
            progressBasisPoints = progressBasisPoints(current, goal.targetAmount),
            percent = percent(current, goal.targetAmount),
            remainingAmount = remaining(current, goal.targetAmount),
            estimate = estimate,
            requiredPerMonth = requiredPerMonth(current, goal.targetAmount, goal.targetDate, today),
            isBehindSchedule = behind,
        )
    }

    /**
     * Status after the balance changes to [balance]. Archived goals stay archived. Crossing the
     * target completes the goal (keeping the first completion time); dropping below reopens it.
     */
    fun settle(goal: SavingsGoal, balance: Long, now: Instant): SavingsGoal = when {
        goal.status == GoalStatus.ARCHIVED -> goal
        balance >= goal.targetAmount ->
            goal.copy(status = GoalStatus.COMPLETED, completedAt = goal.completedAt ?: now)
        else -> goal.copy(status = GoalStatus.ACTIVE, completedAt = null)
    }

    /** True when a change from [before] to [after] is the moment the goal is reached. */
    fun crossesTarget(before: Long, after: Long, target: Long): Boolean = before < target && after >= target

    /** Net balance of a goal from its movements, overflow-checked. */
    fun balanceOf(movements: List<SavingsMovement>): Long =
        movements.fold(0L) { acc, m -> Math.addExact(acc, m.signedAmount) }

    /**
     * True when replaying [movements] in date order never takes the fund below zero, the invariant
     * that every withdrawal is covered by earlier deposits.
     */
    fun neverOverdrawn(movements: List<SavingsMovement>): Boolean {
        var running = 0L
        movements.sortedWith(compareBy<SavingsMovement>({ it.date }, { it.createdAt }, { it.transferId }))
            .forEach {
                running = Math.addExact(running, it.signedAmount)
                if (running < 0) return false
            }
        return true
    }

    /** Splits goals by status and totals saved and target amounts per currency (archived excluded). */
    fun overview(goals: List<SavingsGoalProgress>): SavingsOverview {
        val byStatus = goals.groupBy { it.goal.status }
        val counted = goals.filter { it.goal.status != GoalStatus.ARCHIVED }
        val totals = counted.groupBy { it.goal.currencyCode }.map { (code, items) ->
            SavingsTotal(
                currencyCode = code,
                saved = items.fold(0L) { acc, p -> Math.addExact(acc, p.currentAmount) },
                target = items.fold(0L) { acc, p -> Math.addExact(acc, p.goal.targetAmount) },
                goalCount = items.size,
            )
        }.sortedWith(
            compareByDescending<SavingsTotal> { it.currencyCode == SupportedCurrencies.DEFAULT }
                .thenByDescending { it.goalCount }
                .thenBy { it.currencyCode },
        )
        return SavingsOverview(
            activeGoals = byStatus[GoalStatus.ACTIVE].orEmpty()
                .sortedWith(compareBy({ it.goal.targetDate ?: LocalDate.MAX }, { it.goal.createdAt }, { it.goal.id })),
            completedGoals = byStatus[GoalStatus.COMPLETED].orEmpty()
                .sortedByDescending { it.goal.completedAt },
            archivedGoals = byStatus[GoalStatus.ARCHIVED].orEmpty()
                .sortedByDescending { it.goal.archivedAt },
            totals = totals,
        )
    }

    private fun ceilDiv(a: BigInteger, b: BigInteger): BigInteger {
        val (q, r) = a.divideAndRemainder(b)
        return if (r.signum() > 0) q + BigInteger.ONE else q
    }
}
