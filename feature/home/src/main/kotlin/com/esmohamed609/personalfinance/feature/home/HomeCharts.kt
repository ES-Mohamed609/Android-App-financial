package com.esmohamed609.personalfinance.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.dashboard.CashFlowPoint

/**
 * Running income and expense totals across the period as two smooth lines. Income gets a soft
 * gradient fill. The lines draw in from left to right whenever the data or [animationKey] change.
 */
@Composable
internal fun CashFlowChart(
    points: List<CashFlowPoint>,
    description: String,
    animationKey: Int,
    modifier: Modifier = Modifier,
) {
    val incomeColor = FinanceTheme.colors.income
    val expenseColor = FinanceTheme.colors.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val progress = rememberRevealProgress(points, animationKey)

    val incomeRunning = remember(points) { running(points.map { it.income }) }
    val expenseRunning = remember(points) { running(points.map { it.expense }) }
    val max = maxOf(incomeRunning.lastOrNull() ?: 0L, expenseRunning.lastOrNull() ?: 0L, 1L).toFloat()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp)
            .semantics { contentDescription = description },
    ) {
        val top = 8.dp.toPx()
        val chartHeight = size.height - top
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
        for (i in 0..3) {
            val y = top + chartHeight * i / 3f
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        }
        if (points.isEmpty()) return@Canvas

        fun x(index: Int) = if (points.size == 1) size.width / 2f else size.width * index / (points.size - 1)
        fun y(value: Long) = top + chartHeight * (1f - value / max)

        fun linePath(values: List<Long>): Path = Path().apply {
            moveTo(x(0), y(values[0]))
            for (i in 1 until values.size) {
                // Horizontal-tangent cubic segments give a smooth, never overshooting curve.
                val midX = (x(i - 1) + x(i)) / 2f
                cubicTo(midX, y(values[i - 1]), midX, y(values[i]), x(i), y(values[i]))
            }
        }

        val incomeLine = linePath(incomeRunning)
        val expenseLine = linePath(expenseRunning)
        val fill = Path().apply {
            addPath(incomeLine)
            lineTo(x(points.lastIndex), size.height)
            lineTo(x(0), size.height)
            close()
        }
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

        clipRect(right = size.width * progress) {
            drawPath(
                fill,
                Brush.verticalGradient(
                    listOf(incomeColor.copy(alpha = 0.32f), incomeColor.copy(alpha = 0f)),
                    startY = top,
                    endY = size.height,
                ),
            )
            drawPath(expenseLine, expenseColor, style = stroke)
            drawPath(incomeLine, incomeColor, style = stroke)
        }
        val lastIndex = ((points.size - 1) * progress).toInt()
        val dot = 5.dp.toPx()
        drawCircle(incomeColor, dot, Offset(x(lastIndex), y(incomeRunning[lastIndex])))
        drawCircle(expenseColor, dot, Offset(x(lastIndex), y(expenseRunning[lastIndex])))
    }
}

private fun running(values: List<Long>): List<Long> {
    var acc = 0L
    return values.map { acc = Math.addExact(acc, it); acc }
}

/**
 * Ring that fills to [percent] (0–100, clamped for drawing). Negative rates draw in the expense
 * color, so overspending stands out.
 */
@Composable
internal fun SavingsRateRing(
    percent: Int?,
    animationKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    stroke: Dp = 7.dp,
) {
    val target = ((percent ?: 0).coerceIn(-100, 100)) / 100f
    val progress = rememberRevealProgress(target, animationKey)
    val color = when {
        percent == null -> MaterialTheme.colorScheme.outline
        percent < 0 -> FinanceTheme.colors.expense
        percent < 10 -> FinanceTheme.colors.warning
        else -> FinanceTheme.colors.income
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.size(size)) {
        val width = stroke.toPx()
        val arcSize = Size(this.size.width - width, this.size.height - width)
        val topLeft = Offset(width / 2, width / 2)
        drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(width))
        drawArc(color, -90f, 360f * target * progress, false, topLeft, arcSize, style = Stroke(width, cap = StrokeCap.Round))
    }
}

/** Rounded progress bar that grows to [fraction] (values over 1 fill the bar). */
@Composable
internal fun AnimatedBar(
    fraction: Float,
    color: Color,
    animationKey: Int,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    val reveal = rememberRevealProgress(animationKey)
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(ChartDurationMs), label = "bar")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated * reveal)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(color),
        )
    }
}

/** Bar color for a used/limit fraction: calm under 80%, warning to 100%, alarm above. */
@Composable
internal fun usageColor(fraction: Float): Color = when {
    fraction > 1f -> FinanceTheme.colors.expense
    fraction >= 0.8f -> FinanceTheme.colors.warning
    else -> MaterialTheme.colorScheme.primary
}
