package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How long the confetti burst runs. It plays once; nothing loops, so idle tests never hang. */
private const val ConfettiMillis = 2_400

private data class Particle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val spin: Float,
    val color: Color,
)

/**
 * Shown once when a deposit (or a lower target) completes a goal: a trophy pops in on a spring while
 * confetti bursts out and falls, then the card waits for the user.
 */
@Composable
internal fun GoalCelebration(goalName: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        GoalCelebrationContent(goalName, onDismiss)
    }
}

@Composable
internal fun GoalCelebrationContent(goalName: String, onDismiss: () -> Unit, animate: Boolean = true) {
    val burst = remember { Animatable(if (animate) 0f else 0.35f) }
    val pop = remember { Animatable(if (animate) 0.3f else 1f) }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        burst.animateTo(1f, tween(ConfettiMillis, easing = LinearEasing))
    }
    val palette = AccountColor.entries.map { Color(it.argb) } + FinanceTheme.colors.warning
    val particles = remember(palette) {
        val random = Random(goalName.hashCode())
        List(70) {
            Particle(
                angle = random.nextFloat() * 2f * PI.toFloat(),
                speed = 0.35f + random.nextFloat() * 0.65f,
                size = 6f + random.nextFloat() * 8f,
                spin = random.nextFloat() * 720f - 360f,
                color = palette[random.nextInt(palette.size)],
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag(GoalsTestTags.CELEBRATION),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = burst.value
            if (t <= 0f || t >= 1f) return@Canvas
            val center = Offset(size.width / 2, size.height * 0.42f)
            val reach = size.minDimension * 0.75f
            val fade = 1f - t
            particles.forEach { p ->
                // Out from the centre, then gravity pulls it down.
                val distance = reach * p.speed * t
                val x = center.x + cos(p.angle) * distance
                val y = center.y + sin(p.angle) * distance + size.height * 0.45f * t * t
                val w = p.size * density
                rotate(p.spin * t, pivot = Offset(x, y)) {
                    drawRect(
                        color = p.color.copy(alpha = fade),
                        topLeft = Offset(x - w / 2, y - w / 4),
                        size = Size(w, w / 2),
                    )
                }
            }
        }

        FinanceCard(modifier = Modifier.padding(FinanceTheme.spacing.xl)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Box(
                    modifier = Modifier
                        .scale(pop.value)
                        .size(88.dp)
                        .background(FinanceTheme.colors.warningContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = FinanceTheme.colors.warning,
                        modifier = Modifier.size(52.dp),
                    )
                }
                Text(stringResource(R.string.celebration_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.celebration_message, goalName),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                FinancePrimaryButton(text = stringResource(R.string.celebration_dismiss), onClick = onDismiss)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun GoalCelebrationPreview() {
    FinancePreviewSurface {
        GoalCelebrationContent(goalName = "Emergency Fund", onDismiss = {}, animate = false)
    }
}
