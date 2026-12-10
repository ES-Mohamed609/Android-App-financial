package com.esmohamed609.personalfinance.feature.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.model.account.AccountColor
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.savings.GoalIcon
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val GoalIcon.imageVector: ImageVector
    get() = when (this) {
        GoalIcon.SAVINGS -> Icons.Outlined.Savings
        GoalIcon.EMERGENCY -> Icons.Outlined.Shield
        GoalIcon.TRAVEL -> Icons.Outlined.Flight
        GoalIcon.LAPTOP -> Icons.Outlined.Laptop
        GoalIcon.INVESTMENT -> Icons.Outlined.Insights
        GoalIcon.HOME -> Icons.Outlined.Home
        GoalIcon.CAR -> Icons.Outlined.DirectionsCar
        GoalIcon.EDUCATION -> Icons.Outlined.School
        GoalIcon.GIFT -> Icons.Outlined.CardGiftcard
        GoalIcon.HEALTH -> Icons.Outlined.FavoriteBorder
        GoalIcon.WEDDING -> Icons.Outlined.Diamond
        GoalIcon.STAR -> Icons.Outlined.Star
    }

internal val GoalIcon.labelRes: Int
    get() = when (this) {
        GoalIcon.SAVINGS -> R.string.icon_savings
        GoalIcon.EMERGENCY -> R.string.icon_emergency
        GoalIcon.TRAVEL -> R.string.icon_travel
        GoalIcon.LAPTOP -> R.string.icon_laptop
        GoalIcon.INVESTMENT -> R.string.icon_investment
        GoalIcon.HOME -> R.string.icon_home
        GoalIcon.CAR -> R.string.icon_car
        GoalIcon.EDUCATION -> R.string.icon_education
        GoalIcon.GIFT -> R.string.icon_gift
        GoalIcon.HEALTH -> R.string.icon_health
        GoalIcon.WEDDING -> R.string.icon_wedding
        GoalIcon.STAR -> R.string.icon_star
    }

internal val AccountColor.color: Color get() = Color(argb)

/** The goal's icon on a tinted circle in its color. */
@Composable
internal fun GoalBadge(icon: GoalIcon, color: AccountColor, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(
        modifier = modifier
            .size(size)
            .background(color.color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon.imageVector, contentDescription = null, tint = color.color, modifier = Modifier.size(size * 0.5f))
    }
}

internal fun money(minorUnits: Long, currencyCode: String): String = Money.format(minorUnits, currencyCode)

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

internal fun LocalDate.display(): String = format(dateFormatter)

/** Material date pickers work in UTC midnight milliseconds. */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate =
    java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
