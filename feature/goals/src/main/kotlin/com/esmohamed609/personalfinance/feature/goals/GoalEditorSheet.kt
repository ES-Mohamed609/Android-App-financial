package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceBottomSheetContent
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.savings.SavingsValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalEditorSheet(
    state: GoalEditorState,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onNameChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onIconChange: (GoalIcon) -> Unit,
    onColorChange: (AccountColor) -> Unit,
    onShowDatePicker: (GoalEditorState.DateField?) -> Unit,
    onStartDateChange: (LocalDate) -> Unit,
    onTargetDateChange: (LocalDate?) -> Unit,
    onSave: () -> Unit,
) {
    FinanceModalBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(if (state.isNew) R.string.editor_new_title else R.string.editor_edit_title),
    ) {
        GoalEditorForm(
            state = state,
            onNameChange = onNameChange,
            onTargetChange = onTargetChange,
            onCurrencyChange = onCurrencyChange,
            onIconChange = onIconChange,
            onColorChange = onColorChange,
            onShowDatePicker = onShowDatePicker,
            onClearTargetDate = { onTargetDateChange(null) },
            onSave = onSave,
        )
    }

    when (state.datePicker) {
        GoalEditorState.DateField.START -> GoalDatePicker(
            initial = state.startDate,
            selectable = remember(today) { DateRange(max = today) },
            onConfirm = onStartDateChange,
            onDismissRequest = { onShowDatePicker(null) },
        )
        GoalEditorState.DateField.TARGET -> GoalDatePicker(
            initial = state.targetDate ?: maxOf(today, state.startDate).plusMonths(6),
            selectable = remember(state.startDate) { DateRange(min = state.startDate) },
            onConfirm = { onTargetDateChange(it) },
            onDismissRequest = { onShowDatePicker(null) },
        )
        null -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GoalEditorForm(
    state: GoalEditorState,
    onNameChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onIconChange: (GoalIcon) -> Unit,
    onColorChange: (AccountColor) -> Unit,
    onShowDatePicker: (GoalEditorState.DateField?) -> Unit,
    onClearTargetDate: () -> Unit,
    onSave: () -> Unit,
) {
    val spacing = FinanceTheme.spacing
    val errors = state.errors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        FinanceTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.editor_name),
            placeholder = stringResource(R.string.editor_name_placeholder),
            errorText = when {
                SavingsValidationError.NAME_BLANK in errors -> stringResource(R.string.error_name_blank)
                SavingsValidationError.NAME_TOO_LONG in errors -> stringResource(R.string.error_name_too_long)
                SavingsValidationError.NAME_DUPLICATE in errors -> stringResource(R.string.error_name_duplicate)
                else -> null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GoalsTestTags.EDITOR_NAME),
        )

        FinanceTextField(
            value = state.targetText,
            onValueChange = onTargetChange,
            label = stringResource(R.string.editor_target),
            placeholder = "0",
            prefix = state.currencyCode + " ",
            errorText = amountErrorText(errors),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GoalsTestTags.EDITOR_TARGET),
        )

        FieldLabel(stringResource(R.string.editor_currency))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            SupportedCurrencies.codes.forEach { code ->
                FilterChip(
                    selected = state.currencyCode == code,
                    onClick = { onCurrencyChange(code) },
                    enabled = !state.currencyLocked || state.currencyCode == code,
                    label = { Text(code) },
                )
            }
        }
        if (state.currencyLocked) {
            Text(
                stringResource(R.string.editor_currency_locked),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        DateField(
            label = stringResource(R.string.editor_start_date),
            value = state.startDate.display(),
            error = if (SavingsValidationError.START_DATE_IN_FUTURE in errors) stringResource(R.string.error_start_in_future) else null,
            onClick = { onShowDatePicker(GoalEditorState.DateField.START) },
        )
        DateField(
            label = stringResource(R.string.editor_target_date),
            value = state.targetDate?.display() ?: stringResource(R.string.editor_no_target_date),
            error = if (SavingsValidationError.TARGET_DATE_BEFORE_START in errors) stringResource(R.string.error_target_before_start) else null,
            onClick = { onShowDatePicker(GoalEditorState.DateField.TARGET) },
            onClear = if (state.targetDate != null) onClearTargetDate else null,
        )

        FieldLabel(stringResource(R.string.editor_icon))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GoalIcon.entries.forEach { icon ->
                IconOption(icon = icon, color = state.color, selected = state.icon == icon, onClick = { onIconChange(icon) })
            }
        }

        FieldLabel(stringResource(R.string.editor_color))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            AccountColor.entries.forEach { color ->
                ColorOption(color = color, selected = state.color == color, onClick = { onColorChange(color) })
            }
        }

        FinancePrimaryButton(
            text = stringResource(if (state.isNew) R.string.editor_create else R.string.editor_save),
            onClick = onSave,
            loading = state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GoalsTestTags.EDITOR_SAVE),
        )
    }
}

