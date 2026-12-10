package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringValidationError
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every recurring screen, form, sheet and state, in light and dark, to build/screenshots/9-recurring. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class RecurringScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Screen(
        state: RecurringUiState = RecurringUiState.Success(previewRules(), hasActiveAccounts = true, today = PreviewToday),
    ) = RecurringScreen(state = state, onAdd = {}, onOpenRule = {}, onOpenWallets = {}, onRetry = {})

    @Composable
    private fun Editor(state: RecurringEditorState, income: Boolean = false) = RecurringEditorContent(
        state = state,
        accounts = previewAccounts(),
        categories = if (income) previewIncomeCategories() else previewExpenseCategories(),
        today = PreviewToday,
        actions = RecurringEditorActions(),
    )

    @Test
    fun rules() = shoot("01-rules") { Screen() }

    @Test
    fun empty() = shoot("02-empty") { Screen(RecurringUiState.Success(emptyList(), hasActiveAccounts = true, today = PreviewToday)) }

    @Test
    fun needsAccount() = shoot("03-needs-account") {
        Screen(RecurringUiState.Success(emptyList(), hasActiveAccounts = false, today = PreviewToday))
    }

    @Test
    fun loading() = shoot("04-loading") { Screen(RecurringUiState.Loading) }

    @Test
    fun error() = shoot("05-error") { Screen(RecurringUiState.Error) }

    @Test
    fun newSalary() = shoot("06-new-salary") {
        Editor(
            RecurringEditorState(
                name = "Salary", kind = RecurringKind.SALARY, amountText = "35000", accountId = 1, categoryId = 11,
                startDate = PreviewToday.withDayOfMonth(25),
            ),
            income = true,
        )
    }

    @Test
    fun newSubscriptionWithBackfill() = shoot("07-new-subscription-past-start") { Editor(previewEditorState()) }

    @Test
    fun customSchedule() = shoot("08-custom-schedule") {
        Editor(
            RecurringEditorState(
                name = "Car service", kind = RecurringKind.BILL, amountText = "900", accountId = 2, categoryId = 1,
                frequency = FrequencyChoice.CUSTOM, customUnit = FrequencyUnit.WEEK, intervalText = "6",
                startDate = PreviewToday, endDate = PreviewToday.plusYears(1),
            ),
        )
    }

    @Test
    fun validationErrors() = shoot("09-validation-errors") {
        Editor(
            RecurringEditorState(
                kind = RecurringKind.OTHER_EXPENSE, amountText = "12.345", startDate = PreviewToday,
                endDate = PreviewToday.minusDays(3),
                errors = setOf(
                    RecurringValidationError.NAME_BLANK,
                    RecurringValidationError.AMOUNT_INVALID,
                    RecurringValidationError.ACCOUNT_MISSING,
                    RecurringValidationError.CATEGORY_MISSING,
                    RecurringValidationError.END_BEFORE_START,
                ),
            ),
        )
    }

    @Test
    fun editRule() = shoot("10-edit-rule") {
        val rule = previewRules()[1].rule
        Editor(
            RecurringEditorState(
                id = rule.id, name = rule.name, kind = rule.kind, amountText = "240", accountId = rule.accountId,
                originalAccountId = rule.accountId, categoryId = rule.categoryId, startDate = rule.startDate,
            ),
        )
    }

    @Test
    fun detailsWithRetry() = shoot("11-details-insufficient-balance") {
        Screen()
        RecurringDetailsSheet(previewRules()[2], previewOccurrences(), {}, {}, {}, {}, {}, {})
    }

    @Test
    fun detailsPaused() = shoot("12-details-paused") {
        Screen()
        RecurringDetailsSheet(previewRules()[3], emptyList(), {}, {}, {}, {}, {}, {})
    }

    @Test
    fun endConfirmation() = shoot("13-end-confirmation") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.end_title),
            message = stringResource(R.string.end_message),
            confirmText = stringResource(R.string.end_confirm),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    private companion object {
        const val FEATURE = "9-recurring"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
