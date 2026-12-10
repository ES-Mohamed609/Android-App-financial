package com.esmohamed609.personalfinance.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.esmohamed609.personalfinance.core.database.account.AccountDao
import com.esmohamed609.personalfinance.core.database.account.AccountEntity

/**
 * The app's local source of truth.
 *
 * Schema changes must bump [version] and ship a tested migration. Destructive fallback is
 * deliberately not enabled, because it would erase the user's financial history.
 */
@Database(
    entities = [AccountEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    companion object {
        const val NAME = "finance.db"

        fun create(context: Context): FinanceDatabase =
            Room.databaseBuilder(context.applicationContext, FinanceDatabase::class.java, NAME).build()
    }
}
