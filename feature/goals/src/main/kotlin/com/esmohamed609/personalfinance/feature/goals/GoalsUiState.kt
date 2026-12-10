package com.esmohamed609.personalfinance.feature.goals

import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.domain.savings.SavingsValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoal
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import java.time.LocalDate

/** What the goals list shows. */
sealed interface GoalsUiState {
    data object Loading : GoalsUiState
    data object Error : GoalsUiState
    data class Success(val overview: SavingsOverview) : GoalsUiState
}

/** Sheets, dialogs and messages layered over the list. */
data class GoalsOverlayState(
    /** Goal whose details sheet is open. */
    val selectedGoalId: Long? = null,
    val editor: GoalEditorState? = null,
    val movement: MovementFormState? = null,
    /** Goal waiting for delete confirmation. */
    val pendingDelete: SavingsGoal? = null,
    /** Goal that can't be deleted because money moved through it; the user is offered archive. */
    val deleteBlocked: SavingsGoal? = null,
    val showArchived: Boolean = false,
    /** Name of the goal that was just reached; shows the completion celebration while set. */
    val celebration: String? = null,
    val message: GoalsMessage? = null,
)

data class GoalsMessage(val kind: Kind, val goalName: String, val goalId: Long? = null) {
    enum class Kind { CREATED, UPDATED, ARCHIVED, RESTORED, DELETED, DEPOSITED, WITHDRAWN, FAILED }
}

/** Form for creating ([goalId] null) or editing a goal. */
data class GoalEditorState(
    val goalId: Long? = null,
    val name: String = "",
    val targetText: String = "",
    val currencyCode: String = SupportedCurrencies.DEFAULT,
    val startDate: LocalDate,
    val targetDate: LocalDate? = null,
    val icon: GoalIcon = GoalIcon.SAVINGS,
    val color: AccountColor = AccountColor.EMERALD,
    val currencyLocked: Boolean = false,
    val errors: Set<SavingsValidationError> = emptySet(),
    val isSaving: Boolean = false,
    val datePicker: DateField? = null,
) {
    val isNew: Boolean get() = goalId == null

    enum class DateField { START, TARGET }
}

/** Form for a deposit into or withdrawal from [goalId]. */
data class MovementFormState(
    val goalId: Long,
    val goalName: String,
    val currencyCode: String,
    val type: SavingsMovementType,
    /** What is in the goal now; the most a withdrawal can take. */
    val saved: Long,
    val accountId: Long? = null,
    val amountText: String = "",
    val date: LocalDate,
    val note: String = "",
    /** Generated when the form opens and kept for every retry, so money can only move once. */
    val idempotencyKey: String,
    val errors: Set<SavingsMovementError> = emptySet(),
    /** Available amount reported with INSUFFICIENT_FUNDS or EXCEEDS_SAVED. */
    val available: Long? = null,
    val isSaving: Boolean = false,
    val showDatePicker: Boolean = false,
)

/** Accounts a movement can use: active, same currency as the goal. */
internal fun List<AccountWithBalance>.eligibleFor(currencyCode: String) =
    filter { it.account.isActive && it.account.type.isUserSelectable && it.account.currencyCode == currencyCode }
