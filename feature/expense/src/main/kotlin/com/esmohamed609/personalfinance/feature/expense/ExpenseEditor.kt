package com.esmohamed609.personalfinance.feature.expense

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceLocalImage
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.expense.ExpenseValidationError
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseUseCase
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.account.SupportedCurrencies
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory
import com.esmohamed609.personalfinance.core.model.expense.Necessity
import java.time.LocalDate

/** Test tags for the expense form. */
object ExpenseEditorTestTags {
    const val ROOT = "expense_editor"
    const val AMOUNT = "expense_editor_amount"
    const val AMOUNT_ERROR = "expense_editor_amount_error"
    const val DESCRIPTION = "expense_editor_description"
    const val NOTES = "expense_editor_notes"
    const val DATE = "expense_editor_date"
    const val SAVE = "expense_editor_save"
    const val DELETE = "expense_editor_delete"
    const val NEW_CATEGORY = "expense_editor_new_category"
    const val RECEIPT_ADD = "expense_editor_receipt_add"
    const val RECEIPT_REMOVE = "expense_editor_receipt_remove"
    const val OVERDRAFT = "expense_editor_overdraft"
    fun category(id: Long) = "expense_editor_category_$id"
    fun account(id: Long) = "expense_editor_account_$id"
    fun necessity(necessity: Necessity) = "expense_editor_necessity_${necessity.name}"
}

/** Full-screen form to add or edit an expense. */
@Composable
internal fun ExpenseEditorDialog(
    state: ExpenseEditorState,
    categories: List<ExpenseCategory>,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    balanceAfter: Long?,
    actions: ExpenseEditorActions,
) {
    Dialog(
        onDismissRequest = actions.onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ExpenseEditorContent(
            state = state,
            categories = categories,
            accounts = accounts,
            today = today,
            balanceAfter = balanceAfter,
            actions = actions,
        )
    }
    if (state.showDatePicker) {
        ExpenseDatePicker(
            date = state.date,
            today = today,
            onConfirm = actions.onDateChange,
            onDismissRequest = { actions.onShowDatePicker(false) },
        )
    }
}

