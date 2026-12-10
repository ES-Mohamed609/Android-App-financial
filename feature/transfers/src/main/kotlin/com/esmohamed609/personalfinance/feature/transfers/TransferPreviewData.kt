package com.esmohamed609.personalfinance.feature.transfers

import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.transfer.Transfer
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import java.time.Instant
import java.time.LocalDate

// Sample data for previews and UI tests only; the app reads everything from Room.

internal val PreviewToday: LocalDate = LocalDate.of(2026, 12, 10)

internal fun previewAccounts(): List<AccountWithBalance> {
    fun item(id: Long, name: String, type: AccountType, balance: Long, active: Boolean = true) = AccountWithBalance(
        account = Account(
            id = id,
            name = name,
            type = type,
            currencyCode = "EGP",
            openingBalance = 0,
            createdAt = Instant.parse("2026-12-01T09:00:00Z"),
            icon = type.defaultIcon,
            color = type.defaultColor,
            isActive = active,
        ),
        currentBalance = balance,
    )
    return listOf(
        item(1, "Wallet", AccountType.CASH, 1_250_00),
        item(2, "CIB Payroll", AccountType.BANK_ACCOUNT, 48_300_50),
        item(3, "InstaPay", AccountType.INSTAPAY, 3_500_00),
        item(4, "Old card", AccountType.CUSTOM, 0, active = false),
    )
}

internal fun previewTransfers(): List<TransferDetails> {
    val accounts = previewAccounts().associateBy { it.account.id }
    fun item(id: Long, from: Long, to: Long, amount: Long, daysAgo: Long, notes: String, purpose: TransferPurpose = TransferPurpose.TRANSFER) =
        TransferDetails(
            transfer = Transfer(
                id = id,
                fromAccountId = from,
                toAccountId = to,
                amount = amount,
                currencyCode = "EGP",
                date = PreviewToday.minusDays(daysAgo),
                notes = notes,
                purpose = purpose,
                idempotencyKey = "preview-$id",
                createdAt = Instant.parse("2026-12-01T09:00:00Z"),
                updatedAt = Instant.parse("2026-12-01T09:00:00Z"),
            ),
            fromAccountName = accounts.getValue(from).account.name,
            fromAccountIsActive = accounts.getValue(from).account.isActive,
            toAccountName = accounts.getValue(to).account.name,
            toAccountIsActive = accounts.getValue(to).account.isActive,
        )
    return listOf(
        item(5, 2, 1, 2_000_00, 0, "Cash for the week"),
        item(4, 2, 3, 1_500_00, 0, "Rent share"),
        item(3, 1, 3, 250_00, 1, ""),
        item(2, 2, 3, 5_000_00, 6, "Emergency fund", TransferPurpose.SAVINGS_DEPOSIT),
        item(1, 4, 2, 800_00, 30, "Closed old card"),
    )
}
