package com.esmohamed609.personalfinance.feature.reports.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Charts drawn with Compose Canvas: no chart library, so they follow the app theme exactly, work in
 * light and dark mode, and run in Robolectric tests. Each grows in when its data changes and
 * reports taps through `onSelect` so the screen can show the tapped value's details.
 */

/** Grows from 0 to 1 whenever [key] changes. */
@Composable
internal fun rememberGrowAnimation(key: Any?, durationMillis: Int = 700): Float {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.animateTo(1f, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return progress.value
}

/** One x-axis slot of a bar chart: a value per series, drawn side by side. */
internal data class BarGroup(val label: String, val values: List<Long>)

/**
 * Grouped bar chart with a zero baseline, so negative values hang below it.
 *
 * @param selectedIndex highlighted group; the others fade.
 */
@Composable
internal fun BarChart(
    groups: List<BarGroup>,
    seriesColors: List<Color>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    negativeColor: Color? = null,
) {
    val grow = rememberGrowAnimation(groups)
    // Taps go to the latest callback even though the gesture detector outlives recompositions.
    val select by rememberUpdatedState(onSelect)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxValue = groups.flatMap { it.values }.maxOrNull()?.coerceAtLeast(0L) ?: 0L
    val minValue = groups.flatMap { it.values }.minOrNull()?.coerceAtMost(0L) ?: 0L
    val span = (maxValue - minValue).takeIf { it > 0 } ?: 1L

    Column(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = description }
                .pointerInput(groups.size) {
                    detectTapGestures { offset ->
                        if (groups.isNotEmpty()) {
                            val slot = size.width / groups.size.toFloat()
                            select((offset.x / slot).toInt().coerceIn(0, groups.lastIndex))
                        }
                    }
                },
        ) {
            val zeroY = size.height * (maxValue.toFloat() / span.toFloat())
            // Grid: top, middle and the zero line.
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            listOf(0f, size.height / 2f, size.height).forEach { y ->
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f, pathEffect = dash)
            }
            drawLine(gridColor, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 2f)

            if (groups.isEmpty()) return@Canvas
            val slot = size.width / groups.size
            val seriesCount = max(1, groups.maxOf { it.values.size })
            val groupWidth = slot * 0.7f
            val barWidth = min(groupWidth / seriesCount, 28.dp.toPx())
            val radius = CornerRadius(min(barWidth / 2f, 6.dp.toPx()))
            groups.forEachIndexed { index, group ->
                val alpha = if (selectedIndex == null || selectedIndex == index) 1f else 0.35f
                val startX = slot * index + (slot - barWidth * group.values.size) / 2f
                group.values.forEachIndexed { series, value ->
                    val barHeight = size.height * (abs(value).toFloat() / span) * grow
                    val top = if (value >= 0) zeroY - barHeight else zeroY
                    drawRoundRect(
                        color = (if (value < 0 && negativeColor != null) negativeColor else seriesColors[series % seriesColors.size])
                            .copy(alpha = alpha),
                        topLeft = Offset(startX + barWidth * series + 1f, top),
                        size = Size(barWidth - 2f, max(barHeight, if (value != 0L) 2f else 0f)),
                        cornerRadius = radius,
                    )
                }
            }
        }
        AxisLabels(groups.map { it.label }, selectedIndex)
    }
}

/**
 * Line chart with a soft area fill and a marker on the selected point.
 */
