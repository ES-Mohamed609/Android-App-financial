package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.AnimatedProgressRing
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceBottomSheetContent
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.savings.SavingsGoalDetails
import com.esmohamed609.personalfinance.core.model.savings.CompletionEstimate
import com.esmohamed609.personalfinance.core.model.savings.GoalStatus
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovement
import com.esmohamed609.personalfinance.core.model.savings.SavingsMovementType

/** One goal's progress, schedule, actions and full deposit and withdrawal history. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDetailsSheet(
    details: SavingsGoalDetails,
    onDismissRequest: () -> Unit,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest) {
        GoalDetailsContent(details, onDeposit, onWithdraw, onEdit, onArchive, onRestore, onDelete)
    }
}

@Composable
internal fun GoalDetailsContent(
    details: SavingsGoalDetails,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val progress = details.progress
    val goal = progress.goal
    val currency = goal.currencyCode
    val archived = goal.status == GoalStatus.ARCHIVED
    val spacing = FinanceTheme.spacing

    FinanceBottomSheetContent(
        title = null,
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .testTag(GoalsTestTags.DETAILS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            GoalBadge(goal.icon, goal.color)
            Column(modifier = Modifier.weight(1f)) {
                Text(goal.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val status = when (goal.status) {
                    GoalStatus.COMPLETED -> stringResource(R.string.goals_status_completed)
                    GoalStatus.ARCHIVED -> stringResource(R.string.goals_status_archived)
                    GoalStatus.ACTIVE -> null
                }
                if (status != null) {
                    Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            AnimatedProgressRing(
                progress = progress.progressFraction,
                size = 148.dp,
                strokeWidth = 14.dp,
                color = if (progress.isReached) FinanceTheme.colors.income else goal.color.color,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.goals_percent, progress.percent), style = MaterialTheme.typography.headlineMedium)
                    Text(money(progress.currentAmount, currency), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (archived) {
            Text(stringResource(R.string.details_archived_note), style = MaterialTheme.typography.bodyMedium)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            FinancePrimaryButton(
                text = stringResource(R.string.details_deposit),
                onClick = onDeposit,
                leadingIcon = Icons.Filled.Add,
                enabled = !archived,
                modifier = Modifier
                    .weight(1f)
                    .testTag(GoalsTestTags.DEPOSIT),
            )
            FinanceSecondaryButton(
                text = stringResource(R.string.details_withdraw),
                onClick = onWithdraw,
                leadingIcon = Icons.Filled.Remove,
                enabled = progress.currentAmount > 0,
                modifier = Modifier
                    .weight(1f)
                    .testTag(GoalsTestTags.WITHDRAW),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Stat(stringResource(R.string.details_saved), money(progress.currentAmount, currency))
            Stat(stringResource(R.string.details_target), money(goal.targetAmount, currency))
            Stat(stringResource(R.string.details_remaining), money(progress.remainingAmount, currency))
            Stat(stringResource(R.string.details_start_date), goal.startDate.display())
            Stat(
                stringResource(R.string.details_target_date),
                goal.targetDate?.display() ?: stringResource(R.string.details_no_target_date),
            )
            Stat(
                stringResource(R.string.details_estimate),
                when (val estimate = progress.estimate) {
                    CompletionEstimate.Reached -> stringResource(R.string.details_estimate_reached)
                    CompletionEstimate.NotEnoughData -> stringResource(R.string.details_estimate_none)
                    is CompletionEstimate.OnDate -> estimate.date.display()
                },
                warning = progress.isBehindSchedule,
            )
            progress.requiredPerMonth?.takeIf { it > 0 }?.let {
                Stat(stringResource(R.string.details_per_month), money(it, currency))
            }
        }

        HorizontalDivider()
        Text(
            stringResource(R.string.details_history),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        if (details.movements.isEmpty()) {
            Text(
                stringResource(R.string.details_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(
                    R.string.details_totals,
                    money(details.totalDeposited, currency),
                    money(details.totalWithdrawn, currency),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            details.movements.forEach { MovementRow(it) }
        }

        HorizontalDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            TextButton(onClick = onEdit) { Text(stringResource(R.string.details_edit)) }
            if (archived) {
                TextButton(onClick = onRestore) { Text(stringResource(R.string.details_restore)) }
            } else {
                TextButton(onClick = onArchive) { Text(stringResource(R.string.details_archive)) }
            }
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.details_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, warning: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (warning) FinanceTheme.colors.warningContent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MovementRow(movement: SavingsMovement) {
    val deposit = movement.type == SavingsMovementType.DEPOSIT
    val tint = if (deposit) FinanceTheme.colors.incomeContent else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = FinanceTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
    ) {
        Icon(
            if (deposit) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(if (deposit) R.string.details_deposit else R.string.details_withdraw),
            tint = tint,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(
                    if (deposit) R.string.details_history_deposit else R.string.details_history_withdrawal,
                    movement.accountName,
                ),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOf(movement.date.display(), movement.note).filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            (if (deposit) "+" else "−") + money(movement.amount, movement.currencyCode),
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
        )
    }
}

@ThemePreviews
@Composable
private fun GoalDetailsPreview() {
    FinancePreviewSurface {
        GoalDetailsContent(previewDetails(), {}, {}, {}, {}, {}, {})
    }
}
