package com.esmohamed609.personalfinance.core.model.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountTypeTest {

    @Test
    fun `every default type is available`() {
        assertEquals(
            listOf("CASH", "BANK_ACCOUNT", "VODAFONE_CASH", "INSTAPAY", "SAVINGS_ACCOUNT", "CUSTOM"),
            AccountType.userSelectable.map { it.name },
        )
    }

    @Test
    fun `savings funds exist but are never offered to the user`() {
        assertEquals(AccountType.SAVINGS_FUND, AccountType.fromStorageKey("SAVINGS_FUND"))
        assertEquals(false, AccountType.SAVINGS_FUND.isUserSelectable)
    }

    @Test
    fun `unknown stored values fall back safely`() {
        assertEquals(AccountType.CUSTOM, AccountType.fromStorageKey("CRYPTO"))
        assertEquals(AccountIcon.WALLET, AccountIcon.fromStorageKey("ROCKET"))
        assertEquals(AccountColor.SLATE, AccountColor.fromArgb(0xFF123456))
        assertEquals(AccountType.INSTAPAY, AccountType.fromStorageKey("INSTAPAY"))
    }
}
