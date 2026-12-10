package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType

object RecurringTestTags {
    const val LIST = "recurring_list"
    const val ADD = "recurring_add"
    const val EMPTY = "recurring_empty"
    const val DETAILS = "recurring_details"
    fun rule(id: Long) = "recurring_rule_$id"
}

/** The recurring rules screen, wired to [viewModel]. */
@Composable
fun RecurringRoute(
    viewModel: RecurringViewModel,
    onOpenWallets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val accounts by viewModel.accountList.collectAsStateWithLifecycle()
    val incomeCategories by viewModel.incomeCategories.collectAsStateWithLifecycle()
    val expenseCategories by viewModel.expenseCategories.collectAsStateWithLifecycle()
    val occurrences by viewModel.detailsOccurrences.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val message = overlay.message
    val messageText = message?.let { stringResource(it.textRes) }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.messageShown()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        RecurringScreen(
            state = state,
            onAdd = viewModel::startNew,
            onOpenRule = viewModel::openDetails,
            onOpenWallets = onOpenWallets,
            onRetry = viewModel::retry,
        )
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }

    val success = state as? RecurringUiState.Success
    val details = success?.rules?.firstOrNull { it.rule.id == overlay.detailsRuleId }
    if (details != null) {
        RecurringDetailsSheet(
            details = details,
            occurrences = occurrences,
            onDismissRequest = viewModel::closeDetails,
            onEdit = { viewModel.startEdit(details.rule) },
            onPauseToggle = { viewModel.setPaused(details.rule.id, paused = details.rule.status == RecurringStatus.ACTIVE) },
            onEnd = { viewModel.requestEnd(details.rule.id) },
            onDelete = { viewModel.requestDelete(details.rule.id) },
            onRetryOccurrence = viewModel::retryOccurrence,
        )
    }

    overlay.editor?.let { editor ->
        RecurringEditorDialog(
            state = editor,
            accounts = accounts,
            categories = if (editor.type == RecurringType.INCOME) incomeCategories else expenseCategories,
            today = viewModel.today,
            actions = RecurringEditorActions(
                onDismissRequest = viewModel::closeEditor,
                onKindChange = viewModel::onKindChange,
                onNameChange = viewModel::onNameChange,
                onAmountChange = viewModel::onAmountChange,
                onAccountChange = viewModel::onAccountChange,
                onCategoryChange = viewModel::onCategoryChange,
                onFrequencyChange = viewModel::onFrequencyChange,
                onCustomUnitChange = viewModel::onCustomUnitChange,
                onIntervalChange = viewModel::onIntervalChange,
                onShowDatePicker = viewModel::onShowDatePicker,
                onStartDateChange = viewModel::onStartDateChange,
                onEndDateChange = viewModel::onEndDateChange,
                onNotesChange = viewModel::onNotesChange,
                onSave = viewModel::save,
            ),
        )
    }

    if (overlay.confirmDeleteId != null) {
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title),
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.delete_confirm),
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
        )
    }
    if (overlay.confirmEndId != null) {
        FinanceAlertDialog(
            title = stringResource(R.string.end_title),
            message = stringResource(R.string.end_message),
            confirmText = stringResource(R.string.end_confirm),
            onConfirm = viewModel::confirmEnd,
            onDismissRequest = viewModel::dismissEnd,
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
        )
    }
}

private val RecurringMessage.textRes: Int
    get() = when (this) {
        RecurringMessage.SAVED -> R.string.message_saved
        RecurringMessage.PAUSED -> R.string.message_paused
        RecurringMessage.RESUMED -> R.string.message_resumed
        RecurringMessage.ENDED -> R.string.message_ended
        RecurringMessage.DELETED -> R.string.message_deleted
        RecurringMessage.HAS_HISTORY -> R.string.message_has_history
        RecurringMessage.RETRY_POSTED -> R.string.message_retry_posted
        RecurringMessage.RETRY_INSUFFICIENT -> R.string.message_retry_insufficient
        RecurringMessage.RETRY_UNAVAILABLE -> R.string.message_retry_unavailable
        RecurringMessage.ERROR -> R.string.message_error
    }

