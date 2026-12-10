package com.esmohamed609.personalfinance.core.domain.savings

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.AccountValidationError
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SavingsUseCasesTest {

    private val now = Instant.parse("2026-12-10T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 10)
    private val ledger = FakeSavingsLedger(TimeProvider { now })
    private val savings = SavingsUseCases.create(
        savingsRepository = ledger,
        accountRepository = ledger.accounts,
        transferEngine = ledger.engine,
        timeProvider = TimeProvider { now },
        zone = { ZoneOffset.UTC },
    )
    private val accountUseCases = AccountUseCases.create(ledger.accounts, AccountHistoryChecker(emptyList()), TimeProvider { now })
    private var keys = 0

    private suspend fun account(name: String, balance: Long, currency: String = "EGP", active: Boolean = true): Long =
        ledger.accounts.createAccount(
            Account(0, name, AccountType.CASH, currency, balance, now, AccountType.CASH.defaultIcon, AccountColor.EMERALD, active),
        )

    private suspend fun goal(name: String = "Emergency Fund", target: String = "1000", currency: String = "EGP"): Long =
        (savings.saveGoal(GoalDraft(name = name, targetAmountText = target, currencyCode = currency, startDate = today.minusDays(30))) as SaveGoalResult.Saved).id

    private suspend fun move(
        goalId: Long,
        type: SavingsMovementType,
        accountId: Long?,
        amount: String,
        key: String = "k${keys++}",
        date: LocalDate = today,
    ) = savings.moveMoney(SavingsMovementDraft(goalId, type, accountId, amount, date, "", key))

    private suspend fun deposit(goalId: Long, accountId: Long, amount: String, key: String = "k${keys++}") =
        move(goalId, SavingsMovementType.DEPOSIT, accountId, amount, key)

    private suspend fun withdraw(goalId: Long, accountId: Long, amount: String, key: String = "k${keys++}") =
        move(goalId, SavingsMovementType.WITHDRAWAL, accountId, amount, key)

    private suspend fun fundOf(goalId: Long) = ledger.getGoal(goalId)!!.fundAccountId

    /** Wallets total (user accounts) plus savings total: must equal the sum of every account. */
    private suspend fun totalWealth(currency: String = "EGP"): Long {
        val wallets = accountUseCases.observeOverview().first().activeAccounts
            .filter { it.account.currencyCode == currency }
            .sumOf { ledger.balance(it.account.id) }
        val saved = savings.observeOverview().first().totals.firstOrNull { it.currencyCode == currency }?.saved ?: 0
        return wallets + saved
    }

    // region Goals

    @Test
    fun creatingAGoalCreatesAHiddenEmptyFundAccount() = runTest {
        val id = goal(target = "5,000.50")
        val goal = ledger.getGoal(id)!!
        assertEquals(500_050L, goal.targetAmount)
        assertEquals(GoalStatus.ACTIVE, goal.status)

        val fund = ledger.accounts.getAccount(goal.fundAccountId)!!
        assertEquals(AccountType.SAVINGS_FUND, fund.type)
        assertEquals(0L, fund.openingBalance)
        assertEquals("EGP", fund.currencyCode)

        // Not listed in Wallets or its totals, so pickers never offer it.
        val overview = accountUseCases.observeOverview().first()
        assertTrue(overview.activeAccounts.none { it.account.id == fund.id })
        assertTrue(overview.totals.isEmpty())
    }

    @Test
    fun goalValidation() = runTest {
        goal(name = "Travel")
        val result = savings.saveGoal(
            GoalDraft(
                name = " travel ",
                targetAmountText = "0",
                startDate = today.plusDays(1),
                targetDate = today,
            ),
        ) as SaveGoalResult.Invalid
        assertEquals(
            setOf(
                SavingsValidationError.NAME_DUPLICATE,
                SavingsValidationError.AMOUNT_NOT_POSITIVE,
                SavingsValidationError.START_DATE_IN_FUTURE,
                SavingsValidationError.TARGET_DATE_BEFORE_START,
            ),
            result.errors,
        )
        val decimals = savings.saveGoal(GoalDraft(name = "X", targetAmountText = "1.234", startDate = today)) as SaveGoalResult.Invalid
        assertEquals(setOf(SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS), decimals.errors)
        val blank = savings.saveGoal(GoalDraft(name = "  ", targetAmountText = "", startDate = today)) as SaveGoalResult.Invalid
        assertEquals(setOf(SavingsValidationError.NAME_BLANK, SavingsValidationError.AMOUNT_BLANK), blank.errors)
    }

    @Test
    fun anArchivedGoalFreesItsName() = runTest {
        val first = goal(name = "Laptop Fund")
        savings.archiveGoal(first)
        assertTrue(savings.saveGoal(GoalDraft(name = "Laptop Fund", targetAmountText = "10", startDate = today)) is SaveGoalResult.Saved)
    }

    @Test
    fun editingUpdatesTheGoalAndItsFundButLocksTheCurrencyOnceMoneyMoved() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal(name = "Laptop", target = "1000")
        val edited = savings.saveGoal(
            GoalDraft(id = id, name = "Laptop Fund", targetAmountText = "2000", currencyCode = "USD", startDate = today, targetDate = today.plusMonths(6)),
        )
        assertTrue(edited is SaveGoalResult.Saved)
        val goal = ledger.getGoal(id)!!
        assertEquals("Laptop Fund", goal.name)
        assertEquals("USD", goal.currencyCode)
        assertEquals("Laptop Fund", ledger.accounts.getAccount(goal.fundAccountId)!!.name)

        // Back to EGP before any money moves, then deposit; now the currency is locked.
        savings.saveGoal(GoalDraft(id = id, name = "Laptop Fund", targetAmountText = "2000", currencyCode = "EGP", startDate = today))
        assertTrue(deposit(id, cash, "10") is SavingsMovementResult.Done)
        val locked = savings.saveGoal(GoalDraft(id = id, name = "Laptop Fund", targetAmountText = "2000", currencyCode = "USD", startDate = today))
        assertEquals(SaveGoalResult.Invalid(setOf(SavingsValidationError.CURRENCY_LOCKED)), locked)
    }

    @Test
    fun loweringTheTargetBelowTheBalanceCompletesTheGoal() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal(target = "1000")
        deposit(id, cash, "600")
        val result = savings.saveGoal(GoalDraft(id = id, name = "Emergency Fund", targetAmountText = "500", startDate = today))
        assertEquals(SaveGoalResult.Saved(id, justCompleted = true), result)
        assertEquals(GoalStatus.COMPLETED, ledger.getGoal(id)!!.status)

        // Raising it again reopens it.
        savings.saveGoal(GoalDraft(id = id, name = "Emergency Fund", targetAmountText = "800", startDate = today))
        assertEquals(GoalStatus.ACTIVE, ledger.getGoal(id)!!.status)
    }

    @Test
    fun deleteOnlyWithoutHistoryAndItRemovesTheFundAccount() = runTest {
        val cash = account("Cash", 100_000)
        val empty = goal(name = "Empty")
        val emptyFund = fundOf(empty)
        assertEquals(DeleteGoalResult.Deleted, savings.deleteGoal(empty))
        assertNull(ledger.getGoal(empty))
        assertNull(ledger.accounts.getAccount(emptyFund))

        val used = goal(name = "Used")
        deposit(used, cash, "10")
        withdraw(used, cash, "10")
        // Balance is zero again, but the history must be kept: archive instead.
        assertEquals(DeleteGoalResult.HasHistory, savings.deleteGoal(used))
        assertNotNull(ledger.getGoal(used))
        assertEquals(DeleteGoalResult.NotFound, savings.deleteGoal(999))
    }

    @Test
    fun archiveAndRestore() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal(target = "100")
        deposit(id, cash, "100")
        assertTrue(savings.archiveGoal(id))
        assertEquals(GoalStatus.ARCHIVED, ledger.getGoal(id)!!.status)
        assertEquals(now, ledger.getGoal(id)!!.archivedAt)
        assertEquals(listOf(id), savings.observeOverview().first().archivedGoals.map { it.goal.id })

        // The fund account stays active: the money is still the user's and still withdrawable.
        assertTrue(ledger.accounts.getAccount(fundOf(id))!!.isActive)

        assertTrue(savings.restoreGoal(id))
        // Restored with its balance at the target, so it comes back completed.
        assertEquals(GoalStatus.COMPLETED, ledger.getGoal(id)!!.status)
        assertNull(ledger.getGoal(id)!!.archivedAt)
    }

    // endregion

    // region Movements and financial rules

    @Test
    fun depositMovesMoneyFromAnAccountIntoTheGoal() = runTest {
        val cash = account("Cash", 50_000)
        val id = goal(target = "1000")
        val result = deposit(id, cash, "125.50") as SavingsMovementResult.Done
        assertEquals(12_550L, result.balanceAfter)
        assertFalse(result.justCompleted)
        assertEquals(50_000L - 12_550, ledger.balance(cash))
        assertEquals(12_550L, ledger.balance(fundOf(id)))

        val row = ledger.transfers.single()
        assertEquals(TransferPurpose.SAVINGS_DEPOSIT, row.purpose)
        assertEquals(cash, row.fromAccountId)
        assertEquals(fundOf(id), row.toAccountId)
    }

    @Test
    fun withdrawalMovesMoneyBackToAnAccount() = runTest {
        val cash = account("Cash", 50_000)
        val bank = account("Bank", 0)
        val id = goal(target = "1000")
        deposit(id, cash, "300")
        val result = withdraw(id, bank, "120") as SavingsMovementResult.Done
        assertEquals(18_000L, result.balanceAfter)
        assertEquals(12_000L, ledger.balance(bank))
        assertEquals(TransferPurpose.SAVINGS_WITHDRAWAL, ledger.transfers.last().purpose)
    }

    @Test
    fun savingsNeverChangeTotalWealthAndAreCountedOnce() = runTest {
        val cash = account("Cash", 100_000)
        val bank = account("Bank", 250_000)
        val emergency = goal(name = "Emergency Fund", target = "2000")
        val travel = goal(name = "Travel Fund", target = "1500")
        val before = totalWealth()
        assertEquals(350_000L, before)

        deposit(emergency, cash, "400")
        deposit(travel, bank, "900")
        withdraw(emergency, bank, "150")
        deposit(emergency, bank, "1.25")

        // Money only changed place: wallets + savings still equals the sum of every account, unchanged.
        assertEquals(before, totalWealth())
        assertEquals(before, ledger.sumOfAllAccounts())
        val totals = savings.observeOverview().first().totals.single()
        assertEquals(25_125L + 90_000L, totals.saved)
        assertEquals(2, totals.goalCount)

        // The accounts overview (Home's total balance) reports the same wealth, funds included once.
        // The fake account repository reports opening balances, so feed it the ledger balances.
        val accountsOverview = accountUseCases.observeOverview.buildOverview(
            ledger.accounts.all.map { AccountWithBalance(it, ledger.balance(it.id)) },
        )
        assertEquals(before, accountsOverview.wealthIn("EGP"))
        assertEquals(25_125L + 90_000L, accountsOverview.savingsFundIn("EGP"))
        assertEquals(before - 115_125L, accountsOverview.totals.single().amount)
    }

    @Test
    fun dashboardSourceReportsEachGoalWithItsLedgerBalance() = runTest {
        val cash = account("Cash", 100_000)
        val laptop = goal(name = "Laptop Fund", target = "800")
        deposit(laptop, cash, "120.50")

        val goals = SavingsDashboardSource(savings.observeOverview).observeGoals().first()
        val progress = goals.single()
        assertEquals("goal:$laptop", progress.key)
        assertEquals("Laptop Fund", progress.name)
        assertEquals(12_050L, progress.saved)
        assertEquals(80_000L, progress.target)
        assertEquals("EGP", progress.currencyCode)
    }

    @Test
    fun savingsMovementsAreTransfersNeverIncomeOrExpense() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        deposit(id, cash, "10")
        withdraw(id, cash, "5")
        // Everything savings wrote is a transfer tagged as savings; nothing else exists to be summed
        // as income or expense, and plain transfers are never mistaken for savings.
        assertTrue(
            ledger.transfers.all {
                it.purpose == TransferPurpose.SAVINGS_DEPOSIT || it.purpose == TransferPurpose.SAVINGS_WITHDRAWAL
            },
        )
    }

    @Test
    fun multipleGoalsAreIndependent() = runTest {
        val cash = account("Cash", 100_000)
        val names = listOf("Emergency Fund", "Travel Fund", "Laptop Fund", "Personal Savings", "Investment Fund")
        val ids = names.map { goal(name = it, target = "500") }
        ids.forEachIndexed { i, id -> deposit(id, cash, "${(i + 1) * 10}") }
        ids.forEachIndexed { i, id -> assertEquals((i + 1) * 1_000L, ledger.balanceOf(id)) }
        withdraw(ids[2], cash, "30")
        assertEquals(0L, ledger.balanceOf(ids[2]))
        assertEquals(listOf(1_000L, 2_000L, 0L, 4_000L, 5_000L), ids.map { ledger.balanceOf(it) })
        assertEquals(5, savings.observeOverview().first().activeGoals.size)
    }

    @Test
    fun cannotWithdrawMoreThanSaved() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        deposit(id, cash, "50")
        val result = withdraw(id, cash, "50.01") as SavingsMovementResult.Invalid
        assertEquals(setOf(SavingsMovementError.EXCEEDS_SAVED), result.errors)
        assertEquals(5_000L, result.available)
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun cannotDepositMoreThanTheAccountHas() = runTest {
        val cash = account("Cash", 1_000)
        val id = goal()
        val result = deposit(id, cash, "10.01") as SavingsMovementResult.Invalid
        assertEquals(setOf(SavingsMovementError.INSUFFICIENT_FUNDS), result.errors)
        assertEquals(1_000L, result.available)
        assertTrue(ledger.transfers.isEmpty())
        assertEquals(1_000L, ledger.balance(cash))
    }

    @Test
    fun retryWithTheSameKeyMovesMoneyOnce() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        val first = deposit(id, cash, "100", key = "form-1") as SavingsMovementResult.Done
        val second = deposit(id, cash, "100", key = "form-1") as SavingsMovementResult.Done
        assertEquals(first.transferId, second.transferId)
        assertEquals(1, ledger.transfers.size)
        assertEquals(10_000L, ledger.balanceOf(id))
        assertEquals(90_000L, ledger.balance(cash))
    }

    @Test
    fun failedTransferChangesNothing() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal(target = "10")
        ledger.ledger.failOnInsert = true
        assertTrue(deposit(id, cash, "10") is SavingsMovementResult.Failed)
        ledger.ledger.failOnInsert = false
        assertEquals(0L, ledger.balanceOf(id))
        assertEquals(100_000L, ledger.balance(cash))
        assertTrue(ledger.transfers.isEmpty())
        assertEquals(GoalStatus.ACTIVE, ledger.getGoal(id)!!.status)
    }

    @Test
    fun aFailedStatusSaveNeverHidesMoneyThatMoved() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal(target = "10")
        // The deposit reaches the target, but saving the COMPLETED status fails.
        ledger.failNextGoalUpdate = true
        val result = deposit(id, cash, "10") as SavingsMovementResult.Done
        assertTrue(result.justCompleted)
        assertEquals(1, ledger.transfers.size)
        assertEquals(GoalStatus.ACTIVE, ledger.getGoal(id)!!.status)

        // Reads settle the status from the balance, so the user still sees it completed...
        assertEquals(listOf(id), savings.observeOverview().first().completedGoals.map { it.goal.id })
        // ...and the next movement stores it.
        deposit(id, cash, "1")
        assertEquals(GoalStatus.COMPLETED, ledger.getGoal(id)!!.status)
    }

    @Test
    fun retryingAWithdrawAllThatAlreadyWentThroughStillSucceeds() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        deposit(id, cash, "40")
        assertTrue(withdraw(id, cash, "40", key = "w") is SavingsMovementResult.Done)
        // The goal is empty now, but the same key is recognised before any balance check.
        assertTrue(withdraw(id, cash, "40", key = "w") is SavingsMovementResult.Done)
        assertEquals(2, ledger.transfers.size)
        assertEquals(100_000L, ledger.balance(cash))
    }

    @Test
    fun theEngineRefusesPlainTransfersIntoOrOutOfAGoalFund() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        val fund = fundOf(id)
        val plainIn = ledger.engine.execute(
            com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest(cash, fund, 100, today, idempotencyKey = "p1"),
        )
        assertEquals(
            com.esmohamed609.personalfinance.core.domain.transfer.TransferResult.Invalid(
                setOf(com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError.PURPOSE_MISMATCH),
            ),
            plainIn,
        )
        // A "deposit" that doesn't end in a fund, or a "withdrawal" that doesn't start from one.
        val other = account("Bank", 0)
        val fakeDeposit = ledger.engine.execute(
            com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest(
                cash, other, 100, today, idempotencyKey = "p2", purpose = TransferPurpose.SAVINGS_DEPOSIT,
            ),
        )
        assertTrue(fakeDeposit is com.esmohamed609.personalfinance.core.domain.transfer.TransferResult.Invalid)
        val fakeWithdrawal = ledger.engine.execute(
            com.esmohamed609.personalfinance.core.domain.transfer.TransferRequest(
                cash, fund, 100, today, idempotencyKey = "p3", purpose = TransferPurpose.SAVINGS_WITHDRAWAL,
            ),
        )
        assertTrue(fakeWithdrawal is com.esmohamed609.personalfinance.core.domain.transfer.TransferResult.Invalid)
        assertTrue(ledger.transfers.isEmpty())
    }

    @Test
    fun movementValidation() = runTest {
        val usd = account("Dollars", 100_000, currency = "USD")
        val archived = account("Old", 100_000, active = false)
        val id = goal()
        assertEquals(
            setOf(SavingsMovementError.CURRENCY_MISMATCH),
            (deposit(id, usd, "1") as SavingsMovementResult.Invalid).errors,
        )
        assertEquals(
            setOf(SavingsMovementError.ACCOUNT_ARCHIVED),
            (deposit(id, archived, "1") as SavingsMovementResult.Invalid).errors,
        )
        assertEquals(
            setOf(SavingsMovementError.ACCOUNT_MISSING, SavingsMovementError.AMOUNT_NOT_POSITIVE),
            (move(id, SavingsMovementType.DEPOSIT, null, "-5") as SavingsMovementResult.Invalid).errors,
        )
        val cash = account("Cash", 100_000)
        assertEquals(
            setOf(SavingsMovementError.DATE_IN_FUTURE),
            (move(id, SavingsMovementType.DEPOSIT, cash, "1", date = today.plusDays(1)) as SavingsMovementResult.Invalid).errors,
        )
        // A goal's own fund, or another goal's fund, is never a valid source.
        val other = goal(name = "Other")
        assertEquals(
            setOf(SavingsMovementError.ACCOUNT_MISSING),
            (deposit(id, fundOf(other), "1") as SavingsMovementResult.Invalid).errors,
        )
        assertEquals(SavingsMovementResult.GoalNotFound, deposit(999, cash, "1"))
        assertTrue(ledger.transfers.isEmpty())
    }

    @Test
    fun archivedGoalsAcceptWithdrawalsButNotDeposits() = runTest {
        val cash = account("Cash", 100_000)
        val id = goal()
        deposit(id, cash, "100")
        savings.archiveGoal(id)
        assertEquals(
            setOf(SavingsMovementError.GOAL_ARCHIVED),
            (deposit(id, cash, "1") as SavingsMovementResult.Invalid).errors,
        )
        assertTrue(withdraw(id, cash, "100") is SavingsMovementResult.Done)
        assertEquals(GoalStatus.ARCHIVED, ledger.getGoal(id)!!.status)
        assertEquals(100_000L, ledger.balance(cash))
    }

    @Test
    fun completionTriggersOnceWhenTheTargetIsCrossed() = runTest {
        val cash = account("Cash", 1_000_000)
        val id = goal(target = "1000")
        assertFalse((deposit(id, cash, "600") as SavingsMovementResult.Done).justCompleted)
        assertTrue((deposit(id, cash, "400") as SavingsMovementResult.Done).justCompleted)
        assertEquals(GoalStatus.COMPLETED, ledger.getGoal(id)!!.status)
        assertEquals(now, ledger.getGoal(id)!!.completedAt)
        // Saving more on a completed goal doesn't celebrate again.
        assertFalse((deposit(id, cash, "50") as SavingsMovementResult.Done).justCompleted)

        // Withdrawing below the target reopens it; reaching it again celebrates again.
        withdraw(id, cash, "200")
        assertEquals(GoalStatus.ACTIVE, ledger.getGoal(id)!!.status)
        assertNull(ledger.getGoal(id)!!.completedAt)
        assertTrue((deposit(id, cash, "150") as SavingsMovementResult.Done).justCompleted)
    }

    @Test
    fun detailsShowHistoryNewestFirstWithTotals() = runTest {
        val cash = account("Cash", 100_000)
        val bank = account("Bank", 0)
        val id = goal(target = "1000")
        move(id, SavingsMovementType.DEPOSIT, cash, "300", date = today.minusDays(2))
        move(id, SavingsMovementType.WITHDRAWAL, bank, "100", date = today.minusDays(1))
        move(id, SavingsMovementType.DEPOSIT, cash, "50", date = today)

        val details = savings.observeGoalDetails(id).first()!!
        assertEquals(
            listOf(SavingsMovementType.DEPOSIT, SavingsMovementType.WITHDRAWAL, SavingsMovementType.DEPOSIT),
            details.movements.map { it.type },
        )
        assertEquals(listOf("Cash", "Bank", "Cash"), details.movements.map { it.accountName })
        assertEquals(35_000L, details.totalDeposited)
        assertEquals(10_000L, details.totalWithdrawn)
        assertEquals(25_000L, details.progress.currentAmount)
        assertEquals(25, details.progress.percent)
        assertEquals(SavingsCalculator.balanceOf(details.movements), details.progress.currentAmount)
        assertTrue(SavingsCalculator.neverOverdrawn(details.movements))

        savings.deleteGoal(goal(name = "Gone"))
        assertNull(savings.observeGoalDetails(999).first())
    }

    // endregion

    // region Fund accounts stay out of user-facing account flows

    @Test
    fun usersCannotCreateOrEditFundAccounts() = runTest {
        val id = goal()
        val create = accountUseCases.saveAccount(AccountDraft(name = "Sneaky", type = AccountType.SAVINGS_FUND, currencyCode = "EGP", openingBalance = 1_000))
        assertEquals(SaveAccountResult.Invalid(setOf(AccountValidationError.TYPE_RESERVED)), create)
        val edit = accountUseCases.saveAccount(
            AccountDraft(id = fundOf(id), name = "Changed", type = AccountType.CASH, currencyCode = "EGP", openingBalance = 1_000),
        )
        assertEquals(SaveAccountResult.Invalid(setOf(AccountValidationError.TYPE_RESERVED)), edit)
        assertEquals(0L, ledger.accounts.getAccount(fundOf(id))!!.openingBalance)
        assertFalse(AccountType.userSelectable.contains(AccountType.SAVINGS_FUND))
    }

    @Test
    fun aUserAccountMayShareAGoalsName() = runTest {
        goal(name = "Travel")
        val result = accountUseCases.saveAccount(AccountDraft(name = "Travel", type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0))
        assertTrue(result is SaveAccountResult.Saved)
    }

    // endregion
}
