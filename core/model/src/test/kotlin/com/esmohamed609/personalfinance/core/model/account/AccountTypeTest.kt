package com.esmohamed609.personalfinance.core.model.account

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountTypeTest {

    @Test
    fun `every default type is available`() {
        assertEquals(
            listOf("CASH", "BANK_ACCOUNT", "VODAFONE_CASH", "INSTAPAY", "SAVINGS_ACCOUNT", "CUSTOM"),
            AccountType.entries.map { it.name },
        )
    }

    @Test
    fun `unknown stored values fall back safely`() {
        assertEquals(AccountType.CUSTOM, AccountType.fromStorageKey("CRYPTO"))
        assertEquals(AccountIcon.WALLET, AccountIcon.fromStorageKey("ROCKET"))
        assertEquals(AccountColor.SLATE, AccountColor.fromArgb(0xFF123456))
        assertEquals(AccountType.INSTAPAY, AccountType.fromStorageKey("INSTAPAY"))
    }
}
