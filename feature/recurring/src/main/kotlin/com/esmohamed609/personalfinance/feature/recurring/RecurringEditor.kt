package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.recurring.RecurrenceCalculator
import com.esmohamed609.personalfinance.core.domain.recurring.RecurringValidationError as E
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.recurring.FrequencyUnit
import com.esmohamed609.personalfinance.core.model.recurring.RecurrenceSchedule
import com.esmohamed609.personalfinance.core.model.recurring.RecurringKind
import java.time.LocalDate

object RecurringEditorTestTags {
    const val ROOT = "recurring_editor"
    const val NAME = "recurring_editor_name"
    const val AMOUNT = "recurring_editor_amount"
    const val INTERVAL = "recurring_editor_interval"
    const val SAVE = "recurring_editor_save"
    fun kind(kind: RecurringKind) = "recurring_editor_kind_${kind.name}"
    fun frequency(choice: FrequencyChoice) = "recurring_editor_frequency_${choice.name}"
    fun account(id: Long) = "recurring_editor_account_$id"
    fun category(id: Long) = "recurring_editor_category_$id"
}

/** Every callback of the rule form. */
class RecurringEditorActions(
    val onDismissRequest: () -> Unit = {},
    val onKindChange: (RecurringKind) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onAccountChange: (Long) -> Unit = {},
    val onCategoryChange: (Long) -> Unit = {},
    val onFrequencyChange: (FrequencyChoice) -> Unit = {},
    val onCustomUnitChange: (FrequencyUnit) -> Unit = {},
    val onIntervalChange: (String) -> Unit = {},
    val onShowDatePicker: (DatePickerTarget?) -> Unit = {},
    val onStartDateChange: (LocalDate) -> Unit = {},
    val onEndDateChange: (LocalDate?) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
)

@Composable
internal fun RecurringEditorDialog(
    state: RecurringEditorState,
    accounts: List<AccountWithBalance>,
    categories: List<CategoryOption>,
    today: LocalDate,
    actions: RecurringEditorActions,
) {
    Dialog(
        onDismissRequest = actions.onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        RecurringEditorContent(state, accounts, categories, today, actions)
    }
    when (state.datePicker) {
        DatePickerTarget.START -> RuleDatePicker(
            date = state.startDate,
            onConfirm = actions.onStartDateChange,
            onDismissRequest = { actions.onShowDatePicker(null) },
        )
        DatePickerTarget.END -> RuleDatePicker(
            date = state.endDate ?: state.startDate,
            onConfirm = actions.onEndDateChange,
            onDismissRequest = { actions.onShowDatePicker(null) },
        )
        null -> Unit
    }
}

/** The full-screen rule form; public for previews and screenshots. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringEditorContent(
    state: RecurringEditorState,
    accounts: List<AccountWithBalance>,
    categories: List<CategoryOption>,
    today: LocalDate,
    actions: RecurringEditorActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    val accountOptions = accounts.filter { it.account.isActive || it.account.id == state.originalAccountId }
    val categoryOptions = categories.filter { !it.isArchived || it.id == state.categoryId }
    val currency = accounts.firstOrNull { it.account.id == state.accountId }?.account?.currencyCode
        ?: SupportedCurrencies.DEFAULT

    Scaffold(
        modifier = modifier.fillMaxSize().testTag(RecurringEditorTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_new_title else R.string.editor_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onDismissRequest) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.editor_close))
                    }
                },
                actions = {
                    TextButton(
                        onClick = actions.onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag(RecurringEditorTestTags.SAVE),
                    ) { Text(stringResource(R.string.editor_save)) }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Section(stringResource(R.string.editor_kind)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    RecurringKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.kind == kind,
                            onClick = { actions.onKindChange(kind) },
                            label = { Text(stringResource(kind.labelRes)) },
                            leadingIcon = { Icon(kind.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag(RecurringEditorTestTags.kind(kind)),
                        )
                    }
                }
            }

            FinanceTextField(
                value = state.name,
                onValueChange = actions.onNameChange,
                label = stringResource(R.string.editor_name),
                placeholder = stringResource(R.string.editor_name_placeholder),
                errorText = when {
                    E.NAME_BLANK in state.errors -> stringResource(R.string.error_name_blank)
                    E.NAME_TOO_LONG in state.errors -> stringResource(R.string.error_name_too_long)
                    else -> null
                },
                modifier = Modifier.fillMaxWidth().testTag(RecurringEditorTestTags.NAME),
            )

            FinanceTextField(
                value = state.amountText,
                onValueChange = actions.onAmountChange,
                label = stringResource(R.string.editor_amount),
                prefix = "$currency ",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                errorText = when {
                    E.AMOUNT_BLANK in state.errors -> stringResource(R.string.error_amount_blank)
                    E.AMOUNT_INVALID in state.errors -> stringResource(R.string.error_amount_invalid, currency)
                    E.AMOUNT_NOT_POSITIVE in state.errors -> stringResource(R.string.error_amount_not_positive)
                    else -> null
                },
                modifier = Modifier.fillMaxWidth().testTag(RecurringEditorTestTags.AMOUNT),
            )

            Section(stringResource(R.string.editor_account)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(accountOptions, key = { it.account.id }) { item ->
                        AccountOption(item, selected = item.account.id == state.accountId) {
                            actions.onAccountChange(item.account.id)
                        }
                    }
                }
                ErrorLine(
                    when {
                        E.ACCOUNT_MISSING in state.errors -> stringResource(R.string.error_account_missing)
                        E.ACCOUNT_ARCHIVED in state.errors -> stringResource(R.string.error_account_archived)
                        else -> null
                    },
                )
            }

            Section(stringResource(R.string.editor_category)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    categoryOptions.forEach { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { actions.onCategoryChange(category.id) },
                            label = { Text(category.name) },
                            modifier = Modifier.testTag(RecurringEditorTestTags.category(category.id)),
                        )
                    }
                }
                ErrorLine(if (E.CATEGORY_MISSING in state.errors) stringResource(R.string.error_category_missing) else null)
            }

            Section(stringResource(R.string.editor_frequency)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    FrequencyChoice.entries.forEach { choice ->
                        FilterChip(
                            selected = state.frequency == choice,
                            onClick = { actions.onFrequencyChange(choice) },
                            label = { Text(stringResource(choice.labelRes)) },
                            modifier = Modifier.testTag(RecurringEditorTestTags.frequency(choice)),
                        )
                    }
                }
                if (state.frequency == FrequencyChoice.CUSTOM) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FinanceTextField(
                            value = state.intervalText,
                            onValueChange = actions.onIntervalChange,
                            label = stringResource(R.string.editor_every),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(110.dp).testTag(RecurringEditorTestTags.INTERVAL),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        FrequencyUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = state.customUnit == unit,
                                onClick = { actions.onCustomUnitChange(unit) },
                                label = { Text(stringResource(unit.labelRes)) },
                            )
                        }
                    }
                }
                ErrorLine(if (E.INTERVAL_INVALID in state.errors) stringResource(R.string.error_interval_invalid) else null)
            }

            Section(stringResource(R.string.editor_start)) {
                FilterChip(
                    selected = true,
                    onClick = { actions.onShowDatePicker(DatePickerTarget.START) },
                    label = { Text(state.startDate.formatMedium()) },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                ErrorLine(if (E.START_TOO_OLD in state.errors) stringResource(R.string.error_start_too_old) else null)
            }

            Section(stringResource(R.string.editor_end)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    FilterChip(
                        selected = state.endDate == null,
                        onClick = { actions.onEndDateChange(null) },
                        label = { Text(stringResource(R.string.editor_end_never)) },
                    )
                    FilterChip(
                        selected = state.endDate != null,
                        onClick = { actions.onShowDatePicker(DatePickerTarget.END) },
                        label = {
                            Text(
                                state.endDate?.let { stringResource(R.string.editor_end_on, it.formatMedium()) }
                                    ?: stringResource(R.string.editor_end_pick),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
                ErrorLine(if (E.END_BEFORE_START in state.errors) stringResource(R.string.error_end_before_start) else null)
            }

            SchedulePreview(state, today)

            FinanceTextField(
                value = state.notes,
                onValueChange = actions.onNotesChange,
                label = stringResource(R.string.editor_notes),
                singleLine = false,
                errorText = if (E.NOTES_TOO_LONG in state.errors) stringResource(R.string.error_notes_too_long) else null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Shows the next dates and how many past dates a new rule will record immediately. */
