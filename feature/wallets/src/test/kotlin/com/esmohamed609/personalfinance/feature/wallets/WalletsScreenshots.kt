package com.esmohamed609.personalfinance.feature.wallets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every Wallets screen, sheet and state, in light and dark, to build/screenshots/3-wallets. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class WalletsScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Screen(state: WalletsUiState = WalletsUiState.Success(previewOverview()), showArchived: Boolean = false) =
        WalletsScreen(
            uiState = state,
            showArchived = showArchived,
            onAddAccount = {},
            onAccountClick = {},
            onToggleArchived = {},
            onRetry = {},
        )

    @Test
    fun accounts() = shoot("01-accounts") { Screen() }

    @Test
    fun accountsWithArchived() = shoot("02-accounts-with-archived") { Screen(showArchived = true) }

    @Test
    fun empty() = shoot("03-empty") {
        Screen(WalletsUiState.Success(AccountsOverview(emptyList(), emptyList(), emptyList())))
    }

    @Test
    fun loading() = shoot("04-loading") { Screen(WalletsUiState.Loading) }

    @Test
    fun error() = shoot("05-error") { Screen(WalletsUiState.Error) }

    @Test
    fun addAccount() = shoot("06-add-account") {
        Screen()
        Editor(AccountEditorState())
    }

    @Test
    fun editAccountWithErrors() = shoot("07-edit-account-errors") {
        Screen()
        Editor(
            AccountEditorState(
                accountId = 2,
                name = "",
                type = AccountType.BANK_ACCOUNT,
                openingBalanceText = "12.345",
                icon = AccountType.BANK_ACCOUNT.defaultIcon,
                color = AccountType.BANK_ACCOUNT.defaultColor,
                currencyLocked = true,
                nameError = AccountEditorState.NameError.BLANK,
                balanceError = true,
            ),
        )
    }

    @Test
    fun accountDetails() = shoot("08-account-details") {
        Screen()
        AccountDetailsSheet(
            item = previewOverview().activeAccounts[1],
            onDismissRequest = {},
            onEdit = {},
            onArchive = {},
            onRestore = {},
            onDelete = {},
        )
    }

    @Test
    fun deleteConfirmation() = shoot("09-delete-confirmation") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.delete_confirm_title, "Wallet"),
            message = stringResource(R.string.delete_confirm_message),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @Composable
    private fun Editor(state: AccountEditorState) = AccountEditorSheet(
        state = state,
        onDismissRequest = {},
        onNameChange = {},
        onTypeChange = {},
        onCurrencyChange = {},
        onOpeningBalanceChange = {},
        onIconChange = {},
        onColorChange = {},
        onSave = {},
    )

    private companion object {
        const val FEATURE = "3-wallets"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
