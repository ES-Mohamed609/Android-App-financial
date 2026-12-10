package com.esmohamed609.personalfinance.core.domain.budget

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Food
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.Gym
import com.esmohamed609.personalfinance.core.domain.budget.FakeBudgetRepository.Companion.OldHobby
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class BudgetUseCasesTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private var now: Instant = LocalDateTime.of(2026, 12, 10, 12, 0).atZone(cairo).toInstant()
    private val repository = FakeBudgetRepository()
    private val useCases = BudgetUseCases.create(repository, TimeProvider { now }, { cairo })

    private fun moveTo(date: LocalDate) {
        now = date.atTime(12, 0).atZone(cairo).toInstant()
    }

    @Test
    fun create_validatesInput() = runTest {
        val result = useCases.saveBudget(BudgetDraft(categoryId = null, amountText = ""))
        assertEquals(
            SaveBudgetResult.Invalid(setOf(BudgetValidationError.CATEGORY_MISSING, BudgetValidationError.AMOUNT_BLANK)),
            result,
        )
        assertEquals(
            SaveBudgetResult.Invalid(setOf(BudgetValidationError.AMOUNT_NOT_POSITIVE)),
            useCases.saveBudget(BudgetDraft(Food.id, "0")),
        )
        assertEquals(
            SaveBudgetResult.Invalid(setOf(BudgetValidationError.AMOUNT_INVALID)),
            useCases.saveBudget(BudgetDraft(Food.id, "12.345")),
        )
        assertEquals(
            SaveBudgetResult.Invalid(setOf(BudgetValidationError.CATEGORY_ARCHIVED)),
            useCases.saveBudget(BudgetDraft(OldHobby.id, "100")),
        )
        assertTrue(repository.plans.value.isEmpty())
    }

    @Test
    fun create_thenDuplicateIsRejected() = runTest {
        assertEquals(SaveBudgetResult.Saved(Food.id), useCases.saveBudget(BudgetDraft(Food.id, "4,000")))
        val plan = repository.plans.value.single()
        assertEquals(4_000_00L, plan.amount)
        assertEquals(YearMonth.of(2026, 12), plan.effectiveMonth)
        assertEquals(
            SaveBudgetResult.Invalid(setOf(BudgetValidationError.ALREADY_BUDGETED)),
            useCases.saveBudget(BudgetDraft(Food.id, "100")),
        )
    }

    @Test
    fun customCategoriesCanBeBudgeted() = runTest {
        assertEquals(SaveBudgetResult.Saved(Gym.id), useCases.saveBudget(BudgetDraft(Gym.id, "800")))
        val overview = useCases.observeMonth(null).first()
        assertEquals(Gym, overview.items.single().category)
    }

    @Test
    fun editInSameMonth_replacesTheVersion() = runTest {
        useCases.saveBudget(BudgetDraft(Food.id, "4000"))
        useCases.saveBudget(BudgetDraft(Food.id, "4500", isEdit = true))
        assertEquals(4_500_00L, repository.plans.value.single().amount)
    }

    @Test
    fun editInLaterMonth_keepsPreviousMonthsLimit() = runTest {
        useCases.saveBudget(BudgetDraft(Food.id, "4000"))
        moveTo(LocalDate.of(2027, 1, 3))
        useCases.saveBudget(BudgetDraft(Food.id, "5000", isEdit = true))

        val december = useCases.observeMonth(YearMonth.of(2026, 12)).first()
        val january = useCases.observeMonth(null).first()
        assertEquals(4_000_00L, december.items.single().limit)
        assertEquals(5_000_00L, january.items.single().limit)
        assertEquals(4_000_00L, january.items.single().previousLimit)
    }

    @Test
    fun editOfMissingBudget_isNotFound() = runTest {
        assertEquals(SaveBudgetResult.NotFound, useCases.saveBudget(BudgetDraft(Food.id, "10", isEdit = true)))
    }

    @Test
    fun deleteNewBudget_removesRowAndUndoRestoresIt() = runTest {
        useCases.saveBudget(BudgetDraft(Food.id, "4000"))
        val original = repository.plans.value.single()
        val deletion = useCases.deleteBudget(Food.id)!!
        assertTrue(repository.plans.value.isEmpty())
        assertTrue(useCases.undoDeleteBudget(deletion))
        assertEquals(original, repository.plans.value.single())
    }

    @Test
    fun deleteOlderBudget_keepsHistoryAndUndoRemovesMarker() = runTest {
        useCases.saveBudget(BudgetDraft(Food.id, "4000"))
        moveTo(LocalDate.of(2027, 1, 15))
        val deletion = useCases.deleteBudget(Food.id)!!

        assertTrue(useCases.observeMonth(null).first().items.isEmpty())
        assertEquals(4_000_00L, useCases.observeMonth(YearMonth.of(2026, 12)).first().items.single().limit)

        useCases.undoDeleteBudget(deletion)
        assertEquals(1, repository.plans.value.size)
        assertEquals(4_000_00L, useCases.observeMonth(null).first().items.single().limit)
        assertNull(useCases.deleteBudget(Gym.id))
    }

    @Test
    fun spending_respectsMonthBoundariesInDeviceZone() = runTest {
        useCases.saveBudget(BudgetDraft(Food.id, "1000"))
        repository.addExpense(Food.id, 100_00, LocalDate.of(2026, 11, 30))
        repository.addExpense(Food.id, 200_00, LocalDate.of(2026, 12, 1))
        repository.addExpense(Food.id, 300_00, LocalDate.of(2026, 12, 31))
        repository.addExpense(Food.id, 400_00, LocalDate.of(2027, 1, 1))

        val item = useCases.observeMonth(null).first().items.single()
        assertEquals(500_00L, item.spent)
        assertEquals(100_00L, item.previousSpent)
        assertEquals(BudgetAlertLevel.HALF, item.alertLevel)
    }

    @Test
    fun currentMonth_followsDeviceTimeZone() = runTest {
        // 23:30 on Nov 30 in UTC is already Dec 1 in Cairo (UTC+2).
        now = LocalDateTime.of(2026, 11, 30, 23, 30).toInstant(ZoneOffset.UTC)
        assertEquals(YearMonth.of(2026, 12), useCases.clock.currentMonth())
    }

    @Test
    fun observeToday_rollsOverAtLocalMidnight() = runTest {
        now = LocalDateTime.of(2026, 12, 31, 23, 59, 59).atZone(cairo).toInstant()
        val clock = BudgetClock({ now }, { cairo })
        val days = mutableListOf<LocalDate>()
        // The fake time provider is moved forward when the flow asks how long to wait.
        val job = backgroundScope.launch {
            clock.observeToday().take(2).toList(days)
        }
        testScheduler.runCurrent()
        now = LocalDateTime.of(2027, 1, 1, 0, 0, 1).atZone(cairo).toInstant()
        testScheduler.advanceTimeBy(2_000)
        testScheduler.runCurrent()
        job.join()
        assertEquals(listOf(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1)), days)
    }
}
