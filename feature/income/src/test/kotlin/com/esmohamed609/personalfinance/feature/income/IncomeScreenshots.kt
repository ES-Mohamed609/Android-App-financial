package com.esmohamed609.personalfinance.feature.income

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every income screen, form, sheet and state, in light and dark, to build/screenshots/4-income. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class IncomeScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    private val emptyResult = IncomeListResult(
        emptyList(),
        IncomeCalculator.summarize(emptyList(), emptyList(), PreviewToday),
        hasAnyIncome = false,
    )

    @Composable
    private fun Screen(
        state: IncomeUiState = IncomeUiState.Success(previewResult(), hasActiveAccounts = true, today = PreviewToday),
        filter: IncomeFilter = IncomeFilter(),
    ) = IncomeScreen(
        uiState = state,
        filter = filter,
        categories = previewCategories(),
        accounts = previewAccounts(),
        onQueryChange = {},
        onOpenFilter = {},
        onClearFilters = {},
        onAddIncome = {},
        onIncomeClick = {},
        onOpenWallets = {},
        onRetry = {},
    )

    @Test
    fun incomeList() = shoot("01-income-list") { Screen() }

    @Test
    fun filteredList() = shoot("02-income-filtered") {
        val filter = IncomeFilter(datePreset = DatePreset.THIS_MONTH, categoryIds = setOf(1))
        Screen(
            state = IncomeUiState.Success(previewResult(filter), hasActiveAccounts = true, today = PreviewToday),
            filter = filter,
        )
    }

    @Test
    fun empty() = shoot("03-empty") {
        Screen(IncomeUiState.Success(emptyResult, hasActiveAccounts = true, today = PreviewToday))
    }

    @Test
    fun noAccounts() = shoot("04-no-accounts") {
        Screen(IncomeUiState.Success(emptyResult, hasActiveAccounts = false, today = PreviewToday))
    }

    @Test
    fun loading() = shoot("05-loading") { Screen(IncomeUiState.Loading) }

    @Test
    fun error() = shoot("06-error") { Screen(IncomeUiState.Error) }

    @Test
    fun addIncome() = shoot("07-add-income") {
        Screen()
        Editor(IncomeEditorState(date = PreviewToday, accountId = 2, categoryId = 1))
    }

    @Test
    fun addIncomeWithErrors() = shoot("08-add-income-errors") {
        Screen()
        Editor(
            IncomeEditorState(
                date = PreviewToday,
                amountText = "12.345",
                errors = setOf(
                    IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS,
                    IncomeValidationError.ACCOUNT_MISSING,
                    IncomeValidationError.CATEGORY_MISSING,
                ),
            ),
        )
    }

    @Test
    fun editIncome() = shoot("09-edit-income") {
        Screen()
        val income = previewIncome()[1].income
        Editor(
            IncomeEditorState(
                incomeId = income.id,
                amountText = "3500",
                accountId = income.accountId,
                categoryId = income.categoryId,
                date = income.date,
                description = income.description,
                notes = income.notes,
                originalAccountId = income.accountId,
                originalCategoryId = income.categoryId,
            ),
        )
    }

    @Test
    fun dateFilter() = shoot("10-date-filter") {
        Screen()
        DateFilterSheet(selected = DatePreset.THIS_MONTH, onSelect = {}, onDismissRequest = {})
    }

    @Test
    fun sourceFilter() = shoot("11-source-filter") {
        Screen()
        CategoryFilterSheet(
            categories = previewCategories(),
            selected = setOf(1L, 2L),
            onToggle = {},
            onClear = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun accountFilter() = shoot("12-account-filter") {
        Screen()
        AccountFilterSheet(
            accounts = previewAccounts(),
            selected = setOf(2L),
            onToggle = {},
            onClear = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun manageSources() = shoot("13-manage-sources") {
        Screen()
        CategoryManagerSheet(
            categories = previewCategories(),
            onAdd = {},
            onRename = {},
            onRemove = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun deleteConfirmation() = shoot("14-delete-confirmation") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title),
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @Composable
    private fun Editor(state: IncomeEditorState) = IncomeEditorDialog(
        state = state,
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
        onSave = {},
        onDelete = {},
    )

    private companion object {
        const val FEATURE = "4-income"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
