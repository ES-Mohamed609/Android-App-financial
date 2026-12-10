package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.domain.budget.BudgetValidationError
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** Saves every Budget screen, sheet and state, in light and dark, to build/screenshots/8-budgets. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class BudgetScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Screen(state: BudgetUiState = BudgetUiState.Success(previewOverview())) =
        BudgetDashboardScreen(
            uiState = state,
            onPreviousMonth = {},
            onNextMonth = {},
            onAddBudget = {},
            onBudgetClick = {},
            onRetry = {},
        )

    @Test
    fun dashboard() = shoot("01-dashboard") { Screen() }

    @Test
    fun pastMonth() = shoot("02-past-month-read-only") {
        Screen(BudgetUiState.Success(previewOverview(month = YearMonth.of(2026, 11))))
    }

    @Test
    fun empty() = shoot("03-empty") { Screen(BudgetUiState.Success(previewOverview(withBudgets = false))) }

    @Test
    fun loading() = shoot("04-loading") { Screen(BudgetUiState.Loading) }

    @Test
    fun error() = shoot("05-error") { Screen(BudgetUiState.Error) }

    @Test
    fun addBudget() = shoot("06-add-budget") {
        Screen()
        Editor(
            BudgetEditorState(
                categoryId = PreviewBudgetCategories.Health.id,
                categoryName = "Health",
                amountText = "750",
                choices = listOf(PreviewBudgetCategories.Health),
            ),
        )
    }

    @Test
    fun addBudgetWithErrors() = shoot("07-add-budget-errors") {
        Screen()
        Editor(
            BudgetEditorState(
                amountText = "0",
                choices = listOf(PreviewBudgetCategories.Health),
                errors = setOf(BudgetValidationError.CATEGORY_MISSING, BudgetValidationError.AMOUNT_NOT_POSITIVE),
            ),
        )
    }

    @Test
    fun editBudget() = shoot("08-edit-budget") {
        Screen()
        Editor(
            BudgetEditorState(
                isEdit = true,
                categoryId = PreviewBudgetCategories.Food.id,
                categoryName = "Food",
                amountText = "4000.00",
            ),
        )
    }

    @Test
    fun deleteBudget() = shoot("09-delete-budget") {
        Screen()
        DeleteBudgetDialog(categoryName = "Food", onConfirm = {}, onDismissRequest = {})
    }

    @Test
    fun summaryCard() = shoot("10-summary-card") {
        BudgetSummaryCard(
            uiState = BudgetUiState.Success(previewOverview()),
            onOpen = {},
            modifier = Modifier.padding(16.dp),
        )
    }

    @Composable
    private fun Editor(state: BudgetEditorState) = BudgetEditorSheet(
        state = state,
        onSelectCategory = {},
        onAmountChange = {},
        onCurrencyChange = {},
        onSave = {},
        onDelete = {},
        onDismissRequest = {},
    )

    companion object {
        const val FEATURE = "8-budgets"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun parameters(): List<Array<Any>> = ScreenshotTheme.parameters()
    }
}
