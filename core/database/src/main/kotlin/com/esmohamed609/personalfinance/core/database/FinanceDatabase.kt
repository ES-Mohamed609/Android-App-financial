package com.esmohamed609.personalfinance.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.account.AccountEntity
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryDao
import com.esmohamed609.personalfinance.core.database.expense.ExpenseCategoryEntity
import com.esmohamed609.personalfinance.core.database.expense.ExpenseDao
import com.esmohamed609.personalfinance.core.database.expense.ExpenseEntity
import com.esmohamed609.personalfinance.core.database.expense.seedDefaultExpenseCategories
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryDao
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryEntity
import com.esmohamed609.personalfinance.core.database.income.IncomeDao
import com.esmohamed609.personalfinance.core.database.income.IncomeEntity
import com.esmohamed609.personalfinance.core.database.income.seedDefaultIncomeCategories
import com.esmohamed609.personalfinance.core.database.transfer.TransferDao
import com.esmohamed609.personalfinance.core.database.transfer.TransferEntity
import com.esmohamed609.personalfinance.core.database.recurring.RecurringDao
import com.esmohamed609.personalfinance.core.database.recurring.RecurringOccurrenceEntity
import com.esmohamed609.personalfinance.core.database.recurring.RecurringRuleEntity

/**
 * The app's local source of truth.
 *
 * Schema changes must bump [version] and ship a tested migration. Destructive fallback is
 * deliberately not enabled, because it would erase the user's financial history.
 *
 * Versions:
 * - 1: accounts.
 * - 2: income_categories and incomes (additive, auto-migrated).
 * - 3: expense_categories and expenses (additive, auto-migrated).
 * - 4: transfers (additive, auto-migrated).
 * - 5: recurring_rules and recurring_occurrences (additive, auto-migrated).
 */
@Database(
    entities = [
        AccountEntity::class,
        IncomeCategoryEntity::class,
        IncomeEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        TransferEntity::class,
        RecurringRuleEntity::class,
        RecurringOccurrenceEntity::class,
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    abstract fun incomeDao(): IncomeDao

    abstract fun incomeCategoryDao(): IncomeCategoryDao

    abstract fun expenseDao(): ExpenseDao

    abstract fun expenseCategoryDao(): ExpenseCategoryDao

    abstract fun transferDao(): TransferDao

    abstract fun recurringDao(): RecurringDao

    companion object {
        const val NAME = "finance.db"

        fun create(context: Context): FinanceDatabase =
            Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, NAME)
                .addCallback(SeedCallback)
                .build()

        /** In-memory database with the same seeding as [create], for tests. */
        fun inMemory(context: Context): FinanceDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, FinanceDatabase::class.java)
                .addCallback(SeedCallback)
                .allowMainThreadQueries()
                .build()

        /**
         * Makes sure the built-in income and expense categories exist. Runs on every open, after any
         * migration, so new installs, upgrades from older versions and future built-ins are all
         * covered.
         */
        val SeedCallback: Callback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.seedDefaultIncomeCategories()
                db.seedDefaultExpenseCategories()
            }
        }
    }
}
