package com.esmohamed609.personalfinance.feature.income

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: IncomeUiState,
        filter: IncomeFilter = IncomeFilter(),
        onEvent: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                IncomeScreen(
                    uiState = state,
                    filter = filter,
                    categories = previewCategories(),
                    accounts = previewAccounts(),
                    onQueryChange = { onEvent("query:$it") },
                    onOpenFilter = { onEvent("filter:$it") },
                    onClearFilters = { onEvent("clear") },
                    onAddIncome = { onEvent("add") },
                    onIncomeClick = { onEvent("open:${it.income.id}") },
                    onOpenWallets = { onEvent("wallets") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    private fun empty(hasAccounts: Boolean) = IncomeUiState.Success(
        IncomeListResult(emptyList(), IncomeCalculator.summarize(emptyList(), emptyList(), PreviewToday), false),
        hasActiveAccounts = hasAccounts,
        today = PreviewToday,
    )

    @Test
    fun withoutAccountsPointsToWallets() {
        val events = mutableListOf<String>()
        show(empty(hasAccounts = false)) { events += it }

        composeRule.onNodeWithText("Add an account first").assertIsDisplayed()
        composeRule.onNodeWithText("Go to Wallets").performClick()

        assertEquals(listOf("wallets"), events)
    }

    @Test
    fun emptyStateOffersToAddIncome() {
        val events = mutableListOf<String>()
        show(empty(hasAccounts = true)) { events += it }

        composeRule.onNodeWithText("No income yet").assertIsDisplayed()
        composeRule.onNodeWithText("Add income").performClick()

        assertEquals(listOf("add"), events)
    }

    @Test
    fun listShowsSummaryGroupsAndOpensAnIncome() {
        val events = mutableListOf<String>()
        show(IncomeUiState.Success(previewResult(), hasActiveAccounts = true, today = PreviewToday)) { events += it }

        composeRule.onNodeWithTag(IncomeTestTags.SUMMARY).assertIsDisplayed()
        composeRule.onNodeWithText("Total income").assertIsDisplayed()
        // The summary card fills most of the small test screen, so scroll to the first day header.
        composeRule.onNodeWithTag(IncomeTestTags.LIST).performScrollToNode(hasText("Today"))
        composeRule.onNodeWithText("Today").assertIsDisplayed()

        composeRule.onNodeWithTag(IncomeTestTags.LIST).performScrollToNode(hasTestTag(IncomeTestTags.item(3)))
        composeRule.onNodeWithText("December salary").assertIsDisplayed().performClick()

        assertEquals(listOf("open:3"), events)
    }

    @Test
    fun searchAndFilterChipsReportEvents() {
        val events = mutableListOf<String>()
        show(IncomeUiState.Success(previewResult(), hasActiveAccounts = true, today = PreviewToday)) { events += it }

        composeRule.onNodeWithTag(IncomeTestTags.SEARCH).performTextInput("salary")
        composeRule.onNodeWithTag(IncomeTestTags.FILTER_DATE).performClick()
        composeRule.onNodeWithTag(IncomeTestTags.FILTER_SOURCE).performClick()
        composeRule.onNodeWithTag(IncomeTestTags.FILTER_ACCOUNT).performClick()

        assertEquals(
            listOf("query:salary", "filter:DATE", "filter:CATEGORY", "filter:ACCOUNT"),
            events,
        )
    }

    @Test
    fun noMatchesOffersToClearFilters() {
        val events = mutableListOf<String>()
        val filter = IncomeFilter(query = "nothing like this")
        show(
            IncomeUiState.Success(previewResult(filter), hasActiveAccounts = true, today = PreviewToday),
            filter = filter,
        ) { events += it }

        composeRule.onNodeWithText("No matching income").assertIsDisplayed()
        composeRule.onNodeWithText("Clear filters").performClick()

        assertEquals(listOf("clear"), events)
    }

    @Test
    fun editorShowsValidationErrorsAndSaves() {
        var saves = 0
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                IncomeEditorContent(
                    state = IncomeEditorState(
                        amountText = "0",
                        accountId = 1,
                        date = PreviewToday,
                        errors = setOf(IncomeValidationError.AMOUNT_NOT_POSITIVE, IncomeValidationError.CATEGORY_MISSING),
                    ),
                    categories = previewCategories(),
                    accounts = previewAccounts(),
                    today = PreviewToday,
                    onDismissRequest = {},
                    onAmountChange = {},
                    onAccountChange = {},
                    onCategoryChange = {},
                    onAddCategory = {},
                    onManageCategories = {},
                    onDateChange = {},
                    onShowDatePicker = {},
                    onDescriptionChange = {},
                    onNotesChange = {},
                    onSave = { saves++ },
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("New income").assertIsDisplayed()
        composeRule.onNodeWithText("Income must be more than zero").assertIsDisplayed()
        composeRule.onNodeWithText("Choose where this income came from").assertExists()
        composeRule.onNodeWithTag(IncomeEditorTestTags.SAVE).performScrollTo().performClick()

        assertEquals(1, saves)
    }
}