/** Stateless list of rules; public for previews and screenshots. */
@Composable
fun RecurringScreen(
    state: RecurringUiState,
    onAdd: () -> Unit,
    onOpenRule: (Long) -> Unit,
    onOpenWallets: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    when (state) {
        RecurringUiState.Loading -> LoadingState(modifier = modifier.fillMaxSize(), message = stringResource(R.string.recurring_loading))
        RecurringUiState.Error -> ErrorState(
            title = stringResource(R.string.recurring_error_title),
            message = stringResource(R.string.recurring_error_message),
            modifier = modifier.fillMaxSize(),
            retryText = stringResource(R.string.recurring_retry),
            onRetry = onRetry,
        )
        is RecurringUiState.Success -> when {
            state.rules.isEmpty() && !state.hasActiveAccounts -> EmptyState(
                title = stringResource(R.string.recurring_no_accounts_title),
                message = stringResource(R.string.recurring_no_accounts_message),
                icon = Icons.Outlined.AccountBalanceWallet,
                actionText = stringResource(R.string.recurring_no_accounts_action),
                onAction = onOpenWallets,
                modifier = modifier.fillMaxSize().testTag(RecurringTestTags.EMPTY),
            )
            state.rules.isEmpty() -> EmptyState(
                title = stringResource(R.string.recurring_empty_title),
                message = stringResource(R.string.recurring_empty_message),
                icon = Icons.Outlined.EventRepeat,
                actionText = stringResource(R.string.recurring_empty_action),
                onAction = onAdd,
                modifier = modifier.fillMaxSize().testTag(RecurringTestTags.EMPTY),
            )
            else -> Box(modifier = modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag(RecurringTestTags.LIST),
                    contentPadding = PaddingValues(
                        start = spacing.screenHorizontal,
                        end = spacing.screenHorizontal,
                        top = spacing.sm,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    item(key = "summary") { SummaryCard(state) }
                    if (state.pendingRetries > 0) {
                        item(key = "attention") { AttentionBanner(state.pendingRetries) }
                    }
                    section(R.string.recurring_section_active, state.active, onOpenRule)
                    section(R.string.recurring_section_paused, state.paused, onOpenRule)
                    section(R.string.recurring_section_ended, state.ended, onOpenRule)
                }
                if (state.hasActiveAccounts) {
                    ExtendedFloatingActionButton(
                        onClick = onAdd,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.recurring_new)) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(spacing.lg)
                            .testTag(RecurringTestTags.ADD),
                    )
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    titleRes: Int,
    rules: List<RecurringRuleDetails>,
    onOpenRule: (Long) -> Unit,
) {
    if (rules.isEmpty()) return
    item(key = "header_$titleRes") {
        Text(
            stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = FinanceTheme.spacing.sm),
        )
    }
    items(rules, key = { it.rule.id }) { details ->
        RuleCard(details = details, onClick = { onOpenRule(details.rule.id) })
    }
}

@Composable
private fun SummaryCard(state: RecurringUiState.Success) {
    FinanceCard(style = FinanceCardStyle.Highlighted, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SummaryValue(stringResource(R.string.recurring_summary_active), state.active.size)
            SummaryValue(stringResource(R.string.recurring_summary_paused), state.paused.size)
            SummaryValue(stringResource(R.string.recurring_summary_attention), state.pendingRetries)
        }
    }
}

@Composable
private fun SummaryValue(label: String, value: Int) {
    Column {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AttentionBanner(count: Int) {
    val colors = FinanceTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.warningContainer)
            .padding(FinanceTheme.spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.onWarningContainer)
        Spacer(Modifier.width(FinanceTheme.spacing.md))
        Text(
            stringResource(R.string.recurring_attention_banner, count),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onWarningContainer,
        )
    }
}

@Composable
internal fun KindBadge(details: RecurringRuleDetails, size: androidx.compose.ui.unit.Dp = 44.dp) {
    val colors = FinanceTheme.colors
    val income = details.rule.type == RecurringType.INCOME
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (income) colors.incomeContainer else colors.expenseContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            details.rule.kind.icon,
            contentDescription = null,
            tint = if (income) colors.onIncomeContainer else colors.onExpenseContainer,
        )
    }
}

@Composable
private fun RuleCard(details: RecurringRuleDetails, onClick: () -> Unit) {
    val rule = details.rule
    val spacing = FinanceTheme.spacing
    val muted = rule.status != RecurringStatus.ACTIVE
    FinanceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(RecurringTestTags.rule(rule.id)),
        contentPadding = PaddingValues(spacing.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KindBadge(details)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(rule.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val account = if (details.accountIsActive) {
                    details.accountName
                } else {
                    stringResource(R.string.recurring_archived_account, details.accountName)
                }
                Text(
                    "${rule.schedule.label()} · $account",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when (rule.status) {
                        RecurringStatus.ACTIVE -> stringResource(R.string.recurring_next, rule.nextExecutionDate!!.formatMedium())
                        RecurringStatus.PAUSED -> stringResource(R.string.recurring_status_paused)
                        RecurringStatus.ENDED -> stringResource(R.string.recurring_status_ended)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(spacing.sm))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatSigned(rule.amount, rule.currencyCode, rule.type),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (rule.type == RecurringType.INCOME) FinanceTheme.colors.income else FinanceTheme.colors.expense,
                )
                if (details.pendingRetryCount > 0) {
                    Text(
                        stringResource(R.string.recurring_pending_badge, details.pendingRetryCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = FinanceTheme.colors.warning,
                    )
                }
            }
        }
    }
}
