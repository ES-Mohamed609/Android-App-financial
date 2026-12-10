package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.AnimatedProgressBar
import com.esmohamed609.personalfinance.core.designsystem.component.AnimatedProgressRing
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.savings.SavingsCalculator
import com.esmohamed609.personalfinance.core.model.savings.CompletionEstimate
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsGoalProgress
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType
import com.esmohamed609.personalfinance.core.model.savings.SavingsOverview
import com.esmohamed609.personalfinance.core.model.savings.SavingsTotal

/** Test tags for the Goals screen. */
object GoalsTestTags {
    const val LIST = "goals_list"
    const val SUMMARY = "goals_summary"
    const val ADD_BUTTON = "goals_add"
    const val ARCHIVED_TOGGLE = "goals_archived_toggle"
    const val CELEBRATION = "goals_celebration"
    const val DETAILS = "goal_details"
    const val DEPOSIT = "goal_deposit"
    const val WITHDRAW = "goal_withdraw"
    const val EDITOR_SAVE = "goal_editor_save"
    const val MOVEMENT_SUBMIT = "goal_movement_submit"
    const val MOVEMENT_AMOUNT = "goal_movement_amount"
    const val EDITOR_NAME = "goal_editor_name"
    const val EDITOR_TARGET = "goal_editor_target"
    fun goal(id: Long) = "goals_goal_$id"
    fun movementAccount(id: Long) = "goal_movement_account_$id"
}

/**
 * The Goals tab: savings goals with animated progress, the sheets to create, edit, deposit into,
 * withdraw from, archive and delete them, and the completion celebration. Fits inside a parent
 * Scaffold that supplies the top bar.
 */
@Composable
fun GoalsRoute(
    viewModel: GoalsViewModel,
    onOpenWallets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val text = context.getString(message.kind.textRes, message.goalName)
        val result = snackbarHostState.showSnackbar(
            message = text,
            actionLabel = if (message.goalId != null) context.getString(R.string.message_undo) else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && message.goalId != null) {
            viewModel.undoArchive(message.goalId)
        }
    }

    GoalsScreen(
        uiState = uiState,
        showArchived = overlay.showArchived,
        snackbarHostState = snackbarHostState,
        onAddGoal = viewModel::startCreate,
        onGoalClick = viewModel::openDetails,
        onToggleArchived = viewModel::toggleArchived,
        onRetry = viewModel::retry,
        modifier = modifier,
    )

    // One sheet at a time: the details sheet returns once a form on top of it closes.
    val openDetails = details
    if (openDetails != null && overlay.editor == null && overlay.movement == null) {
        val hasHistory = openDetails.movements.isNotEmpty()
        GoalDetailsSheet(
            details = openDetails,
            onDismissRequest = viewModel::closeDetails,
            onDeposit = {
                viewModel.startMovement(openDetails.progress.goal, openDetails.progress.currentAmount, SavingsMovementType.DEPOSIT)
            },
            onWithdraw = {
                viewModel.startMovement(openDetails.progress.goal, openDetails.progress.currentAmount, SavingsMovementType.WITHDRAWAL)
            },
            onEdit = { viewModel.startEdit(openDetails.progress.goal, hasHistory) },
            onArchive = { viewModel.archive(openDetails.progress.goal) },
            onRestore = { viewModel.restore(openDetails.progress.goal) },
            onDelete = { viewModel.requestDelete(openDetails.progress.goal, hasHistory) },
        )
    }

    overlay.editor?.let { editor ->
        GoalEditorSheet(
            state = editor,
            today = viewModel.today,
            onDismissRequest = viewModel::closeEditor,
            onNameChange = viewModel::onNameChange,
            onTargetChange = viewModel::onTargetChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onIconChange = viewModel::onIconChange,
            onColorChange = viewModel::onColorChange,
            onShowDatePicker = viewModel::showDatePicker,
            onStartDateChange = viewModel::onStartDateChange,
            onTargetDateChange = viewModel::onTargetDateChange,
            onSave = viewModel::saveGoal,
        )
    }

    overlay.movement?.let { form ->
        MovementSheet(
            state = form,
            accounts = accounts.eligibleFor(form.currencyCode),
            today = viewModel.today,
            onDismissRequest = viewModel::closeMovement,
            onAccountChange = viewModel::onMovementAccountChange,
            onAmountChange = viewModel::onMovementAmountChange,
            onNoteChange = viewModel::onMovementNoteChange,
            onShowDatePicker = viewModel::showMovementDatePicker,
            onDateChange = viewModel::onMovementDateChange,
            onWithdrawAll = viewModel::withdrawAll,
            onOpenWallets = {
                viewModel.closeMovement()
                viewModel.closeDetails()
                onOpenWallets()
            },
            onSubmit = viewModel::submitMovement,
        )
    }

    overlay.pendingDelete?.let { goal ->
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title, goal.name),
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.details_delete),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
        )
    }

    overlay.deleteBlocked?.let { goal ->
        FinanceAlertDialog(
            title = stringResource(R.string.delete_blocked_title, goal.name),
            message = stringResource(R.string.delete_blocked_message),
            confirmText = stringResource(R.string.details_archive),
            dismissText = stringResource(R.string.editor_cancel),
            onConfirm = { viewModel.archive(goal) },
            onDismissRequest = viewModel::dismissDelete,
        )
    }

    overlay.celebration?.let { name ->
        GoalCelebration(goalName = name, onDismiss = viewModel::celebrationShown)
    }
}

