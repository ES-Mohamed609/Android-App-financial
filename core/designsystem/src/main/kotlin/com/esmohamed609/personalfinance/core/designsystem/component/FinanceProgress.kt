package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme

/** Default duration of progress fills, long enough to read as motion, short enough not to wait on. */
const val ProgressAnimationMillis = 900

/**
 * Animates from the previous value to [target] (from 0 on first show), so a bar fills up when it
 * appears and glides when the value changes.
 */
@Composable
private fun animatedFraction(target: Float, durationMillis: Int): Float {
    val clamped = target.coerceIn(0f, 1f)
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(clamped) {
        animatable.animateTo(clamped, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return animatable.value
}

/**
 * Rounded horizontal progress bar that animates its fill.
 *
 * @param progress 0..1; values outside are clamped.
 * @param color fill color; defaults to the brand primary.
 */
@Composable
fun AnimatedProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 10.dp,
    durationMillis: Int = ProgressAnimationMillis,
) {
    val fraction = animatedFraction(progress, durationMillis)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) },
    ) {
        val radius = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(color = trackColor, cornerRadius = radius)
        if (fraction > 0f) {
            // Never narrower than the bar is tall, so a tiny value still shows as a dot.
            val width = (size.width * fraction).coerceAtLeast(size.height)
            drawRoundRect(color = color, size = Size(width, size.height), cornerRadius = radius)
        }
    }
}

/**
 * Circular progress ring that animates its sweep, with optional content in the middle (usually the
 * percentage).
 */
@Composable
fun AnimatedProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    strokeWidth: Dp = 10.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    durationMillis: Int = ProgressAnimationMillis,
    content: @Composable () -> Unit = {},
) {
    val fraction = animatedFraction(progress, durationMillis)
    Box(
        modifier = modifier
            .size(size)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke),
            )
            if (fraction > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

@ThemePreviews
@Composable
private fun FinanceProgressPreview() {
    FinancePreviewSurface {
        Column(
            modifier = Modifier.padding(FinanceTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
        ) {
            AnimatedProgressBar(progress = 0.62f)
            AnimatedProgressBar(progress = 0.01f, color = FinanceTheme.colors.warning)
            Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
                AnimatedProgressRing(progress = 0.45f) { Text("45%", style = MaterialTheme.typography.titleMedium) }
                AnimatedProgressRing(progress = 1f, color = FinanceTheme.colors.income) {
                    Text("100%", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
