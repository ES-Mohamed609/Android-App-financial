package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.domain.savings.SavingsValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every Goals screen, sheet and state, in light and dark, to build/screenshots/7-goals. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class GoalsScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Screen(state: GoalsUiState = GoalsUiState.Success(previewOverview()), showArchived: Boolean = false) =
        GoalsScreen(
            uiState = state,
            showArchived = showArchived,
            snackbarHostState = remember { SnackbarHostState() },
            onAddGoal = {},
            onGoalClick = {},
            onToggleArchived = {},
            onRetry = {},
        )

    @Test
    fun goals() = shoot("01-goals") { Screen() }

    @Test
    fun goalsWithArchived() = shoot("02-goals-with-archived") { Screen(showArchived = true) }

    @Test
    fun empty() = shoot("03-empty") {
        Screen(GoalsUiState.Success(SavingsOverview(emptyList(), emptyList(), emptyList(), emptyList())))
    }

    @Test
    fun loading() = shoot("04-loading") { Screen(GoalsUiState.Loading) }

    @Test
    fun error() = shoot("05-error") { Screen(GoalsUiState.Error) }

    @Test
    fun goalDetails() = shoot("06-goal-details") {
        Screen()
        GoalDetailsSheet(
            details = previewDetails(),
            onDismissRequest = {},
            onDeposit = {},
            onWithdraw = {},
            onEdit = {},
            onArchive = {},
            onRestore = {},
            onDelete = {},
        )
    }

    @Test
    fun newGoal() = shoot("07-new-goal") {
        Screen()
        Editor(GoalEditorState(startDate = PreviewToday))
    }

    @Test
    fun editGoalWithErrors() = shoot("08-edit-goal-errors") {
        Screen()
        Editor(
            GoalEditorState(
                goalId = 3,
                name = "",
                targetText = "12.345",
                startDate = PreviewToday,
                targetDate = PreviewToday.minusDays(5),
                icon = GoalIcon.LAPTOP,
                color = AccountColor.INDIGO,
                currencyLocked = true,
                errors = setOf(
                    SavingsValidationError.NAME_BLANK,
                    SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS,
                    SavingsValidationError.TARGET_DATE_BEFORE_START,
                ),
            ),
        )
    }

    @Test
    fun deposit() = shoot("09-deposit") {
        Screen()
        Movement(movementState(SavingsMovementType.DEPOSIT).copy(accountId = 2, amountText = "2,500", note = "December"))
    }

    @Test
    fun withdrawInsufficient() = shoot("10-withdraw-too-much") {
        Screen()
        Movement(
            movementState(SavingsMovementType.WITHDRAWAL).copy(
                accountId = 1,
                amountText = "30,000",
                errors = setOf(SavingsMovementError.EXCEEDS_SAVED),
                available = 27_500_00,
            ),
        )
    }

    @Test
    fun deleteConfirmation() = shoot("11-delete-confirmation") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title, "Investment Fund"),
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.details_delete),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun deleteBlocked() = shoot("12-delete-blocked") {
        Screen()
        FinanceAlertDialog(
            title = stringResource(R.string.delete_blocked_title, "Emergency Fund"),
            message = stringResource(R.string.delete_blocked_message),
            confirmText = stringResource(R.string.details_archive),
            dismissText = stringResource(R.string.editor_cancel),
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun completionCelebration() = shoot("13-goal-completed") {
        Screen()
        // Captured mid-burst so the confetti is visible; the real dialog animates in.
        Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            GoalCelebrationContent(goalName = "Laptop Fund", onDismiss = {}, animate = false)
        }
    }

    private fun movementState(type: SavingsMovementType) = MovementFormState(
        goalId = 1,
        goalName = "Emergency Fund",
        currencyCode = "EGP",
        type = type,
        saved = 27_500_00,
        date = PreviewToday,
        idempotencyKey = "screenshot",
    )

    @Composable
    private fun Editor(state: GoalEditorState) = GoalEditorSheet(
        state = state,
        today = PreviewToday,
        onDismissRequest = {},
        onNameChange = {},
        onTargetChange = {},
        onCurrencyChange = {},
        onIconChange = {},
        onColorChange = {},
        onShowDatePicker = {},
        onStartDateChange = {},
        onTargetDateChange = {},
        onSave = {},
    )

    @Composable
    private fun Movement(state: MovementFormState) = MovementSheet(
        state = state,
        accounts = previewAccounts(),
        today = PreviewToday,
        onDismissRequest = {},
        onAccountChange = {},
        onAmountChange = {},
        onNoteChange = {},
        onShowDatePicker = {},
        onDateChange = {},
        onWithdrawAll = {},
        onOpenWallets = {},
        onSubmit = {},
    )

    private companion object {
        const val FEATURE = "7-goals"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
