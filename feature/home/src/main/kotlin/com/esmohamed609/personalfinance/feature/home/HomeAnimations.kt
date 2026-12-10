package com.esmohamed609.personalfinance.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.esmohamed609.personalfinance.core.model.account.Money
import kotlin.math.roundToLong

internal const val CounterDurationMs = 900
internal const val ChartDurationMs = 1_100

/**
 * Money amount that counts from its previous value (or zero on first show and after a refresh) to
 * [amount]. The animation ends on the exact value, so what is shown always matches the database.
 * While [hidden], shows dots instead and does not animate.
 */
@Composable
internal fun AnimatedMoneyText(
    amount: Long,
    currencyCode: String,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    animationKey: Int = 0,
    signed: Boolean = false,
) {
    var shown by remember { mutableLongStateOf(0L) }
    var lastKey by remember { mutableLongStateOf(Long.MIN_VALUE) }
    LaunchedEffect(amount, animationKey) {
        val from = if (lastKey != animationKey.toLong()) 0L else shown
        lastKey = animationKey.toLong()
        val delta = amount.toDouble() - from.toDouble()
        animate(0f, 1f, animationSpec = tween(CounterDurationMs, easing = FastOutSlowInEasing)) { value, _ ->
            shown = from + (delta * value).roundToLong()
        }
        shown = amount
    }
    val text = if (hidden) stringResource(R.string.balance_hidden) else formatMoney(shown, currencyCode, signed)
    Text(
        text = text,
        modifier = modifier.semantics {
            // Screen readers and tests read the final value, never a mid-animation one.
            stateDescription = if (hidden) "hidden" else formatMoney(amount, currencyCode, signed)
        },
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

internal fun formatMoney(amount: Long, currencyCode: String, signed: Boolean = false): String {
    val text = Money.format(amount, currencyCode)
    return if (signed && amount > 0) "+$text" else text
}

/** A 0→1 progress that replays whenever [keys] change. Used to draw charts in. */
@Composable
internal fun rememberRevealProgress(vararg keys: Any?): Float {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(*keys) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(ChartDurationMs, easing = FastOutSlowInEasing))
    }
    return progress.value
}
