package com.esmohamed609.personalfinance.feature.wallets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.Account
import com.esmohamed609.personalfinance.core.model.account.AccountType
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.account.AccountsOverview
import com.esmohamed609.personalfinance.core.model.account.CurrencyTotal
import java.time.Instant

/** Test tags for the Wallets screen. */
object WalletsTestTags {
    const val LIST = "wallets_list"
    const val TOTAL = "wallets_total"
    const val ADD_BUTTON = "wallets_add"
    const val ARCHIVED_TOGGLE = "wallets_archived_toggle"
    const val TRANSFER_BUTTON = "wallets_transfer"
    fun account(id: Long) = "wallets_account_$id"
}

/**
 * The Wallets tab: account list with balances, total balance, and the sheets to view, create,
 * edit, archive and delete accounts. Fits inside a parent Scaffold that supplies the top bar.
 */
@Composable
fun WalletsRoute(
    viewModel: WalletsViewModel,
    modifier: Modifier = Modifier,
    onOpenTransfers: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val text = context.getString(message.kind.textRes, message.accountName)
        val result = snackbarHostState.showSnackbar(
            message = text,
            actionLabel = if (message.accountId != null) context.getString(R.string.message_undo) else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && message.accountId != null) {
            viewModel.undoArchive(message.accountId)
        }
    }

    WalletsScreen(
        uiState = uiState,
        showArchived = overlay.showArchived,
        snackbarHostState = snackbarHostState,
        onAddAccount = viewModel::startCreate,
        onAccountClick = viewModel::openDetails,
        onToggleArchived = viewModel::toggleArchived,
        onRetry = viewModel::retry,
        onTransfer = onOpenTransfers,
        modifier = modifier,
    )

    val overview = (uiState as? WalletsUiState.Success)?.overview
    val selected = overlay.selectedAccountId?.let { id ->
        overview?.let { (it.activeAccounts + it.archivedAccounts).firstOrNull { item -> item.account.id == id } }
    }
    if (selected != null) {
        AccountDetailsSheet(
            item = selected,
            onDismissRequest = viewModel::closeDetails,
            onEdit = { viewModel.startEdit(selected.account) },
            onArchive = { viewModel.archive(selected.account) },
            onRestore = { viewModel.restore(selected.account) },
            onDelete = { viewModel.requestDelete(selected.account) },
        )
    }

    overlay.editor?.let { editor ->
        AccountEditorSheet(
            state = editor,
            onDismissRequest = viewModel::closeEditor,
            onNameChange = viewModel::onNameChange,
            onTypeChange = viewModel::onTypeChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onOpeningBalanceChange = viewModel::onOpeningBalanceChange,
            onIconChange = viewModel::onIconChange,
            onColorChange = viewModel::onColorChange,
            onSave = viewModel::save,
        )
    }

    overlay.pendingDelete?.let { account ->
        FinanceAlertDialog(
            title = stringResource(R.string.delete_confirm_title, account.name),
            message = stringResource(R.string.delete_confirm_message),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDeleteDialogs,
        )
    }

    overlay.deleteBlocked?.let { account ->
        FinanceAlertDialog(
            title = stringResource(R.string.delete_blocked_title),
            message = stringResource(R.string.delete_blocked_message, account.name),
            confirmText = stringResource(R.string.delete_blocked_archive),
            dismissText = stringResource(R.string.editor_cancel),
            onConfirm = { viewModel.archive(account) },
            onDismissRequest = viewModel::dismissDeleteDialogs,
        )
    }
}

private val WalletsMessage.Kind.textRes: Int
    get() = when (this) {
        WalletsMessage.Kind.CREATED -> R.string.message_created
        WalletsMessage.Kind.UPDATED -> R.string.message_updated
        WalletsMessage.Kind.ARCHIVED -> R.string.message_archived
        WalletsMessage.Kind.RESTORED -> R.string.message_restored
        WalletsMessage.Kind.DELETED -> R.string.message_deleted
        WalletsMessage.Kind.FAILED -> R.string.message_failed
    }

