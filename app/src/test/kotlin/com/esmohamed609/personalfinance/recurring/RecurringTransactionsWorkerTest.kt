package com.esmohamed609.personalfinance.recurring

import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.esmohamed609.personalfinance.FinanceApplication
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringRuleDraft
import com.esmohamed609.personalfinance.core.domain.recurring.SaveRecurringRuleResult
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The WorkManager worker records due dates once, however many times it runs. */
@RunWith(RobolectricTestRunner::class)
class RecurringTransactionsWorkerTest {

    private val app: FinanceApplication = ApplicationProvider.getApplicationContext()

    @Test
    fun workerRecordsMissedDatesOnceAcrossRuns() = runBlocking {
        val container = app.container
        val account = container.accountUseCases.saveAccount(
            AccountDraft(name = "Bank", type = AccountType.BANK_ACCOUNT, currencyCode = "EGP", openingBalance = 0),
        ) as SaveAccountResult.Saved
        val salaryCategory = container.incomeUseCases.observeCategories().first().first()
        val today = LocalDate.now()
        val saved = container.recurringUseCases.saveRule(
            RecurringRuleDraft(
                name = "Salary", kind = RecurringKind.SALARY, type = RecurringType.INCOME, amountText = "100",
                accountId = account.id, categoryId = salaryCategory.id, unit = FrequencyUnit.WEEK, interval = 1,
                startDate = today.minusWeeks(3), endDate = null,
            ),
        )
        val ruleId = (saved as SaveRecurringRuleResult.Saved).id

        repeat(3) {
            val worker = TestListenableWorkerBuilder<RecurringTransactionsWorker>(app).build()
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
        }

        val occurrences = container.recurringUseCases.observeOccurrences(ruleId).first()
        assertEquals(4, occurrences.size)
        assertEquals(4, container.incomeUseCases.observeIncome(flowOf(IncomeFilter())).first().items.size)
        assertEquals(today.plusWeeks(1), container.recurringUseCases.observeRules().first().single().rule.nextExecutionDate)
    }
}