@Composable
private fun amountErrorText(errors: Set<SavingsValidationError>): String? = when {
    SavingsValidationError.AMOUNT_BLANK in errors -> stringResource(R.string.error_amount_blank)
    SavingsValidationError.AMOUNT_NOT_POSITIVE in errors -> stringResource(R.string.error_amount_not_positive)
    SavingsValidationError.AMOUNT_TOO_LARGE in errors -> stringResource(R.string.error_amount_too_large)
    SavingsValidationError.AMOUNT_TOO_MANY_DECIMALS in errors -> stringResource(R.string.error_amount_decimals)
    SavingsValidationError.AMOUNT_INVALID in errors -> stringResource(R.string.error_amount_invalid)
    else -> null
}

@Composable
internal fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A read-only field that opens a date picker. */
@Composable
internal fun DateField(
    label: String,
    value: String,
    onClick: () -> Unit,
    error: String? = null,
    onClear: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            FinanceTextField(
                value = value,
                onValueChange = {},
                label = label,
                readOnly = true,
                errorText = error,
                trailingIcon = {
                    IconButton(onClick = onClick) { Icon(Icons.Outlined.Event, contentDescription = label) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (onClear != null) {
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.editor_clear_target_date))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
internal class DateRange(private val min: LocalDate? = null, private val max: LocalDate? = null) : SelectableDates {
    private val minMillis = min?.toPickerMillis()
    private val maxMillis = max?.toPickerMillis()

    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        (minMillis == null || utcTimeMillis >= minMillis) && (maxMillis == null || utcTimeMillis <= maxMillis)

    override fun isSelectableYear(year: Int): Boolean =
        (min == null || year >= min.year) && (max == null || year <= max.year)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDatePicker(
    initial: LocalDate,
    selectable: SelectableDates,
    onConfirm: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.toPickerMillis(), selectableDates = selectable)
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

@Composable
private fun IconOption(icon: GoalIcon, color: AccountColor, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) color.color else MaterialTheme.colorScheme.onSurfaceVariant
    val label = stringResource(icon.labelRes)
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(if (selected) tint.copy(alpha = 0.16f) else Color.Transparent, CircleShape)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) tint else MaterialTheme.colorScheme.outlineVariant), CircleShape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.imageVector, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ColorOption(color: AccountColor, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color.color, CircleShape)
            .border(
                BorderStroke(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 0.8f else 0f)),
                CircleShape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = color.name.lowercase().replaceFirstChar(Char::uppercase) },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@ThemePreviews
@Composable
private fun GoalEditorPreview() {
    FinancePreviewSurface {
        FinanceBottomSheetContent(title = stringResource(R.string.editor_new_title)) {
            GoalEditorForm(
                state = GoalEditorState(
                    name = "Laptop Fund",
                    targetText = "45000",
                    startDate = LocalDate.of(2026, 12, 1),
                    targetDate = LocalDate.of(2027, 6, 1),
                    icon = GoalIcon.LAPTOP,
                    color = AccountColor.INDIGO,
                ),
                onNameChange = {},
                onTargetChange = {},
                onCurrencyChange = {},
                onIconChange = {},
                onColorChange = {},
                onShowDatePicker = {},
                onClearTargetDate = {},
                onSave = {},
            )
        }
    }
}
