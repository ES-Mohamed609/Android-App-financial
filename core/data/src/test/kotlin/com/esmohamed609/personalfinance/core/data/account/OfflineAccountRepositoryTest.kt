package com.esmohamed609.personalfinance.core.data.account

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.database.FinanceDatabase
import com.esmohamed609.personalfinance.core.domain.TimeProvider
import com.esmohamed609.personalfinance.core.domain.account.AccountDraft
import com.esmohamed609.personalfinance.core.domain.account.AccountHistoryChecker
import com.esmohamed609.personalfinance.core.domain.account.AccountHistorySource
import com.esmohamed609.personalfinance.core.domain.account.AccountUseCases
import com.esmohamed609.personalfinance.core.domain.account.DeleteAccountResult
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountResult
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

/** Use cases running against a real (in-memory) Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineAccountRepositoryTest {

    private lateinit var database: FinanceDatabase
    private lateinit var repository: OfflineAccountRepository
    private lateinit var useCases: AccountUseCases
    private val history = mutableMapOf<Long, Int>()
    private val now = Instant.parse("2026-12-10T12:30:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = OfflineAccountRepository(database.accountDao())
        useCases = AccountUseCases.create(
            repository = repository,
            historyChecker = AccountHistoryChecker(listOf(AccountHistorySource { history[it] ?: 0 })),
            timeProvider = { now },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun save(draft: AccountDraft) = (useCases.saveAccount(draft) as SaveAccountResult.Saved).id

    @Test
    fun roundTripsEveryAccountField() = runTest {
        val id = save(
            AccountDraft(
                name = "InstaPay",
                type = AccountType.INSTAPAY,
                currencyCode = "EGP",
                openingBalance = 1_250_50,
                icon = AccountIcon.STAR,
                color = AccountColor.SKY,
            ),
        )

        val account = repository.getAccount(id)!!
        assertEquals("InstaPay", account.name)
        assertEquals(AccountType.INSTAPAY, account.type)
        assertEquals("EGP", account.currencyCode)
        assertEquals(1_250_50L, account.openingBalance)
        assertEquals(now, account.createdAt)
        assertEquals(AccountIcon.STAR, account.icon)
        assertEquals(AccountColor.SKY, account.color)
        assertTrue(account.isActive)
    }

    @Test
    fun overviewReadsBalancesAndTotalsFromTheDatabase() = runTest {
        save(AccountDraft(name = "Cash", type = AccountType.CASH, currencyCode = "EGP", openingBalance = 300_00))
        save(AccountDraft(name = "Bank", type = AccountType.BANK_ACCOUNT, currencyCode = "EGP", openingBalance = 700_00))
        val archived = save(AccountDraft(name = "Old", type = AccountType.CUSTOM, currencyCode = "EGP", openingBalance = 5_00))
        useCases.archiveAccount(archived)

        val overview = useCases.observeOverview().first()

        assertEquals(listOf(300_00L, 700_00L), overview.activeAccounts.map { it.currentBalance })
        assertEquals(1_000_00L, overview.totals.single().amount)
        assertEquals(listOf("Old"), overview.archivedAccounts.map { it.account.name })
        assertEquals(now, overview.archivedAccounts.single().account.archivedAt)
    }

    @Test
    fun accountWithHistoryCanOnlyBeArchived() = runTest {
        val id = save(AccountDraft(name = "Cash", type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0))
        history[id] = 4

        assertEquals(DeleteAccountResult.HasHistory, useCases.deleteAccount(id))
        assertNotNull(repository.getAccount(id))

        assertTrue(useCases.archiveAccount(id))
        assertFalse(repository.getAccount(id)!!.isActive)
    }

    @Test
    fun accountWithoutHistoryIsDeleted() = runTest {
        val id = save(AccountDraft(name = "Cash", type = AccountType.CASH, currencyCode = "EGP", openingBalance = 0))

        assertEquals(DeleteAccountResult.Deleted, useCases.deleteAccount(id))
        assertTrue(repository.getAccounts().isEmpty())
    }
}
