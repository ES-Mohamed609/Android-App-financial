package com.esmohamed609.personalfinance.feature.wallets

import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies

/** What the account list shows. */
sealed interface WalletsUiState {
    data object Loading : WalletsUiState
    data object Error : WalletsUiState
    data class Success(val overview: AccountsOverview) : WalletsUiState
}

/** Sheets, dialogs and messages layered over the list. */
data class WalletsOverlayState(
    /** Account whose details sheet is open. */
    val selectedAccountId: Long? = null,
    val editor: AccountEditorState? = null,
    /** Account waiting for delete confirmation. */
    val pendingDelete: Account? = null,
    /** Account that can't be deleted because it has history; the user is offered archive. */
    val deleteBlocked: Account? = null,
    val showArchived: Boolean = false,
    val message: WalletsMessage? = null,
)

/** Form for creating ([accountId] null) or editing an account. */
data class AccountEditorState(
    val accountId: Long? = null,
    val name: String = "",
    val type: AccountType = AccountType.CASH,
    val currencyCode: String = SupportedCurrencies.DEFAULT,
    val openingBalanceText: String = "",
    val icon: AccountIcon = AccountType.CASH.defaultIcon,
    val color: AccountColor = AccountType.CASH.defaultColor,
    /** True when the account has records, so its currency can no longer change. */
    val currencyLocked: Boolean = false,
    val nameError: NameError? = null,
    val balanceError: Boolean = false,
    val isSaving: Boolean = false,
) {
    val isNew: Boolean get() = accountId == null

    enum class NameError { BLANK, TOO_LONG, DUPLICATE }
}

/** One-off confirmation shown in a snackbar. */
data class WalletsMessage(
    val kind: Kind,
    val accountName: String,
    /** Set for [Kind.ARCHIVED] so the snackbar can offer Undo. */
    val accountId: Long? = null,
) {
    enum class Kind { CREATED, UPDATED, ARCHIVED, RESTORED, DELETED, FAILED }
}
