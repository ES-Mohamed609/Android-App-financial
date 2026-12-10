package com.esmohamed609.personalfinance.feature.expense

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.expense.SaveExpenseCategoryUseCase
import com.esmohamed609.personalfinance.core.domain.income.CategoryValidationError
import com.esmohamed609.personalfinance.core.model.expense.ExpenseCategory

/** Test tags for the category sheet and dialogs. */
object ExpenseSheetTestTags {
    const val CATEGORY_NAME = "expense_category_name"
    const val CATEGORY_SAVE = "expense_category_save"
    fun removeCategory(id: Long) = "expense_category_remove_$id"
}

/**
 * The expense form, category manager, delete confirmation and snackbar messages. Shown on top of
 * whichever screen lists expenses; that screen opens them through [viewModel]. Messages go to
 * [snackbarHostState], which the caller shows.
 */
@Composable
fun ExpenseOverlays(viewModel: ExpenseViewModel, snackbarHostState: SnackbarHostState) {
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accountList.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // The system photo picker needs no storage permission; the picked image is copied right away.
    val pickReceipt = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onReceiptPicked(uri.toString())
    }

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val deleted = message.deleted
        val result = snackbarHostState.showSnackbar(
            message = context.getString(message.kind.textRes, message.name),
            actionLabel = if (deleted != null) context.getString(R.string.expense_message_undo) else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && deleted != null) {
            viewModel.undoDelete(deleted)
        }
    }

    overlay.editor?.let { editor ->
        ExpenseEditorDialog(
            state = editor,
            categories = categories,
            accounts = accounts,
            today = viewModel.today(),
            balanceAfter = viewModel.balanceAfterSave(editor, accounts),
            actions = ExpenseEditorActions(
                onDismissRequest = viewModel::closeEditor,
                onAmountChange = viewModel::onAmountChange,
                onAccountChange = viewModel::onAccountChange,
                onCategoryChange = viewModel::onCategoryChange,
                onNecessityChange = viewModel::onNecessityChange,
                onAddCategory = { viewModel.startAddCategory(selectInEditor = true) },
                onManageCategories = viewModel::openCategoryManager,
                onDateChange = viewModel::onDateChange,
                onShowDatePicker = viewModel::showDatePicker,
                onDescriptionChange = viewModel::onDescriptionChange,
                onNotesChange = viewModel::onNotesChange,
                onPickReceipt = {
                    pickReceipt.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemoveReceipt = viewModel::removeReceipt,
                onSave = viewModel::save,
                onDelete = viewModel::requestDelete,
            ),
        )
    }

    if (overlay.showCategoryManager) {
        ExpenseCategoryManagerSheet(
            categories = categories.filterNot { it.isArchived },
            onAdd = { viewModel.startAddCategory(selectInEditor = false) },
            onRename = viewModel::startRenameCategory,
            onRemove = viewModel::removeCategory,
            onDismissRequest = viewModel::closeCategoryManager,
        )
    }

    overlay.categoryDialog?.let { dialog ->
        ExpenseCategoryNameDialog(
            state = dialog,
            onNameChange = viewModel::onCategoryNameChange,
            onConfirm = viewModel::saveCategory,
            onDismissRequest = viewModel::closeCategoryDialog,
        )
    }

    if (overlay.pendingDeleteId != null) {
        FinanceAlertDialog(
            title = stringResource(R.string.expense_delete_title),
            message = stringResource(R.string.expense_delete_message),
            confirmText = stringResource(R.string.expense_delete_confirm),
            dismissText = stringResource(R.string.expense_cancel),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
        )
    }
}

private val ExpenseMessage.Kind.textRes: Int
    get() = when (this) {
        ExpenseMessage.Kind.ADDED -> R.string.expense_message_added
        ExpenseMessage.Kind.UPDATED -> R.string.expense_message_updated
        ExpenseMessage.Kind.DELETED -> R.string.expense_message_deleted
        ExpenseMessage.Kind.RESTORE_FAILED -> R.string.expense_message_restore_failed
        ExpenseMessage.Kind.NOT_FOUND -> R.string.expense_message_not_found
        ExpenseMessage.Kind.CATEGORY_DELETED -> R.string.expense_message_category_deleted
        ExpenseMessage.Kind.CATEGORY_ARCHIVED -> R.string.expense_message_category_archived
        ExpenseMessage.Kind.RECEIPT_FAILED -> R.string.expense_message_receipt_failed
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseCategoryManagerSheet(
    categories: List<ExpenseCategory>,
    onAdd: () -> Unit,
    onRename: (ExpenseCategory) -> Unit,
    onRemove: (ExpenseCategory) -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest, title = stringResource(R.string.expense_category_manager_title)) {
        Text(
            stringResource(R.string.expense_category_manager_note),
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
                    ExpenseCategoryAvatar(category, size = 36.dp)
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
                            stringResource(R.string.expense_category_built_in),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        IconButton(onClick = { onRename(category) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.expense_category_rename, category.name))
                        }
                        IconButton(
                            onClick = { onRemove(category) },
                            modifier = Modifier.testTag(ExpenseSheetTestTags.removeCategory(category.id)),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.expense_category_remove, category.name))
                        }
                    }
                }
            }
        }
        FinanceSecondaryButton(
            text = stringResource(R.string.expense_category_add),
            onClick = onAdd,
            leadingIcon = Icons.Filled.Add,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ExpenseCategoryNameDialog(
    state: ExpenseCategoryDialogState,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val max = SaveExpenseCategoryUseCase.MAX_NAME_LENGTH
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                stringResource(
                    if (state.categoryId == null) R.string.expense_category_dialog_new else R.string.expense_category_dialog_rename,
                ),
            )
        },
        text = {
            FinanceTextField(
                value = state.name,
                onValueChange = onNameChange,
                label = stringResource(R.string.expense_category_name),
                placeholder = stringResource(R.string.expense_category_name_placeholder),
                supportingText = stringResource(R.string.expense_editor_counter, state.name.trim().length, max),
                errorText = when (state.error) {
                    CategoryValidationError.NAME_BLANK -> stringResource(R.string.expense_category_name_blank)
                    CategoryValidationError.NAME_TOO_LONG -> stringResource(R.string.expense_category_name_too_long, max)
                    CategoryValidationError.NAME_DUPLICATE -> stringResource(R.string.expense_category_name_duplicate)
                    CategoryValidationError.BUILT_IN -> stringResource(R.string.expense_category_name_built_in)
                    null -> null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(ExpenseSheetTestTags.CATEGORY_NAME),
            )
        },
        confirmButton = {
            FinancePrimaryButton(
                text = stringResource(R.string.expense_editor_save),
                onClick = onConfirm,
                modifier = Modifier.testTag(ExpenseSheetTestTags.CATEGORY_SAVE),
            )
        },
        dismissButton = { FinanceTextButton(text = stringResource(R.string.expense_cancel), onClick = onDismissRequest) },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
