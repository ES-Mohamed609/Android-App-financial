package com.esmohamed609.personalfinance.feature.recurring

import com.esmohamed609.personalfinance.core.domain.recurring.RecurringValidationError
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import java.time.LocalDate

sealed interface RecurringUiState {
    data object Loading : RecurringUiState
    data object Error : RecurringUiState
    data class Success(
        val rules: List<RecurringRuleDetails>,
        val hasActiveAccounts: Boolean,
        val today: LocalDate,
    ) : RecurringUiState {
        val active get() = rules.filter { it.rule.status == RecurringStatus.ACTIVE }
        val paused get() = rules.filter { it.rule.status == RecurringStatus.PAUSED }
        val ended get() = rules.filter { it.rule.status == RecurringStatus.ENDED }
        val pendingRetries get() = rules.sumOf { it.pendingRetryCount }
    }
}

/** A category the form can offer, for either income or expense. */
data class CategoryOption(val id: Long, val name: String, val defaultKey: String?, val isArchived: Boolean)

/** How the "Repeats" chips are set. CUSTOM shows the "every N units" fields. */
enum class FrequencyChoice { DAILY, WEEKLY, MONTHLY, YEARLY, CUSTOM }

data class RecurringEditorState(
    val id: Long? = null,
    val name: String = "",
    val kind: RecurringKind = RecurringKind.SALARY,
    val amountText: String = "",
    val accountId: Long? = null,
    val originalAccountId: Long? = null,
    val categoryId: Long? = null,
    val frequency: FrequencyChoice = FrequencyChoice.MONTHLY,
    val customUnit: FrequencyUnit = FrequencyUnit.MONTH,
    val intervalText: String = "1",
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val notes: String = "",
    val errors: Set<RecurringValidationError> = emptySet(),
    val isSaving: Boolean = false,
    val datePicker: DatePickerTarget? = null,
) {
    val isNew: Boolean get() = id == null
    val type get() = kind.defaultType

    val unit: FrequencyUnit
        get() = when (frequency) {
            FrequencyChoice.DAILY -> FrequencyUnit.DAY
            FrequencyChoice.WEEKLY -> FrequencyUnit.WEEK
            FrequencyChoice.MONTHLY -> FrequencyUnit.MONTH
            FrequencyChoice.YEARLY -> FrequencyUnit.YEAR
            FrequencyChoice.CUSTOM -> customUnit
        }

    val interval: Int?
        get() = if (frequency == FrequencyChoice.CUSTOM) intervalText.trim().toIntOrNull() else 1
}

enum class DatePickerTarget { START, END }

enum class RecurringMessage {
    SAVED, PAUSED, RESUMED, ENDED, DELETED, HAS_HISTORY,
    RETRY_POSTED, RETRY_INSUFFICIENT, RETRY_UNAVAILABLE, ERROR,
}

data class RecurringOverlayState(
    val editor: RecurringEditorState? = null,
    val detailsRuleId: Long? = null,
    val confirmDeleteId: Long? = null,
    val confirmEndId: Long? = null,
    val message: RecurringMessage? = null,
)
