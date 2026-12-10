package com.esmohamed609.personalfinance.feature.transfers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.transfer.TransferDetails
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import java.time.LocalDate

/** Test tags for the transfer history. */
object TransfersTestTags {
    const val ROOT = "transfers_root"
    const val LIST = "transfers_list"
    const val EMPTY = "transfers_empty"
    const val NEW_BUTTON = "transfers_new"
    const val DETAILS = "transfers_details"
    const val DETAILS_EDIT = "transfers_details_edit"
    const val DETAILS_DELETE = "transfers_details_delete"
    fun item(id: Long) = "transfers_item_$id"
}

/**
 * The transfer screen: history newest first, a button for a new transfer, the details sheet with
 * edit and delete, and the form. Fits inside a parent Scaffold that supplies the top bar.
 */
@Composable
fun TransfersRoute(viewModel: TransfersViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val text = when (message.kind) {
            TransferMessage.Kind.CREATED -> context.getString(R.string.message_created)
            TransferMessage.Kind.UPDATED -> context.getString(R.string.message_updated)
            TransferMessage.Kind.DELETED -> context.getString(R.string.message_deleted)
            TransferMessage.Kind.RESTORE_FAILED -> context.getString(R.string.message_restore_failed)
            TransferMessage.Kind.NOT_FOUND -> context.getString(R.string.message_not_found)
            TransferMessage.Kind.FAILED -> context.getString(R.string.message_failed)
            TransferMessage.Kind.DELETE_BLOCKED ->
                context.getString(R.string.message_delete_blocked, message.accountName, message.amountText)
        }
        val result = snackbarHostState.showSnackbar(
            message = text,
            actionLabel = if (message.deleted != null) context.getString(R.string.message_undo) else null,
            duration = if (message.kind == TransferMessage.Kind.DELETE_BLOCKED) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && message.deleted != null) viewModel.undoDelete(message.deleted)
    }

    TransfersScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNewTransfer = viewModel::startCreate,
        onTransferClick = viewModel::openDetails,
        onRetry = viewModel::retry,
        modifier = modifier,
    )

    val success = uiState as? TransfersUiState.Success
    viewModel.details(overlay.selectedId)?.let { details ->
        TransferDetailsSheet(
            details = details,
            onDismissRequest = viewModel::closeDetails,
            onEdit = { viewModel.startEdit(details.transfer) },
            onDelete = { viewModel.requestDelete(details.transfer.id) },
        )
    }

    viewModel.details(overlay.pendingDeleteId)?.let { details ->
        val transfer = details.transfer
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title),
            message = stringResource(
                R.string.delete_message,
                formatMoney(transfer.amount, transfer.currencyCode),
                details.fromAccountName,
                details.toAccountName,
            ),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.delete_cancel),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
        )
    }

    if (success != null) {
        overlay.editor?.let { editor ->
            TransferEditorDialog(
                state = editor,
                accounts = success.accounts,
                today = success.today,
                onDismissRequest = viewModel::closeEditor,
                onAmountChange = viewModel::onAmountChange,
                onFromChange = viewModel::onFromChange,
                onToChange = viewModel::onToChange,
                onSwap = viewModel::swapAccounts,
                onDateChange = viewModel::onDateChange,
                onShowDatePicker = viewModel::showDatePicker,
                onNotesChange = viewModel::onNotesChange,
                onSave = viewModel::save,
            )
        }
    }
}

