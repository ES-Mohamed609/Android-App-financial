package com.esmohamed609.personalfinance.feature.income

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AssistChip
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
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.income.IncomeValidationError
import com.esmohamed609.personalfinance.core.domain.income.SaveIncomeUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import java.time.LocalDate

/** Test tags for the income form. */
object IncomeEditorTestTags {
    const val ROOT = "income_editor"
    const val AMOUNT = "income_editor_amount"
    const val AMOUNT_ERROR = "income_editor_amount_error"
    const val DESCRIPTION = "income_editor_description"
    const val NOTES = "income_editor_notes"
    const val DATE = "income_editor_date"
    const val SAVE = "income_editor_save"
    const val DELETE = "income_editor_delete"
    const val NEW_SOURCE = "income_editor_new_source"
    fun category(id: Long) = "income_editor_category_$id"
    fun account(id: Long) = "income_editor_account_$id"
}

/** Full-screen form to add or edit an income. */
@Composable
internal fun IncomeEditorDialog(
    state: IncomeEditorState,
    categories: List<IncomeCategory>,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onAmountChange: (String) -> Unit,
    onAccountChange: (Long) -> Unit,
    onCategoryChange: (Long) -> Unit,
    onAddCategory: () -> Unit,
    onManageCategories: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        IncomeEditorContent(
            state = state,
            categories = categories,
            accounts = accounts,
            today = today,
            onDismissRequest = onDismissRequest,
            onAmountChange = onAmountChange,
            onAccountChange = onAccountChange,
            onCategoryChange = onCategoryChange,
            onAddCategory = onAddCategory,
            onManageCategories = onManageCategories,
            onDateChange = onDateChange,
            onShowDatePicker = onShowDatePicker,
            onDescriptionChange = onDescriptionChange,
            onNotesChange = onNotesChange,
            onSave = onSave,
            onDelete = onDelete,
        )
    }
    if (state.showDatePicker) {
        IncomeDatePicker(
            date = state.date,
            today = today,
            onConfirm = onDateChange,
            onDismissRequest = { onShowDatePicker(false) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun IncomeEditorContent(
    state: IncomeEditorState,
    categories: List<IncomeCategory>,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    onDismissRequest: () -> Unit,
    onAmountChange: (String) -> Unit,
    onAccountChange: (Long) -> Unit,
    onCategoryChange: (Long) -> Unit,
    onAddCategory: () -> Unit,
    onManageCategories: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onShowDatePicker: (Boolean) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    // Archived accounts and sources are offered only when the income already uses them.
    val accountOptions = accounts.filter { it.account.isActive || it.account.id == state.originalAccountId }
    val categoryOptions = categories.filter { !it.isArchived || it.id == state.originalCategoryId }
    val selectedAccount = accounts.firstOrNull { it.account.id == state.accountId }?.account
    val currency = selectedAccount?.currencyCode ?: SupportedCurrencies.DEFAULT

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(IncomeEditorTestTags.ROOT),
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
                    TextButton(onClick = onSave, enabled = !state.isSaving) {
                        Text(stringResource(R.string.editor_save))
                    }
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

            Section(
                title = stringResource(R.string.editor_source),
                action = {
                    FinanceTextButton(text = stringResource(R.string.editor_source_manage), onClick = onManageCategories)
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    categoryOptions.forEach { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { onCategoryChange(category.id) },
                            label = { Text(category.name) },
                            leadingIcon = { Icon(category.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag(IncomeEditorTestTags.category(category.id)),
                        )
                    }
                    AssistChip(
                        onClick = onAddCategory,
                        label = { Text(stringResource(R.string.editor_source_new)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag(IncomeEditorTestTags.NEW_SOURCE),
                    )
                }
                ErrorLine(
                    when {
                        IncomeValidationError.CATEGORY_MISSING in state.errors -> stringResource(R.string.editor_source_missing)
                        IncomeValidationError.CATEGORY_ARCHIVED in state.errors -> stringResource(R.string.editor_source_archived)
                        else -> null
                    },
                )
            }

            Section(title = stringResource(R.string.editor_account)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(accountOptions, key = { it.account.id }) { item ->
                        AccountOption(
                            item = item,
                            selected = item.account.id == state.accountId,
                            onClick = { onAccountChange(item.account.id) },
                        )
                    }
                }
                ErrorLine(
                    when {
                        IncomeValidationError.ACCOUNT_MISSING in state.errors -> stringResource(R.string.editor_account_missing)
                        IncomeValidationError.ACCOUNT_ARCHIVED in state.errors -> stringResource(R.string.editor_account_archived)
                        else -> null
                    },
                )
            }

            Section(title = stringResource(R.string.editor_date)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.date == today,
                        onClick = { onDateChange(today) },
                        label = { Text(stringResource(R.string.income_today)) },
                    )
                    FilterChip(
                        selected = state.date == today.minusDays(1),
                        onClick = { onDateChange(today.minusDays(1)) },
                        label = { Text(stringResource(R.string.income_yesterday)) },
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
                        modifier = Modifier.testTag(IncomeEditorTestTags.DATE),
                    )
                }
                Text(
                    state.date.formatFull(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ErrorLine(
                    if (IncomeValidationError.DATE_IN_FUTURE in state.errors) stringResource(R.string.editor_date_future) else null,
                )
            }

            val maxDescription = SaveIncomeUseCase.MAX_DESCRIPTION_LENGTH
            FinanceTextField(
                value = state.description,
                onValueChange = onDescriptionChange,
                label = stringResource(R.string.editor_description),
                placeholder = stringResource(R.string.editor_description_placeholder),
                supportingText = stringResource(R.string.editor_counter, state.description.trim().length, maxDescription),
                errorText = if (IncomeValidationError.DESCRIPTION_TOO_LONG in state.errors) {
                    stringResource(R.string.editor_too_long, maxDescription)
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(IncomeEditorTestTags.DESCRIPTION),
            )

            val maxNotes = SaveIncomeUseCase.MAX_NOTES_LENGTH
            FinanceTextField(
                value = state.notes,
                onValueChange = onNotesChange,
                label = stringResource(R.string.editor_notes),
                placeholder = stringResource(R.string.editor_notes_placeholder),
                supportingText = stringResource(R.string.editor_counter, state.notes.trim().length, maxNotes),
                errorText = if (IncomeValidationError.NOTES_TOO_LONG in state.errors) {
                    stringResource(R.string.editor_too_long, maxNotes)
                } else {
                    null
                },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .testTag(IncomeEditorTestTags.NOTES),
            )

            FinancePrimaryButton(
                text = stringResource(if (state.isNew) R.string.editor_save_new else R.string.editor_save_edit),
                onClick = onSave,
                loading = state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(IncomeEditorTestTags.SAVE),
            )
            if (!state.isNew) {
                FinanceTextButton(
                    text = stringResource(R.string.editor_delete),
                    onClick = onDelete,
                    leadingIcon = Icons.Outlined.Delete,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag(IncomeEditorTestTags.DELETE),
                )
            }
            Spacer(Modifier.padding(bottom = spacing.lg))
        }
    }
}

@Composable
private fun AmountCard(text: String, currencyCode: String, error: String?, onValueChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val amountStyle = FinanceTheme.textStyles.amountLarge.copy(color = FinanceTheme.colors.incomeContent)
    val label = stringResource(R.string.editor_amount)
    FinanceCard(style = FinanceCardStyle.Filled, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                currencyCode,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.width(FinanceTheme.spacing.md))
            BasicTextField(
                value = text,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = amountStyle,
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                decorationBox = { inner ->
                    if (text.isEmpty()) {
                        Text("0", style = amountStyle.copy(color = colors.onSurfaceVariant.copy(alpha = 0.4f)))
                    }
                    inner()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label }
                    .testTag(IncomeEditorTestTags.AMOUNT),
            )
        }
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.testTag(IncomeEditorTestTags.AMOUNT_ERROR),
            )
        }
    }
}

