package com.esmohamed609.personalfinance.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.account.AccountEntity
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryDao
import com.esmohamed609.personalfinance.core.database.income.IncomeCategoryEntity
import com.esmohamed609.personalfinance.core.database.income.IncomeDao
import com.esmohamed609.personalfinance.core.database.income.IncomeEntity
import com.esmohamed609.personalfinance.core.database.income.seedDefaultIncomeCategories

/**
 * The app's local source of truth.
 *
 * Schema changes must bump [version] and ship a tested migration. Destructive fallback is
 * deliberately not enabled, because it would erase the user's financial history.
 *
 * Versions:
 * - 1: accounts.
 * - 2: income_categories and incomes (additive, auto-migrated).
 */
@Database(
    entities = [AccountEntity::class, IncomeCategoryEntity::class, IncomeEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    abstract fun incomeDao(): IncomeDao

    abstract fun incomeCategoryDao(): IncomeCategoryDao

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
         * Makes sure the built-in income categories exist. Runs on every open, after any migration,
         * so new installs, upgrades from version 1 and future built-ins are all covered.
         */
        val SeedCallback: Callback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.seedDefaultIncomeCategories()
            }
        }
    }
}
