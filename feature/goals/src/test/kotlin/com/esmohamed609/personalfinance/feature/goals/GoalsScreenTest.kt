package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class GoalsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: GoalsUiState, showArchived: Boolean = false, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                GoalsScreen(
                    uiState = state,
                    showArchived = showArchived,
                    snackbarHostState = SnackbarHostState(),
                    onAddGoal = { onEvent("add") },
                    onGoalClick = { onEvent("open:$it") },
                    onToggleArchived = { onEvent("archived") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    @Test
    fun emptyStateOffersToCreateAGoal() {
        val events = mutableListOf<String>()
        show(GoalsUiState.Success(previewOverview().copy(activeGoals = emptyList(), completedGoals = emptyList(), totals = emptyList()))) { events += it }
        composeRule.onNodeWithText("Start saving towards something").assertIsDisplayed()
        composeRule.onNodeWithText("Create a goal").performClick()
        assertEquals(listOf("add"), events)
    }

    @Test
    fun errorStateRetries() {
        val events = mutableListOf<String>()
        show(GoalsUiState.Error) { events += it }
        composeRule.onNodeWithText("Couldn't load your goals").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), events)
    }

    @Test
    fun listShowsTotalsGoalsProgressAndCompletedSection() {
        val events = mutableListOf<String>()
        show(GoalsUiState.Success(previewOverview())) { events += it }

        composeRule.onNodeWithTag(GoalsTestTags.SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithText("Total saved").assertIsDisplayed()
        composeRule.onNodeWithText("Emergency Fund").assertIsDisplayed()
        // 27,500 of 60,000 rounds to 46%.
        composeRule.onNodeWithTag(GoalsTestTags.LIST).performScrollToNode(hasTestTag(GoalsTestTags.goal(1)))
        composeRule.onNodeWithTag(GoalsTestTags.goal(1)).assertIsDisplayed()
        composeRule.onNodeWithText("46%", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(GoalsTestTags.LIST).performScrollToNode(hasText("Completed"))
        composeRule.onNodeWithTag(GoalsTestTags.LIST).performScrollToNode(hasText("Personal Savings"))
        composeRule.onNodeWithText("Personal Savings").performClick()
        assertEquals(listOf("open:5"), events)
    }

    @Test
    fun detailsShowScheduleAndHistory() {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                GoalDetailsContent(previewDetails(), {}, {}, {}, {}, {}, {})
            }
        }
        composeRule.onNodeWithTag(GoalsTestTags.DETAILS).performScrollToNode(hasText("Estimated completion"))
        composeRule.onNodeWithText("Estimated completion").assertIsDisplayed()
        composeRule.onNodeWithTag(GoalsTestTags.DETAILS).performScrollToNode(hasText("History"))
        composeRule.onNodeWithTag(GoalsTestTags.DETAILS).performScrollToNode(hasText("To Wallet"))
        composeRule.onNodeWithText("To Wallet").assertIsDisplayed()
    }

    @Test
    fun movementFormShowsTheAvailableAmountWhenTheAccountIsShort() {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                MovementForm(
                    state = MovementFormState(
                        goalId = 1,
                        goalName = "Laptop Fund",
                        currencyCode = "EGP",
                        type = SavingsMovementType.DEPOSIT,
                        saved = 0,
                        accountId = 1,
                        amountText = "5000",
                        date = LocalDate.of(2026, 12, 10),
                        idempotencyKey = "k",
                        errors = setOf(SavingsMovementError.INSUFFICIENT_FUNDS),
                        available = 2_350_00,
                    ),
                    accounts = previewAccounts(),
                    onAccountChange = {},
                    onAmountChange = {},
                    onNoteChange = {},
                    onShowDatePicker = {},
                    onWithdrawAll = {},
                    onOpenWallets = {},
                    onSubmit = {},
                )
            }
        }
        composeRule.onNode(hasText("Not enough money in this account", substring = true)).assertIsDisplayed()
    }

    @Test
    fun celebrationNamesTheGoalAndDismisses() {
        var dismissed = false
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                GoalCelebrationContent(goalName = "Emergency Fund", onDismiss = { dismissed = true })
            }
        }
        composeRule.onNodeWithText("Goal reached!").assertIsDisplayed()
        composeRule.onNodeWithText("You saved everything for Emergency Fund.").assertIsDisplayed()
        composeRule.onNodeWithText("Awesome").performClick()
        assertEquals(true, dismissed)
    }
}
