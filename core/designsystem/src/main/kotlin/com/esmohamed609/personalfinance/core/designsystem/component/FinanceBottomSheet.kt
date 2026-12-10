package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme

/**
 * Modal bottom sheet with the app's shape and colors, an optional title, and padded content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge.copy(
            bottomStart = CornerSize(0),
            bottomEnd = CornerSize(0),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        FinanceBottomSheetContent(title = title, content = content)
    }
}

/** Layout used inside [FinanceModalBottomSheet]; public so sheet bodies can be previewed. */
@Composable
fun FinanceBottomSheetContent(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FinanceTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = spacing.xl, end = spacing.xl, bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}

@ThemePreviews
@Composable
private fun FinanceBottomSheetContentPreview() {
    FinancePreviewSurface {
        FinanceBottomSheetContent(title = "Sheet title") {
            Text("Sheet body content goes here.", style = MaterialTheme.typography.bodyMedium)
            FinancePrimaryButton(text = "Continue", onClick = {}, modifier = Modifier.fillMaxWidth())
        }
    }
}
