package com.esmohamed609.personalfinance.feature.expense

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseValidationError
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.expense.DefaultExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.saveScreenshot
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import com.esmohamed609.personalfinance.core.screenshot.setScreenshotContent
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/** Saves the expense form, its states and the category tools, in light and dark, to build/screenshots/5-expenses. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ExpenseScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.of(2026, 12, 10)

    private val categories = DefaultExpenseCategory.entries.mapIndexed { index, key -> ExpenseCategory(index + 1L, key.defaultName, key) } +
        ExpenseCategory(100, "Gym", null)

    private val accounts = listOf(
        account(1, "Wallet", AccountType.CASH, 850_00),
        account(2, "CIB Payroll", AccountType.BANK_ACCOUNT, 41_220_50),
        account(3, "Vodafone Cash", AccountType.VODAFONE_CASH, 600_00),
    )

    private fun account(id: Long, name: String, type: AccountType, balance: Long) = AccountWithBalance(
        Account(id, name, type, "EGP", 0, Instant.parse("2026-12-01T09:00:00Z"), type.defaultIcon, type.defaultColor, true),
        balance,
    )

    private fun shoot(name: String, content: @Composable () -> Unit) = composeRule.screenshot(FEATURE, name, theme, content)

    @Composable
    private fun Form(state: ExpenseEditorState, balanceAfter: Long? = null) = ExpenseEditorContent(
        state = state,
        categories = categories,
        accounts = accounts,
        today = today,
        balanceAfter = balanceAfter,
        actions = ExpenseEditorActions(),
    )

    @Test
    fun newExpense() = shoot("20-add-expense") {
        Form(ExpenseEditorState(date = today, accountId = 1))
    }

    @Test
    fun filledExpense() = shoot("21-add-expense-filled") {
        Form(
            ExpenseEditorState(
                date = today,
                amountText = "420.75",
                accountId = 2,
                categoryId = 1,
                necessity = Necessity.ESSENTIAL,
                description = "Weekly groceries",
                notes = "Carrefour Maadi",
            ),
            balanceAfter = 40_799_75,
        )
    }

    @Test
    fun errors() = shoot("22-add-expense-errors") {
        Form(
            ExpenseEditorState(
                date = today,
                amountText = "12.345",
                errors = setOf(
                    ExpenseValidationError.AMOUNT_TOO_MANY_DECIMALS,
                    ExpenseValidationError.ACCOUNT_MISSING,
                    ExpenseValidationError.CATEGORY_MISSING,
                    ExpenseValidationError.NECESSITY_MISSING,
                ),
            ),
        )
    }

    @Test
    fun overdraftWarning() = shoot("23-overdraft-warning") {
        Form(
            ExpenseEditorState(
                date = today.minusDays(12),
                amountText = "1200",
                accountId = 1,
                categoryId = 3,
                necessity = Necessity.OPTIONAL,
                description = "New headphones",
            ),
            balanceAfter = -350_00,
        )
    }

    @Test
    fun editWithReceipt() {
        val receipt = writeSampleReceipt(folder.root)
        composeRule.setScreenshotContent(theme) {
            Form(
                ExpenseEditorState(
                    expenseId = 1,
                    date = today,
                    amountText = "420.75",
                    accountId = 1,
                    categoryId = 1,
                    necessity = Necessity.ESSENTIAL,
                    necessityChosen = true,
                    description = "Weekly groceries",
                    notes = "Carrefour Maadi",
                    receiptUri = receipt,
                    originalAccountId = 1,
                    originalCategoryId = 1,
                    originalAmount = 420_75,
                ),
                balanceAfter = 850_00,
            )
        }
        // The receipt decodes off the main thread.
        Thread.sleep(1_500)
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.saveScreenshot(FEATURE, "24-edit-expense-receipt", theme)
    }

    @Test
    fun manageCategories() = shoot("25-manage-categories") {
        Form(ExpenseEditorState(date = today, accountId = 1))
        ExpenseCategoryManagerSheet(categories = categories, onAdd = {}, onRename = {}, onRemove = {}, onDismissRequest = {})
    }

    @Test
    fun newCategory() = shoot("26-new-category") {
        Form(ExpenseEditorState(date = today, accountId = 1))
        ExpenseCategoryNameDialog(
            state = ExpenseCategoryDialogState(name = "Pets"),
            onNameChange = {},
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @Test
    fun deleteConfirmation() = shoot("27-delete-expense") {
        Form(ExpenseEditorState(expenseId = 1, date = today, amountText = "185", accountId = 3, categoryId = 6, necessity = Necessity.OPTIONAL))
        FinanceAlertDialog(
            title = stringResource(R.string.expense_delete_title),
            message = stringResource(R.string.expense_delete_message),
            confirmText = stringResource(R.string.expense_delete_confirm),
            dismissText = stringResource(R.string.expense_cancel),
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    private companion object {
        const val FEATURE = "5-expenses"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}
