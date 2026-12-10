package com.esmohamed609.personalfinance.core.domain.account

import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AccountUseCasesTest {

    private val repository = FakeAccountRepository()
    private val recordCounts = mutableMapOf<Long, Int>()
    private val historyChecker = AccountHistoryChecker(listOf(AccountHistorySource { recordCounts[it] ?: 0 }))
    private var now = Instant.parse("2026-12-10T10:00:00Z")
    private val useCases = AccountUseCases.create(repository, historyChecker, TimeProvider { now })

    private fun draft(
        name: String = "Wallet",
        type: AccountType = AccountType.CASH,
        currency: String = "EGP",
        opening: Long = 0,
        id: Long? = null,
    ) = AccountDraft(id = id, name = name, type = type, currencyCode = currency, openingBalance = opening)

    private suspend fun create(
        name: String,
        type: AccountType = AccountType.CASH,
        currency: String = "EGP",
        opening: Long = 0,
    ): Long = (useCases.saveAccount(draft(name, type, currency, opening)) as SaveAccountResult.Saved).id

    @Test
    fun `creates an active account with type defaults and the current time`() = runTest {
        val id = create("  Vodafone   wallet ", AccountType.VODAFONE_CASH, opening = 50_00)

        val account = repository.getAccount(id)!!
        assertEquals("Vodafone wallet", account.name)
        assertEquals(AccountType.VODAFONE_CASH, account.type)
        assertEquals(AccountIcon.PHONE, account.icon)
        assertEquals(AccountColor.RED, account.color)
        assertEquals(5_000L, account.openingBalance)
        assertEquals(now, account.createdAt)
        assertTrue(account.isActive)
        assertNull(account.archivedAt)
    }

    @Test
    fun `allows multiple accounts`() = runTest {
        AccountType.userSelectable.forEachIndexed { index, type -> create("Account $index", type) }

        assertEquals(AccountType.userSelectable.size, repository.all.size)
    }

    @Test
    fun `rejects blank, long and duplicate names and unknown currencies`() = runTest {
        create("Cash")

        assertEquals(
            SaveAccountResult.Invalid(setOf(AccountValidationError.NAME_BLANK)),
            useCases.saveAccount(draft(name = "   ")),
        )
        assertEquals(
            SaveAccountResult.Invalid(setOf(AccountValidationError.NAME_TOO_LONG)),
            useCases.saveAccount(draft(name = "x".repeat(SaveAccountUseCase.MAX_NAME_LENGTH + 1))),
        )
        assertEquals(
            SaveAccountResult.Invalid(setOf(AccountValidationError.NAME_DUPLICATE, AccountValidationError.UNSUPPORTED_CURRENCY)),
            useCases.saveAccount(draft(name = "cash", currency = "XYZ")),
        )
        assertEquals(1, repository.all.size)
    }

    @Test
    fun `an archived account's name can be reused`() = runTest {
        val id = create("Cash")
        useCases.archiveAccount(id)

        assertTrue(useCases.saveAccount(draft(name = "Cash")) is SaveAccountResult.Saved)
    }

    @Test
    fun `editing keeps the creation date and status`() = runTest {
        val id = create("Bank", AccountType.BANK_ACCOUNT, opening = 100_00)
        val created = repository.getAccount(id)!!.createdAt
        now = now.plusSeconds(3_600)

        val result = useCases.saveAccount(
            draft(id = id, name = "CIB", type = AccountType.BANK_ACCOUNT, currency = "USD", opening = 250_00),
        )

        assertEquals(SaveAccountResult.Saved(id), result)
        val account = repository.getAccount(id)!!
        assertEquals("CIB", account.name)
        assertEquals("USD", account.currencyCode)
        assertEquals(25_000L, account.openingBalance)
        assertEquals(created, account.createdAt)
        assertTrue(account.isActive)
    }

    @Test
    fun `editing an account can keep its own name`() = runTest {
        val id = create("Cash")

        assertEquals(SaveAccountResult.Saved(id), useCases.saveAccount(draft(id = id, name = "CASH")))
    }

    @Test
    fun `currency is locked once the account has history`() = runTest {
        val id = create("Bank", currency = "EGP")
        recordCounts[id] = 3

        val result = useCases.saveAccount(draft(id = id, name = "Bank", currency = "USD"))

        assertEquals(SaveAccountResult.Invalid(setOf(AccountValidationError.CURRENCY_LOCKED)), result)
        assertEquals("EGP", repository.getAccount(id)!!.currencyCode)
    }

    @Test
    fun `editing a missing account reports not found`() = runTest {
        assertEquals(SaveAccountResult.NotFound, useCases.saveAccount(draft(id = 42)))
    }

    @Test
    fun `archive hides the account but keeps it, restore brings it back`() = runTest {
        val id = create("Savings", AccountType.SAVINGS_ACCOUNT)

        assertTrue(useCases.archiveAccount(id))
        val archived = repository.getAccount(id)!!
        assertFalse(archived.isActive)
        assertEquals(now, archived.archivedAt)

        assertTrue(useCases.restoreAccount(id))
        val restored = repository.getAccount(id)!!
        assertTrue(restored.isActive)
        assertNull(restored.archivedAt)
        assertFalse(useCases.archiveAccount(999))
    }

    @Test
    fun `delete is refused when the account has history`() = runTest {
        val id = create("Cash")
        recordCounts[id] = 1

        assertEquals(DeleteAccountResult.HasHistory, useCases.deleteAccount(id))
        assertEquals(1, repository.all.size)
    }

    @Test
    fun `delete removes an account without history`() = runTest {
        val id = create("Cash")

        assertEquals(DeleteAccountResult.Deleted, useCases.deleteAccount(id))
        assertTrue(repository.all.isEmpty())
        assertEquals(DeleteAccountResult.NotFound, useCases.deleteAccount(id))
    }

    @Test
    fun `history checker asks every source`() = runTest {
        val checker = AccountHistoryChecker(
            listOf(AccountHistorySource { 0 }, AccountHistorySource { if (it == 7L) 2 else 0 }),
        )
        assertTrue(checker.hasHistory(7))
        assertFalse(checker.hasHistory(8))
        assertFalse(AccountHistoryChecker(emptyList()).hasHistory(7))
    }

    @Test
    fun `overview totals active accounts per currency`() = runTest {
        create("Cash", opening = 100_00)
        create("Bank", AccountType.BANK_ACCOUNT, opening = 2_500_00)
        create("Dollars", currency = "USD", opening = 40_00)
        val old = create("Old", opening = 999_00)
        useCases.archiveAccount(old)

        val overview = useCases.observeOverview().first()

        assertEquals(listOf("Cash", "Bank", "Dollars"), overview.activeAccounts.map { it.account.name })
        assertEquals(listOf("Old"), overview.archivedAccounts.map { it.account.name })
        assertEquals(listOf("EGP", "USD"), overview.totals.map { it.currencyCode })
        assertEquals(2_600_00L, overview.totals[0].amount)
        assertEquals(2, overview.totals[0].accountCount)
        assertEquals(40_00L, overview.totals[1].amount)
        assertFalse(overview.isEmpty)
    }

    @Test
    fun `overview of no accounts is empty`() = runTest {
        val overview = useCases.observeOverview().first()

        assertTrue(overview.isEmpty)
        assertTrue(overview.totals.isEmpty())
    }
}