@Composable
private fun Set<IncomeValidationError>.amountError(currencyCode: String): String? = when {
    IncomeValidationError.AMOUNT_BLANK in this -> stringResource(R.string.editor_amount_blank)
    IncomeValidationError.AMOUNT_INVALID in this -> stringResource(R.string.editor_amount_invalid)
    IncomeValidationError.AMOUNT_NOT_POSITIVE in this -> stringResource(R.string.editor_amount_not_positive)
    IncomeValidationError.AMOUNT_TOO_LARGE in this -> stringResource(R.string.editor_amount_too_large)
    IncomeValidationError.AMOUNT_TOO_MANY_DECIMALS in this -> stringResource(
        R.string.editor_amount_decimals,
        currencyCode,
        SupportedCurrencies.fractionDigits(currencyCode),
    )
    else -> null
}

@Composable
private fun Section(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            action?.invoke()
        }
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
            .testTag(IncomeEditorTestTags.account(account.id)),
    ) {
        Column(modifier = Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp))) {
            Text(
                if (account.isActive) account.name else stringResource(R.string.income_archived_account, account.name),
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
@Composable
private fun IncomeDatePicker(
    date: LocalDate,
    today: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val selectable = remember(today) { PastOrToday(today) }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toPickerMillis(),
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onConfirm(pickerMillisToDate(it)) } },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.editor_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.editor_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

@ThemePreviews
@Composable
private fun IncomeEditorPreview() {
    FinancePreviewSurface {
        IncomeEditorContent(
            state = IncomeEditorState(
                amountText = "15000",
                accountId = 2,
                categoryId = 1,
                date = LocalDate.of(2026, 12, 1),
                description = "December salary",
            ),
            categories = previewCategories(),
            accounts = previewAccounts(),
            today = LocalDate.of(2026, 12, 10),
            onDismissRequest = {},
            onAmountChange = {},
            onAccountChange = {},
            onCategoryChange = {},
            onAddCategory = {},
            onManageCategories = {},
            onDateChange = {},
            onShowDatePicker = {},
            onDescriptionChange = {},
            onNotesChange = {},
            onSave = {},
            onDelete = {},
        )
    }
}
