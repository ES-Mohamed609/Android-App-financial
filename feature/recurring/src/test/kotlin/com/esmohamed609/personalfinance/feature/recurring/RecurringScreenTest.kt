package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecurringScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: RecurringUiState, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                RecurringScreen(
                    state = state,
                    onAdd = { onEvent("add") },
                    onOpenRule = { onEvent("open:$it") },
                    onOpenWallets = { onEvent("wallets") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    @Test
    fun withoutAccountsPointsToWallets() {
        val events = mutableListOf<String>()
        show(RecurringUiState.Success(emptyList(), hasActiveAccounts = false, today = PreviewToday)) { events += it }
        composeRule.onNodeWithText("Add an account first").assertIsDisplayed()
        composeRule.onNodeWithText("Open Wallets").performClick()
        assertEquals(listOf("wallets"), events)
    }

    @Test
    fun emptyStateOffersToAddARule() {
        val events = mutableListOf<String>()
        show(RecurringUiState.Success(emptyList(), hasActiveAccounts = true, today = PreviewToday)) { events += it }
        composeRule.onNodeWithText("No recurring transactions yet").assertIsDisplayed()
        composeRule.onNodeWithText("Add a rule").performClick()
        assertEquals(listOf("add"), events)
    }

    @Test
    fun listsRulesWithAttentionBannerAndOpensDetails() {
        val events = mutableListOf<String>()
        show(RecurringUiState.Success(previewRules(), hasActiveAccounts = true, today = PreviewToday)) { events += it }
        composeRule.onNodeWithText("Salary").assertIsDisplayed()
        composeRule.onNodeWithText("Netflix").assertIsDisplayed()
        composeRule.onNodeWithTag(RecurringTestTags.LIST).performScrollToNode(hasText("1 to retry"))
        composeRule.onNodeWithText("1 to retry").assertIsDisplayed()
        composeRule.onNodeWithTag(RecurringTestTags.LIST).performScrollToNode(hasTestTag(RecurringTestTags.rule(2)))
        composeRule.onNodeWithTag(RecurringTestTags.rule(2)).performClick()
        composeRule.onNodeWithTag(RecurringTestTags.ADD).performClick()
        assertEquals(listOf("open:2", "add"), events)
    }

    @Test
    fun errorStateRetries() {
        val events = mutableListOf<String>()
        show(RecurringUiState.Error) { events += it }
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), events)
    }

    @Test
    fun detailsShowHistoryAndRetry() {
        val events = mutableListOf<String>()
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                RecurringDetailsContent(
                    details = previewRules()[2],
                    occurrences = previewOccurrences(),
                    onEdit = { events += "edit" },
                    onPauseToggle = { events += "pause" },
                    onEnd = { events += "end" },
                    onDelete = { events += "delete" },
                    onRetryOccurrence = { events += "retry:$it" },
                )
            }
        }
        composeRule.onNodeWithText("Pause").performScrollTo().performClick()
        composeRule.onNodeWithText("Not enough balance").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performScrollTo().performClick()
        assertEquals(listOf("pause", "retry:3"), events)
    }
}
