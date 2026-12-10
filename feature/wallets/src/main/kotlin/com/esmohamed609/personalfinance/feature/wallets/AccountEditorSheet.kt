package com.esmohamed609.personalfinance.feature.wallets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.account.SaveAccountUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.AccountIcon
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies

/** Test tags for the account editor. */
object AccountEditorTestTags {
    const val NAME = "editor_name"
    const val BALANCE = "editor_balance"
    const val SAVE = "editor_save"
    fun type(type: AccountType) = "editor_type_${type.name}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountEditorSheet(
    state: AccountEditorState,
    onDismissRequest: () -> Unit,
    onNameChange: (String) -> Unit,
    onTypeChange: (AccountType) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onOpeningBalanceChange: (String) -> Unit,
    onIconChange: (AccountIcon) -> Unit,
    onColorChange: (AccountColor) -> Unit,
    onSave: () -> Unit,
) {
    FinanceModalBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(if (state.isNew) R.string.editor_title_new else R.string.editor_title_edit),
    ) {
        AccountEditorForm(
            state = state,
            onNameChange = onNameChange,
            onTypeChange = onTypeChange,
            onCurrencyChange = onCurrencyChange,
            onOpeningBalanceChange = onOpeningBalanceChange,
            onIconChange = onIconChange,
            onColorChange = onColorChange,
            onSave = onSave,
            onCancel = onDismissRequest,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccountEditorForm(
    state: AccountEditorState,
    onNameChange: (String) -> Unit,
    onTypeChange: (AccountType) -> Unit,
    onCurrencyChange: (String) -> Unit,
    onOpeningBalanceChange: (String) -> Unit,
    onIconChange: (AccountIcon) -> Unit,
    onColorChange: (AccountColor) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    val maxName = SaveAccountUseCase.MAX_NAME_LENGTH
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        FieldLabel(stringResource(R.string.editor_type))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            AccountType.userSelectable.forEach { type ->
                FilterChip(
                    selected = state.type == type,
                    onClick = { onTypeChange(type) },
                    label = { Text(stringResource(type.labelRes)) },
                    leadingIcon = {
                        Icon(type.defaultIcon.imageVector, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag(AccountEditorTestTags.type(type)),
                )
            }
        }

        FinanceTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.editor_name),
            placeholder = stringResource(R.string.editor_name_placeholder),
            supportingText = stringResource(R.string.editor_name_counter, state.name.trim().length, maxName),
            errorText = when (state.nameError) {
                AccountEditorState.NameError.BLANK -> stringResource(R.string.editor_name_blank)
                AccountEditorState.NameError.TOO_LONG -> stringResource(R.string.editor_name_too_long, maxName)
                AccountEditorState.NameError.DUPLICATE -> stringResource(R.string.editor_name_duplicate)
                null -> null
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AccountEditorTestTags.NAME),
        )

        FieldLabel(stringResource(R.string.editor_currency))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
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

        FinanceTextField(
            value = state.openingBalanceText,
            onValueChange = onOpeningBalanceChange,
            label = stringResource(R.string.editor_opening_balance),
            placeholder = "0",
            prefix = state.currencyCode + " ",
            supportingText = stringResource(R.string.editor_opening_balance_help),
            errorText = if (state.balanceError) {
                stringResource(
                    R.string.editor_opening_balance_error,
                    SupportedCurrencies.fractionDigits(state.currencyCode),
                )
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AccountEditorTestTags.BALANCE),
        )

        FieldLabel(stringResource(R.string.editor_icon))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AccountIcon.entries.forEach { icon ->
                IconOption(
                    icon = icon,
                    color = state.color,
                    selected = state.icon == icon,
                    onClick = { onIconChange(icon) },
                )
            }
        }

        FieldLabel(stringResource(R.string.editor_color))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AccountColor.entries.forEach { color ->
                ColorOption(color = color, selected = state.color == color, onClick = { onColorChange(color) })
            }
        }

        FinancePrimaryButton(
            text = stringResource(if (state.isNew) R.string.editor_save_new else R.string.editor_save_edit),
            onClick = onSave,
            loading = state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AccountEditorTestTags.SAVE),
        )
        FinanceTextButton(
            text = stringResource(R.string.editor_cancel),
            onClick = onCancel,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun IconOption(icon: AccountIcon, color: AccountColor, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) color.composeColor else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(48.dp)
            .background(if (selected) tint.copy(alpha = 0.16f) else Color.Transparent, CircleShape)
            .border(
                BorderStroke(if (selected) 2.dp else 1.dp, if (selected) tint else MaterialTheme.colorScheme.outlineVariant),
                CircleShape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = icon.name.lowercase().replaceFirstChar(Char::uppercase) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.imageVector, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ColorOption(color: AccountColor, selected: Boolean, onClick: () -> Unit) {
    val selectedLabel = stringResource(R.string.color_selected)
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(color.composeColor, CircleShape)
            .border(
                BorderStroke(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 0.8f else 0f)),
                CircleShape,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics {
                contentDescription = color.name.lowercase().replaceFirstChar(Char::uppercase) +
                    if (selected) ", $selectedLabel" else ""
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@ThemePreviews
@Composable
private fun AccountEditorPreview() {
    FinancePreviewSurface {
        FinanceBottomSheetContent(title = stringResource(R.string.editor_title_new)) {
            AccountEditorForm(
                state = AccountEditorState(
                    name = "Vodafone Cash",
                    type = AccountType.VODAFONE_CASH,
                    icon = AccountType.VODAFONE_CASH.defaultIcon,
                    color = AccountType.VODAFONE_CASH.defaultColor,
                    openingBalanceText = "350",
                ),
                onNameChange = {},
                onTypeChange = {},
                onCurrencyChange = {},
                onOpeningBalanceChange = {},
                onIconChange = {},
                onColorChange = {},
                onSave = {},
                onCancel = {},
            )
        }
    }
}
