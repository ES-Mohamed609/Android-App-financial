package com.esmohamed609.personalfinance.core.domain.transfer

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardCalculator
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.random.Random

/**
 * Financial consistency suite for the transfer engine: every rule in docs/financial-rules.md that
 * concerns transfers has at least one test here. The Room-backed twin in core:data repeats the
 * critical cases against real SQLite.
 */
class TransferEngineConsistencyTest {

    private val today = LocalDate.of(2026, 12, 10)
    private val now = Instant.parse("2026-12-10T12:00:00Z")
    private lateinit var ledger: FakeLedger
    private lateinit var engine: TransferEngine

    @Before
    fun setUp() {
        ledger = FakeLedger()
        engine = TransferEngine(
            transfers = ledger.repository,
            accounts = ledger.accounts,
            balances = ledger.balances,
            runner = ledger.runner,
            timeProvider = TimeProvider { now },
            zone = { ZoneOffset.UTC },
        )
    }

    private var keys = 0

    private fun request(from: Long?, to: Long?, amount: Long, key: String = "k${keys++}", date: LocalDate = today, notes: String = "") =
        TransferRequest(from, to, amount, date, notes, key)

    // Rules 1, 2 and 5: debit the source, credit the destination, preserve the total.

    @Test
    fun transferMovesMoneyAndPreservesTotal() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 50_00)
        val totalBefore = ledger.total()

        val result = engine.execute(request(cash, bank, 30_00, notes = "  rent share  "))

        val transfer = (result as TransferResult.Executed).transfer
        assertEquals(70_00L, ledger.balanceOf(cash))
        assertEquals(80_00L, ledger.balanceOf(bank))
        assertEquals(totalBefore, ledger.total())
        assertEquals("EGP", transfer.currencyCode)
        assertEquals("rent share", transfer.notes)
        assertEquals(TransferPurpose.TRANSFER, transfer.purpose)
        assertEquals(now, transfer.createdAt)
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun movingTheWholeBalanceLeavesExactlyZero() = runTest {
        val cash = ledger.account("Cash", 123_45)
        val bank = ledger.account("Bank", 0)

        assertTrue(engine.execute(request(cash, bank, 123_45)) is TransferResult.Executed)

        assertEquals(0L, ledger.balanceOf(cash))
        assertEquals(123_45L, ledger.balanceOf(bank))
    }

    @Test
    fun smallestUnitsAreExact() = runTest {
        val cash = ledger.account("Cash", 1_00)
        val bank = ledger.account("Bank", 0)
        repeat(100) { assertTrue(engine.execute(request(cash, bank, 1)) is TransferResult.Executed) }
        assertEquals(0L, ledger.balanceOf(cash))
        assertEquals(1_00L, ledger.balanceOf(bank))
    }

    // Insufficient balance policy.

    @Test
    fun insufficientBalanceIsRejectedWithoutWriting() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)

        val result = engine.execute(request(cash, bank, 100_01))

        assertEquals(TransferResult.InsufficientFunds(accountId = cash, available = 100_00, required = 100_01), result)
        assertEquals(100_00L, ledger.balanceOf(cash))
        assertEquals(0L, ledger.balanceOf(bank))
        assertTrue(ledger.transfers.isEmpty())
    }

    @Test
    fun emptyAccountCannotSend() = runTest {
        val cash = ledger.account("Cash", 0)
        val bank = ledger.account("Bank", 10_00)
        assertTrue(engine.execute(request(cash, bank, 1)) is TransferResult.InsufficientFunds)
    }

    @Test
    fun negativeAccountCanReceiveButNotSend() = runTest {
        val overdrawn = ledger.account("Card", -50_00)
        val bank = ledger.account("Bank", 100_00)

        assertTrue(engine.execute(request(bank, overdrawn, 20_00)) is TransferResult.Executed)
        assertEquals(-30_00L, ledger.balanceOf(overdrawn))
        assertTrue(engine.execute(request(overdrawn, bank, 1)) is TransferResult.InsufficientFunds)
        assertEquals(-30_00L, ledger.balanceOf(overdrawn))
    }

    @Test
    fun balanceIncludesIncomeAndExpenses() = runTest {
        val cash = ledger.account("Cash", 10_00)
        val bank = ledger.account("Bank", 0)
        ledger.otherMovements[cash] = 40_00 // e.g. +60 income, −20 expenses

        assertTrue(engine.execute(request(cash, bank, 50_00)) is TransferResult.Executed)
        assertTrue(engine.execute(request(cash, bank, 1)) is TransferResult.InsufficientFunds)
    }

    // Rule 9: no duplicate execution.

    @Test
    fun sameKeyExecutesOnce() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)

        val first = engine.execute(request(cash, bank, 10_00, key = "form-1")) as TransferResult.Executed
        val second = engine.execute(request(cash, bank, 10_00, key = "form-1"))
        val third = engine.execute(request(cash, bank, 99_00, key = "form-1"))

        assertEquals(TransferResult.Duplicate(first.transfer), second)
        assertEquals(TransferResult.Duplicate(first.transfer), third)
        assertEquals(1, ledger.transfers.size)
        assertEquals(90_00L, ledger.balanceOf(cash))
        assertEquals(10_00L, ledger.balanceOf(bank))
    }

    @Test
    fun keyIsTrimmedBeforeTheLookup() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        engine.execute(request(cash, bank, 10_00, key = "recurring:1:2026-12-01"))
        assertTrue(engine.execute(request(cash, bank, 10_00, key = " recurring:1:2026-12-01 ")) is TransferResult.Duplicate)
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun differentKeysAreDifferentTransfers() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        engine.execute(request(cash, bank, 10_00, key = "a"))
        engine.execute(request(cash, bank, 10_00, key = "b"))
        assertEquals(2, ledger.transfers.size)
        assertEquals(80_00L, ledger.balanceOf(cash))
    }

    @Test
    fun blankOrHugeKeyIsInvalid() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.IDEMPOTENCY_KEY_INVALID)),
            engine.execute(request(cash, bank, 1, key = "  ")),
        )
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.IDEMPOTENCY_KEY_INVALID)),
            engine.execute(request(cash, bank, 1, key = "x".repeat(TransferEngine.MAX_KEY_LENGTH + 1))),
        )
        assertTrue(ledger.transfers.isEmpty())
    }

    // Rules 6 and 7: atomic writes, incomplete transfers rolled back.

    @Test
    fun databaseFailureRollsBackAndKeyCanBeRetried() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        ledger.failOnInsert = true

        val failed = engine.execute(request(cash, bank, 40_00, key = "retry-me"))

        assertTrue(failed is TransferResult.Failed)
        assertTrue(ledger.transfers.isEmpty())
        assertEquals(1, ledger.rollbacks)
        assertEquals(100_00L, ledger.balanceOf(cash))
        assertEquals(0L, ledger.balanceOf(bank))

        ledger.failOnInsert = false
        assertTrue(engine.execute(request(cash, bank, 40_00, key = "retry-me")) is TransferResult.Executed)
        assertEquals(60_00L, ledger.balanceOf(cash))
        assertEquals(40_00L, ledger.balanceOf(bank))
    }

    @Test
    fun writeThatDoesNotMoveBalancesIsRolledBack() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        ledger.balanceIgnoresTransfers = true

        val result = engine.execute(request(cash, bank, 10_00))

        assertTrue(result is TransferResult.Failed)
        assertTrue((result as TransferResult.Failed).cause is LedgerInconsistencyException)
        assertTrue(ledger.transfers.isEmpty())
    }

    @Test
    fun failureInsideACallersTransactionIsNeverReportedAsDuplicate() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        ledger.failOnInsert = true

        // In a nested transaction the failed row stays visible until the outer one rolls back.
        val result = ledger.runner.inTransaction { engine.execute(request(cash, bank, 10_00, key = "nested")) }

        assertTrue(result is TransferResult.Failed)
    }

    @Test
    fun everyOperationRunsInOneTransaction() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 10_00)) as TransferResult.Executed).transfer
        engine.edit(TransferEdit(created.id, cash, bank, 20_00, today))
        val deleted = (engine.delete(created.id) as TransferResult.Deleted).transfer
        engine.restore(deleted)
        assertEquals(4, ledger.transactionsStarted)
    }

    @Test
    fun dashboardListsTransfersButNeverCountsThemAsIncomeOrSpending() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        engine.execute(request(cash, bank, 40_00, notes = "Rent share"))

        val entries = TransferDashboardSource(ledger.repository).observeEntries().first()

        assertEquals(DashboardEntryKind.TRANSFER, entries.single().kind)
        assertEquals("Rent share", entries.single().title)
        assertEquals(0L, DashboardCalculator.total(entries, DashboardEntryKind.INCOME, "EGP"))
        assertEquals(0L, DashboardCalculator.total(entries, DashboardEntryKind.EXPENSE, "EGP"))
    }

    // Validation.

    @Test
    fun sameAccountIsRejected() = runTest {
        val cash = ledger.account("Cash", 100_00)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.SAME_ACCOUNT)),
            engine.execute(request(cash, cash, 1_00)),
        )
    }

    @Test
    fun currenciesAreNeverMixed() = runTest {
        val egp = ledger.account("Cash", 100_00, currency = "EGP")
        val usd = ledger.account("Dollars", 100_00, currency = "USD")
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.CURRENCY_MISMATCH)),
            engine.execute(request(egp, usd, 1_00)),
        )
        assertEquals(100_00L, ledger.balanceOf(egp))
        assertEquals(100_00L, ledger.balanceOf(usd))
    }

    @Test
    fun missingAccountsAreRejected() = runTest {
        val cash = ledger.account("Cash", 100_00)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.SOURCE_MISSING, TransferValidationError.DESTINATION_MISSING)),
            engine.execute(request(null, 999, 1_00)),
        )
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.DESTINATION_MISSING)),
            engine.execute(request(cash, null, 1_00)),
        )
    }

    @Test
    fun archivedAccountsCannotBeChosen() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val old = ledger.account("Old", 100_00, active = false)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.DESTINATION_ARCHIVED)),
            engine.execute(request(cash, old, 1_00)),
        )
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.SOURCE_ARCHIVED)),
            engine.execute(request(old, cash, 1_00)),
        )
    }

    @Test
    fun amountMustBePositiveAndBounded() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        assertEquals(TransferResult.Invalid(setOf(TransferValidationError.AMOUNT_NOT_POSITIVE)), engine.execute(request(cash, bank, 0)))
        assertEquals(TransferResult.Invalid(setOf(TransferValidationError.AMOUNT_NOT_POSITIVE)), engine.execute(request(cash, bank, -5)))
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.AMOUNT_TOO_LARGE)),
            engine.execute(request(cash, bank, TransferAmount.maxMinorUnits("EGP") + 1)),
        )
        assertTrue(ledger.transfers.isEmpty())
    }

    @Test
    fun futureDatesAndLongNotesAreRejected() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.DATE_IN_FUTURE)),
            engine.execute(request(cash, bank, 1_00, date = today.plusDays(1))),
        )
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.NOTES_TOO_LONG)),
            engine.execute(request(cash, bank, 1_00, notes = "x".repeat(TransferEngine.MAX_NOTES_LENGTH + 1))),
        )
        assertTrue(engine.execute(request(cash, bank, 1_00, date = today.minusYears(3))) is TransferResult.Executed)
    }

    // Rule 8: safe editing.

    @Test
    fun editReversesTheOldMovementAndAppliesTheNewOne() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val wallet = ledger.account("Wallet", 0)
        val total = ledger.total()
        val created = (engine.execute(request(cash, bank, 30_00)) as TransferResult.Executed).transfer

        val edited = engine.edit(TransferEdit(created.id, cash, wallet, 45_00, today.minusDays(1), "moved"))

        val transfer = (edited as TransferResult.Executed).transfer
        assertEquals(55_00L, ledger.balanceOf(cash))
        assertEquals(0L, ledger.balanceOf(bank))
        assertEquals(45_00L, ledger.balanceOf(wallet))
        assertEquals(total, ledger.total())
        assertEquals(created.idempotencyKey, transfer.idempotencyKey)
        assertEquals(created.createdAt, transfer.createdAt)
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun editCanReverseDirection() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 30_00)) as TransferResult.Executed).transfer

        assertTrue(engine.edit(TransferEdit(created.id, bank, cash, 30_00, today)) is TransferResult.InsufficientFunds)
        assertEquals(70_00L, ledger.balanceOf(cash))

        ledger.otherMovements[bank] = 30_00
        assertTrue(engine.edit(TransferEdit(created.id, bank, cash, 30_00, today)) is TransferResult.Executed)
        assertEquals(130_00L, ledger.balanceOf(cash))
        assertEquals(0L, ledger.balanceOf(bank))
    }

    @Test
    fun editCountsTheMoneyAlreadyMovedByTheSameTransfer() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 100_00)) as TransferResult.Executed).transfer
        assertEquals(0L, ledger.balanceOf(cash))

        // Same amount again is fine: the old 100 comes back before the new 100 leaves.
        assertTrue(engine.edit(TransferEdit(created.id, cash, bank, 100_00, today)) is TransferResult.Executed)
        assertEquals(
            TransferResult.InsufficientFunds(cash, available = 0, required = 1),
            engine.edit(TransferEdit(created.id, cash, bank, 100_01, today)),
        )
        assertEquals(0L, ledger.balanceOf(cash))
        assertEquals(100_00L, ledger.balanceOf(bank))
    }

    @Test
    fun editThatWouldOverdrawTheDestinationIsRejected() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 50_00)) as TransferResult.Executed).transfer
        ledger.otherMovements[bank] = -40_00 // the bank spent 40 of the 50 it received

        val result = engine.edit(TransferEdit(created.id, cash, bank, 5_00, today))

        assertEquals(TransferResult.InsufficientFunds(bank, available = 10_00, required = 45_00), result)
        assertEquals(50_00L, ledger.transfers.single().amount)
    }

    @Test
    fun editMayKeepAnAccountArchivedAfterwards() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val other = ledger.account("Other", 0, active = false)
        val created = (engine.execute(request(cash, bank, 10_00)) as TransferResult.Executed).transfer
        ledger.accounts.setArchived(bank, now)

        assertTrue(engine.edit(TransferEdit(created.id, cash, bank, 20_00, today, "note")) is TransferResult.Executed)
        assertEquals(
            TransferResult.Invalid(setOf(TransferValidationError.DESTINATION_ARCHIVED)),
            engine.edit(TransferEdit(created.id, cash, other, 20_00, today)),
        )
    }

    @Test
    fun editFailureRollsBack() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 10_00)) as TransferResult.Executed).transfer
        ledger.failOnUpdate = true

        assertTrue(engine.edit(TransferEdit(created.id, cash, bank, 60_00, today)) is TransferResult.Failed)

        assertEquals(created, ledger.transfers.single())
        assertEquals(90_00L, ledger.balanceOf(cash))
        assertEquals(10_00L, ledger.balanceOf(bank))
    }

    @Test
    fun editOfMissingTransferIsNotFound() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        assertEquals(TransferResult.NotFound, engine.edit(TransferEdit(42, cash, bank, 1, today)))
    }

    // Rule 8: safe deletion and Undo.

    @Test
    fun deleteReversesBothSidesAndUndoRestoresTheSameRecord() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 25_00)) as TransferResult.Executed).transfer

        val deleted = engine.delete(created.id)

        assertEquals(TransferResult.Deleted(created), deleted)
        assertEquals(100_00L, ledger.balanceOf(cash))
        assertEquals(0L, ledger.balanceOf(bank))

        assertEquals(TransferResult.Executed(created), engine.restore(created))
        assertEquals(created, ledger.transfers.single())
        assertEquals(75_00L, ledger.balanceOf(cash))
        assertTrue(engine.restore(created) is TransferResult.Duplicate)
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun deleteThatWouldOverdrawTheDestinationIsRejected() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 50_00)) as TransferResult.Executed).transfer
        ledger.otherMovements[bank] = -30_00

        assertEquals(TransferResult.InsufficientFunds(bank, available = 20_00, required = 50_00), engine.delete(created.id))
        assertEquals(1, ledger.transfers.size)
    }

    @Test
    fun deleteFailureRollsBack() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 10_00)) as TransferResult.Executed).transfer
        ledger.failOnDelete = true

        assertTrue(engine.delete(created.id) is TransferResult.Failed)
        assertEquals(listOf(created), ledger.transfers)
        assertEquals(90_00L, ledger.balanceOf(cash))
    }

    @Test
    fun deletingTwiceIsNotFound() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 10_00)) as TransferResult.Executed).transfer
        engine.delete(created.id)
        assertEquals(TransferResult.NotFound, engine.delete(created.id))
        assertEquals(100_00L, ledger.balanceOf(cash))
    }

    @Test
    fun undoIsRefusedWhenItWouldOverdrawTheSource() = runTest {
        val cash = ledger.account("Cash", 100_00)
        val bank = ledger.account("Bank", 0)
        val created = (engine.execute(request(cash, bank, 60_00)) as TransferResult.Executed).transfer
        engine.delete(created.id)
        engine.execute(request(cash, bank, 70_00))

        assertTrue(engine.restore(created) is TransferResult.InsufficientFunds)
        assertEquals(30_00L, ledger.balanceOf(cash))
    }

    // Rule 5 under load: random operations never create or destroy money.

    @Test
    fun randomOperationsPreserveTheTotalAndNeverOverdraw() = runTest {
        val random = Random(20261210)
        val ids = (1..5).map { ledger.account("A$it", random.nextLong(0, 500_00)) }
        val total = ledger.total()

        repeat(600) { step ->
            when (random.nextInt(4)) {
                0, 1 -> engine.execute(request(ids.random(random), ids.random(random), random.nextLong(1, 200_00)))
                2 -> ledger.transfers.randomOrNull(random)?.let {
                    engine.edit(TransferEdit(it.id, ids.random(random), ids.random(random), random.nextLong(1, 200_00), today))
                }
                else -> ledger.transfers.randomOrNull(random)?.let { engine.delete(it.id) }
            }
            assertEquals("total changed at step $step", total, ledger.total())
            ids.forEach { assertTrue("account $it overdrawn at step $step", ledger.balanceOf(it)!! >= 0) }
        }
        assertTrue("the run should exercise real transfers", ledger.transfers.size > 10)
    }

    @Test
    fun randomFailuresNeverLeaveHalfTransfers() = runTest {
        val random = Random(7)
        val ids = (1..4).map { ledger.account("A$it", 300_00) }
        val total = ledger.total()

        repeat(300) {
            ledger.failOnInsert = random.nextInt(3) == 0
            ledger.failOnUpdate = random.nextInt(3) == 0
            ledger.failOnDelete = random.nextInt(3) == 0
            val before = ledger.transfers
            val result = when (random.nextInt(3)) {
                0 -> engine.execute(request(ids.random(random), ids.random(random), random.nextLong(1, 100_00)))
                1 -> ledger.transfers.randomOrNull(random)?.let {
                    engine.edit(TransferEdit(it.id, it.fromAccountId, it.toAccountId, random.nextLong(1, 100_00), today))
                }
                else -> ledger.transfers.randomOrNull(random)?.let { engine.delete(it.id) }
            }
            if (result is TransferResult.Failed) assertEquals(before, ledger.transfers)
            assertEquals(total, ledger.total())
        }
    }
}
