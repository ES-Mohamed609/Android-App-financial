package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme

private val ButtonContentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)

/** Main call to action. Use at most one per screen area. */
@Composable
fun FinancePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = FinanceTheme.spacing.touchTarget),
        enabled = enabled && !loading,
        contentPadding = ButtonContentPadding,
    ) {
        ButtonContent(text = text, loading = loading, leadingIcon = leadingIcon)
    }
}

/** Secondary action shown next to or below a primary button. */
@Composable
fun FinanceSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = FinanceTheme.spacing.touchTarget),
        enabled = enabled && !loading,
        contentPadding = ButtonContentPadding,
    ) {
        ButtonContent(text = text, loading = loading, leadingIcon = leadingIcon)
    }
}

/** Low-emphasis action, such as "See all" or a dialog dismiss. */
@Composable
fun FinanceTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    TextButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        ButtonContent(text = text, loading = false, leadingIcon = leadingIcon)
    }
}

/** Action that deletes or cannot be undone. */
@Composable
fun FinanceDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = FinanceTheme.spacing.touchTarget),
        enabled = enabled && !loading,
        contentPadding = ButtonContentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
    ) {
        ButtonContent(text = text, loading = loading, leadingIcon = leadingIcon)
    }
}

@Composable
private fun ButtonContent(text: String, loading: Boolean, leadingIcon: ImageVector?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(FinanceTheme.spacing.sm))
        } else if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(FinanceTheme.spacing.sm))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@ThemePreviews
@Composable
private fun FinanceButtonsPreview() {
    FinancePreviewSurface {
        Column(
            modifier = Modifier.padding(FinanceTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
        ) {
            FinancePrimaryButton("Add transaction", onClick = {}, leadingIcon = Icons.Filled.Add, modifier = Modifier.fillMaxWidth())
            FinancePrimaryButton("Saving", onClick = {}, loading = true, modifier = Modifier.fillMaxWidth())
            FinanceSecondaryButton("Cancel", onClick = {}, modifier = Modifier.fillMaxWidth())
            FinancePrimaryButton("Disabled", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
            FinanceDestructiveButton("Delete", onClick = {}, leadingIcon = Icons.Filled.Delete, modifier = Modifier.fillMaxWidth())
            FinanceTextButton("See all", onClick = {})
        }
    }
}
