package com.esmohamed609.personalfinance.feature.activity

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: ActivityUiState, onEvent: (String) -> Unit = {}) {
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                ActivityScreen(
                    uiState = state,
                    filter = TransactionFilter(),
                    categories = sampleCategories(),
                    accounts = sampleAccounts(),
                    onQueryChange = { onEvent("query:$it") },
                    onOpenFilter = { onEvent("filter:$it") },
                    onClearFilters = { onEvent("clear") },
                    onAddExpense = { onEvent("addExpense") },
                    onAddIncome = { onEvent("addIncome") },
                    onItemClick = { onEvent("item:${it.kind}:${it.id}") },
                    onOpenWallets = { onEvent("wallets") },
                    onRetry = { onEvent("retry") },
                )
            }
        }
    }

    @Test
    fun showsSpendingSummaryAndBothKinds() {
        val result = sampleResult()
        show(ActivityUiState.Success(result, hasActiveAccounts = true))

        composeRule.onNodeWithTag(ActivityTestTags.SUMMARY_SPENT)
            .assertTextContains(Money.format(result.summary.spent, "EGP"))
        val expense = result.items.first { it.kind == TransactionKind.EXPENSE }
        composeRule.onNodeWithTag(ActivityTestTags.LIST).performScrollToNode(hasTestTag(ActivityTestTags.item(expense)))
        composeRule.onNodeWithTag(ActivityTestTags.item(expense)).assertIsDisplayed()
        val income = result.items.first { it.kind == TransactionKind.INCOME }
        composeRule.onNodeWithTag(ActivityTestTags.LIST).performScrollToNode(hasTestTag(ActivityTestTags.item(income)))
        composeRule.onNodeWithTag(ActivityTestTags.item(income)).assertIsDisplayed()
    }

    @Test
    fun buttonsAndRowsReportEvents() {
        val events = mutableListOf<String>()
        val result = sampleResult()
        show(ActivityUiState.Success(result, hasActiveAccounts = true)) { events += it }

        composeRule.onNodeWithTag(ActivityTestTags.ADD_EXPENSE).performClick()
        composeRule.onNodeWithTag(ActivityTestTags.ADD_INCOME).performClick()
        composeRule.onNodeWithTag(ActivityTestTags.FILTER_TYPE).performClick()
        val first = result.items.first()
        composeRule.onNodeWithTag(ActivityTestTags.LIST).performScrollToNode(hasTestTag(ActivityTestTags.item(first)))
        // A semantics click, because the row may sit under the add buttons after scrolling.
        composeRule.onNodeWithTag(ActivityTestTags.item(first)).performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf("addExpense", "addIncome", "filter:TYPE", "item:${first.kind}:${first.id}"), events)
    }

    @Test
    fun noAccountsPointsToWallets() {
        val events = mutableListOf<String>()
        show(ActivityUiState.Success(emptyResult(), hasActiveAccounts = false)) { events += it }
        composeRule.onNodeWithText("Go to Wallets").performClick()
        assertEquals(listOf("wallets"), events)
    }

    @Test
    fun detailsShowEverythingAndOfferEditAndDelete() {
        val item = sampleTransactions().first { it.kind == TransactionKind.EXPENSE && it.notes.isNotBlank() }
        val events = mutableListOf<String>()
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = false) {
                TransactionDetailsContent(
                    item = item,
                    today = SampleToday,
                    onShowReceipt = {},
                    onEdit = { events += "edit" },
                    onDelete = { events += "delete" },
                )
            }
        }
        composeRule.onNodeWithText(item.description).assertIsDisplayed()
        composeRule.onNodeWithText(item.notes).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Essential").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TransactionDetailsTestTags.EDIT).performScrollTo().performClick()
        composeRule.onNodeWithTag(TransactionDetailsTestTags.DELETE).performScrollTo().performClick()
        assertEquals(listOf("edit", "delete"), events)
    }
}
