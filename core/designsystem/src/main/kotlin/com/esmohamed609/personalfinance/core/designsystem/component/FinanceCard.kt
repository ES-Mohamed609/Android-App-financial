package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme

/** Visual weight of a [FinanceCard]. */
enum class FinanceCardStyle {
    /** Raised surface, the default for content on the screen background. */
    Filled,

    /** Flat with a hairline border, for secondary or nested content. */
    Outlined,

    /** Brand-tinted, for a single highlighted card such as a balance summary. */
    Highlighted,
}

/**
 * Rounded card used for every grouped block of content.
 *
 * @param onClick makes the whole card clickable when not null.
 */
@Composable
fun FinanceCard(
    modifier: Modifier = Modifier,
    style: FinanceCardStyle = FinanceCardStyle.Filled,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(FinanceTheme.spacing.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val containerColor: Color
    val contentColor: Color
    val border: BorderStroke?
    when (style) {
        FinanceCardStyle.Filled -> {
            containerColor = colors.surfaceContainerLowest
            contentColor = colors.onSurface
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f))
        }
        FinanceCardStyle.Outlined -> {
            containerColor = Color.Transparent
            contentColor = colors.onSurface
            border = BorderStroke(1.dp, colors.outlineVariant)
        }
        FinanceCardStyle.Highlighted -> {
            containerColor = colors.primaryContainer
            contentColor = colors.onPrimaryContainer
            border = null
        }
    }
    val cardColors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor)
    val shape = MaterialTheme.shapes.large
    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm),
            content = content,
        )
    }
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = cardColors, border = border, content = body)
    } else {
        Card(modifier = modifier, shape = shape, colors = cardColors, border = border, content = body)
    }
}

@ThemePreviews
@Composable
private fun FinanceCardPreview() {
    FinancePreviewSurface {
        Column(
            modifier = Modifier.padding(FinanceTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
        ) {
            FinanceCardStyle.entries.forEach { style ->
                FinanceCard(modifier = Modifier.fillMaxWidth(), style = style) {
                    Text(style.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Rounded card content",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
