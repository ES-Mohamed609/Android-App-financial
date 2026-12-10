package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews

/**
 * Confirmation or information dialog.
 *
 * @param dismissText label for the dismiss button; omit it for a single-button dialog.
 * @param destructive styles the confirm button for actions that delete data.
 */
@Composable
fun FinanceAlertDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        icon = if (icon == null) null else {
            {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        },
        title = { Text(title, textAlign = if (icon != null) TextAlign.Center else TextAlign.Start) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (destructive) {
                FinanceDestructiveButton(text = confirmText, onClick = onConfirm)
            } else {
                FinancePrimaryButton(text = confirmText, onClick = onConfirm)
            }
        },
        dismissButton = if (dismissText == null) null else { { FinanceTextButton(text = dismissText, onClick = onDismissRequest) } },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@ThemePreviews
@Composable
private fun FinanceAlertDialogPreview() {
    FinancePreviewSurface {
        FinanceAlertDialog(
            title = "Delete item?",
            message = "This can't be undone.",
            confirmText = "Delete",
            dismissText = "Cancel",
            icon = Icons.Filled.Delete,
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }
}