/** Everything the form can do, bundled so previews and screenshots can pass no-ops. */
class ExpenseEditorActions(
    val onDismissRequest: () -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onAccountChange: (Long) -> Unit = {},
    val onCategoryChange: (Long) -> Unit = {},
    val onNecessityChange: (Necessity) -> Unit = {},
    val onAddCategory: () -> Unit = {},
    val onManageCategories: () -> Unit = {},
    val onDateChange: (LocalDate) -> Unit = {},
    val onShowDatePicker: (Boolean) -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onNotesChange: (String) -> Unit = {},
    val onPickReceipt: () -> Unit = {},
    val onRemoveReceipt: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/**
 * The form's content without the dialog window, for previews, tests and screenshots.
 *
 * @param balanceAfter the selected account's balance once this expense is saved; a negative value
 * shows a warning, but saving is still allowed because cards and overdrafts can go below zero.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditorContent(
    state: ExpenseEditorState,
    categories: List<ExpenseCategory>,
    accounts: List<AccountWithBalance>,
    today: LocalDate,
    balanceAfter: Long?,
    actions: ExpenseEditorActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    // Archived accounts and categories are offered only when the expense already uses them.
    val accountOptions = accounts.filter { it.account.isActive || it.account.id == state.originalAccountId }
    val categoryOptions = categories.filter { !it.isArchived || it.id == state.originalCategoryId }
    val selectedAccount = accounts.firstOrNull { it.account.id == state.accountId }?.account
    val currency = selectedAccount?.currencyCode ?: SupportedCurrencies.DEFAULT

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag(ExpenseEditorTestTags.ROOT),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(stringResource(if (state.isNew) R.string.expense_editor_new_title else R.string.expense_editor_edit_title))
                },
                navigationIcon = {
                    IconButton(onClick = actions.onDismissRequest) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.expense_editor_close))
                    }
                },
                actions = {
                    TextButton(onClick = actions.onSave, enabled = !state.isSaving && !state.isImportingReceipt) {
                        Text(stringResource(R.string.expense_editor_save))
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
                onValueChange = actions.onAmountChange,
            )

            Section(
                title = stringResource(R.string.expense_editor_category),
                action = {
                    FinanceTextButton(text = stringResource(R.string.expense_editor_category_manage), onClick = actions.onManageCategories)
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    categoryOptions.forEach { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { actions.onCategoryChange(category.id) },
                            label = { Text(category.name) },
                            leadingIcon = { Icon(category.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag(ExpenseEditorTestTags.category(category.id)),
                        )
                    }
                    AssistChip(
                        onClick = actions.onAddCategory,
                        label = { Text(stringResource(R.string.expense_editor_category_new)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag(ExpenseEditorTestTags.NEW_CATEGORY),
                    )
                }
                ErrorLine(
                    when {
                        ExpenseValidationError.CATEGORY_MISSING in state.errors -> stringResource(R.string.expense_editor_category_missing)
                        ExpenseValidationError.CATEGORY_ARCHIVED in state.errors -> stringResource(R.string.expense_editor_category_archived)
                        else -> null
                    },
                )
            }

            Section(title = stringResource(R.string.expense_editor_necessity)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    NecessityOption(
                        necessity = Necessity.ESSENTIAL,
                        icon = Icons.Outlined.Verified,
                        hint = stringResource(R.string.expense_essential_hint),
                        selected = state.necessity == Necessity.ESSENTIAL,
                        onClick = { actions.onNecessityChange(Necessity.ESSENTIAL) },
                        modifier = Modifier.weight(1f),
                    )
                    NecessityOption(
                        necessity = Necessity.OPTIONAL,
                        icon = Icons.Outlined.Spa,
                        hint = stringResource(R.string.expense_optional_hint),
                        selected = state.necessity == Necessity.OPTIONAL,
                        onClick = { actions.onNecessityChange(Necessity.OPTIONAL) },
                        modifier = Modifier.weight(1f),
                    )
                }
                ErrorLine(
                    if (ExpenseValidationError.NECESSITY_MISSING in state.errors) {
                        stringResource(R.string.expense_editor_necessity_missing)
                    } else {
                        null
                    },
                )
            }

            Section(title = stringResource(R.string.expense_editor_account)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    items(accountOptions, key = { it.account.id }) { item ->
                        AccountOption(
                            item = item,
                            selected = item.account.id == state.accountId,
                            onClick = { actions.onAccountChange(item.account.id) },
                        )
                    }
                }
                ErrorLine(
                    when {
                        ExpenseValidationError.ACCOUNT_MISSING in state.errors -> stringResource(R.string.expense_editor_account_missing)
                        ExpenseValidationError.ACCOUNT_ARCHIVED in state.errors -> stringResource(R.string.expense_editor_account_archived)
                        else -> null
                    },
                )
                if (selectedAccount != null && balanceAfter != null && balanceAfter < 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag(ExpenseEditorTestTags.OVERDRAFT),
                    ) {
                        Icon(
                            Icons.Outlined.ReportProblem,
                            contentDescription = null,
                            tint = FinanceTheme.colors.warningContent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(spacing.xs))
                        Text(
                            stringResource(
                                R.string.expense_editor_overdraft,
                                selectedAccount.name,
                                Money.format(balanceAfter, selectedAccount.currencyCode),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = FinanceTheme.colors.warningContent,
                        )
                    }
                }
            }

            Section(title = stringResource(R.string.expense_editor_date)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = state.date == today,
                        onClick = { actions.onDateChange(today) },
                        label = { Text(stringResource(R.string.expense_today)) },
                    )
                    FilterChip(
                        selected = state.date == today.minusDays(1),
                        onClick = { actions.onDateChange(today.minusDays(1)) },
                        label = { Text(stringResource(R.string.expense_yesterday)) },
                    )
                    val other = state.date != today && state.date != today.minusDays(1)
                    FilterChip(
                        selected = other,
                        onClick = { actions.onShowDatePicker(true) },
                        label = {
                            Text(
                                if (other) state.date.formatMedium() else stringResource(R.string.expense_editor_date_pick),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag(ExpenseEditorTestTags.DATE),
                    )
                }
                Text(
                    state.date.formatFull(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ErrorLine(
                    if (ExpenseValidationError.DATE_IN_FUTURE in state.errors) stringResource(R.string.expense_editor_date_future) else null,
                )
            }

            val maxDescription = SaveExpenseUseCase.MAX_DESCRIPTION_LENGTH
            FinanceTextField(
                value = state.description,
                onValueChange = actions.onDescriptionChange,
                label = stringResource(R.string.expense_editor_description),
                placeholder = stringResource(R.string.expense_editor_description_placeholder),
                supportingText = stringResource(R.string.expense_editor_counter, state.description.trim().length, maxDescription),
                errorText = if (ExpenseValidationError.DESCRIPTION_TOO_LONG in state.errors) {
                    stringResource(R.string.expense_editor_too_long, maxDescription)
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExpenseEditorTestTags.DESCRIPTION),
            )

            val maxNotes = SaveExpenseUseCase.MAX_NOTES_LENGTH
            FinanceTextField(
                value = state.notes,
                onValueChange = actions.onNotesChange,
                label = stringResource(R.string.expense_editor_notes),
                placeholder = stringResource(R.string.expense_editor_notes_placeholder),
                supportingText = stringResource(R.string.expense_editor_counter, state.notes.trim().length, maxNotes),
                errorText = if (ExpenseValidationError.NOTES_TOO_LONG in state.errors) {
                    stringResource(R.string.expense_editor_too_long, maxNotes)
                } else {
                    null
                },
                singleLine = false,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 112.dp)
                    .testTag(ExpenseEditorTestTags.NOTES),
            )

            Section(title = stringResource(R.string.expense_editor_receipt)) {
                ReceiptField(
                    receiptUri = state.receiptUri,
                    importing = state.isImportingReceipt,
                    onPick = actions.onPickReceipt,
                    onRemove = actions.onRemoveReceipt,
                )
            }

            FinancePrimaryButton(
                text = stringResource(if (state.isNew) R.string.expense_editor_save_new else R.string.expense_editor_save_edit),
                onClick = actions.onSave,
                loading = state.isSaving,
                enabled = !state.isImportingReceipt,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExpenseEditorTestTags.SAVE),
            )
            if (!state.isNew) {
                FinanceTextButton(
                    text = stringResource(R.string.expense_editor_delete),
                    onClick = actions.onDelete,
                    leadingIcon = Icons.Outlined.Delete,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag(ExpenseEditorTestTags.DELETE),
                )
            }
            Spacer(Modifier.padding(bottom = spacing.lg))
        }
    }
}

@Composable
private fun AmountCard(text: String, currencyCode: String, error: String?, onValueChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val amountStyle = FinanceTheme.textStyles.amountLarge.copy(color = FinanceTheme.colors.expenseContent)
    val label = stringResource(R.string.expense_editor_amount)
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
                    if (text.isEmpty()) {
                        Text("0", style = amountStyle.copy(color = colors.onSurfaceVariant.copy(alpha = 0.4f)))
                    }
                    inner()
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label }
                    .testTag(ExpenseEditorTestTags.AMOUNT),
            )
        }
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                modifier = Modifier.testTag(ExpenseEditorTestTags.AMOUNT_ERROR),
            )
        }
    }
}

@Composable
private fun Set<ExpenseValidationError>.amountError(currencyCode: String): String? = when {
    ExpenseValidationError.AMOUNT_BLANK in this -> stringResource(R.string.expense_editor_amount_blank)
    ExpenseValidationError.AMOUNT_INVALID in this -> stringResource(R.string.expense_editor_amount_invalid)
    ExpenseValidationError.AMOUNT_NOT_POSITIVE in this -> stringResource(R.string.expense_editor_amount_not_positive)
    ExpenseValidationError.AMOUNT_TOO_LARGE in this -> stringResource(R.string.expense_editor_amount_too_large)
    ExpenseValidationError.AMOUNT_TOO_MANY_DECIMALS in this -> stringResource(
        R.string.expense_editor_amount_decimals,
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
private fun NecessityOption(
    necessity: Necessity,
    icon: ImageVector,
    hint: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLowest,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = modifier.testTag(ExpenseEditorTestTags.necessity(necessity)),
    ) {
        Column(
            modifier = Modifier.padding(PaddingValues(horizontal = 14.dp, vertical = 12.dp)),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xxs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(FinanceTheme.spacing.xs))
                Text(stringResource(necessity.labelRes), style = MaterialTheme.typography.titleSmall)
            }
            Text(hint, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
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
            .testTag(ExpenseEditorTestTags.account(account.id)),
    ) {
        Column(modifier = Modifier.padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp))) {
            Text(
                if (account.isActive) account.name else stringResource(R.string.expense_archived_account, account.name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.expense_editor_account_balance, Money.format(item.currentBalance, account.currencyCode)),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReceiptField(receiptUri: String?, importing: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    val spacing = FinanceTheme.spacing
    when {
        importing -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(spacing.sm))
            Text(stringResource(R.string.expense_editor_receipt_loading), style = MaterialTheme.typography.bodyMedium)
        }
        receiptUri != null -> Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(MaterialTheme.shapes.medium),
            ) {
                FinanceLocalImage(
                    fileUri = receiptUri,
                    contentDescription = stringResource(R.string.expense_editor_receipt_image),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                FinanceSecondaryButton(
                    text = stringResource(R.string.expense_editor_receipt_replace),
                    onClick = onPick,
                    leadingIcon = Icons.Outlined.AddPhotoAlternate,
                    modifier = Modifier.weight(1f),
                )
                FinanceTextButton(
                    text = stringResource(R.string.expense_editor_receipt_remove),
                    onClick = onRemove,
                    leadingIcon = Icons.Outlined.Delete,
                    modifier = Modifier.testTag(ExpenseEditorTestTags.RECEIPT_REMOVE),
                )
            }
        }
        else -> FinanceSecondaryButton(
            text = stringResource(R.string.expense_editor_receipt_add),
            onClick = onPick,
            leadingIcon = Icons.Outlined.AddPhotoAlternate,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(ExpenseEditorTestTags.RECEIPT_ADD),
        )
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
private fun ExpenseDatePicker(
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
            ) { Text(stringResource(R.string.expense_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.expense_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}
