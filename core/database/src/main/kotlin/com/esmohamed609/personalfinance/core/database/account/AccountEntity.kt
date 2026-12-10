package com.esmohamed609.personalfinance.core.database.account

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Row of the `accounts` table. Enums are stored by name and times as epoch milliseconds so the
 * table stays readable and independent of Kotlin class layout.
 *
 * Rows are never removed when the account has history: archiving sets [isActive] to false and
 * records [archivedAt]. Future tables that reference an account must declare a foreign key with
 * `onDelete = ForeignKey.RESTRICT` and register an AccountHistorySource.
 */
@Entity(
    tableName = "accounts",
    indices = [Index(value = ["is_active"])],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "currency_code")
    val currencyCode: String,
    /** Minor units of [currencyCode]. */
    @ColumnInfo(name = "opening_balance")
    val openingBalance: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "icon")
    val icon: String,
    /** 0xAARRGGBB. */
    @ColumnInfo(name = "color")
    val color: Long,
    @ColumnInfo(name = "is_active", defaultValue = "1")
    val isActive: Boolean = true,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long? = null,
)

/** An account row with its computed balance. */
data class AccountWithBalanceRow(
    @Embedded val account: AccountEntity,
    @ColumnInfo(name = "current_balance")
    val currentBalance: Long,
)
