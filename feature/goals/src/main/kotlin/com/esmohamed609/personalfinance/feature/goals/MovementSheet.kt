package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceBottomSheetContent
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.savings.SavingsMovementError
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import java.time.LocalDate

/** Deposit into or withdraw from a goal, always against one of the user's own accounts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MovementSheet(
    state: MovementFormState,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onAccountChange: (Long) -> Unit,
    onAmountChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onWithdrawAll: () -> Unit,
    onOpenWallets: () -> Unit,
    onSubmit: () -> Unit,
) {
    val deposit = state.type == SavingsMovementType.DEPOSIT
    FinanceModalBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(if (deposit) R.string.movement_deposit_title else R.string.movement_withdraw_title, state.goalName),
    ) {
        MovementForm(state, accounts, onAccountChange, onAmountChange, onNoteChange, onShowDatePicker, onWithdrawAll, onOpenWallets, onSubmit)
    }
    if (state.showDatePicker) {
        GoalDatePicker(
            initial = state.date,
            selectable = remember(today) { DateRange(max = today) },
            onConfirm = onDateChange,
            onDismissRequest = { onShowDatePicker(false) },
        )
    }
}

@Composable
internal fun MovementForm(
    state: MovementFormState,
    accounts: List<AccountWithBalance>,
    onAccountChange: (Long) -> Unit,
    onAmountChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onWithdrawAll: () -> Unit,
    onOpenWallets: () -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = FinanceTheme.spacing
    val deposit = state.type == SavingsMovementType.DEPOSIT
    val errors = state.errors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        FieldLabel(stringResource(if (deposit) R.string.movement_from_account else R.string.movement_to_account))
        if (accounts.isEmpty()) {
            Text(stringResource(R.string.movement_no_accounts, state.currencyCode), style = MaterialTheme.typography.bodyMedium)
            FinanceSecondaryButton(text = stringResource(R.string.movement_open_wallets), onClick = onOpenWallets)
            return@Column
        }
        Column(modifier = Modifier.selectableGroup()) {
            accounts.forEach { item ->
                val account = item.account
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = state.accountId == account.id,
                            onClick = { onAccountChange(account.id) },
                            role = Role.RadioButton,
                        )
                        .padding(vertical = spacing.xs)
                        .testTag(GoalsTestTags.movementAccount(account.id)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = state.accountId == account.id, onClick = null)
                    Text(account.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = spacing.sm))
                    Text(
                        money(item.currentBalance, account.currencyCode),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        accountError(errors, state)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        FinanceTextField(
            value = state.amountText,
            onValueChange = onAmountChange,
            label = stringResource(R.string.movement_amount),
            placeholder = "0",
            prefix = state.currencyCode + " ",
            supportingText = if (!deposit) stringResource(R.string.movement_saved_available, money(state.saved, state.currencyCode)) else null,
            errorText = amountError(errors, state),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GoalsTestTags.MOVEMENT_AMOUNT),
        )
        if (!deposit && state.saved > 0) {
            TextButton(onClick = onWithdrawAll) { Text(stringResource(R.string.movement_withdraw_all)) }
        }

        DateField(
            label = stringResource(R.string.movement_date),
            value = state.date.display(),
            error = if (SavingsMovementError.DATE_IN_FUTURE in errors) stringResource(R.string.error_date_in_future) else null,
            onClick = { onShowDatePicker(true) },
        )

        FinanceTextField(
            value = state.note,
            onValueChange = onNoteChange,
            label = stringResource(R.string.movement_note),
            errorText = if (SavingsMovementError.NOTE_TOO_LONG in errors) stringResource(R.string.error_note_too_long) else null,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            stringResource(R.string.movement_rule_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FinancePrimaryButton(
            text = stringResource(if (deposit) R.string.movement_deposit_action else R.string.movement_withdraw_action),
            onClick = onSubmit,
            loading = state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(GoalsTestTags.MOVEMENT_SUBMIT),
        )
    }
}

@Composable
private fun accountError(errors: Set<SavingsMovementError>, state: MovementFormState): String? = when {
    SavingsMovementError.ACCOUNT_MISSING in errors -> stringResource(R.string.error_account_missing)
    SavingsMovementError.ACCOUNT_ARCHIVED in errors -> stringResource(R.string.error_account_archived)
    SavingsMovementError.CURRENCY_MISMATCH in errors -> stringResource(R.string.error_currency_mismatch)
    SavingsMovementError.GOAL_ARCHIVED in errors -> stringResource(R.string.error_goal_archived)
    SavingsMovementError.INSUFFICIENT_FUNDS in errors ->
        stringResource(R.string.error_insufficient_funds, money(state.available ?: 0, state.currencyCode))
    else -> null
}

@Composable
private fun amountError(errors: Set<SavingsMovementError>, state: MovementFormState): String? = when {
    SavingsMovementError.AMOUNT_BLANK in errors -> stringResource(R.string.error_amount_blank)
    SavingsMovementError.AMOUNT_NOT_POSITIVE in errors -> stringResource(R.string.error_amount_not_positive)
    SavingsMovementError.AMOUNT_TOO_LARGE in errors -> stringResource(R.string.error_amount_too_large)
    SavingsMovementError.AMOUNT_TOO_MANY_DECIMALS in errors -> stringResource(R.string.error_amount_decimals)
    SavingsMovementError.AMOUNT_INVALID in errors -> stringResource(R.string.error_amount_invalid)
    SavingsMovementError.EXCEEDS_SAVED in errors ->
        stringResource(R.string.error_exceeds_saved, money(state.available ?: state.saved, state.currencyCode))
    else -> null
}

@ThemePreviews
@Composable
private fun MovementFormPreview() {
    FinancePreviewSurface {
        FinanceBottomSheetContent(title = stringResource(R.string.movement_deposit_title, "Laptop Fund")) {
            MovementForm(
                state = MovementFormState(
                    goalId = 1,
                    goalName = "Laptop Fund",
                    currencyCode = "EGP",
                    type = SavingsMovementType.DEPOSIT,
                    saved = 1_200_000,
                    accountId = 2,
                    amountText = "1500",
                    date = LocalDate.of(2026, 12, 10),
                    idempotencyKey = "preview",
                ),
                accounts = previewAccounts(),
                onAccountChange = {},
                onAmountChange = {},
                onNoteChange = {},
                onShowDatePicker = {},
                onWithdrawAll = {},
                onOpenWallets = {},
                onSubmit = {},
            )
        }
    }
}
