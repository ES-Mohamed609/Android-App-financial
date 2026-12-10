package com.esmohamed609.personalfinance.feature.transfers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAmount
import com.esmohamed609.personalfinance.core.domain.transfer.TransferAmountResult
import com.esmohamed609.personalfinance.core.domain.transfer.TransferEngine
import com.esmohamed609.personalfinance.core.domain.transfer.TransferValidationError
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import java.time.LocalDate

/** Test tags for the transfer form. */
object TransferEditorTestTags {
    const val ROOT = "transfer_editor"
    const val AMOUNT = "transfer_editor_amount"
    const val AMOUNT_ERROR = "transfer_editor_amount_error"
    const val ACCOUNT_ERROR = "transfer_editor_account_error"
    const val INSUFFICIENT = "transfer_editor_insufficient"
    const val FAILED = "transfer_editor_failed"
    const val SWAP = "transfer_editor_swap"
    const val DATE = "transfer_editor_date"
    const val NOTES = "transfer_editor_notes"
    const val PREVIEW = "transfer_editor_preview"
    const val SAVE = "transfer_editor_save"
    fun from(id: Long) = "transfer_editor_from_$id"
    fun to(id: Long) = "transfer_editor_to_$id"
}

/** Full-screen form to make or edit a transfer. */
@Composable
internal fun TransferEditorDialog(
    state: TransferEditorState,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onAmountChange: (String) -> Unit,
    onFromChange: (Long) -> Unit,
    onToChange: (Long) -> Unit,
    onSwap: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        TransferEditorContent(
            state = state,
            accounts = accounts,
            today = today,
            onDismissRequest = onDismissRequest,
            onAmountChange = onAmountChange,
            onFromChange = onFromChange,
            onToChange = onToChange,
            onSwap = onSwap,
            onDateChange = onDateChange,
            onShowDatePicker = onShowDatePicker,
            onNotesChange = onNotesChange,
            onSave = onSave,
        )
    }
    if (state.showDatePicker) {
        TransferDatePicker(
            date = state.date,
            today = today,
            onConfirm = onDateChange,
            onDismissRequest = { onShowDatePicker(false) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferEditorContent(
    state: TransferEditorState,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onAmountChange: (String) -> Unit,
    onFromChange: (Long) -> Unit,
    onToChange: (Long) -> Unit,
    onSwap: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    val options = pickableAccounts(accounts, state.originalFromId, state.originalToId)
    val from = accounts.firstOrNull { it.account.id == state.fromAccountId }
    val to = accounts.firstOrNull { it.account.id == state.toAccountId }
    val currency = from?.account?.currencyCode ?: SupportedCurrencies.DEFAULT
    // Destinations must share the source's currency; transfers never convert.
    val toOptions = options.filter { from == null || it.account.currencyCode == from.account.currencyCode }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(TransferEditorTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_new_title else R.string.editor_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.editor_close))
                    }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = !state.isSaving) { Text(stringResource(R.string.editor_save)) }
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
            AmountCard(
                text = state.amountText,
                currencyCode = currency,
                error = state.errors.amountError(currency),
                onValueChange = onAmountChange,
            )

            Section(stringResource(R.string.editor_from)) {
                AccountRow(options, state.fromAccountId, TransferEditorTestTags::from, onFromChange)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                FilledTonalIconButton(onClick = onSwap, modifier = Modifier.testTag(TransferEditorTestTags.SWAP)) {
                    Icon(Icons.Outlined.SwapVert, contentDescription = stringResource(R.string.editor_swap))
                }
            }
            Section(stringResource(R.string.editor_to)) {
                AccountRow(toOptions, state.toAccountId, TransferEditorTestTags::to, onToChange)
            }
            state.errors.accountError()?.let {
                ErrorLine(it, Modifier.testTag(TransferEditorTestTags.ACCOUNT_ERROR))
            }

            BalancePreview(state, from, to)

            state.insufficient?.let { info ->
                val account = accounts.firstOrNull { it.account.id == info.accountId }?.account
                val code = account?.currencyCode ?: currency
                ErrorLine(
                    stringResource(
                        R.string.editor_insufficient,
                        account?.name.orEmpty(),
                        formatMoney(info.available, code),
                        formatMoney(info.required, code),
                    ),
                    Modifier.testTag(TransferEditorTestTags.INSUFFICIENT),
                )
            }

            Section(stringResource(R.string.editor_date)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = state.date == today,
                        onClick = { onDateChange(today) },
                        label = { Text(stringResource(R.string.transfers_today)) },
                    )
                    FilterChip(
                        selected = state.date == today.minusDays(1),
                        onClick = { onDateChange(today.minusDays(1)) },
                        label = { Text(stringResource(R.string.transfers_yesterday)) },
                    )
                    val other = state.date != today && state.date != today.minusDays(1)
                    FilterChip(
                        selected = other,
                        onClick = { onShowDatePicker(true) },
                        label = {
                            Text(
                                if (other) state.date.formatMedium() else stringResource(R.string.editor_date_pick),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag(TransferEditorTestTags.DATE),
                    )
                }
                Text(state.date.formatFull(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (TransferValidationError.DATE_IN_FUTURE in state.errors) ErrorLine(stringResource(R.string.editor_date_future))
            }

            val maxNotes = TransferEngine.MAX_NOTES_LENGTH
            FinanceTextField(
                value = state.notes,
                onValueChange = onNotesChange,
                label = stringResource(R.string.editor_notes),
                placeholder = stringResource(R.string.editor_notes_placeholder),
                supportingText = stringResource(R.string.editor_counter, state.notes.trim().length, maxNotes),
                errorText = if (TransferValidationError.NOTES_TOO_LONG in state.errors) stringResource(R.string.editor_too_long, maxNotes) else null,
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .testTag(TransferEditorTestTags.NOTES),
            )

            if (state.failed) {
                ErrorLine(stringResource(R.string.editor_failed), Modifier.testTag(TransferEditorTestTags.FAILED))
            }
            FinancePrimaryButton(
                text = stringResource(if (state.isNew) R.string.editor_save_new else R.string.editor_save_edit),
                onClick = onSave,
                loading = state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(TransferEditorTestTags.SAVE),
            )
            Spacer(Modifier.padding(bottom = spacing.lg))
        }
    }
}

