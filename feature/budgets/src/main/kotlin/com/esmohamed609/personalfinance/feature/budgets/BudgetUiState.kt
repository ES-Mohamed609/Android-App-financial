package com.esmohamed609.personalfinance.feature.budgets

import com.esmohamed609.personalfinance.core.domain.budget.BudgetDeletion
import com.esmohamed609.personalfinance.core.domain.budget.BudgetValidationError
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.budget.BudgetCategory
import com.esmohamed609.personalfinance.core.model.budget.BudgetMonthOverview
import com.esmohamed609.personalfinance.core.model.budget.CategoryBudgetStatus

sealed interface BudgetUiState {
    data object Loading : BudgetUiState
    data object Error : BudgetUiState
    data class Success(val overview: BudgetMonthOverview) : BudgetUiState
}

/** The create/edit form. [categoryId] is fixed when editing. */
data class BudgetEditorState(
    val isEdit: Boolean = false,
    val categoryId: Long? = null,
    val categoryName: String = "",
    val amountText: String = "",
    val currencyCode: String = SupportedCurrencies.DEFAULT,
    val errors: Set<BudgetValidationError> = emptySet(),
    val notFound: Boolean = false,
    val saving: Boolean = false,
    /** Categories the user can pick when adding. */
    val choices: List<BudgetCategory> = emptyList(),
)

data class BudgetMessage(val kind: Kind, val name: String, val deletion: BudgetDeletion? = null) {
    enum class Kind { SAVED, DELETED }
}

data class BudgetOverlayState(
    val editor: BudgetEditorState? = null,
    val pendingDelete: CategoryBudgetStatus? = null,
    val message: BudgetMessage? = null,
)
