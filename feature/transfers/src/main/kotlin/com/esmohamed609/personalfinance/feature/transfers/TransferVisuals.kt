package com.esmohamed609.personalfinance.feature.transfers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.transfer.TransferPurpose
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Transfer icon on a neutral disc. Transfers use neutral colors on purpose: they are neither
 * income (green) nor spending (red).
 */
@Composable
internal fun TransferAvatar(purpose: TransferPurpose, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .background(colors.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (purpose == TransferPurpose.TRANSFER) Icons.Outlined.SwapHoriz else Icons.Outlined.Savings,
            contentDescription = null,
            tint = colors.onSecondaryContainer,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

internal fun formatMoney(amount: Long, currencyCode: String): String = Money.format(amount, currencyCode)

private val MediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val FullDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

internal fun LocalDate.formatMedium(): String = MediumDate.format(this)

internal fun LocalDate.formatFull(): String = FullDate.format(this)

/** Material date pickers work in UTC midnight milliseconds. */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
