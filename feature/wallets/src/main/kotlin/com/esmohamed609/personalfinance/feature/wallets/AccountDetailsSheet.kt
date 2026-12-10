package com.esmohamed609.personalfinance.feature.wallets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceBottomSheetContent
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Test tags for the account details sheet. */
object AccountDetailsTestTags {
    const val EDIT = "details_edit"
    const val ARCHIVE = "details_archive"
    const val RESTORE = "details_restore"
    const val DELETE = "details_delete"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountDetailsSheet(
    item: AccountWithBalance,
    onDismissRequest: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    FinanceModalBottomSheet(onDismissRequest = onDismissRequest) {
        AccountDetailsContent(
            item = item,
            onEdit = onEdit,
            onArchive = onArchive,
            onRestore = onRestore,
            onDelete = onDelete,
        )
    }
}

@Composable
internal fun AccountDetailsContent(
    item: AccountWithBalance,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val account = item.account
    val spacing = FinanceTheme.spacing
    val archived = !account.isActive
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(icon = account.icon, color = account.color, size = 56.dp, dimmed = archived)
            Spacer(Modifier.width(spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    account.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(account.type.labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (archived) ArchivedBadge()
        }

        FinanceCard(style = FinanceCardStyle.Outlined, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.details_current_balance),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatMoney(item.currentBalance, account.currencyCode),
                style = FinanceTheme.textStyles.amountLarge,
                color = amountColor(item.currentBalance),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.details_currency), account.currencyCode)
            InfoRow(
                stringResource(R.string.details_opening_balance),
                formatMoney(account.openingBalance, account.currencyCode),
            )
            InfoRow(stringResource(R.string.details_created), formatDate(account.createdAt))
            InfoRow(
                stringResource(R.string.details_status),
                if (archived) {
                    stringResource(R.string.details_status_archived, account.archivedAt?.let(::formatDate).orEmpty())
                } else {
                    stringResource(R.string.details_status_active)
                },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            FinanceSecondaryButton(
                text = stringResource(R.string.details_edit),
                onClick = onEdit,
                leadingIcon = Icons.Outlined.Edit,
                modifier = Modifier
                    .weight(1f)
                    .testTag(AccountDetailsTestTags.EDIT),
            )
            if (archived) {
                FinanceSecondaryButton(
                    text = stringResource(R.string.details_restore),
                    onClick = onRestore,
                    leadingIcon = Icons.Outlined.Unarchive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(AccountDetailsTestTags.RESTORE),
                )
            } else {
                FinanceSecondaryButton(
                    text = stringResource(R.string.details_archive),
                    onClick = onArchive,
                    leadingIcon = Icons.Outlined.Archive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(AccountDetailsTestTags.ARCHIVE),
                )
            }
        }
        if (!archived) {
            Text(
                stringResource(R.string.details_archive_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .testTag(AccountDetailsTestTags.DELETE),
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(spacing.sm))
            Text(stringResource(R.string.details_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private val DateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun formatDate(instant: Instant): String = DateFormatter.format(instant.atZone(ZoneId.systemDefault()))

@ThemePreviews
@Composable
private fun AccountDetailsPreview() {
    FinancePreviewSurface {
        FinanceBottomSheetContent(title = null) {
            AccountDetailsContent(
                item = previewOverview().activeAccounts[1],
                onEdit = {},
                onArchive = {},
                onRestore = {},
                onDelete = {},
            )
        }
    }
}
