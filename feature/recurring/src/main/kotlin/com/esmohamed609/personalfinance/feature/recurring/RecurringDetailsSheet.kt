package com.esmohamed609.personalfinance.feature.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.recurring.OccurrenceStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringOccurrence
import com.esmohamed609.personalfinance.core.model.recurring.RecurringRuleDetails
import com.esmohamed609.personalfinance.core.model.recurring.RecurringStatus
import com.esmohamed609.personalfinance.core.model.recurring.RecurringType

/** A rule's details, its actions and the history of every date it handled. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringDetailsSheet(
    details: RecurringRuleDetails,
    occurrences: List<RecurringOccurrence>,
    onDismissRequest: () -> Unit,
    onEdit: () -> Unit,
    onPauseToggle: () -> Unit,
    onEnd: () -> Unit,
    onDelete: () -> Unit,
    onRetryOccurrence: (Long) -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest) {
        RecurringDetailsContent(details, occurrences, onEdit, onPauseToggle, onEnd, onDelete, onRetryOccurrence)
    }
}

/** Body of [RecurringDetailsSheet]; also used by previews and screenshots. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringDetailsContent(
    details: RecurringRuleDetails,
    occurrences: List<RecurringOccurrence>,
    onEdit: () -> Unit,
    onPauseToggle: () -> Unit,
    onEnd: () -> Unit,
    onDelete: () -> Unit,
    onRetryOccurrence: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rule = details.rule
    val spacing = FinanceTheme.spacing
    val none = stringResource(R.string.details_none)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag(RecurringTestTags.DETAILS),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KindBadge(details, size = 52.dp)
            Spacer(Modifier.width(spacing.md))
            Column(Modifier.weight(1f)) {
                Text(rule.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(rule.kind.labelRes) + " · " + when (rule.status) {
                        RecurringStatus.ACTIVE -> rule.schedule.label()
                        RecurringStatus.PAUSED -> stringResource(R.string.recurring_status_paused)
                        RecurringStatus.ENDED -> stringResource(R.string.recurring_status_ended)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            formatSigned(rule.amount, rule.currencyCode, rule.type),
            style = MaterialTheme.typography.headlineMedium,
            color = if (rule.type == RecurringType.INCOME) FinanceTheme.colors.income else FinanceTheme.colors.expense,
        )

        DetailRow(stringResource(R.string.details_account), details.accountName)
        DetailRow(stringResource(R.string.details_category), details.categoryName ?: none)
        DetailRow(stringResource(R.string.details_schedule), rule.schedule.label())
        DetailRow(stringResource(R.string.details_starts), rule.startDate.formatMedium())
        DetailRow(stringResource(R.string.details_ends), rule.endDate?.formatMedium() ?: stringResource(R.string.editor_end_never))
        DetailRow(stringResource(R.string.details_next), rule.nextExecutionDate?.formatMedium() ?: none)
        if (rule.status == RecurringStatus.PAUSED) {
            Text(
                stringResource(R.string.details_paused_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            FinanceSecondaryButton(text = stringResource(R.string.details_edit), onClick = onEdit, leadingIcon = Icons.Outlined.Edit)
            if (rule.status != RecurringStatus.ENDED) {
                val active = rule.status == RecurringStatus.ACTIVE
                FinanceSecondaryButton(
                    text = stringResource(if (active) R.string.details_pause else R.string.details_resume),
                    onClick = onPauseToggle,
                    leadingIcon = if (active) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                )
                FinanceSecondaryButton(text = stringResource(R.string.details_end), onClick = onEnd, leadingIcon = Icons.Outlined.StopCircle)
            }
            if (occurrences.isEmpty()) {
                FinanceSecondaryButton(text = stringResource(R.string.details_delete), onClick = onDelete, leadingIcon = Icons.Outlined.Delete)
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.details_history), style = MaterialTheme.typography.titleMedium)
        if (occurrences.isEmpty()) {
            Text(
                stringResource(R.string.details_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        occurrences.forEach { occurrence ->
            OccurrenceRow(occurrence, onRetry = { onRetryOccurrence(occurrence.id) })
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun OccurrenceRow(occurrence: RecurringOccurrence, onRetry: () -> Unit) {
    val colors = FinanceTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).testTag("recurring_occurrence_${occurrence.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(occurrence.date.formatMedium(), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(
                    when (occurrence.status) {
                        OccurrenceStatus.POSTED -> R.string.occurrence_posted
                        OccurrenceStatus.INSUFFICIENT_BALANCE -> R.string.occurrence_insufficient
                        OccurrenceStatus.FAILED -> R.string.occurrence_failed
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = when (occurrence.status) {
                    OccurrenceStatus.POSTED -> MaterialTheme.colorScheme.onSurfaceVariant
                    OccurrenceStatus.INSUFFICIENT_BALANCE -> colors.warning
                    OccurrenceStatus.FAILED -> MaterialTheme.colorScheme.error
                },
            )
        }
        Text(
            formatSigned(occurrence.amount, occurrence.currencyCode, occurrence.type),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (occurrence.status == OccurrenceStatus.INSUFFICIENT_BALANCE) {
            FinanceTextButton(text = stringResource(R.string.details_retry), onClick = onRetry)
        }
    }
}

