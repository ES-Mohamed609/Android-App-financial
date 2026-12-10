package com.esmohamed609.personalfinance.feature.income

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeCategoryUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import java.time.LocalDate

/** Test tags for sheets and dialogs. */
object IncomeSheetTestTags {
    const val CATEGORY_NAME = "category_name"
    const val CATEGORY_SAVE = "category_save"
    fun datePreset(preset: DatePreset) = "date_preset_${preset.name}"
    fun categoryOption(id: Long) = "category_option_$id"
    fun accountOption(id: Long) = "account_option_$id"
    fun removeCategory(id: Long) = "category_remove_$id"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateFilterSheet(
    selected: DatePreset,
    onSelect: (DatePreset) -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.filter_date_title)) {
        Column {
            DatePreset.entries.forEach { preset ->
                OptionRow(
                    text = stringResource(preset.labelRes),
                    selected = preset == selected,
                    multiSelect = false,
                    onClick = { onSelect(preset) },
                    modifier = Modifier.testTag(IncomeSheetTestTags.datePreset(preset)),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryFilterSheet(
    categories: List<IncomeCategory>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.filter_source_title)) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            categories.forEach { category ->
                OptionRow(
                    text = category.name,
                    supporting = if (category.isArchived) stringResource(R.string.archived_label) else null,
                    selected = category.id in selected,
                    multiSelect = true,
                    onClick = { onToggle(category.id) },
                    modifier = Modifier.testTag(IncomeSheetTestTags.categoryOption(category.id)),
                )
            }
        }
        SheetButtons(onClear = onClear, onDone = onDismissRequest)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountFilterSheet(
    accounts: List<AccountWithBalance>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.filter_account_title)) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            accounts.forEach { item ->
                val account = item.account
                OptionRow(
                    text = account.name,
                    supporting = if (account.isActive) {
                        formatMoney(item.currentBalance, account.currencyCode)
                    } else {
                        stringResource(R.string.archived_label)
                    },
                    selected = account.id in selected,
                    multiSelect = true,
                    onClick = { onToggle(account.id) },
                    modifier = Modifier.testTag(IncomeSheetTestTags.accountOption(account.id)),
                )
            }
        }
        SheetButtons(onClear = onClear, onDone = onDismissRequest)
    }
}

@Composable
private fun SheetButtons(onClear: () -> Unit, onDone: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
        FinanceSecondaryButton(text = stringResource(R.string.filter_clear), onClick = onClear, modifier = Modifier.weight(1f))
        FinancePrimaryButton(text = stringResource(R.string.filter_done), onClick = onDone, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun OptionRow(
    text: String,
    selected: Boolean,
    multiSelect: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    val rowModifier = if (multiSelect) {
        Modifier.toggleable(value = selected, onValueChange = { onClick() }, role = Role.Checkbox)
    } else {
        Modifier.selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FinanceTheme.spacing.touchTarget)
            .then(rowModifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (multiSelect) {
            Checkbox(checked = selected, onCheckedChange = null)
        } else {
            RadioButton(selected = selected, onClick = null)
        }
        Spacer(Modifier.width(FinanceTheme.spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Only today and earlier can be picked: income is recorded once received. */
@OptIn(ExperimentalMaterial3Api::class)
internal class PastOrToday(today: LocalDate) : SelectableDates {
    private val todayMillis = today.toPickerMillis()
    private val year = today.year

    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis

    override fun isSelectableYear(year: Int): Boolean = year <= this.year
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomRangeDialog(
    initial: DateRange,
    today: LocalDate,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val selectable = remember(today) { PastOrToday(today) }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial.start?.toPickerMillis(),
        initialSelectedEndDateMillis = initial.end?.toPickerMillis(),
        selectableDates = selectable,
    )
    val start = state.selectedStartDateMillis
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    if (start != null) {
                        val end = state.selectedEndDateMillis ?: start
                        onConfirm(pickerMillisToDate(start), pickerMillisToDate(end))
                    }
                },
                enabled = start != null,
            ) { Text(stringResource(R.string.date_range_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.editor_cancel)) }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.date_range_title),
                    modifier = Modifier.padding(start = FinanceTheme.spacing.xl, top = FinanceTheme.spacing.lg),
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryManagerSheet(
    categories: List<IncomeCategory>,
    onAdd: () -> Unit,
    onRename: (IncomeCategory) -> Unit,
    onRemove: (IncomeCategory) -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.category_manager_title)) {
        Text(
            stringResource(R.string.category_manager_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm),
        ) {
            categories.forEach { category ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = FinanceTheme.spacing.touchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryAvatar(category, size = 36.dp)
                    Spacer(Modifier.width(FinanceTheme.spacing.md))
                    Text(
                        category.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (category.isDefault) {
                        Text(
                            stringResource(R.string.category_built_in),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        IconButton(onClick = { onRename(category) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.category_rename, category.name))
                        }
                        IconButton(
                            onClick = { onRemove(category) },
                            modifier = Modifier.testTag(IncomeSheetTestTags.removeCategory(category.id)),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.category_remove, category.name))
                        }
                    }
                }
            }
        }
        FinanceSecondaryButton(
            text = stringResource(R.string.category_add),
            onClick = onAdd,
            leadingIcon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun CategoryNameDialog(
    state: CategoryDialogState,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val max = SaveIncomeCategoryUseCase.MAX_NAME_LENGTH
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(stringResource(if (state.categoryId == null) R.string.category_dialog_new else R.string.category_dialog_rename))
        },
        text = {
            FinanceTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = stringResource(R.string.category_name),
                placeholder = stringResource(R.string.category_name_placeholder),
                supportingText = stringResource(R.string.editor_counter, state.name.trim().length, max),
                errorText = when (state.error) {
                    CategoryValidationError.NAME_BLANK -> stringResource(R.string.category_name_blank)
                    CategoryValidationError.NAME_TOO_LONG -> stringResource(R.string.category_name_too_long, max)
                    CategoryValidationError.NAME_DUPLICATE -> stringResource(R.string.category_name_duplicate)
                    CategoryValidationError.BUILT_IN -> stringResource(R.string.category_name_built_in)
                    null -> null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(IncomeSheetTestTags.CATEGORY_NAME),
            )
        },
        confirmButton = {
            FinancePrimaryButton(
                text = stringResource(R.string.editor_save),
                onClick = onConfirm,
                modifier = Modifier.testTag(IncomeSheetTestTags.CATEGORY_SAVE),
            )
        },
        dismissButton = { FinanceTextButton(text = stringResource(R.string.editor_cancel), onClick = onDismissRequest) },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
