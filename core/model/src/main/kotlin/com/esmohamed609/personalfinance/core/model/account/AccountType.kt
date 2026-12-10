package com.esmohamed609.personalfinance.core.model.account

/** The kind of place money is kept. Each type suggests a default icon and color. */
enum class AccountType(
    val defaultIcon: AccountIcon,
    val defaultColor: AccountColor,
) {
    CASH(AccountIcon.CASH, AccountColor.EMERALD),
    BANK_ACCOUNT(AccountIcon.BANK, AccountColor.INDIGO),
    VODAFONE_CASH(AccountIcon.PHONE, AccountColor.RED),
    INSTAPAY(AccountIcon.TRANSFER, AccountColor.VIOLET),
    SAVINGS_ACCOUNT(AccountIcon.SAVINGS, AccountColor.AMBER),
    CUSTOM(AccountIcon.WALLET, AccountColor.SLATE),

    /**
     * Holds the money of one savings goal. Created and managed only by the savings feature: hidden
     * from Wallets, its totals and every account picker, and never chosen by the user. Its balance is
     * part of total wealth exactly once, because money only reaches it by transfer.
     */
    SAVINGS_FUND(AccountIcon.SAVINGS, AccountColor.EMERALD),
    ;

    /** False for types the app manages itself, which the user can't pick or see as accounts. */
    val isUserSelectable: Boolean get() = this != SAVINGS_FUND

    companion object {
        /** Reads a stored name, falling back to [CUSTOM] for values written by a newer version. */
        fun fromStorageKey(key: String): AccountType = entries.firstOrNull { it.name == key } ?: CUSTOM

        /** Types offered in the account form. */
        val userSelectable: List<AccountType> get() = entries.filter { it.isUserSelectable }
    }
}

/** Icon chosen for an account. Stored by name so the order can change safely. */
enum class AccountIcon {
    WALLET,
    CASH,
    BANK,
    PHONE,
    TRANSFER,
    SAVINGS,
    CARD,
    BRIEFCASE,
    HOME,
    SHOPPING,
    TRAVEL,
    STAR,
    ;

    companion object {
        fun fromStorageKey(key: String): AccountIcon = entries.firstOrNull { it.name == key } ?: WALLET
    }
}

/** Account accent colors, as 0xAARRGGBB. Stored as the ARGB value so custom colors stay possible. */
enum class AccountColor(val argb: Long) {
    EMERALD(0xFF10B981),
    TEAL(0xFF14B8A6),
    SKY(0xFF0EA5E9),
    INDIGO(0xFF6366F1),
    VIOLET(0xFF8B5CF6),
    PINK(0xFFEC4899),
    RED(0xFFE60000),
    AMBER(0xFFF59E0B),
    SLATE(0xFF64748B),
    ;

    companion object {
        fun fromArgb(argb: Long): AccountColor = entries.firstOrNull { it.argb == argb } ?: SLATE
    }
}
