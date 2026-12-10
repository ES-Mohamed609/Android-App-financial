package com.esmohamed609.personalfinance.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Upgrading must keep every record and add the new tables with their built-in categories. */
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

    @Test
    fun migrate2To3KeepsIncomeAndSeedsExpenseCategories() = runTest {
        helper.createDatabase(dbName, 2).use { db ->
            db.execSQL(
                """
                INSERT INTO accounts (id, name, type, currency_code, opening_balance, created_at, icon, color, is_active, archived_at)
                VALUES (3, 'Bank', 'BANK_ACCOUNT', 'EGP', 100000, 1700000000000, 'BANK', 4284572145, 1, NULL)
                """.trimIndent(),
            )
            db.execSQL("INSERT INTO income_categories (id, name, default_key, is_archived) VALUES (1, 'Salary', 'SALARY', 0)")
            db.execSQL(
                """
                INSERT INTO incomes (id, amount, currency_code, account_id, category_id, date, description, notes, created_at, updated_at)
                VALUES (5, 50000, 'EGP', 3, 1, 20000, 'Pay', '', 1700000000000, 1700000000000)
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(dbName, 3, true).close()

        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
            dbName,
        ).addCallback(FinanceDatabase.SeedCallback).allowMainThreadQueries().build()
        try {
            assertEquals(50000L, database.incomeDao().getIncome(5)!!.amount)
            assertEquals(150000L, database.accountDao().observeAccountsWithBalance().first().single().currentBalance)
            assertEquals(
                listOf(
                    "FOOD", "TRANSPORTATION", "SHOPPING", "BILLS", "EDUCATION",
                    "ENTERTAINMENT", "HEALTH", "FAMILY", "SUBSCRIPTIONS", "OTHER",
                ),
                database.expenseCategoryDao().getCategories().map { it.defaultKey },
            )
            assertEquals(0, database.expenseDao().countForAccount(3))
        } finally {
            database.close()
        }
    }

    @Test
    fun migrate3To4KeepsEveryBalanceAndAddsAnEmptyTransfersTable() = runTest {
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL(
                """
                INSERT INTO accounts (id, name, type, currency_code, opening_balance, created_at, icon, color, is_active, archived_at)
                VALUES (3, 'Bank', 'BANK_ACCOUNT', 'EGP', 100000, 1700000000000, 'BANK', 4284572145, 1, NULL)
                """.trimIndent(),
            )
            db.execSQL("INSERT INTO income_categories (id, name, default_key, is_archived) VALUES (1, 'Salary', 'SALARY', 0)")
            db.execSQL(
                """
                INSERT INTO incomes (id, amount, currency_code, account_id, category_id, date, description, notes, created_at, updated_at)
                VALUES (5, 50000, 'EGP', 3, 1, 20000, 'Pay', '', 1700000000000, 1700000000000)
                """.trimIndent(),
            )
            db.execSQL("INSERT INTO expense_categories (id, name, default_key, is_archived) VALUES (1, 'Food', 'FOOD', 0)")
            db.execSQL(
                """
                INSERT INTO expenses (id, amount, currency_code, account_id, category_id, date, necessity, description, notes, receipt_uri, created_at, updated_at)
                VALUES (9, 20000, 'EGP', 3, 1, 20000, 'ESSENTIAL', 'Groceries', '', NULL, 1700000000000, 1700000000000)
                """.trimIndent(),
            )
        }

        // Validates the migrated schema against the version 4 export.
        helper.runMigrationsAndValidate(dbName, 4, true).close()

        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
            dbName,
        ).addCallback(FinanceDatabase.SeedCallback).allowMainThreadQueries().build()
        try {
            assertEquals(130000L, database.accountDao().observeAccountsWithBalance().first().single().currentBalance)
            assertEquals(130000L, database.accountDao().balanceOf(3))
            assertEquals(0, database.transferDao().countForAccount(3))
            assertEquals(emptyList<Any>(), database.transferDao().getAll())
        } finally {
            database.close()
        }
    }

    @Test
    fun migrate4To5AddsRecurringTablesThatRejectDuplicateDates() = runTest {
        helper.createDatabase(dbName, 4).use { db ->
            db.execSQL(
                """
                INSERT INTO accounts (id, name, type, currency_code, opening_balance, created_at, icon, color, is_active, archived_at)
                VALUES (3, 'Bank', 'BANK_ACCOUNT', 'EGP', 100000, 1700000000000, 'BANK', 4284572145, 1, NULL)
                """.trimIndent(),
            )
        }

        helper.runMigrationsAndValidate(dbName, 5, true).use { db ->
            db.execSQL(
                """
                INSERT INTO recurring_rules (id, name, type, kind, amount, currency_code, account_id, category_id,
                    frequency_unit, frequency_interval, start_date, end_date, next_execution_date, is_active, notes,
                    created_at, updated_at)
                VALUES (1, 'Salary', 'INCOME', 'SALARY', 500000, 'EGP', 3, 1, 'MONTH', 1, 20000, NULL, 20000, 1, '',
                    1700000000000, 1700000000000)
                """.trimIndent(),
            )
            val insertOccurrence = """
                INSERT INTO recurring_occurrences (rule_id, occurrence_date, status, type, amount, currency_code,
                    transaction_id, idempotency_key, created_at, updated_at)
                VALUES (1, 20000, 'POSTED', 'INCOME', 500000, 'EGP', 9, 'recurring:1:2024-10-04', 0, 0)
            """.trimIndent()
            db.execSQL(insertOccurrence)
            // The same rule and date can never be stored twice.
            assertTrue(runCatching { db.execSQL(insertOccurrence) }.isFailure)
            db.query("SELECT COUNT(*) FROM recurring_occurrences").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }

        // Opening with the real database checks the exported identity hash against the generated one.
        val database = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            FinanceDatabase::class.java,
            dbName,
        ).addCallback(FinanceDatabase.SeedCallback).allowMainThreadQueries().build()
        try {
            assertEquals(1, database.recurringDao().occurrenceCount(1))
        } finally {
            database.close()
        }
    }
}
