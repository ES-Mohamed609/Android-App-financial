package com.esmohamed609.personalfinance.feature.activity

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.DateRange
import java.time.LocalDate
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityCategories
import com.esmohamed609.personalfinance.core.model.transaction.CategoryKey
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter

/** Test tags for the filter sheets. */
object ActivitySheetTestTags {
    fun type(type: TransactionTypeFilter) = "activity_type_${type.name}"
    fun datePreset(preset: DatePreset) = "activity_date_preset_${preset.name}"
    fun categoryOption(key: CategoryKey) = "activity_category_${key.kind.name}_${key.id}"
    fun accountOption(id: Long) = "activity_account_option_$id"
}

internal val TransactionTypeFilter.labelRes: Int
    get() = when (this) {
        TransactionTypeFilter.ALL -> R.string.filter_type_all
        TransactionTypeFilter.EXPENSES -> R.string.filter_type_expenses
        TransactionTypeFilter.ESSENTIAL -> R.string.filter_type_essential
        TransactionTypeFilter.OPTIONAL -> R.string.filter_type_optional
        TransactionTypeFilter.INCOME -> R.string.filter_type_income
    }

internal val DatePreset.labelRes: Int
    get() = when (this) {
        DatePreset.ALL_TIME -> R.string.date_preset_all
        DatePreset.THIS_MONTH -> R.string.date_preset_this_month
        DatePreset.LAST_MONTH -> R.string.date_preset_last_month
        DatePreset.LAST_3_MONTHS -> R.string.date_preset_last_3_months
        DatePreset.THIS_YEAR -> R.string.date_preset_this_year
        DatePreset.CUSTOM -> R.string.date_preset_custom
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypeFilterSheet(
    selected: TransactionTypeFilter,
    onSelect: (TransactionTypeFilter) -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.filter_type_title)) {
        Column {
            TransactionTypeFilter.entries.forEach { type ->
                OptionRow(
                    text = stringResource(type.labelRes),
                    selected = type == selected,
                    multiSelect = false,
                    onClick = { onSelect(type) },
                    modifier = Modifier.testTag(ActivitySheetTestTags.type(type)),
                )
            }
        }
    }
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
                    modifier = Modifier.testTag(ActivitySheetTestTags.datePreset(preset)),
                )
            }
        }
    }
}

/** Expense categories and income sources, limited to the kinds [type] shows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryFilterSheet(
    categories: ActivityCategories,
    type: TransactionTypeFilter,
    selected: Set<CategoryKey>,
    onToggle: (CategoryKey) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val showExpenses = type != TransactionTypeFilter.INCOME
    val showIncome = type == TransactionTypeFilter.ALL || type == TransactionTypeFilter.INCOME
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.filter_category_title)) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (showExpenses) {
                GroupLabel(stringResource(R.string.filter_category_expenses))
                categories.expense.forEach { category ->
                    val key = CategoryKey(TransactionKind.EXPENSE, category.id)
                    OptionRow(
                        text = category.name,
                        supporting = if (category.isArchived) stringResource(R.string.archived_label) else null,
                        selected = key in selected,
                        multiSelect = true,
                        onClick = { onToggle(key) },
                        modifier = Modifier.testTag(ActivitySheetTestTags.categoryOption(key)),
                    )
                }
            }
            if (showIncome) {
                GroupLabel(stringResource(R.string.filter_category_income))
                categories.income.forEach { category ->
                    val key = CategoryKey(TransactionKind.INCOME, category.id)
                    OptionRow(
                        text = category.name,
                        supporting = if (category.isArchived) stringResource(R.string.archived_label) else null,
                        selected = key in selected,
                        multiSelect = true,
                        onClick = { onToggle(key) },
                        modifier = Modifier.testTag(ActivitySheetTestTags.categoryOption(key)),
                    )
                }
            }
        }
        SheetButtons(onClear = onClear, onDone = onDismissRequest)
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = FinanceTheme.spacing.md, bottom = FinanceTheme.spacing.xs),
    )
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
                    modifier = Modifier.testTag(ActivitySheetTestTags.accountOption(account.id)),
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

/** Only today and earlier can be picked: transactions are recorded once they happen. */
@OptIn(ExperimentalMaterial3Api::class)
private class PastOrToday(today: LocalDate) : SelectableDates {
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
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.activity_cancel)) }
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