@Composable
private fun SchedulePreview(state: RecurringEditorState, today: LocalDate) {
    val interval = state.interval?.takeIf { it in 1..RecurrenceSchedule.MAX_INTERVAL } ?: return
    if (state.endDate != null && state.endDate.isBefore(state.startDate)) return
    val schedule = RecurrenceSchedule(state.unit, interval)
    val upcoming = RecurrenceCalculator.occurrencesBetween(
        schedule, state.startDate, from = today, until = today.plusYears(5), endDate = state.endDate, limit = 3,
    )
    val backfill = if (state.isNew && state.startDate.isBefore(today)) {
        RecurrenceCalculator.occurrencesBetween(
            schedule, state.startDate, from = state.startDate, until = today.minusDays(1), endDate = state.endDate, limit = 400,
        ).size
    } else {
        0
    }
    val style = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        Text(
            if (upcoming.isEmpty()) {
                stringResource(R.string.editor_no_upcoming)
            } else {
                stringResource(R.string.editor_upcoming, upcoming.joinToString(", ") { it.formatMedium() })
            },
            style = style,
            color = color,
        )
        if (backfill > 0) {
            Text(stringResource(R.string.editor_backfill, backfill), style = style, color = FinanceTheme.colors.warning)
        }
        if (!state.isNew) Text(stringResource(R.string.editor_edit_hint), style = style, color = color)
    }
}

private val FrequencyChoice.labelRes: Int
    get() = when (this) {
        FrequencyChoice.DAILY -> R.string.frequency_daily
        FrequencyChoice.WEEKLY -> R.string.frequency_weekly
        FrequencyChoice.MONTHLY -> R.string.frequency_monthly
        FrequencyChoice.YEARLY -> R.string.frequency_yearly
        FrequencyChoice.CUSTOM -> R.string.frequency_custom
    }

private val FrequencyUnit.labelRes: Int
    get() = when (this) {
        FrequencyUnit.DAY -> R.string.unit_days
        FrequencyUnit.WEEK -> R.string.unit_weeks
        FrequencyUnit.MONTH -> R.string.unit_months
        FrequencyUnit.YEAR -> R.string.unit_years
    }

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun ErrorLine(text: String?) {
    if (text != null) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun AccountOption(item: AccountWithBalance, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val account = item.account
    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLowest,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = Modifier
            .widthIn(min = 140.dp, max = 220.dp)
            .testTag(RecurringEditorTestTags.account(account.id)),
    ) {
        Column(modifier = Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp))) {
            Text(
                if (account.isActive) account.name else stringResource(R.string.recurring_archived_account, account.name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.editor_account_balance, Money.format(item.currentBalance, account.currencyCode)),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleDatePicker(date: LocalDate, onConfirm: (LocalDate) -> Unit, onDismissRequest: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = date.toPickerMillis())
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onConfirm(pickerMillisToDate(it)) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.editor_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.editor_cancel)) } },
    ) {
        DatePicker(state = state)
    }
}
