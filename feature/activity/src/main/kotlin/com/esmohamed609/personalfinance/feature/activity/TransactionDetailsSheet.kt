package com.esmohamed609.personalfinance.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceDestructiveButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceLocalImage
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Test tags for the details sheet. */
object TransactionDetailsTestTags {
    const val ROOT = "transaction_details"
    const val AMOUNT = "transaction_details_amount"
    const val EDIT = "transaction_details_edit"
    const val DELETE = "transaction_details_delete"
    const val RECEIPT = "transaction_details_receipt"
}

private val DateTime: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

/** Everything recorded about one transaction, with Edit and Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionDetailsSheet(
    item: TransactionItem,
    today: LocalDate,
    showReceiptFullScreen: Boolean,
    onShowReceipt: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    FinanceModalBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(if (item.kind == TransactionKind.INCOME) R.string.details_title_income else R.string.details_title_expense),
        modifier = Modifier.testTag(TransactionDetailsTestTags.ROOT),
    ) {
        TransactionDetailsContent(item = item, today = today, onShowReceipt = { onShowReceipt(true) }, onEdit = onEdit, onDelete = onDelete)
    }
    val receipt = item.receiptUri
    if (showReceiptFullScreen && receipt != null) {
        Dialog(
            onDismissRequest = { onShowReceipt(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                FinanceLocalImage(
                    fileUri = receipt,
                    contentDescription = stringResource(R.string.details_receipt_full),
                    contentScale = ContentScale.Fit,
                    maxDimensionPx = 2048,
                    modifier = Modifier.fillMaxSize(),
                )
                IconButton(
                    onClick = { onShowReceipt(false) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(FinanceTheme.spacing.lg),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.details_close), tint = Color.White)
                }
            }
        }
    }
}

/** The sheet's body, without the sheet, for tests and screenshots. */
@Composable
fun TransactionDetailsContent(
    item: TransactionItem,
    today: LocalDate,
    onShowReceipt: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    val zone = ZoneId.systemDefault()
    Column(
        modifier = modifier
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TransactionAvatar(item, size = 52.dp)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    formatSigned(item),
                    style = FinanceTheme.textStyles.amountLarge,
                    color = kindColors(item.kind).content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(TransactionDetailsTestTags.AMOUNT),
                )
                Text(
                    item.description.ifBlank { stringResource(item.kind.labelRes) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DetailRow(
            stringResource(if (item.kind == TransactionKind.INCOME) R.string.details_source else R.string.details_category),
            item.categoryName,
        )
        DetailRow(
            stringResource(R.string.details_account),
            if (item.accountIsActive) item.accountName else stringResource(R.string.activity_archived_account, item.accountName),
        )
        DetailRow(
            stringResource(R.string.details_date),
            when (item.date) {
                today -> stringResource(R.string.activity_today)
                today.minusDays(1) -> stringResource(R.string.activity_yesterday)
                else -> item.date.formatFull()
            },
        )
        item.necessity?.let { DetailRow(stringResource(R.string.details_necessity), stringResource(it.labelRes)) }
        if (item.notes.isNotBlank()) {
            DetailRow(stringResource(R.string.details_notes), item.notes, multiline = true)
        }

        item.receiptUri?.let { receipt ->
            Text(
                stringResource(R.string.details_receipt),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FinanceLocalImage(
                fileUri = receipt,
                contentDescription = stringResource(R.string.details_receipt_image),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onShowReceipt)
                    .testTag(TransactionDetailsTestTags.RECEIPT),
            )
        }

        val created = (item.expense?.createdAt ?: item.income?.createdAt ?: item.createdAt).atZone(zone)
        val updated = (item.expense?.updatedAt ?: item.income?.updatedAt)?.atZone(zone)
        Text(
            buildString {
                append(stringResource(R.string.details_created, DateTime.format(created)))
                if (updated != null && updated != created) {
                    append("  ·  ")
                    append(stringResource(R.string.details_updated, DateTime.format(updated)))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (item.kind == TransactionKind.INCOME || item.kind == TransactionKind.EXPENSE) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                FinanceDestructiveButton(
                    text = stringResource(R.string.details_delete),
                    onClick = onDelete,
                    leadingIcon = Icons.Outlined.Delete,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(TransactionDetailsTestTags.DELETE),
                )
                FinancePrimaryButton(
                    text = stringResource(R.string.details_edit),
                    onClick = onEdit,
                    leadingIcon = Icons.Outlined.Edit,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(TransactionDetailsTestTags.EDIT),
                )
            }
        }
        Spacer(Modifier.height(spacing.sm))
    }
}

@Composable
private fun DetailRow(label: String, value: String, multiline: Boolean = false) {
    if (multiline) {
        Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xxs)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.5f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}
