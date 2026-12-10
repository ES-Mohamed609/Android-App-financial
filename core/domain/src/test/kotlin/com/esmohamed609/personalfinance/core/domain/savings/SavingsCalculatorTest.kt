package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.savings.CompletionEstimate
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SavingsCalculatorTest {

    private val today = LocalDate.of(2026, 12, 10)

    private fun goal(
        id: Long = 1,
        target: Long = 100_000,
        start: LocalDate = today.minusDays(30),
        targetDate: LocalDate? = null,
        status: GoalStatus = GoalStatus.ACTIVE,
        currency: String = "EGP",
        completedAt: Instant? = null,
        archivedAt: Instant? = null,
    ) = SavingsGoal(
        id = id,
        fundAccountId = 100 + id,
        name = "Goal $id",
        targetAmount = target,
        currencyCode = currency,
        startDate = start,
        targetDate = targetDate,
        icon = GoalIcon.SAVINGS,
        color = AccountColor.EMERALD,
        status = status,
        createdAt = Instant.ofEpochSecond(id),
        completedAt = completedAt,
        archivedAt = archivedAt,
    )

    private var nextTransfer = 1L
    private fun movement(type: SavingsMovementType, amount: Long, date: LocalDate = today) = SavingsMovement(
        transferId = nextTransfer++,
        goalId = 1,
        type = type,
        amount = amount,
        currencyCode = "EGP",
        accountId = 1,
        accountName = "Cash",
        date = date,
        note = "",
        createdAt = Instant.ofEpochSecond(nextTransfer),
    )

    @Test
    fun progressIsExactAndCapped() {
        assertEquals(0, SavingsCalculator.progressBasisPoints(0, 100))
        assertEquals(0, SavingsCalculator.progressBasisPoints(-5, 100))
        assertEquals(3333, SavingsCalculator.progressBasisPoints(1, 3))
        assertEquals(9999, SavingsCalculator.progressBasisPoints(99_999, 100_000))
        assertEquals(10_000, SavingsCalculator.progressBasisPoints(100, 100))
        assertEquals(10_000, SavingsCalculator.progressBasisPoints(250, 100))
    }

    @Test
    fun progressDoesNotOverflowForHugeAmounts() {
        // 1e15 minor units * 10,000 would overflow a Long.
        val target = 2_000_000_000_000_000L
        assertEquals(5000, SavingsCalculator.progressBasisPoints(target / 2, target))
        assertEquals(50, SavingsCalculator.percent(target / 2, target))
    }

    @Test
    fun percentNeverClaimsDoneEarlyOrNothingWhenSomethingIsSaved() {
        assertEquals(0, SavingsCalculator.percent(0, 100_000))
        assertEquals(1, SavingsCalculator.percent(1, 100_000)) // 0.001% still shows progress
        assertEquals(99, SavingsCalculator.percent(99_999, 100_000)) // 99.999% is not 100
        assertEquals(50, SavingsCalculator.percent(50_000, 100_000))
        assertEquals(34, SavingsCalculator.percent(33_500, 100_000)) // half-up
        assertEquals(100, SavingsCalculator.percent(100_000, 100_000))
        assertEquals(100, SavingsCalculator.percent(150_000, 100_000))
    }

    @Test
    fun targetMustBePositive() {
        assertThrows(IllegalArgumentException::class.java) { SavingsCalculator.percent(1, 0) }
        assertThrows(IllegalArgumentException::class.java) { SavingsCalculator.progressBasisPoints(1, -1) }
    }

    @Test
    fun remainingIsNeverNegative() {
        assertEquals(60_000, SavingsCalculator.remaining(40_000, 100_000))
        assertEquals(0, SavingsCalculator.remaining(120_000, 100_000))
        assertEquals(100_000, SavingsCalculator.remaining(0, 100_000))
    }

    @Test
    fun estimateProjectsAveragePaceSinceStart() {
        // 25% in 30 days -> 75% takes 90 more days.
        val estimate = SavingsCalculator.estimateCompletion(25_000, 100_000, today.minusDays(30), today)
        assertEquals(CompletionEstimate.OnDate(today.plusDays(90)), estimate)
    }

    @Test
    fun estimateRoundsPartialDaysUp() {
        // 30,000 in 10 days; 70,000 left takes 23.33 days -> 24.
        val estimate = SavingsCalculator.estimateCompletion(30_000, 100_000, today.minusDays(10), today)
        assertEquals(CompletionEstimate.OnDate(today.plusDays(24)), estimate)
    }

    @Test
    fun estimateEdgeCases() {
        assertEquals(CompletionEstimate.Reached, SavingsCalculator.estimateCompletion(100, 100, today, today))
        assertEquals(CompletionEstimate.NotEnoughData, SavingsCalculator.estimateCompletion(0, 100, today.minusDays(5), today))
        // Saved on the start day itself: counts as one day of pace.
        assertEquals(
            CompletionEstimate.OnDate(today.plusDays(1)),
            SavingsCalculator.estimateCompletion(50, 100, today, today),
        )
        // A tiny amount over a long time projects past 100 years: no date.
        assertEquals(
            CompletionEstimate.NotEnoughData,
            SavingsCalculator.estimateCompletion(1, 1_000_000, today.minusDays(365), today),
        )
    }

    @Test
    fun requiredPerMonthCountsTheCurrentMonth() {
        assertNull(SavingsCalculator.requiredPerMonth(0, 100, null, today))
        // Dec 10 -> Mar 10: Dec, Jan, Feb, Mar = 4 months.
        assertEquals(25_000L, SavingsCalculator.requiredPerMonth(0, 100_000, LocalDate.of(2027, 3, 10), today))
        // Dec 10 -> Mar 5: Mar 5 is before the 10th, so Dec, Jan, Feb = 3 months, rounded up.
        assertEquals(33_334L, SavingsCalculator.requiredPerMonth(0, 100_000, LocalDate.of(2027, 3, 5), today))
        // Later this month: everything now.
        assertEquals(100_000L, SavingsCalculator.requiredPerMonth(0, 100_000, today.plusDays(5), today))
        // Past or today: everything remaining is due.
        assertEquals(60_000L, SavingsCalculator.requiredPerMonth(40_000, 100_000, today, today))
        assertEquals(0L, SavingsCalculator.requiredPerMonth(100_000, 100_000, LocalDate.of(2027, 3, 10), today))
    }

    @Test
    fun progressFlagsGoalsBehindSchedule() {
        val onTrack = SavingsCalculator.progress(goal(targetDate = today.plusDays(200)), 25_000, today)
        assertFalse(onTrack.isBehindSchedule) // done in 90 days
        val behind = SavingsCalculator.progress(goal(targetDate = today.plusDays(30)), 25_000, today)
        assertTrue(behind.isBehindSchedule)
        val overdue = SavingsCalculator.progress(goal(targetDate = today.minusDays(1)), 0, today)
        assertTrue(overdue.isBehindSchedule)
        val done = SavingsCalculator.progress(goal(targetDate = today.minusDays(1)), 100_000, today)
        assertFalse(done.isBehindSchedule)
        assertTrue(done.isReached)
        assertEquals(1f, done.progressFraction)
    }

    @Test
    fun settleCompletesAndReopens() {
        val now = Instant.parse("2026-12-10T10:00:00Z")
        val completed = SavingsCalculator.settle(goal(), 100_000, now)
        assertEquals(GoalStatus.COMPLETED, completed.status)
        assertEquals(now, completed.completedAt)

        // Further deposits keep the first completion time.
        val again = SavingsCalculator.settle(completed, 120_000, now.plusSeconds(60))
        assertEquals(now, again.completedAt)

        val reopened = SavingsCalculator.settle(completed, 99_999, now)
        assertEquals(GoalStatus.ACTIVE, reopened.status)
        assertNull(reopened.completedAt)

        val archived = goal(status = GoalStatus.ARCHIVED, archivedAt = now)
        assertEquals(archived, SavingsCalculator.settle(archived, 100_000, now))
    }

    @Test
    fun crossingTheTargetIsDetectedOnce() {
        assertTrue(SavingsCalculator.crossesTarget(90, 100, 100))
        assertTrue(SavingsCalculator.crossesTarget(0, 150, 100))
        assertFalse(SavingsCalculator.crossesTarget(100, 150, 100)) // already reached
        assertFalse(SavingsCalculator.crossesTarget(10, 99, 100))
    }

    @Test
    fun balanceAndOverdraftChecks() {
        val ok = listOf(
            movement(SavingsMovementType.DEPOSIT, 500, today.minusDays(3)),
            movement(SavingsMovementType.WITHDRAWAL, 200, today.minusDays(2)),
            movement(SavingsMovementType.DEPOSIT, 100, today),
        )
        assertEquals(400, SavingsCalculator.balanceOf(ok))
        assertTrue(SavingsCalculator.neverOverdrawn(ok))

        val bad = listOf(
            movement(SavingsMovementType.WITHDRAWAL, 200, today.minusDays(5)),
            movement(SavingsMovementType.DEPOSIT, 500, today),
        )
        assertEquals(300, SavingsCalculator.balanceOf(bad))
        assertFalse(SavingsCalculator.neverOverdrawn(bad))
    }

    @Test
    fun balanceRefusesToOverflow() {
        assertThrows(ArithmeticException::class.java) {
            SavingsCalculator.balanceOf(
                listOf(
                    movement(SavingsMovementType.DEPOSIT, Long.MAX_VALUE),
                    movement(SavingsMovementType.DEPOSIT, 1),
                ),
            )
        }
    }

    @Test
    fun overviewSplitsByStatusAndTotalsPerCurrencyWithoutArchived() {
        val now = Instant.parse("2026-12-10T10:00:00Z")
        val items = listOf(
            SavingsCalculator.progress(goal(id = 1, target = 100_000, targetDate = today.plusDays(60)), 40_000, today),
            SavingsCalculator.progress(goal(id = 2, target = 50_000), 10_000, today),
            SavingsCalculator.progress(goal(id = 3, target = 20_000, status = GoalStatus.COMPLETED, completedAt = now), 20_000, today),
            SavingsCalculator.progress(goal(id = 4, target = 30_000, status = GoalStatus.ARCHIVED, archivedAt = now), 5_000, today),
            SavingsCalculator.progress(goal(id = 5, target = 1_000, currency = "USD"), 500, today),
        )
        val overview = SavingsCalculator.overview(items)
        assertEquals(listOf(1L, 2L, 5L), overview.activeGoals.map { it.goal.id }) // dated goal first
        assertEquals(listOf(3L), overview.completedGoals.map { it.goal.id })
        assertEquals(listOf(4L), overview.archivedGoals.map { it.goal.id })
        assertEquals(listOf("EGP", "USD"), overview.totals.map { it.currencyCode })
        val egp = overview.totals.first()
        assertEquals(70_000, egp.saved)
        assertEquals(170_000, egp.target)
        assertEquals(3, egp.goalCount)
    }
}
