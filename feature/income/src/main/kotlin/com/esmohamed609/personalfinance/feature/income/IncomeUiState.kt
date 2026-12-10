package com.esmohamed609.personalfinance.feature.income

import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.model.income.Income
import java.time.LocalDate

/** What the income list shows. */
sealed interface IncomeUiState {
    data object Loading : IncomeUiState
    data object Error : IncomeUiState
    data class Success(
        val result: IncomeListResult,
        /** False when the user has no active account to receive income yet. */
        val hasActiveAccounts: Boolean,
        val today: LocalDate,
    ) : IncomeUiState
}

/** Which filter sheet is open. */
enum class IncomeFilterSheet { DATE, CATEGORY, ACCOUNT }

/** Sheets, dialogs and messages layered over the list. */
data class IncomeOverlayState(
    val editor: IncomeEditorState? = null,
    /** Income waiting for delete confirmation. */
    val pendingDeleteId: Long? = null,
    val filterSheet: IncomeFilterSheet? = null,
    val showCustomRangePicker: Boolean = false,
    val showCategoryManager: Boolean = false,
    val categoryDialog: CategoryDialogState? = null,
    val message: IncomeMessage? = null,
)

/** The income form, for a new income ([incomeId] null) or an edit. */
data class IncomeEditorState(
    val incomeId: Long? = null,
    val amountText: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val date: LocalDate,
    val description: String = "",
    val notes: String = "",
    /** The saved account and category, which stay selectable even when archived. */
    val originalAccountId: Long? = null,
    val originalCategoryId: Long? = null,
    val errors: Set<IncomeValidationError> = emptySet(),
    val isSaving: Boolean = false,
    val showDatePicker: Boolean = false,
) {
    val isNew: Boolean get() = incomeId == null
}

/** Add ([categoryId] null) or rename a custom category. */
data class CategoryDialogState(
    val categoryId: Long? = null,
    val name: String = "",
    val error: CategoryValidationError? = null,
    /** When true, a newly created category is selected in the open income form. */
    val selectInEditor: Boolean = false,
)

/** One-off confirmation shown in a snackbar. */
data class IncomeMessage(
    val kind: Kind,
    /** Set for [Kind.DELETED] so the snackbar can offer Undo. */
    val deleted: Income? = null,
    val name: String = "",
) {
    enum class Kind { ADDED, UPDATED, DELETED, RESTORE_FAILED, NOT_FOUND, CATEGORY_DELETED, CATEGORY_ARCHIVED }
}

// Errors cleared when the user edits the matching field.
internal val AmountErrors = setOf(
    IncomeValidationError.AMOUNT_BLANK,
    IncomeValidationError.AMOUNT_INVALID,
    IncomeValidationError.AMOUNT_NOT_POSITIVE,
    IncomeValidationError.AMOUNT_TOO_LARGE,
    IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS,
)
internal val AccountErrors = setOf(IncomeValidationError.ACCOUNT_MISSING, IncomeValidationError.ACCOUNT_ARCHIVED)
internal val CategoryErrors = setOf(IncomeValidationError.CATEGORY_MISSING, IncomeValidationError.CATEGORY_ARCHIVED)
internal val DateErrors = setOf(IncomeValidationError.DATE_IN_FUTURE)
internal val DescriptionErrors = setOf(IncomeValidationError.DESCRIPTION_TOO_LONG)
internal val NotesErrors = setOf(IncomeValidationError.NOTES_TOO_LONG)