@Composable
internal fun LineChart(
    values: List<Long>,
    labels: List<String>,
    color: Color,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val grow = rememberGrowAnimation(values)
    // Taps go to the latest callback even though the gesture detector outlives recompositions.
    val select by rememberUpdatedState(onSelect)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val markerFill = MaterialTheme.colorScheme.surface
    val maxValue = values.maxOrNull()?.coerceAtLeast(0L) ?: 0L
    val minValue = values.minOrNull()?.coerceAtMost(0L) ?: 0L
    val span = (maxValue - minValue).takeIf { it > 0 } ?: 1L

    Column(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .semantics { contentDescription = description }
                .pointerInput(values.size) {
                    detectTapGestures { offset ->
                        if (values.isNotEmpty()) {
                            val slot = size.width / values.size.toFloat()
                            select((offset.x / slot).toInt().coerceIn(0, values.lastIndex))
                        }
                    }
                },
        ) {
            val inset = 8.dp.toPx()
            val chartHeight = size.height - inset * 2
            fun y(value: Long) = inset + chartHeight * ((maxValue - value).toFloat() / span)
            val zeroY = y(0)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            listOf(inset, size.height / 2f, size.height - inset).forEach { gy ->
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f, pathEffect = dash)
            }
            drawLine(gridColor, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 2f)
            if (values.isEmpty()) return@Canvas

            val slot = size.width / values.size
            val points = values.mapIndexed { i, v ->
                // Points rise from the zero line as the chart animates in.
                Offset(slot * i + slot / 2f, zeroY + (y(v) - zeroY) * grow)
            }
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(points.last().x, zeroY)
                lineTo(points.first().x, zeroY)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f))))
            drawPath(line, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            points.forEachIndexed { i, p ->
                val selected = i == selectedIndex
                if (selected) {
                    drawLine(color.copy(alpha = 0.4f), Offset(p.x, 0f), Offset(p.x, size.height), strokeWidth = 2f)
                }
                drawCircle(markerFill, radius = (if (selected) 7 else 4).dp.toPx(), center = p)
                drawCircle(color, radius = (if (selected) 7 else 4).dp.toPx(), center = p, style = Stroke(2.5.dp.toPx()))
            }
        }
        AxisLabels(labels, selectedIndex)
    }
}

/** One slice of a [DonutChart]. */
internal data class DonutSlice(val value: Long, val color: Color)

/**
 * Donut chart. Taps on a slice select it; [center] draws in the hole, usually the selected value.
 */
@Composable
internal fun DonutChart(
    slices: List<DonutSlice>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    diameter: Dp = 188.dp,
    center: @Composable () -> Unit,
) {
    val grow = rememberGrowAnimation(slices)
    // Taps go to the latest callback even though the gesture detector outlives recompositions.
    val select by rememberUpdatedState(onSelect)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val total = slices.sumOf { it.value.coerceAtLeast(0L) }.toFloat()

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .size(diameter)
                .semantics { contentDescription = description }
                .pointerInput(slices) {
                    detectTapGestures { offset ->
                        if (total <= 0f) return@detectTapGestures
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val distance = hypot(offset.x - c.x, offset.y - c.y)
                        val outer = size.width / 2f
                        if (distance < outer * 0.45f || distance > outer) return@detectTapGestures
                        // Angle measured clockwise from 12 o'clock, like the drawing.
                        var angle = Math.toDegrees(atan2((offset.y - c.y).toDouble(), (offset.x - c.x).toDouble())) + 90.0
                        if (angle < 0) angle += 360.0
                        var acc = 0.0
                        slices.forEachIndexed { index, slice ->
                            acc += slice.value.coerceAtLeast(0L) / total * 360.0
                            if (angle <= acc) {
                                select(index)
                                return@detectTapGestures
                            }
                        }
                    }
                },
        ) {
            val stroke = size.minDimension * 0.16f
            val inset = stroke / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            if (total <= 0f) return@Canvas
            var start = -90f
            val gap = if (slices.count { it.value > 0 } > 1) 1.5f else 0f
            slices.forEachIndexed { index, slice ->
                val sweep = slice.value.coerceAtLeast(0L) / total * 360f * grow
                if (sweep > 0f) {
                    val selected = index == selectedIndex
                    val alpha = if (selectedIndex == null || selected) 1f else 0.4f
                    val width = if (selected) stroke * 1.18f else stroke
                    drawArc(
                        color = slice.color.copy(alpha = alpha),
                        startAngle = start + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width),
                    )
                }
                start += sweep
            }
        }
        Box(Modifier.size(diameter * 0.62f), contentAlignment = Alignment.Center) { center() }
    }
}

/** Labels under a chart, one per slot; when there are many, only every few is shown. */
@Composable
private fun AxisLabels(labels: List<String>, selectedIndex: Int?) {
    if (labels.isEmpty()) return
    val step = when {
        labels.size <= 8 -> 1
        labels.size <= 16 -> 2
        else -> (labels.size + 7) / 8
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Text(
                text = if (index % step == 0 || selected) label else "",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Palette for categorical series (categories, accounts), readable in light and dark mode. */
internal val CategoricalPalette = listOf(
    Color(0xFF10B981),
    Color(0xFF6366F1),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
    Color(0xFF0EA5E9),
    Color(0xFF8B5CF6),
    Color(0xFF14B8A6),
    Color(0xFF94A3B8),
)