/** Stateless Wallets list, for previews and tests. */
@Composable
fun WalletsScreen(
    uiState: WalletsUiState,
    showArchived: Boolean,
    onAddAccount: () -> Unit,
    onAccountClick: (Long) -> Unit,
    onToggleArchived: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onTransfer: (() -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            WalletsUiState.Loading -> LoadingState(
                message = stringResource(R.string.wallets_loading),
                modifier = Modifier.align(Alignment.Center),
            )
            WalletsUiState.Error -> ErrorState(
                title = stringResource(R.string.wallets_error_title),
                message = stringResource(R.string.wallets_error_message),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            is WalletsUiState.Success -> if (uiState.overview.isEmpty) {
                EmptyState(
                    title = stringResource(R.string.wallets_empty_title),
                    message = stringResource(R.string.wallets_empty_message),
                    icon = Icons.Outlined.AccountBalanceWallet,
                    actionText = stringResource(R.string.wallets_add_account),
                    onAction = onAddAccount,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                AccountList(
                    overview = uiState.overview,
                    showArchived = showArchived,
                    onAccountClick = onAccountClick,
                    onToggleArchived = onToggleArchived,
                    onTransfer = onTransfer,
                )
                ExtendedFloatingActionButton(
                    onClick = onAddAccount,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.wallets_add_account)) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(FinanceTheme.spacing.lg)
                        .testTag(WalletsTestTags.ADD_BUTTON),
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        )
    }
}

@Composable
private fun AccountList(
    overview: AccountsOverview,
    showArchived: Boolean,
    onAccountClick: (Long) -> Unit,
    onToggleArchived: () -> Unit,
    onTransfer: (() -> Unit)?,
) {
    val spacing = FinanceTheme.spacing
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(WalletsTestTags.LIST),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.sm,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(key = "total") {
            TotalBalanceCard(totals = overview.totals)
        }
        // Moving money needs two accounts; the transfers screen explains that when there's one.
        if (onTransfer != null && overview.activeAccounts.isNotEmpty()) {
            item(key = "transfer") {
                FinanceSecondaryButton(
                    text = stringResource(R.string.wallets_transfer),
                    onClick = onTransfer,
                    leadingIcon = Icons.Outlined.SwapHoriz,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(WalletsTestTags.TRANSFER_BUTTON),
                )
            }
        }
        item(key = "accounts_header") {
            SectionHeader(stringResource(R.string.wallets_section_accounts))
        }
        if (overview.activeAccounts.isEmpty()) {
            item(key = "all_archived") {
                Text(
                    stringResource(R.string.wallets_all_archived),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(overview.activeAccounts, key = { it.account.id }) { item ->
            AccountCard(item = item, onClick = { onAccountClick(item.account.id) })
        }
        if (overview.archivedAccounts.isNotEmpty()) {
            item(key = "archived_header") {
                ArchivedHeader(
                    count = overview.archivedAccounts.size,
                    expanded = showArchived,
                    onToggle = onToggleArchived,
                )
            }
            if (showArchived) {
                items(overview.archivedAccounts, key = { it.account.id }) { item ->
                    AccountCard(item = item, onClick = { onAccountClick(item.account.id) })
                }
            }
        }
    }
}

@Composable
private fun TotalBalanceCard(totals: List<CurrencyTotal>) {
    val spacing = FinanceTheme.spacing
    FinanceCard(
        style = FinanceCardStyle.Highlighted,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WalletsTestTags.TOTAL),
    ) {
        Text(
            stringResource(R.string.wallets_total_balance),
            style = MaterialTheme.typography.titleSmall,
        )
        val primary = totals.firstOrNull()
        if (primary == null) {
            Text(stringResource(R.string.wallets_no_active_total), style = MaterialTheme.typography.titleLarge)
        } else {
            Text(
                formatMoney(primary.amount, primary.currencyCode),
                style = FinanceTheme.textStyles.amountLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(R.plurals.wallets_active_accounts, primary.accountCount, primary.accountCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val others = totals.drop(1)
        if (others.isNotEmpty()) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = spacing.xs),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
            )
            Text(stringResource(R.string.wallets_other_currencies), style = MaterialTheme.typography.labelLarge)
            others.forEach { total ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(total.currencyCode, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(formatMoney(total.amount, total.currencyCode), style = FinanceTheme.textStyles.amountSmall)
                }
            }
            Text(
                stringResource(R.string.wallets_totals_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .padding(top = FinanceTheme.spacing.sm)
            .semantics { heading() },
    )
}

@Composable
private fun ArchivedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val stateText = stringResource(if (expanded) R.string.wallets_hide_archived else R.string.wallets_show_archived)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = FinanceTheme.spacing.sm)
            .semantics { stateDescription = stateText }
            .testTag(WalletsTestTags.ARCHIVED_TOGGLE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.wallets_section_archived, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
        )
    }
}

@Composable
private fun AccountCard(item: AccountWithBalance, onClick: () -> Unit) {
    val account = item.account
    val archived = !account.isActive
    val spacing = FinanceTheme.spacing
    FinanceCard(
        style = if (archived) FinanceCardStyle.Outlined else FinanceCardStyle.Filled,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(WalletsTestTags.account(account.id)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(icon = account.icon, color = account.color, dimmed = archived)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    account.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(account.type.labelRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (archived) {
                        Spacer(Modifier.width(spacing.sm))
                        ArchivedBadge()
                    }
                }
            }
            Spacer(Modifier.width(spacing.sm))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatMoney(item.currentBalance, account.currencyCode),
                    style = FinanceTheme.textStyles.amountMedium,
                    color = if (archived) MaterialTheme.colorScheme.onSurfaceVariant else amountColor(item.currentBalance),
                    maxLines = 1,
                )
                Text(
                    account.currencyCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ArchivedBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            stringResource(R.string.wallets_archived_badge),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = FinanceTheme.spacing.sm, vertical = FinanceTheme.spacing.xxs),
        )
    }
}

