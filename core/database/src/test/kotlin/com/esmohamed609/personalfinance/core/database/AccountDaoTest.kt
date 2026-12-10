package com.esmohamed609.personalfinance.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.account.AccountEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountDaoTest {

    private lateinit var database: FinanceDatabase
    private lateinit var dao: AccountDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = database.accountDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(name: String, createdAt: Long = 1_000, opening: Long = 0, currency: String = "EGP") =
        AccountEntity(
            name = name,
            type = "CASH",
            currencyCode = currency,
            openingBalance = opening,
            createdAt = createdAt,
            icon = "CASH",
            color = 0xFF10B981,
        )

    @Test
    fun insertAndReadBackEveryField() = runTest {
        val id = dao.insert(entity("Wallet", createdAt = 1_700_000_000_000, opening = 12_345, currency = "USD"))

        val stored = dao.getAccount(id)!!
        assertEquals(id, stored.id)
        assertEquals("Wallet", stored.name)
        assertEquals("CASH", stored.type)
        assertEquals("USD", stored.currencyCode)
        assertEquals(12_345L, stored.openingBalance)
        assertEquals(1_700_000_000_000L, stored.createdAt)
        assertEquals("CASH", stored.icon)
        assertEquals(0xFF10B981, stored.color)
        assertTrue(stored.isActive)
        assertNull(stored.archivedAt)
    }

    @Test
    fun generatesDistinctIdsForMultipleAccounts() = runTest {
        val ids = (1..5).map { dao.insert(entity("Account $it")) }

        assertEquals(5, ids.toSet().size)
        assertEquals(5, dao.getAccounts().size)
    }

    @Test
    fun balanceStartsAtOpeningBalance() = runTest {
        dao.insert(entity("Cash", opening = 50_000))
        dao.insert(entity("Debt", opening = -2_500))

        val rows = dao.observeAccountsWithBalance().first()

        assertEquals(listOf(50_000L, -2_500L), rows.map { it.currentBalance })
        assertEquals(rows.map { it.account.openingBalance }, rows.map { it.currentBalance })
    }

    @Test
    fun archivingKeepsTheRowAndOrdersItLast() = runTest {
        val first = dao.insert(entity("First", createdAt = 1))
        dao.insert(entity("Second", createdAt = 2))

        assertEquals(1, dao.setActive(first, isActive = false, archivedAt = 5_000))

        val rows = dao.observeAccountsWithBalance().first()
        assertEquals(listOf("Second", "First"), rows.map { it.account.name })
        val archived = dao.getAccount(first)!!
        assertFalse(archived.isActive)
        assertEquals(5_000L, archived.archivedAt)
        assertEquals("First", archived.name)

        dao.setActive(first, isActive = true, archivedAt = null)
        assertTrue(dao.getAccount(first)!!.isActive)
        assertNull(dao.getAccount(first)!!.archivedAt)
    }

    @Test
    fun updateChangesFieldsButKeepsId() = runTest {
        val id = dao.insert(entity("Bank"))

        dao.update(dao.getAccount(id)!!.copy(name = "CIB", openingBalance = 99))

        val updated = dao.getAccount(id)!!
        assertEquals("CIB", updated.name)
        assertEquals(99L, updated.openingBalance)
        assertEquals(1, dao.getAccounts().size)
    }

    @Test
    fun deleteRemovesOnlyThatAccount() = runTest {
        val keep = dao.insert(entity("Keep"))
        val remove = dao.insert(entity("Remove"))

        assertEquals(1, dao.delete(remove))
        assertEquals(0, dao.delete(remove))
        assertEquals(listOf(keep), dao.getAccounts().map { it.id })
    }

    @Test
    fun insertingAnExistingIdIsRejected() = runTest {
        val id = dao.insert(entity("Cash"))
        try {
            dao.insert(entity("Other").copy(id = id))
            fail("Expected a constraint failure")
        } catch (expected: SQLiteConstraintException) {
            assertEquals("Cash", dao.getAccount(id)!!.name)
        }
    }

    @Test
    fun observerSeesNewAccounts() = runTest {
        assertTrue(dao.observeAccountsWithBalance().first().isEmpty())
        dao.insert(entity("Cash"))
        assertEquals(1, dao.observeAccountsWithBalance().first().size)
    }
}
