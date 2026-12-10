package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.budget.BudgetValidationError
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BudgetEditorSheet(
    state: BudgetEditorState,
    onSelectCategory: (Long) -> Unit,
    onAmountChange: (String) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val spacing = FinanceTheme.spacing
    val title = if (state.isEdit) {
        stringResource(R.string.budget_editor_edit, state.categoryName)
    } else {
        stringResource(R.string.budget_editor_new)
    }
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = title) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            if (!state.isEdit) {
                Text(stringResource(R.string.budget_editor_category), style = MaterialTheme.typography.labelLarge)
                if (state.choices.isEmpty()) {
                    Text(
                        stringResource(R.string.budget_editor_no_categories),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        state.choices.forEach { category ->
                            FilterChip(
                                selected = category.id == state.categoryId,
                                onClick = { onSelectCategory(category.id) },
                                label = { Text(category.name) },
                                leadingIcon = { Icon(category.icon(), contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.testTag(BudgetTestTags.categoryOption(category.id)),
                            )
                        }
                    }
                }
                categoryError(state.errors)?.let { ErrorText(stringResource(it)) }
            }

            FinanceTextField(
                value = state.amountText,
                onValueChange = onAmountChange,
                label = stringResource(R.string.budget_editor_amount),
                prefix = state.currencyCode + " ",
                errorText = amountError(state.errors)?.let { stringResource(it) },
                supportingText = stringResource(R.string.budget_editor_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.AMOUNT),
            )

            Text(stringResource(R.string.budget_editor_currency), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                SupportedCurrencies.codes.forEach { code ->
                    FilterChip(
                        selected = code == state.currencyCode,
                        onClick = { onCurrencyChange(code) },
                        label = { Text(code) },
                        modifier = Modifier.testTag(BudgetTestTags.currencyOption(code)),
                    )
                }
            }
            if (BudgetValidationError.CURRENCY_UNSUPPORTED in state.errors) {
                ErrorText(stringResource(R.string.budget_error_currency))
            }
            if (state.notFound) ErrorText(stringResource(R.string.budget_error_not_found))

            FinancePrimaryButton(
                text = stringResource(R.string.budget_save),
                onClick = onSave,
                loading = state.saving,
                enabled = state.isEdit || state.choices.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.SAVE),
            )
            if (state.isEdit) {
                FinanceTextButton(
                    text = stringResource(R.string.budget_delete),
                    onClick = onDelete,
                    leadingIcon = Icons.Outlined.Delete,
                    modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.DELETE),
                )
            }
        }
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private fun categoryError(errors: Set<BudgetValidationError>): Int? = when {
    BudgetValidationError.CATEGORY_MISSING in errors -> R.string.budget_error_category_missing
    BudgetValidationError.CATEGORY_ARCHIVED in errors -> R.string.budget_error_category_archived
    BudgetValidationError.ALREADY_BUDGETED in errors -> R.string.budget_error_already_budgeted
    else -> null
}

private fun amountError(errors: Set<BudgetValidationError>): Int? = when {
    BudgetValidationError.AMOUNT_BLANK in errors -> R.string.budget_error_amount_blank
    BudgetValidationError.AMOUNT_INVALID in errors -> R.string.budget_error_amount_invalid
    BudgetValidationError.AMOUNT_NOT_POSITIVE in errors -> R.string.budget_error_amount_not_positive
    else -> null
}

@Composable
internal fun DeleteBudgetDialog(categoryName: String, onConfirm: () -> Unit, onDismissRequest: () -> Unit) {
    FinanceAlertDialog(
        title = stringResource(R.string.budget_delete_title, categoryName),
        message = stringResource(R.string.budget_delete_message),
        confirmText = stringResource(R.string.budget_delete_confirm),
        dismissText = stringResource(R.string.budget_cancel),
        onConfirm = onConfirm,
        onDismissRequest = onDismissRequest,
        icon = Icons.Outlined.Delete,
        destructive = true,
    )
}
