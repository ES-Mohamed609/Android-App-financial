package com.esmohamed609.personalfinance.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Upgrading must keep every account and add the income tables with the built-in categories. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FinanceDatabase::class.java,
    )

    @Test
    fun migrate1To2KeepsAccountsAndSeedsCategories() = runTest {
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO accounts (id, name, type, currency_code, opening_balance, created_at, icon, color, is_active, archived_at)
                VALUES (7, 'Wallet', 'CASH', 'EGP', 12345, 1700000000000, 'CASH', 4279286145, 1, NULL)
                """.trimIndent(),
            )
        }

        // Validates the migrated schema against the version 2 export.
        helper.runMigrationsAndValidate(dbName, 2, true).close()

        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
            dbName,
        ).addCallback(FinanceDatabase.SeedCallback).allowMainThreadQueries().build()
        try {
            val account = database.accountDao().getAccount(7)!!
            assertEquals("Wallet", account.name)
            assertEquals(12345L, account.openingBalance)
            assertEquals(12345L, database.accountDao().observeAccountsWithBalance().first().single().currentBalance)
            assertEquals(
                listOf("SALARY", "FREELANCING", "TEACHING", "PROJECTS", "GIFTS", "OTHER_INCOME"),
                database.incomeCategoryDao().getCategories().map { it.defaultKey },
            )
        } finally {
            database.close()
        }
    }
}
