package com.esmohamed609.personalfinance.feature.wallets

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp")
class WalletsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: WalletsUiState, showArchived: Boolean = false, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                WalletsScreen(
                    uiState = state,
                    showArchived = showArchived,
                    onAddAccount = { onEvent("add") },
                    onAccountClick = { onEvent("open:$it") },
                    onToggleArchived = { onEvent("toggle") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    @Test
    fun emptyStateOffersToAddAnAccount() {
        val events = mutableListOf<String>()
        show(WalletsUiState.Success(AccountsOverview(emptyList(), emptyList(), emptyList()))) { events += it }

        composeRule.onNodeWithText("No accounts yet").assertIsDisplayed()
        composeRule.onNodeWithText("Add account").performClick()

        assertEquals(listOf("add"), events)
    }

    @Test
    fun showsTotalAndEveryActiveAccount() {
        val events = mutableListOf<String>()
        show(WalletsUiState.Success(previewOverview())) { events += it }

        composeRule.onNodeWithTag(WalletsTestTags.TOTAL).assertIsDisplayed()
        composeRule.onNodeWithText("Total balance").assertIsDisplayed()
        // The EGP total covers the three EGP accounts; USD is listed separately.
        composeRule.onNodeWithText("Across 3 active accounts").assertIsDisplayed()
        composeRule.onNodeWithText("Other currencies").assertIsDisplayed()

        listOf(1L to "Wallet", 2L to "CIB Payroll", 3L to "Vodafone Cash").forEach { (id, name) ->
            composeRule.onNodeWithTag(WalletsTestTags.LIST).performScrollToNode(hasTestTag(WalletsTestTags.account(id)))
            composeRule.onNodeWithText(name).assertIsDisplayed()
        }

        composeRule.onNodeWithTag(WalletsTestTags.LIST)
            .performScrollToNode(hasTestTag(WalletsTestTags.account(4)))
        composeRule.onNodeWithText("Dollar savings").assertIsDisplayed().performClick()

        assertEquals(listOf("open:4"), events)
    }

    @Test
    fun archivedAccountsAreCollapsedUntilToggled() {
        val events = mutableListOf<String>()
        show(WalletsUiState.Success(previewOverview())) { events += it }

        composeRule.onNodeWithTag(WalletsTestTags.LIST)
            .performScrollToNode(hasTestTag(WalletsTestTags.ARCHIVED_TOGGLE))
        composeRule.onNodeWithText("Archived (1)").assertIsDisplayed().performClick()
        assertTrue(composeRule.onAllNodesWithTextCount("Old card") == 0)
        assertEquals(listOf("toggle"), events)
    }

    @Test
    fun errorStateOffersRetry() {
        val events = mutableListOf<String>()
        show(WalletsUiState.Error) { events += it }

        composeRule.onNodeWithText("Try again").performClick()

        assertEquals(listOf("retry"), events)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().size
}