private val GoalsMessage.Kind.textRes: Int
    get() = when (this) {
        GoalsMessage.Kind.CREATED -> R.string.message_created
        GoalsMessage.Kind.UPDATED -> R.string.message_updated
        GoalsMessage.Kind.ARCHIVED -> R.string.message_archived
        GoalsMessage.Kind.RESTORED -> R.string.message_restored
        GoalsMessage.Kind.DELETED -> R.string.message_deleted
        GoalsMessage.Kind.DEPOSITED -> R.string.message_deposited
        GoalsMessage.Kind.WITHDRAWN -> R.string.message_withdrawn
        GoalsMessage.Kind.FAILED -> R.string.message_failed
    }

@Composable
fun GoalsScreen(
    uiState: GoalsUiState,
    showArchived: Boolean,
    snackbarHostState: SnackbarHostState,
    onAddGoal: () -> Unit,
    onGoalClick: (Long) -> Unit,
    onToggleArchived: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            GoalsUiState.Loading -> LoadingState(message = stringResource(R.string.goals_loading))
            GoalsUiState.Error -> ErrorState(
                title = stringResource(R.string.goals_error_title),
                message = stringResource(R.string.goals_error_message),
                onRetry = onRetry,
            )
            is GoalsUiState.Success -> if (uiState.overview.isEmpty) {
                EmptyState(
                    title = stringResource(R.string.goals_empty_title),
                    message = stringResource(R.string.goals_empty_message),
                    icon = Icons.Outlined.Savings,
                    actionText = stringResource(R.string.goals_empty_action),
                    onAction = onAddGoal,
                )
            } else {
                GoalsList(
                    overview = uiState.overview,
                    showArchived = showArchived,
                    onGoalClick = onGoalClick,
                    onToggleArchived = onToggleArchived,
                )
            }
        }

        if (uiState is GoalsUiState.Success && !uiState.overview.isEmpty) {
            ExtendedFloatingActionButton(
                onClick = onAddGoal,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.goals_add)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(FinanceTheme.spacing.lg)
                    .testTag(GoalsTestTags.ADD_BUTTON),
            )
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun GoalsList(
    overview: SavingsOverview,
    showArchived: Boolean,
    onGoalClick: (Long) -> Unit,
    onToggleArchived: () -> Unit,
) {
    val spacing = FinanceTheme.spacing
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(GoalsTestTags.LIST),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.sm,
            bottom = 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        if (overview.totals.isNotEmpty()) {
            item(key = "summary") { SummaryCard(overview.totals) }
        }
        if (overview.activeGoals.isNotEmpty()) {
            item(key = "active_header") { SectionHeader(stringResource(R.string.goals_section_active)) }
            items(overview.activeGoals, key = { it.goal.id }) { GoalCard(it, onClick = { onGoalClick(it.goal.id) }) }
        }
        if (overview.completedGoals.isNotEmpty()) {
            item(key = "completed_header") { SectionHeader(stringResource(R.string.goals_section_completed)) }
            items(overview.completedGoals, key = { it.goal.id }) { GoalCard(it, onClick = { onGoalClick(it.goal.id) }) }
        }
        if (overview.archivedGoals.isNotEmpty()) {
            item(key = "archived_toggle") {
                TextButton(onClick = onToggleArchived, modifier = Modifier.testTag(GoalsTestTags.ARCHIVED_TOGGLE)) {
                    Text(
                        if (showArchived) {
                            stringResource(R.string.goals_hide_archived)
                        } else {
                            stringResource(R.string.goals_show_archived, overview.archivedGoals.size)
                        },
                    )
                }
            }
            if (showArchived) {
                items(overview.archivedGoals, key = { it.goal.id }) { GoalCard(it, onClick = { onGoalClick(it.goal.id) }) }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = FinanceTheme.spacing.sm)
            .semantics { heading() },
    )
}

