package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.DefaultCategories
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Entertainment
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Food
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Gym
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.OldHobby
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Shopping
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Transportation
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import com.esmohamed609.personalfinance.core.model.budget.BudgetPeriod
import com.esmohamed609.personalfinance.core.model.budget.BudgetPlan
import com.esmohamed609.personalfinance.core.model.budget.CategorySpending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class BudgetCalculatorTest {

    private val dec = YearMonth.of(2026, 12)

    private fun plan(categoryId: Long, month: YearMonth, egp: Long, removed: Boolean = false, currency: String = "EGP") =
        BudgetPlan(0, categoryId, month, egp * 100, currency, removed, Instant.EPOCH, Instant.EPOCH)

    private fun spent(categoryId: Long, egp: Long, currency: String = "EGP") = CategorySpending(categoryId, currency, egp * 100)

    @Test
    fun alertLevel_reachesEachThresholdExactly() {
        val limit = 4_000_00L
        assertNull(BudgetCalculator.alertLevel(1_999_99, limit))
        assertEquals(BudgetAlertLevel.HALF, BudgetCalculator.alertLevel(2_000_00, limit))
        assertEquals(BudgetAlertLevel.HALF, BudgetCalculator.alertLevel(2_999_99, limit))
        assertEquals(BudgetAlertLevel.THREE_QUARTERS, BudgetCalculator.alertLevel(3_000_00, limit))
        assertEquals(BudgetAlertLevel.THREE_QUARTERS, BudgetCalculator.alertLevel(3_599_99, limit))
        assertEquals(BudgetAlertLevel.NINETY, BudgetCalculator.alertLevel(3_600_00, limit))
        assertEquals(BudgetAlertLevel.NINETY, BudgetCalculator.alertLevel(3_999_99, limit))
        assertEquals(BudgetAlertLevel.EXCEEDED, BudgetCalculator.alertLevel(4_000_00, limit))
        assertEquals(BudgetAlertLevel.EXCEEDED, BudgetCalculator.alertLevel(9_000_00, limit))
    }

    @Test
    fun alertLevel_usesExactArithmeticForOddLimits() {
        // 75% of 3 piasters is 2.25, so 2 is below and 3 is the full budget.
        assertEquals(BudgetAlertLevel.HALF, BudgetCalculator.alertLevel(2, 3))
        assertEquals(BudgetAlertLevel.EXCEEDED, BudgetCalculator.alertLevel(3, 3))
        // Huge values don't overflow.
        assertEquals(BudgetAlertLevel.HALF, BudgetCalculator.alertLevel(Long.MAX_VALUE / 2, Long.MAX_VALUE - 1))
    }

    @Test
    fun percentUsed_roundsDownSoHundredMeansReached() {
        assertEquals(99, BudgetCalculator.percentUsed(3_999_99, 4_000_00))
        assertEquals(100, BudgetCalculator.percentUsed(4_000_00, 4_000_00))
        assertEquals(150, BudgetCalculator.percentUsed(6_000_00, 4_000_00))
        assertEquals(0, BudgetCalculator.percentUsed(0, 4_000_00))
    }

    @Test
    fun changePercent_isNullWithoutPreviousSpending() {
        assertNull(BudgetCalculator.changePercent(100, 0))
        assertEquals(25, BudgetCalculator.changePercent(125, 100))
        assertEquals(-50, BudgetCalculator.changePercent(50, 100))
        assertEquals(1, BudgetCalculator.changePercent(1005, 1000)) // 0.5 rounds half up
    }

    @Test
    fun plansFor_usesLatestVersionNotAfterTheMonth() {
        val plans = listOf(
            plan(Food.id, YearMonth.of(2026, 10), 3_000),
            plan(Food.id, dec, 4_000),
            plan(Shopping.id, YearMonth.of(2026, 9), 1_500),
            plan(Shopping.id, YearMonth.of(2026, 11), 0, removed = true),
        )
        assertEquals(3_000_00L, BudgetCalculator.plansFor(plans, YearMonth.of(2026, 11))[Food.id]?.amount)
        assertEquals(4_000_00L, BudgetCalculator.plansFor(plans, dec)[Food.id]?.amount)
        assertEquals(4_000_00L, BudgetCalculator.plansFor(plans, YearMonth.of(2027, 3))[Food.id]?.amount)
        assertNull(BudgetCalculator.plansFor(plans, YearMonth.of(2026, 9))[Food.id])
        assertEquals(1_500_00L, BudgetCalculator.plansFor(plans, YearMonth.of(2026, 10))[Shopping.id]?.amount)
        assertNull(BudgetCalculator.plansFor(plans, dec)[Shopping.id])
    }

    @Test
    fun period_coversWholeCalendarMonthIncludingLeapDay() {
        val feb = BudgetPeriod(YearMonth.of(2028, 2))
        assertEquals(LocalDate.of(2028, 2, 1), feb.start)
        assertEquals(LocalDate.of(2028, 2, 29), feb.end)
        assertTrue(LocalDate.of(2028, 2, 29) in feb)
        assertFalse(LocalDate.of(2028, 3, 1) in feb)
        assertFalse(LocalDate.of(2028, 1, 31) in feb)
        assertEquals(YearMonth.of(2025, 12), BudgetPeriod(YearMonth.of(2026, 1)).previous.month)
    }

    @Test
    fun overview_computesStatusTotalsAlertsAndComparison() {
        val plans = listOf(
            plan(Food.id, YearMonth.of(2026, 11), 3_500),
            plan(Food.id, dec, 4_000),
            plan(Transportation.id, dec, 2_000),
            plan(Shopping.id, dec, 1_500),
            plan(Entertainment.id, dec, 1_000),
        )
        val overview = BudgetCalculator.overview(
            month = dec,
            today = LocalDate.of(2026, 12, 10),
            plans = plans,
            categories = DefaultCategories,
            spending = listOf(spent(Food.id, 3_000), spent(Transportation.id, 500), spent(Entertainment.id, 1_200), spent(Gym.id, 900)),
            previousSpending = listOf(spent(Food.id, 2_400), spent(Shopping.id, 300)),
        )

        assertEquals(listOf(Entertainment, Food, Transportation, Shopping), overview.items.map { it.category })
        val food = overview.items.first { it.category == Food }
        assertEquals(1_000_00L, food.remaining)
        assertEquals(75, food.percentUsed)
        assertEquals(BudgetAlertLevel.THREE_QUARTERS, food.alertLevel)
        assertEquals(2_400_00L, food.previousSpent)
        assertEquals(3_500_00L, food.previousLimit)
        assertEquals(25, food.changeFromPrevious)

        val entertainment = overview.items.first { it.category == Entertainment }
        assertEquals(-200_00L, entertainment.remaining)
        assertTrue(entertainment.isExceeded)

        val shopping = overview.items.first { it.category == Shopping }
        assertEquals(-100, shopping.changeFromPrevious)
        assertNull(shopping.alertLevel)

        val total = overview.totals.single()
        assertEquals(8_500_00L, total.limit)
        assertEquals(4_700_00L, total.spent) // Gym has no budget, so its 900 is not counted
        assertEquals(55, total.percentUsed)
        assertEquals(BudgetAlertLevel.HALF, total.alertLevel)

        assertEquals(listOf(Entertainment, Food), overview.alerts.map { it.category })
        // Unbudgeted active categories can get a budget; archived ones can't.
        assertEquals(listOf(Gym), overview.availableCategories)
        assertTrue(OldHobby !in overview.availableCategories)
        assertEquals(22, overview.daysLeft)
        assertTrue(overview.isEditable)
    }

    @Test
    fun overview_onlyCountsSpendingInTheBudgetCurrency() {
        val overview = BudgetCalculator.overview(
            month = dec,
            today = LocalDate.of(2026, 12, 1),
            plans = listOf(plan(Food.id, dec, 4_000), plan(Gym.id, dec, 50, currency = "USD")),
            categories = DefaultCategories,
            spending = listOf(spent(Food.id, 1_000), spent(Food.id, 30, "USD"), spent(Gym.id, 20, "USD")),
            previousSpending = emptyList(),
        )
        assertEquals(1_000_00L, overview.items.first { it.category == Food }.spent)
        assertEquals(listOf("EGP", "USD"), overview.totals.map { it.currencyCode })
        assertEquals(20_00L, overview.totals[1].spent)
    }

    @Test
    fun overview_ofPastMonthIsReadOnly() {
        val overview = BudgetCalculator.overview(
            YearMonth.of(2026, 11), LocalDate.of(2026, 12, 1), emptyList(), DefaultCategories, emptyList(), emptyList(),
        )
        assertFalse(overview.isEditable)
        assertEquals(0, overview.daysLeft)
        assertTrue(overview.items.isEmpty())
    }
}