/** Stateless transfer history, for previews and tests. */
@Composable
fun TransfersScreen(
    uiState: TransfersUiState,
    onNewTransfer: () -> Unit,
    onTransferClick: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize().testTag(TransfersTestTags.ROOT)) {
        when (uiState) {
            TransfersUiState.Loading -> LoadingState(
                message = stringResource(R.string.transfers_loading),
                modifier = Modifier.align(Alignment.Center),
            )
            TransfersUiState.Error -> ErrorState(
                title = stringResource(R.string.transfers_error_title),
                message = stringResource(R.string.transfers_error_message),
                retryText = stringResource(R.string.transfers_retry),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            is TransfersUiState.Success -> {
                if (uiState.transfers.isEmpty()) {
                    val canTransfer = uiState.canTransfer
                    EmptyState(
                        title = stringResource(if (canTransfer) R.string.transfers_empty_title else R.string.transfers_need_accounts_title),
                        message = stringResource(if (canTransfer) R.string.transfers_empty_message else R.string.transfers_need_accounts_message),
                        icon = Icons.Outlined.SwapHoriz,
                        actionText = if (canTransfer) stringResource(R.string.transfers_new) else null,
                        onAction = if (canTransfer) onNewTransfer else null,
                        modifier = Modifier.align(Alignment.Center).testTag(TransfersTestTags.EMPTY),
                    )
                } else {
                    TransferList(uiState.transfers, uiState.today, onTransferClick)
                    if (uiState.canTransfer) {
                        ExtendedFloatingActionButton(
                            onClick = onNewTransfer,
                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.transfers_new)) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(FinanceTheme.spacing.lg)
                                .testTag(TransfersTestTags.NEW_BUTTON),
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp),
        )
    }
}

@Composable
private fun TransferList(transfers: List<TransferDetails>, today: LocalDate, onClick: (Long) -> Unit) {
    val spacing = FinanceTheme.spacing
    val byDay = transfers.groupBy { it.transfer.date }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(TransfersTestTags.LIST),
        contentPadding = PaddingValues(start = spacing.screenHorizontal, end = spacing.screenHorizontal, top = spacing.sm, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        byDay.forEach { (day, items) ->
            item(key = "day_$day") {
                Text(
                    when (day) {
                        today -> stringResource(R.string.transfers_today)
                        today.minusDays(1) -> stringResource(R.string.transfers_yesterday)
                        else -> day.formatFull()
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = spacing.sm).semantics { heading() },
                )
            }
            items(items, key = { it.transfer.id }) { details ->
                TransferRow(details, onClick = { onClick(details.transfer.id) })
            }
        }
    }
}

@Composable
private fun TransferRow(details: TransferDetails, onClick: () -> Unit) {
    val transfer = details.transfer
    val spacing = FinanceTheme.spacing
    FinanceCard(
        style = FinanceCardStyle.Filled,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        modifier = Modifier.fillMaxWidth().testTag(TransfersTestTags.item(transfer.id)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TransferAvatar(transfer.purpose)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.transfers_route, details.fromName(), details.toName()),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = purposeLabel(transfer.purpose) ?: transfer.notes.takeIf { it.isNotBlank() }
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(spacing.sm))
            // Neutral color and no sign: a transfer is neither money in nor money out.
            Text(
                formatMoney(transfer.amount, transfer.currencyCode),
                style = FinanceTheme.textStyles.amountSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TransferDetails.fromName() =
    if (fromAccountIsActive) fromAccountName else stringResource(R.string.transfers_archived_account, fromAccountName)

@Composable
private fun TransferDetails.toName() =
    if (toAccountIsActive) toAccountName else stringResource(R.string.transfers_archived_account, toAccountName)

@Composable
private fun purposeLabel(purpose: TransferPurpose): String? = when (purpose) {
    TransferPurpose.TRANSFER -> null
    TransferPurpose.SAVINGS_DEPOSIT -> stringResource(R.string.transfers_purpose_savings_deposit)
    TransferPurpose.SAVINGS_WITHDRAWAL -> stringResource(R.string.transfers_purpose_savings_withdrawal)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferDetailsSheet(
    details: TransferDetails,
    onDismissRequest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    FinanceModalBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.details_title),
        modifier = Modifier.testTag(TransfersTestTags.DETAILS),
    ) {
        TransferDetailsBody(details, onEdit, onDelete)
    }
}

@Composable
internal fun TransferDetailsBody(details: TransferDetails, onEdit: () -> Unit, onDelete: () -> Unit) {
    val transfer = details.transfer
    val spacing = FinanceTheme.spacing
    // Scrolls so Edit and Delete stay reachable on small screens and large font sizes.
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(
            formatMoney(transfer.amount, transfer.currencyCode),
            style = FinanceTheme.textStyles.amountLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        purposeLabel(transfer.purpose)?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        DetailLine(stringResource(R.string.details_from), details.fromName())
        DetailLine(stringResource(R.string.details_to), details.toName())
        DetailLine(stringResource(R.string.details_date), transfer.date.formatFull())
        DetailLine(stringResource(R.string.details_notes), transfer.notes.ifBlank { stringResource(R.string.details_no_notes) })
        FinancePrimaryButton(
            text = stringResource(R.string.details_edit),
            onClick = onEdit,
            leadingIcon = Icons.Outlined.Edit,
            modifier = Modifier.fillMaxWidth().testTag(TransfersTestTags.DETAILS_EDIT),
        )
        FinanceSecondaryButton(
            text = stringResource(R.string.details_delete),
            onClick = onDelete,
            leadingIcon = Icons.Outlined.Delete,
            modifier = Modifier.fillMaxWidth().testTag(TransfersTestTags.DETAILS_DELETE),
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@ThemePreviews
@Composable
private fun TransfersScreenPreview() {
    FinancePreviewSurface {
        TransfersScreen(
            uiState = TransfersUiState.Success(previewTransfers(), previewAccounts(), LocalDate.of(2026, 12, 10)),
            onNewTransfer = {},
            onTransferClick = {},
            onRetry = {},
        )
    }
}

@ThemePreviews
@Composable
private fun TransfersEmptyPreview() {
    FinancePreviewSurface {
        TransfersScreen(
            uiState = TransfersUiState.Success(emptyList(), previewAccounts(), LocalDate.of(2026, 12, 10)),
            onNewTransfer = {},
            onTransferClick = {},
            onRetry = {},
        )
    }
}
