package com.esmohamed609.personalfinance.feature.transfers

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every transfer screen, form, sheet and state, in light and dark, to build/screenshots/6-transfers. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class TransfersScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Screen(state: TransfersUiState = TransfersUiState.Success(previewTransfers(), previewAccounts(), PreviewToday)) =
        TransfersScreen(uiState = state, onNewTransfer = {}, onTransferClick = {}, onRetry = {})

    @Composable
    private fun Editor(state: TransferEditorState) = TransferEditorContent(
        state = state,
        accounts = previewAccounts(),
        today = PreviewToday,
        onDismissRequest = {},
        onAmountChange = {},
        onFromChange = {},
        onToChange = {},
        onSwap = {},
        onDateChange = {},
        onShowDatePicker = {},
        onNotesChange = {},
        onSave = {},
    )

    @Test
    fun history() = shoot("01-history") { Screen() }

    @Test
    fun empty() = shoot("02-empty") { Screen(TransfersUiState.Success(emptyList(), previewAccounts(), PreviewToday)) }

    @Test
    fun needsAccounts() = shoot("03-needs-two-accounts") {
        Screen(TransfersUiState.Success(emptyList(), previewAccounts().take(1), PreviewToday))
    }

    @Test
    fun loading() = shoot("04-loading") { Screen(TransfersUiState.Loading) }

    @Test
    fun error() = shoot("05-error") { Screen(TransfersUiState.Error) }

    @Test
    fun newTransfer() = shoot("06-new-transfer") {
        Editor(
            TransferEditorState(
                idempotencyKey = "k",
                fromAccountId = 2,
                toAccountId = 1,
                amountText = "1500",
                date = PreviewToday,
                notes = "Cash for the week",
            ),
        )
    }

    @Test
    fun insufficientBalance() = shoot("07-insufficient-balance") {
        Editor(
            TransferEditorState(
                idempotencyKey = "k",
                fromAccountId = 1,
                toAccountId = 3,
                amountText = "1300",
                date = PreviewToday,
                insufficient = InsufficientFundsInfo(1, 1_250_00, 1_300_00),
            ),
        )
    }

    @Test
    fun validationErrors() = shoot("08-validation-errors") {
        Editor(
            TransferEditorState(
                idempotencyKey = "k",
                fromAccountId = 1,
                toAccountId = 1,
                amountText = "12.345",
                date = PreviewToday,
                errors = setOf(TransferValidationError.AMOUNT_TOO_MANY_DECIMALS, TransferValidationError.SAME_ACCOUNT),
            ),
        )
    }

    @Test
    fun editTransfer() = shoot("09-edit-transfer") {
        val transfer = previewTransfers().first().transfer
        Editor(
            TransferEditorState(
                transferId = transfer.id,
                idempotencyKey = transfer.idempotencyKey,
                fromAccountId = transfer.fromAccountId,
                toAccountId = transfer.toAccountId,
                amountText = "2000",
                date = transfer.date,
                notes = transfer.notes,
                originalFromId = transfer.fromAccountId,
                originalToId = transfer.toAccountId,
                originalAmount = transfer.amount,
            ),
        )
    }

    @Test
    fun details() = shoot("10-details") {
        Screen()
        TransferDetailsSheet(previewTransfers().first(), onDismissRequest = {}, onEdit = {}, onDelete = {})
    }

    @Test
    fun deleteConfirmation() = shoot("11-delete-confirmation") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title),
            message = stringResource(R.string.delete_message, "EGP 2,000.00", "CIB Payroll", "Wallet"),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.delete_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    private companion object {
        const val FEATURE = "6-transfers"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
