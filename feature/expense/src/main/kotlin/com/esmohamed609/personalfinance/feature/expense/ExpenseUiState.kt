package com.esmohamed609.personalfinance.feature.expense

import com.esmohamed609.personalfinance.core.domain.expense.ExpenseValidationError
import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import java.time.LocalDate

/** Sheets, dialogs and messages for adding, editing and deleting expenses. */
data class ExpenseOverlayState(
    val editor: ExpenseEditorState? = null,
    /** Expense waiting for delete confirmation. */
    val pendingDeleteId: Long? = null,
    val showCategoryManager: Boolean = false,
    val categoryDialog: ExpenseCategoryDialogState? = null,
    val message: ExpenseMessage? = null,
)

/** The expense form, for a new expense ([expenseId] null) or an edit. */
data class ExpenseEditorState(
    val expenseId: Long? = null,
    val amountText: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val necessity: Necessity? = null,
    /** True once the user picked a necessity themselves, so a category change no longer overrides it. */
    val necessityChosen: Boolean = false,
    val date: LocalDate,
    val description: String = "",
    val notes: String = "",
    val receiptUri: String? = null,
    val isImportingReceipt: Boolean = false,
    /** The saved account, category and amount, which stay selectable / count back when editing. */
    val originalAccountId: Long? = null,
    val originalCategoryId: Long? = null,
    val originalAmount: Long = 0L,
    val errors: Set<ExpenseValidationError> = emptySet(),
    val isSaving: Boolean = false,
    val showDatePicker: Boolean = false,
) {
    val isNew: Boolean get() = expenseId == null
}

/** Add ([categoryId] null) or rename a custom category. */
data class ExpenseCategoryDialogState(
    val categoryId: Long? = null,
    val name: String = "",
    val error: CategoryValidationError? = null,
    /** When true, a newly created category is selected in the open form. */
    val selectInEditor: Boolean = false,
)

/** One-off confirmation shown in a snackbar. */
data class ExpenseMessage(
    val kind: Kind,
    /** Set for [Kind.DELETED] so the snackbar can offer Undo. */
    val deleted: Expense? = null,
    val name: String = "",
) {
    enum class Kind {
        ADDED,
        UPDATED,
        DELETED,
        RESTORE_FAILED,
        NOT_FOUND,
        CATEGORY_DELETED,
        CATEGORY_ARCHIVED,
        RECEIPT_FAILED,
    }
}

// Errors cleared when the user edits the matching field.
internal val AmountErrors = setOf(
    ExpenseValidationError.AMOUNT_BLANK,
    ExpenseValidationError.AMOUNT_INVALID,
    ExpenseValidationError.AMOUNT_NOT_POSITIVE,
    ExpenseValidationError.AMOUNT_TOO_LARGE,
    ExpenseValidationError.AMOUNT_TOO_MANY_DECIMALS,
)
internal val AccountErrors = setOf(ExpenseValidationError.ACCOUNT_MISSING, ExpenseValidationError.ACCOUNT_ARCHIVED)
internal val CategoryErrors = setOf(ExpenseValidationError.CATEGORY_MISSING, ExpenseValidationError.CATEGORY_ARCHIVED)
