package com.esmohamed609.personalfinance.core.domain.recurring

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.FakeAccountRepository
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RecurringUseCasesTest {

    private val store = FakeRecurringStore()
    private val accounts = FakeAccountRepository()
    private val today = LocalDate.parse("2026-12-10")
    private val timeProvider = TimeProvider { today.atTime(9, 0).toInstant(ZoneOffset.UTC) }
    private lateinit var useCases: RecurringUseCases
    private var activeId = 0L
    private var archivedId = 0L

    @Before
    fun setUp() = runBlocking {
        fun account(name: String, active: Boolean) = Account(
            id = 0, name = name, type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0,
            createdAt = timeProvider.now(), icon = AccountIcon.entries.first(), color = AccountColor.entries.first(),
            isActive = active,
        )
        activeId = accounts.createAccount(account("Cash", true))
        archivedId = accounts.createAccount(account("Old", false))
        useCases = RecurringUseCases.create(
            store, accounts, store, store, store, timeProvider = timeProvider, zone = { ZoneOffset.UTC },
        )
    }

    private fun draft(
        name: String = "Netflix",
        amount: String = "250",
        accountId: Long? = activeId,
        categoryId: Long? = 10,
        interval: Int? = 1,
        start: LocalDate = today,
        end: LocalDate? = null,
    ) = RecurringRuleDraft(
        name = name, kind = RecurringKind.SUBSCRIPTION, type = RecurringType.EXPENSE, amountText = amount,
        accountId = accountId, categoryId = categoryId, unit = FrequencyUnit.MONTH, interval = interval,
        startDate = start, endDate = end,
    )

    private suspend fun errorsOf(draft: RecurringRuleDraft): Set<RecurringValidationError> =
        (useCases.saveRule(draft) as SaveRecurringRuleResult.Invalid).errors

    @Test
    fun validRuleIsSavedWithTheAccountCurrencyAndStartAsNextDate() = runTest {
        val id = (useCases.saveRule(draft(start = today.plusDays(3))) as SaveRecurringRuleResult.Saved).id
        val rule = store.getRule(id)!!
        assertEquals(25_000L, rule.amount)
        assertEquals("EGP", rule.currencyCode)
        assertEquals(today.plusDays(3), rule.nextExecutionDate)
        assertEquals(RecurringStatus.ACTIVE, rule.status)
    }

    @Test
    fun rejectsInvalidFields() = runTest {
        assertEquals(setOf(RecurringValidationError.NAME_BLANK), errorsOf(draft(name = " ")))
        assertEquals(setOf(RecurringValidationError.AMOUNT_BLANK), errorsOf(draft(amount = "")))
        assertEquals(setOf(RecurringValidationError.AMOUNT_INVALID), errorsOf(draft(amount = "12.345")))
        assertEquals(setOf(RecurringValidationError.AMOUNT_NOT_POSITIVE), errorsOf(draft(amount = "0")))
        assertEquals(setOf(RecurringValidationError.ACCOUNT_MISSING), errorsOf(draft(accountId = null)))
        assertEquals(setOf(RecurringValidationError.ACCOUNT_ARCHIVED), errorsOf(draft(accountId = archivedId)))
        // An income category id is not valid for an expense rule.
        assertEquals(setOf(RecurringValidationError.CATEGORY_MISSING), errorsOf(draft(categoryId = 1)))
        assertEquals(setOf(RecurringValidationError.INTERVAL_INVALID), errorsOf(draft(interval = 0)))
        assertEquals(setOf(RecurringValidationError.INTERVAL_INVALID), errorsOf(draft(interval = null)))
        assertEquals(setOf(RecurringValidationError.END_BEFORE_START), errorsOf(draft(end = today.minusDays(1))))
        assertEquals(setOf(RecurringValidationError.START_TOO_OLD), errorsOf(draft(start = today.minusYears(2))))
    }

    @Test
    fun deleteOnlyWorksWithoutHistory() = runTest {
        val unused = (useCases.saveRule(draft(start = today.plusDays(1))) as SaveRecurringRuleResult.Saved).id
        assertEquals(DeleteRecurringRuleResult.Deleted, useCases.deleteRule(unused))

        store.openingBalances[activeId] = 1_000_00
        val used = (useCases.saveRule(draft()) as SaveRecurringRuleResult.Saved).id
        useCases.processor.runDue()
        assertEquals(DeleteRecurringRuleResult.HasHistory, useCases.deleteRule(used))
    }

    @Test
    fun endingKeepsHistoryAndStopsFutureDates() = runTest {
        store.openingBalances[activeId] = 1_000_00
        val id = (useCases.saveRule(draft(start = today.minusMonths(1))) as SaveRecurringRuleResult.Saved).id
        useCases.processor.runDue()
        assertTrue(useCases.endRule(id))
        assertEquals(RecurringStatus.ENDED, store.getRule(id)!!.status)
        assertEquals(2, store.occurrences.size)
    }

    @Test
    fun accountsWithRulesAreArchiveOnly() = runTest {
        useCases.saveRule(draft())
        assertEquals(1, RecurringAccountHistorySource(store).recordCount(activeId))
    }
}