internal fun previewOverview(): AccountsOverview {
    fun item(id: Long, name: String, type: AccountType, currency: String, balance: Long, active: Boolean = true) =
        AccountWithBalance(
            account = Account(
                id = id,
                name = name,
                type = type,
                currencyCode = currency,
                openingBalance = balance,
                createdAt = Instant.parse("2026-12-01T09:00:00Z"),
                icon = type.defaultIcon,
                color = type.defaultColor,
                isActive = active,
                archivedAt = if (active) null else Instant.parse("2026-12-05T09:00:00Z"),
            ),
            currentBalance = balance,
        )
    return AccountsOverview(
        activeAccounts = listOf(
            item(1, "Wallet", AccountType.CASH, "EGP", 1_250_00),
            item(2, "CIB Payroll", AccountType.BANK_ACCOUNT, "EGP", 48_300_50),
            item(3, "Vodafone Cash", AccountType.VODAFONE_CASH, "EGP", -150_00),
            item(4, "Dollar savings", AccountType.SAVINGS_ACCOUNT, "USD", 2_000_00),
        ),
        archivedAccounts = listOf(item(5, "Old card", AccountType.CUSTOM, "EGP", 0, active = false)),
        totals = listOf(CurrencyTotal("EGP", 49_400_50, 3), CurrencyTotal("USD", 2_000_00, 1)),
    )
}

@ThemePreviews
@Composable
private fun WalletsScreenPreview() {
    FinancePreviewSurface {
        WalletsScreen(
            uiState = WalletsUiState.Success(previewOverview()),
            showArchived = true,
            onAddAccount = {},
            onAccountClick = {},
            onToggleArchived = {},
            onRetry = {},
            modifier = Modifier.height(900.dp),
        )
    }
}

@ThemePreviews
@Composable
private fun WalletsEmptyPreview() {
    FinancePreviewSurface {
        WalletsScreen(
            uiState = WalletsUiState.Success(AccountsOverview(emptyList(), emptyList(), emptyList())),
            showArchived = false,
            onAddAccount = {},
            onAccountClick = {},
            onToggleArchived = {},
            onRetry = {},
        )
    }
}