/** Total saved per currency with an overall progress ring. */
@Composable
private fun SummaryCard(totals: List<SavingsTotal>) {
    val main = totals.first()
    FinanceCard(
        style = FinanceCardStyle.Highlighted,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(GoalsTestTags.SUMMARY),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.lg),
        ) {
            val percent = SavingsCalculator.percent(main.saved, main.target.coerceAtLeast(1))
            AnimatedProgressRing(
                progress = SavingsCalculator.progressBasisPoints(main.saved, main.target.coerceAtLeast(1)) / 10_000f,
                size = 84.dp,
                strokeWidth = 9.dp,
            ) {
                Text(stringResource(R.string.goals_percent, percent), style = MaterialTheme.typography.titleMedium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xxs)) {
                Text(stringResource(R.string.goals_total_saved), style = MaterialTheme.typography.labelLarge)
                Text(
                    money(main.saved, main.currencyCode),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.goals_total_of_target, money(main.target, main.currencyCode)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    pluralStringResource(R.plurals.goals_total_count, main.goalCount, main.goalCount),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        totals.drop(1).forEach { other ->
            Text(
                stringResource(
                    R.string.goals_card_amounts,
                    money(other.saved, other.currencyCode),
                    money(other.target, other.currencyCode),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(stringResource(R.string.goals_totals_note), style = MaterialTheme.typography.bodySmall)
    }
}

/** One goal: badge, name, amounts, animated bar, percent and the schedule line. */
@Composable
internal fun GoalCard(item: SavingsGoalProgress, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val goal = item.goal
    val spacing = FinanceTheme.spacing
    val barColor = when {
        goal.status == GoalStatus.ARCHIVED -> MaterialTheme.colorScheme.outline
        item.isReached -> FinanceTheme.colors.income
        else -> goal.color.color
    }
    val percentText = stringResource(R.string.goals_percent_description, item.percent)
    FinanceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag(GoalsTestTags.goal(goal.id)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            GoalBadge(goal.icon, goal.color)
            Column(modifier = Modifier.weight(1f)) {
                Text(goal.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(
                        R.string.goals_card_amounts,
                        money(item.currentAmount, goal.currencyCode),
                        money(goal.targetAmount, goal.currencyCode),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (goal.status == GoalStatus.COMPLETED) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.goals_status_completed),
                    tint = FinanceTheme.colors.income,
                )
            } else {
                Text(
                    stringResource(R.string.goals_percent, item.percent),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { contentDescription = percentText },
                )
            }
        }
        AnimatedProgressBar(progress = item.progressFraction, color = barColor)
        ScheduleLine(item)
    }
}

@Composable
private fun ScheduleLine(item: SavingsGoalProgress) {
    val goal = item.goal
    val (text, warning) = when {
        goal.status == GoalStatus.ARCHIVED -> stringResource(R.string.goals_status_archived) to false
        goal.status == GoalStatus.COMPLETED || item.isReached -> stringResource(R.string.goals_status_completed) to false
        item.isBehindSchedule -> stringResource(R.string.goals_behind_schedule) to true
        else -> when (val estimate = item.estimate) {
            is CompletionEstimate.OnDate -> stringResource(R.string.goals_estimate_on, estimate.date.display()) to false
            CompletionEstimate.Reached -> stringResource(R.string.goals_status_completed) to false
            CompletionEstimate.NotEnoughData -> stringResource(R.string.goals_estimate_none) to false
        }
    }
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (warning) FinanceTheme.colors.warningContent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        goal.targetDate?.let {
            Text(
                stringResource(R.string.goals_due, it.display()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@ThemePreviews
@Composable
private fun GoalsScreenPreview() {
    FinancePreviewSurface {
        GoalsScreen(
            uiState = GoalsUiState.Success(previewOverview()),
            showArchived = false,
            snackbarHostState = remember { SnackbarHostState() },
            onAddGoal = {},
            onGoalClick = {},
            onToggleArchived = {},
            onRetry = {},
        )
    }
}

@ThemePreviews
@Composable
private fun GoalsEmptyPreview() {
    FinancePreviewSurface {
        GoalsScreen(
            uiState = GoalsUiState.Success(SavingsOverview(emptyList(), emptyList(), emptyList(), emptyList())),
            showArchived = false,
            snackbarHostState = remember { SnackbarHostState() },
            onAddGoal = {},
            onGoalClick = {},
            onToggleArchived = {},
            onRetry = {},
        )
    }
}
