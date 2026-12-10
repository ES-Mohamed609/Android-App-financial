package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RecurringTransactionProcessorTest {

    private val store = FakeRecurringStore()
    private val accounts = FakeAccountRepository()
    private var today = LocalDate.parse("2026-12-10")
    private val timeProvider = TimeProvider { today.atTime(9, 0).toInstant(ZoneOffset.UTC) }
    private var runRequests = 0
    private lateinit var useCases: RecurringUseCases
    private var accountId = 0L

    @Before
    fun setUp() = runBlocking {
        accountId = accounts.createAccount(
            Account(
                id = 0, name = "Bank", type = AccountType.BANK_ACCOUNT, currencyCode = "EGP", openingBalance = 0,
                createdAt = timeProvider.now(), icon = AccountIcon.entries.first(), color = AccountColor.entries.first(),
                isActive = true,
            ),
        )
        useCases = RecurringUseCases.create(
            repository = store, accounts = accounts, categories = store, poster = store, runner = store,
            runRequester = { runRequests++ }, timeProvider = timeProvider, zone = { ZoneOffset.UTC },
        )
    }

    private fun d(text: String) = LocalDate.parse(text)

    private suspend fun createRule(
        type: RecurringType = RecurringType.INCOME,
        amount: String = "1000",
        start: LocalDate = today,
        end: LocalDate? = null,
        unit: FrequencyUnit = FrequencyUnit.MONTH,
        interval: Int = 1,
    ): Long {
        val result = useCases.saveRule(
            RecurringRuleDraft(
                name = if (type == RecurringType.INCOME) "Salary" else "Internet",
                kind = if (type == RecurringType.INCOME) RecurringKind.SALARY else RecurringKind.BILL,
                type = type,
                amountText = amount,
                accountId = accountId,
                categoryId = if (type == RecurringType.INCOME) 1L else 10L,
                unit = unit,
                interval = interval,
                startDate = start,
                endDate = end,
            ),
        )
        return (result as SaveRecurringRuleResult.Saved).id
    }

    @Test
    fun postsTodaysOccurrenceOnceAndAdvances() = runTest {
        val id = createRule()
        val summary = useCases.processor.runDue()

        assertEquals(1, summary.posted)
        assertEquals(1, store.transactions.size)
        assertEquals(d("2027-01-10"), store.getRule(id)!!.nextExecutionDate)
        val occurrence = store.occurrences.single()
        assertEquals(OccurrenceStatus.POSTED, occurrence.status)
        assertEquals("recurring:$id:2026-12-10", occurrence.idempotencyKey)
        assertEquals(store.transactions.single().id, occurrence.transactionId)
        assertEquals(100_000L, store.transactions.single().request.amount)
    }

    @Test
    fun reopeningTheAppNeverDuplicates() = runTest {
        createRule()
        repeat(5) { useCases.processor.runDue() }
        assertEquals(1, store.transactions.size)
        assertEquals(1, store.occurrences.size)
    }

    @Test
    fun missedDatesAreCaughtUpInOrder() = runTest {
        val id = createRule(start = d("2026-08-31"))
        useCases.processor.runDue()

        assertEquals(
            listOf("2026-08-31", "2026-09-30", "2026-10-31", "2026-11-30").map(::d),
            store.transactions.map { it.request.date },
        )
        assertEquals(d("2026-12-31"), store.getRule(id)!!.nextExecutionDate)
    }

    @Test
    fun appClosedForMonthsCatchesUpWhenReopened() = runTest {
        createRule(start = d("2026-12-01"))
        useCases.processor.runDue()
        assertEquals(1, store.transactions.size)

        today = d("2027-04-15")
        useCases.processor.runDue()
        assertEquals(
            listOf("2026-12-01", "2027-01-01", "2027-02-01", "2027-03-01", "2027-04-01").map(::d),
            store.transactions.map { it.request.date },
        )
        useCases.processor.runDue()
        assertEquals(5, store.transactions.size)
    }

    @Test
    fun futureRulesWaitForTheirStartDate() = runTest {
        createRule(start = d("2026-12-25"))
        useCases.processor.runDue()
        assertTrue(store.transactions.isEmpty())
        today = d("2026-12-25")
        useCases.processor.runDue()
        assertEquals(1, store.transactions.size)
    }

    @Test
    fun endDateStopsTheRuleAndMarksItEnded() = runTest {
        val id = createRule(start = d("2026-10-10"), end = d("2026-11-10"))
        useCases.processor.runDue()
        assertEquals(2, store.transactions.size)
        assertNull(store.getRule(id)!!.nextExecutionDate)
        assertEquals(RecurringStatus.ENDED, store.getRule(id)!!.status)
    }

    @Test
    fun crashMidTransactionLeavesNothingAndTheRetryPostsOnce() = runTest {
        val id = createRule()
        store.crashAfterPostOnce = true
        runCatching { useCases.processor.runDue() }

        assertTrue("the half-written transaction was rolled back", store.transactions.isEmpty())
        assertTrue(store.occurrences.isEmpty())
        assertEquals(today, store.getRule(id)!!.nextExecutionDate)

        useCases.processor.runDue()
        assertEquals(1, store.transactions.size)
        assertEquals(1, store.occurrences.size)
    }

    @Test
    fun anExistingOccurrenceIsNotPostedAgain() = runTest {
        // Simulates a rule whose next date was moved back onto a handled date (e.g. restored data).
        val id = createRule()
        useCases.processor.runDue()
        store.updateRule(store.getRule(id)!!.copy(nextExecutionDate = today))

        val summary = useCases.processor.runDue()
        assertEquals(1, summary.alreadyHandled)
        assertEquals(1, store.transactions.size)
        assertEquals(d("2027-01-10"), store.getRule(id)!!.nextExecutionDate)
    }

    @Test
    fun concurrentRunsDoNotDuplicate() = runTest {
        createRule(start = d("2026-06-10"))
        (1..4).map { async { useCases.processor.runDue() } }.awaitAll()
        assertEquals(7, store.transactions.size)
        assertEquals(store.transactions.map { it.request.date }.distinct().size, store.transactions.size)
    }

    @Test
    fun insufficientBalanceRecordsNothingAndCanBeRetried() = runTest {
        store.openingBalances[accountId] = 50_00
        val id = createRule(type = RecurringType.EXPENSE, amount = "120")

        val summary = useCases.processor.runDue()
        assertEquals(1, summary.insufficientBalance)
        assertTrue(store.transactions.isEmpty())
        assertEquals(50_00, store.balance(accountId))
        val occurrence = store.occurrences.single()
        assertEquals(OccurrenceStatus.INSUFFICIENT_BALANCE, occurrence.status)
        // The rule keeps running.
        assertEquals(RecurringStatus.ACTIVE, store.getRule(id)!!.status)
        assertEquals(d("2027-01-10"), store.getRule(id)!!.nextExecutionDate)

        val stillShort = useCases.retryOccurrence(occurrence.id)
        assertTrue(stillShort is RetryOccurrenceResult.StillInsufficient)

        store.openingBalances[accountId] = 500_00
        assertTrue(useCases.retryOccurrence(occurrence.id) is RetryOccurrenceResult.Posted)
        assertEquals(RetryOccurrenceResult.AlreadyPosted, useCases.retryOccurrence(occurrence.id))
        assertEquals(1, store.transactions.size)
        assertEquals(d("2026-12-10"), store.transactions.single().request.date)
        assertEquals(OccurrenceStatus.POSTED, store.occurrences.single().status)
        assertEquals(380_00, store.balance(accountId))
    }

    @Test
    fun incomeIsNeverBlockedByBalance() = runTest {
        store.openingBalances[accountId] = -10_00
        createRule(type = RecurringType.INCOME, amount = "5")
        assertEquals(1, useCases.processor.runDue().posted)
    }

    @Test
    fun unavailableAccountFailsOnceAndPausesTheRule() = runTest {
        val id = createRule(start = d("2026-09-10"))
        store.unavailableAccounts += accountId
        val summary = useCases.processor.runDue()

        assertEquals(1, summary.failed)
        assertEquals(OccurrenceStatus.FAILED, store.occurrences.single().status)
        assertEquals(RecurringStatus.PAUSED, store.getRule(id)!!.status)
        assertTrue(store.transactions.isEmpty())
    }

    @Test
    fun pausedRulesSkipDatesAndResumeFromToday() = runTest {
        val id = createRule(start = d("2026-12-10"), unit = FrequencyUnit.DAY)
        useCases.processor.runDue()
        assertTrue(useCases.setPaused(id, paused = true))

        today = d("2026-12-20")
        useCases.processor.runDue()
        assertEquals(1, store.transactions.size)

        assertTrue(useCases.setPaused(id, paused = false))
        assertEquals(d("2026-12-20"), store.getRule(id)!!.nextExecutionDate)
        useCases.processor.runDue()
        assertEquals(listOf(d("2026-12-10"), d("2026-12-20")), store.transactions.map { it.request.date })
    }

    @Test
    fun editingAmountAppliesToFutureDatesOnly() = runTest {
        val id = createRule(start = d("2026-11-10"))
        useCases.processor.runDue()
        val rule = store.getRule(id)!!
        useCases.saveRule(
            RecurringRuleDraft(
                id = id, name = rule.name, kind = rule.kind, type = rule.type, amountText = "1500",
                accountId = accountId, categoryId = rule.categoryId, unit = FrequencyUnit.MONTH, interval = 1,
                startDate = rule.startDate, endDate = null,
            ),
        )
        assertEquals(d("2027-01-10"), store.getRule(id)!!.nextExecutionDate)
        today = d("2027-01-10")
        useCases.processor.runDue()
        assertEquals(listOf(100_000L, 100_000L, 150_000L), store.transactions.map { it.request.amount })
    }

    @Test
    fun editingTheScheduleDoesNotRepeatOrBackfill() = runTest {
        val id = createRule(start = d("2026-11-01"))
        useCases.processor.runDue() // 1 Nov, 1 Dec
        val rule = store.getRule(id)!!
        // Move to the 5th from 5 Nov: 5 Nov and 5 Dec are after the last handled date (1 Dec) only for 5 Dec.
        useCases.saveRule(
            RecurringRuleDraft(
                id = id, name = rule.name, kind = rule.kind, type = rule.type, amountText = "1000",
                accountId = accountId, categoryId = rule.categoryId, unit = FrequencyUnit.MONTH, interval = 1,
                startDate = d("2026-11-05"), endDate = null,
            ),
        )
        assertEquals(d("2026-12-10"), today)
        // min(old next = 1 Jan, today = 10 Dec) => no date before 10 Dec under the new schedule.
        assertEquals(d("2027-01-05"), store.getRule(id)!!.nextExecutionDate)
        useCases.processor.runDue()
        assertEquals(2, store.transactions.size)
    }

    @Test
    fun runLimitStopsAndTheNextRunContinues() = runTest {
        val processor = RecurringTransactionProcessor(
            store, store, store, RecurringClock(timeProvider) { ZoneOffset.UTC }, maxOccurrencesPerRun = 10,
        )
        createRule(start = d("2026-11-10"), unit = FrequencyUnit.DAY)
        val first = processor.runDue()
        assertTrue(first.hasMore)
        assertEquals(10, store.transactions.size)
        while (processor.runDue().hasMore) Unit
        assertEquals(31, store.transactions.size)
        assertFalse(processor.runDue().hasMore)
    }

    @Test
    fun savingAndResumingAskForABackgroundRun() = runTest {
        val id = createRule()
        assertEquals(1, runRequests)
        useCases.setPaused(id, true)
        useCases.setPaused(id, false)
        assertEquals(2, runRequests)
    }
}
