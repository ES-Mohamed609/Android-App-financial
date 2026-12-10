package com.esmohamed609.personalfinance.feature.transfers

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransfersScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: TransfersUiState, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                TransfersScreen(
                    uiState = state,
                    onNewTransfer = { onEvent("new") },
                    onTransferClick = { onEvent("open:$it") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    @Test
    fun historyShowsRoutesAndOpensDetails() {
        val events = mutableListOf<String>()
        show(TransfersUiState.Success(previewTransfers(), previewAccounts(), PreviewToday)) { events += it }

        composeRule.onNodeWithText("CIB Payroll → Wallet").assertIsDisplayed()
        composeRule.onNodeWithText("Cash for the week").assertIsDisplayed()
        composeRule.onNodeWithTag(TransfersTestTags.item(5)).performClick()
        composeRule.onNodeWithTag(TransfersTestTags.NEW_BUTTON).performClick()

        assertEquals(listOf("open:5", "new"), events)
    }

    @Test
    fun emptyHistoryOffersANewTransfer() {
        val events = mutableListOf<String>()
        show(TransfersUiState.Success(emptyList(), previewAccounts(), PreviewToday)) { events += it }

        composeRule.onNodeWithText("No transfers yet").assertIsDisplayed()
        composeRule.onNodeWithText("New transfer").performClick()

        assertEquals(listOf("new"), events)
    }

    @Test
    fun withOneAccountExplainsWhatIsMissing() {
        show(TransfersUiState.Success(emptyList(), previewAccounts().take(1), PreviewToday))

        composeRule.onNodeWithText("Add another account").assertIsDisplayed()
    }

    @Test
    fun errorStateRetries() {
        val events = mutableListOf<String>()
        show(TransfersUiState.Error) { events += it }

        composeRule.onNodeWithText("Try again").performClick()

        assertEquals(listOf("retry"), events)
    }

    @Test
    fun editorShowsTheBalancePreviewAndTheInsufficientReason() {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                TransferEditorContent(
                    state = TransferEditorState(
                        idempotencyKey = "k",
                        fromAccountId = 1,
                        toAccountId = 3,
                        amountText = "1300",
                        date = PreviewToday,
                        insufficient = InsufficientFundsInfo(1, 1_250_00, 1_300_00),
                        errors = setOf(TransferValidationError.SAME_ACCOUNT),
                    ),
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
            }
        }

        composeRule.onNodeWithTag(TransferEditorTestTags.PREVIEW).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TransferEditorTestTags.INSUFFICIENT).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Choose two different accounts").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun detailsOfferEditAndDelete() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                TransferDetailsBody(previewTransfers().first(), onEdit = { events += "edit" }, onDelete = { events += "delete" })
            }
        }

        composeRule.onNodeWithText("Cash for the week").assertIsDisplayed()
        composeRule.onNodeWithTag(TransfersTestTags.DETAILS_EDIT).performScrollTo().performClick()
        composeRule.onNodeWithTag(TransfersTestTags.DETAILS_DELETE).performScrollTo().performClick()

        assertEquals(listOf("edit", "delete"), events)
    }
}