/** Shows both balances after the transfer, so the user sees the effect before saving. */
@Composable
private fun BalancePreview(state: TransferEditorState, from: AccountWithBalance?, to: AccountWithBalance?) {
    if (from == null || to == null || from.account.id == to.account.id) return
    val code = from.account.currencyCode
    if (to.account.currencyCode != code) return
    val amount = (TransferAmount.parse(state.amountText, code) as? TransferAmountResult.Valid)?.minorUnits ?: return
    // While editing, the saved transfer is already inside both balances: take it out first.
    fun undoOriginal(id: Long): Long = when (id) {
        state.originalFromId -> state.originalAmount
        state.originalToId -> -state.originalAmount
        else -> 0L
    }
    val fromAfter = from.currentBalance + undoOriginal(from.account.id) - amount
    val toAfter = to.currentBalance + undoOriginal(to.account.id) + amount
    FinanceCard(style = FinanceCardStyle.Outlined, modifier = Modifier.fillMaxWidth().testTag(TransferEditorTestTags.PREVIEW)) {
        Text(stringResource(R.string.editor_after), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            stringResource(R.string.editor_after_line, from.account.name, formatMoney(fromAfter, code)),
            style = MaterialTheme.typography.bodyMedium,
            color = if (fromAfter < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Text(stringResource(R.string.editor_after_line, to.account.name, formatMoney(toAfter, code)), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AmountCard(text: String, currencyCode: String, error: String?, onValueChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val amountStyle = FinanceTheme.textStyles.amountLarge.copy(color = colors.onSurface)
    val label = stringResource(R.string.editor_amount)
    FinanceCard(style = FinanceCardStyle.Filled, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(currencyCode, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.width(FinanceTheme.spacing.md))
            BasicTextField(
                value = text,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = amountStyle,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                decorationBox = { inner ->
                    if (text.isEmpty()) Text("0", style = amountStyle.copy(color = colors.onSurfaceVariant.copy(alpha = 0.4f)))
                    inner()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label }
                    .testTag(TransferEditorTestTags.AMOUNT),
            )
        }
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = colors.error, modifier = Modifier.testTag(TransferEditorTestTags.AMOUNT_ERROR))
        }
    }
}

@Composable
private fun Set<TransferValidationError>.amountError(currencyCode: String): String? = when {
    TransferValidationError.AMOUNT_BLANK in this -> stringResource(R.string.editor_amount_blank)
    TransferValidationError.AMOUNT_INVALID in this -> stringResource(R.string.editor_amount_invalid)
    TransferValidationError.AMOUNT_NOT_POSITIVE in this -> stringResource(R.string.editor_amount_not_positive)
    TransferValidationError.AMOUNT_TOO_LARGE in this -> stringResource(R.string.editor_amount_too_large)
    TransferValidationError.AMOUNT_TOO_MANY_DECIMALS in this -> stringResource(
        R.string.editor_amount_decimals,
        currencyCode,
        SupportedCurrencies.fractionDigits(currencyCode),
    )
    else -> null
}

@Composable
private fun Set<TransferValidationError>.accountError(): String? = when {
    TransferValidationError.SOURCE_MISSING in this -> stringResource(R.string.editor_from_missing)
    TransferValidationError.DESTINATION_MISSING in this -> stringResource(R.string.editor_to_missing)
    TransferValidationError.SAME_ACCOUNT in this -> stringResource(R.string.editor_same_account)
    TransferValidationError.CURRENCY_MISMATCH in this -> stringResource(R.string.editor_currency_mismatch)
    TransferValidationError.SOURCE_ARCHIVED in this -> stringResource(R.string.editor_from_archived)
    TransferValidationError.DESTINATION_ARCHIVED in this -> stringResource(R.string.editor_to_archived)
    else -> null
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ErrorLine(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = modifier)
}

@Composable
private fun AccountRow(
    options: List<AccountWithBalance>,
    selectedId: Long?,
    tag: (Long) -> String,
    onSelect: (Long) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        items(options, key = { it.account.id }) { item ->
            AccountOption(item, selected = item.account.id == selectedId, tag = tag(item.account.id), onClick = { onSelect(item.account.id) })
        }
    }
}

@Composable
private fun AccountOption(item: AccountWithBalance, selected: Boolean, tag: String, onClick: () -> Unit) {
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
            .testTag(tag),
    ) {
        Column(modifier = Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp))) {
            Text(
                if (account.isActive) account.name else stringResource(R.string.transfers_archived_account, account.name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.editor_account_balance, formatMoney(item.currentBalance, account.currencyCode)),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private class PastOrToday(today: LocalDate) : SelectableDates {
    private val todayMillis = today.toPickerMillis()
    private val year = today.year

    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis

    override fun isSelectableYear(year: Int): Boolean = year <= this.year
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransferDatePicker(date: LocalDate, today: LocalDate, onConfirm: (LocalDate) -> Unit, onDismissRequest: () -> Unit) {
    val selectable = remember(today) { PastOrToday(today) }
    val state = rememberDatePickerState(initialSelectedDateMillis = date.toPickerMillis(), selectableDates = selectable)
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

@ThemePreviews
@Composable
private fun TransferEditorPreview() {
    FinancePreviewSurface {
        TransferEditorContent(
            state = TransferEditorState(
                idempotencyKey = "preview",
                fromAccountId = 1,
                toAccountId = 2,
                amountText = "1500",
                date = LocalDate.of(2026, 12, 10),
                notes = "Monthly savings",
            ),
            accounts = previewAccounts(),
            today = LocalDate.of(2026, 12, 10),
            onDismissRequest = {},
            onAmountChange = {},
            onFromChange = {},
            onToChange = {},
            onSwap = {},
            onDateChange = {},
            onShowDatePicker = {},
            onNotesChange = {},
            onSave = {},
        )
    }
}
