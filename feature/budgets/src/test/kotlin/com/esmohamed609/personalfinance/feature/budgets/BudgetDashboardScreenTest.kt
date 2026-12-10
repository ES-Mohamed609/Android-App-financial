package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class BudgetDashboardScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: BudgetUiState, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                BudgetDashboardScreen(
                    uiState = state,
                    onPreviousMonth = { onEvent("previous") },
                    onNextMonth = { onEvent("next") },
                    onAddBudget = { onEvent("add") },
                    onBudgetClick = { onEvent("open:${it.category.name}") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    private fun progress(value: Float) = SemanticsMatcher.expectValue(
        SemanticsProperties.ProgressBarRangeInfo,
        ProgressBarRangeInfo(value, 0f..1f),
    )

    @Test
    fun emptyCurrentMonth_offersToAddBudget() {
        val events = mutableListOf<String>()
        show(BudgetUiState.Success(previewOverview(withBudgets = false))) { events += it }

        composeRule.onNodeWithText("Plan your month").assertIsDisplayed()
        composeRule.onNodeWithText("Add budget").performClick()
        assertEquals(listOf("add"), events)
    }

    @Test
    fun overview_showsTotalsAndComparison() {
        show(BudgetUiState.Success(previewOverview()))

        composeRule.onNodeWithText("December 2026").assertIsDisplayed()
        composeRule.onNodeWithTag(BudgetTestTags.overview("EGP")).assertIsDisplayed()
        composeRule.onNodeWithText("75% used").assertIsDisplayed()
        composeRule.onNodeWithText("14 days left").assertIsDisplayed()
        composeRule.onNodeWithTag(BudgetTestTags.NEXT_MONTH).assertIsNotEnabled()
    }

    @Test
    fun alerts_listReachedThresholdsMostSevereFirst() {
        show(BudgetUiState.Success(previewOverview()))

        composeRule.onNode(hasScrollableList()).performScrollToNode(hasTestTag(BudgetTestTags.ALERTS))
        composeRule.onNodeWithText("Entertainment is over budget").assertExists()
        composeRule.onNodeWithText("Food reached 90% of its budget").assertExists()
        composeRule.onNodeWithText("Transportation reached 50% of its budget").assertExists()
        composeRule.onNodeWithTag(BudgetTestTags.alert(PreviewBudgetCategories.Gym.id)).assertDoesNotExist()
    }

    @Test
    fun categoryCards_showProgressRemainingAndOpenEditor() {
        val events = mutableListOf<String>()
        show(BudgetUiState.Success(previewOverview())) { events += it }
        val food = PreviewBudgetCategories.Food.id

        composeRule.onNode(hasScrollableList()).performScrollToNode(hasTestTag(BudgetTestTags.item(food)))
        composeRule.onNodeWithTag(BudgetTestTags.progress(food), useUnmergedTree = true).assert(progress(0.91f))
        // The Add budget button floats over the list, so trigger the card's click action directly.
        composeRule.onNodeWithTag(BudgetTestTags.item(food)).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("open:Food"), events)

        val entertainment = PreviewBudgetCategories.Entertainment.id
        composeRule.onNode(hasScrollableList()).performScrollToNode(hasTestTag(BudgetTestTags.item(entertainment)))
        // Over budget: the bar is full and the card says by how much.
        composeRule.onNodeWithTag(BudgetTestTags.progress(entertainment), useUnmergedTree = true).assert(progress(1f))
    }

    @Test
    fun pastMonth_isReadOnly() {
        val events = mutableListOf<String>()
        show(BudgetUiState.Success(previewOverview(month = YearMonth.of(2026, 11)))) { events += it }

        composeRule.onNodeWithTag(BudgetTestTags.READ_ONLY).assertIsDisplayed()
        composeRule.onNodeWithTag(BudgetTestTags.ADD).assertDoesNotExist()
        composeRule.onNodeWithTag(BudgetTestTags.NEXT_MONTH).performClick()
        assertEquals(listOf("next"), events)
    }

    @Test
    fun error_offersRetry() {
        val events = mutableListOf<String>()
        show(BudgetUiState.Error) { events += it }
        composeRule.onNodeWithText("Couldn't load your budgets").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), events)
    }

    private fun hasScrollableList() = SemanticsMatcher.keyIsDefined(SemanticsProperties.IndexForKey)
}
