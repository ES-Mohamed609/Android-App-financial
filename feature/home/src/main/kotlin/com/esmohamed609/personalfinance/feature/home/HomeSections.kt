package com.esmohamed609.personalfinance.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.dashboard.DashboardCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntry
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardEntryKind
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardPeriod
import com.esmohamed609.personalfinance.core.model.dashboard.DashboardSummary
import com.esmohamed609.personalfinance.core.model.income.DateRange
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// Period

@Composable
internal fun PeriodBar(
    period: DashboardPeriod,
    today: LocalDate,
    canGoForward: Boolean,
    actions: HomeActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
            FilterChip(
                selected = period is DashboardPeriod.Month,
                onClick = actions.onSelectMonthly,
                label = { Text(stringResource(R.string.period_month)) },
                modifier = Modifier.testTag(HomeTestTags.PERIOD_MONTHLY),
            )
            FilterChip(
                selected = period is DashboardPeriod.Custom,
                onClick = actions.onSelectCustom,
                label = { Text(stringResource(R.string.period_custom)) },
                leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, Modifier.size(18.dp)) },
                modifier = Modifier.testTag(HomeTestTags.PERIOD_CUSTOM),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (period is DashboardPeriod.Month) {
                IconButton(onClick = actions.onPreviousMonth, modifier = Modifier.testTag(HomeTestTags.PREVIOUS_MONTH)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = stringResource(R.string.period_previous))
                }
            }
            Text(
                text = periodLabel(period),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .testTag(HomeTestTags.PERIOD_LABEL)
                    .padding(horizontal = if (period is DashboardPeriod.Month) 0.dp else FinanceTheme.spacing.xs),
                textAlign = if (period is DashboardPeriod.Month) TextAlign.Center else null,
            )
            if (period is DashboardPeriod.Month) {
                IconButton(
                    onClick = actions.onNextMonth,
                    enabled = canGoForward,
                    modifier = Modifier.testTag(HomeTestTags.NEXT_MONTH),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.period_next))
                }
            }
        }
    }
}

private val MonthFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())
private val DayFormat: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
private val ShortDayFormat: DateTimeFormatter get() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

@Composable
private fun periodLabel(period: DashboardPeriod): String = when (period) {
    is DashboardPeriod.Month -> period.month.format(MonthFormat).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    is DashboardPeriod.Custom -> stringResource(R.string.period_range_format, period.start.format(DayFormat), period.end.format(DayFormat))
}

/** Only today and earlier can be chosen: the dashboard reports what already happened. */
@OptIn(ExperimentalMaterial3Api::class)
private class UpToToday(today: LocalDate) : SelectableDates {
    private val todayMillis = today.toPickerMillis()
    private val year = today.year
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
    override fun isSelectableYear(year: Int): Boolean = year <= this.year
}

private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardRangeDialog(
    initial: DateRange,
    today: LocalDate,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val selectable = remember(today) { UpToToday(today) }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial.start?.toPickerMillis(),
        initialSelectedEndDateMillis = initial.end?.let { if (it.isAfter(today)) today else it }?.toPickerMillis(),
        selectableDates = selectable,
    )
    val start = state.selectedStartDateMillis
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    if (start != null) {
                        onConfirm(pickerMillisToDate(start), pickerMillisToDate(state.selectedEndDateMillis ?: start))
                    }
                },
                enabled = start != null,
            ) { Text(stringResource(R.string.period_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.period_cancel)) }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.period_pick_title),
                    modifier = Modifier.padding(start = FinanceTheme.spacing.xl, top = FinanceTheme.spacing.lg),
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

// Balance

private val HeroGradient = Brush.linearGradient(
    listOf(Color(0xFF065F46), Color(0xFF047857), Color(0xFF0F766E)),
)
private val OnHero = Color.White
private val OnHeroMuted = Color.White.copy(alpha = 0.78f)

@Composable
internal fun BalanceHero(
    summary: DashboardSummary,
    hidden: Boolean,
    animationKey: Int,
    onToggleHide: () -> Unit,
) {
    val spacing = FinanceTheme.spacing
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(HeroGradient)
            .padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.balance_total),
                style = MaterialTheme.typography.titleSmall,
                color = OnHeroMuted,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggleHide, modifier = Modifier.testTag(HomeTestTags.HIDE_TOGGLE)) {
                Icon(
                    imageVector = if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = stringResource(if (hidden) R.string.balance_show else R.string.balance_hide),
                    tint = OnHero,
                )
            }
        }
        AnimatedMoneyText(
            amount = summary.totalBalance,
            currencyCode = summary.currencyCode,
            hidden = hidden,
            style = FinanceTheme.textStyles.amountLarge,
            color = OnHero,
            animationKey = animationKey,
            modifier = Modifier.testTag(HomeTestTags.TOTAL_BALANCE),
        )
        if (summary.otherBalances.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.balance_other_currencies,
                    if (hidden) {
                        stringResource(R.string.balance_hidden)
                    } else {
                        summary.otherBalances.joinToString(" · ") { formatMoney(it.amount, it.currencyCode) }
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = OnHeroMuted,
            )
        }
        Spacer(Modifier.height(spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            HeroPill(
                text = stringResource(
                    R.string.balance_net_period,
                    if (hidden) stringResource(R.string.balance_hidden) else formatMoney(summary.netSavings, summary.currencyCode, signed = true),
                ),
            )
            if (summary.totalSavings != 0L) {
                HeroPill(
                    text = stringResource(
                        R.string.balance_in_savings,
                        if (hidden) stringResource(R.string.balance_hidden) else formatMoney(summary.totalSavings, summary.currencyCode),
                    ),
                )
            }
        }
    }
}

@Composable
private fun HeroPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = OnHero,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = FinanceTheme.spacing.md, vertical = FinanceTheme.spacing.xs),
    )
}

// KPIs

@Composable
internal fun KpiGrid(summary: DashboardSummary, hidden: Boolean, animationKey: Int, columns: Int) {
    val colors = FinanceTheme.colors
    val tiles: List<@Composable (Modifier) -> Unit> = listOf(
        { m ->
            MoneyKpi(
                label = stringResource(R.string.kpi_income),
                icon = Icons.Outlined.SouthWest,
                tint = colors.incomeContent,
                container = colors.incomeContainer,
                amount = summary.income,
                currency = summary.currencyCode,
                caption = changeCaption(summary.incomeChange),
                hidden = hidden,
                animationKey = animationKey,
                modifier = m.testTag(HomeTestTags.INCOME),
            )
        },
        { m ->
            MoneyKpi(
                label = stringResource(R.string.kpi_expenses),
                icon = Icons.Outlined.NorthEast,
                tint = colors.expenseContent,
                container = colors.expenseContainer,
                amount = summary.expenses,
                currency = summary.currencyCode,
                caption = changeCaption(summary.expenseChange),
                hidden = hidden,
                animationKey = animationKey,
                modifier = m.testTag(HomeTestTags.EXPENSES),
            )
        },
        { m ->
            MoneyKpi(
                label = stringResource(R.string.kpi_savings),
                icon = Icons.Outlined.Savings,
                tint = MaterialTheme.colorScheme.primary,
                container = MaterialTheme.colorScheme.primaryContainer,
                amount = summary.totalSavings,
                currency = summary.currencyCode,
                caption = stringResource(R.string.kpi_savings_caption),
                hidden = hidden,
                animationKey = animationKey,
                modifier = m.testTag(HomeTestTags.SAVINGS),
            )
        },
        { m -> SavingsRateKpi(summary.savingsRate, animationKey, m.testTag(HomeTestTags.SAVINGS_RATE)) },
    )
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
        tiles.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
                row.forEach { tile -> tile(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun changeCaption(change: Int?): String = when {
    change == null -> stringResource(R.string.kpi_no_comparison)
    change > 0 -> stringResource(R.string.kpi_change_up, change)
    change < 0 -> stringResource(R.string.kpi_change_down, -change)
    else -> stringResource(R.string.kpi_change_flat)
}

@Composable
private fun KpiIcon(icon: ImageVector, tint: Color, container: Color) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MoneyKpi(
    label: String,
    icon: ImageVector,
    tint: Color,
    container: Color,
    amount: Long,
    currency: String,
    caption: String,
    hidden: Boolean,
    animationKey: Int,
    modifier: Modifier,
) {
    FinanceCard(modifier = modifier, contentPadding = PaddingValues(FinanceTheme.spacing.lg)) {
        KpiIcon(icon, tint, container)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AnimatedMoneyText(
            amount = amount,
            currencyCode = currency,
            hidden = hidden,
            style = FinanceTheme.textStyles.amountMedium,
            animationKey = animationKey,
        )
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SavingsRateKpi(rate: Int?, animationKey: Int, modifier: Modifier) {
    FinanceCard(modifier = modifier, contentPadding = PaddingValues(FinanceTheme.spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
                Text(
                    stringResource(R.string.kpi_savings_rate),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (rate == null) stringResource(R.string.kpi_rate_none) else stringResource(R.string.kpi_rate_value, rate),
                    style = FinanceTheme.textStyles.amountMedium,
                )
            }
            SavingsRateRing(percent = rate, animationKey = animationKey, size = 48.dp, stroke = 6.dp)
        }
        Text(
            stringResource(if (rate == null) R.string.kpi_rate_caption_none else R.string.kpi_rate_caption_kept),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Cash flow

@Composable
private fun SectionHeader(title: String, subtitle: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(FinanceTheme.spacing.xs))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun CashFlowCard(summary: DashboardSummary, hidden: Boolean, animationKey: Int, modifier: Modifier) {
    FinanceCard(modifier = modifier.testTag(HomeTestTags.CASH_FLOW)) {
        SectionHeader(stringResource(R.string.cashflow_title), stringResource(R.string.cashflow_subtitle))
        Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.lg)) {
            LegendDot(FinanceTheme.colors.income, stringResource(R.string.kpi_income))
            LegendDot(FinanceTheme.colors.expense, stringResource(R.string.kpi_expenses))
        }
        val hasData = summary.income != 0L || summary.expenses != 0L
        CashFlowChart(
            points = summary.cashFlow,
            description = if (hidden) {
                stringResource(R.string.cashflow_title)
            } else {
                stringResource(
                    R.string.cashflow_description,
                    formatMoney(summary.income, summary.currencyCode),
                    formatMoney(summary.expenses, summary.currencyCode),
                )
            },
            animationKey = animationKey,
        )
        val first = summary.cashFlow.firstOrNull()?.start
        val last = summary.cashFlow.lastOrNull()?.start
        if (first != null && last != null) {
            Row {
                Text(first.format(ShortDayFormat), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(last.format(ShortDayFormat), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!hasData) {
            Text(stringResource(R.string.cashflow_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// Budgets

@Composable
internal fun BudgetCard(summary: DashboardSummary, hidden: Boolean, animationKey: Int, modifier: Modifier) {
    FinanceCard(modifier = modifier.testTag(HomeTestTags.BUDGETS)) {
        SectionHeader(stringResource(R.string.budget_title))
        val overall = summary.budgetUsage
        if (overall == null) {
            Text(stringResource(R.string.budget_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@FinanceCard
        }
        val fraction = DashboardCalculator.usageFraction(overall)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.budget_percent, IncomeCalculator.percent(overall.spent, overall.limit)),
                style = FinanceTheme.textStyles.amountMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (hidden) {
                    stringResource(R.string.balance_hidden)
                } else {
                    stringResource(R.string.budget_used, formatMoney(overall.spent, overall.currencyCode), formatMoney(overall.limit, overall.currencyCode))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedBar(fraction, usageColor(fraction), animationKey, height = 10.dp)
        summary.budgets.take(4).forEach { budget ->
            val f = DashboardCalculator.usageFraction(budget)
            Spacer(Modifier.height(FinanceTheme.spacing.xs))
            Row {
                Text(budget.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.budget_percent, IncomeCalculator.percent(budget.spent, budget.limit)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedBar(f, usageColor(f), animationKey, height = 6.dp)
        }
    }
}

// Recent transactions

@Composable
internal fun RecentCard(summary: DashboardSummary, hidden: Boolean, onSeeAll: () -> Unit, modifier: Modifier) {
    FinanceCard(modifier = modifier.testTag(HomeTestTags.RECENT)) {
        SectionHeader(stringResource(R.string.recent_title), action = stringResource(R.string.recent_see_all), onAction = onSeeAll)
        if (summary.recent.isEmpty()) {
            Text(stringResource(R.string.recent_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        summary.recent.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            RecentRow(entry, hidden)
        }
    }
}

@Composable
private fun RecentRow(entry: DashboardEntry, hidden: Boolean) {
    val colors = FinanceTheme.colors
    val (icon, tint, container) = when (entry.kind) {
        DashboardEntryKind.INCOME -> Triple(Icons.Outlined.SouthWest, colors.incomeContent, colors.incomeContainer)
        DashboardEntryKind.EXPENSE -> Triple(Icons.Outlined.NorthEast, colors.expenseContent, colors.expenseContainer)
        DashboardEntryKind.TRANSFER -> Triple(Icons.Outlined.SwapHoriz, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHighest)
    }
    val amountText = when {
        hidden -> stringResource(R.string.balance_hidden)
        entry.kind == DashboardEntryKind.INCOME -> "+" + formatMoney(entry.amount, entry.currencyCode)
        entry.kind == DashboardEntryKind.EXPENSE -> "−" + formatMoney(entry.amount, entry.currencyCode)
        else -> formatMoney(entry.amount, entry.currencyCode)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = FinanceTheme.spacing.xs)
            .testTag(HomeTestTags.recentItem(entry.key)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KpiIcon(icon, tint, container)
        Spacer(Modifier.width(FinanceTheme.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(R.string.recent_subtitle, entry.category, entry.accountName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(FinanceTheme.spacing.sm))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                amountText,
                style = FinanceTheme.textStyles.amountSmall,
                color = when (entry.kind) {
                    DashboardEntryKind.INCOME -> colors.incomeContent
                    DashboardEntryKind.EXPENSE -> colors.expenseContent
                    DashboardEntryKind.TRANSFER -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                entry.date.format(ShortDayFormat),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// Accounts

@Composable
internal fun AccountsOverview(summary: DashboardSummary, hidden: Boolean, animationKey: Int, onManage: () -> Unit) {
    if (summary.accounts.isEmpty()) return
    Column(Modifier.testTag(HomeTestTags.ACCOUNTS), verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        SectionHeader(stringResource(R.string.accounts_title), action = stringResource(R.string.accounts_manage), onAction = onManage)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
            items(summary.accounts, key = { it.account.id }) { item ->
                AccountTile(item, summary, hidden, animationKey)
            }
        }
    }
}

@Composable
private fun AccountTile(item: AccountWithBalance, summary: DashboardSummary, hidden: Boolean, animationKey: Int) {
    val accent = Color(item.account.color.argb.toInt())
    val sameCurrency = item.account.currencyCode == summary.currencyCode
    val share = if (sameCurrency && summary.totalBalance > 0 && item.currentBalance > 0) {
        IncomeCalculator.percent(item.currentBalance, summary.totalBalance)
    } else {
        null
    }
    FinanceCard(
        modifier = Modifier
            .width(176.dp)
            .testTag(HomeTestTags.account(item.account.id)),
        contentPadding = PaddingValues(FinanceTheme.spacing.lg),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.account.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Text(item.account.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AnimatedMoneyText(
            amount = item.currentBalance,
            currencyCode = item.account.currencyCode,
            hidden = hidden,
            style = FinanceTheme.textStyles.amountSmall,
            animationKey = animationKey,
        )
        if (share != null) {
            AnimatedBar(share / 100f, accent, animationKey, height = 4.dp)
            Text(stringResource(R.string.accounts_share, share), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// Goals

@Composable
internal fun GoalsCard(summary: DashboardSummary, hidden: Boolean, animationKey: Int, modifier: Modifier) {
    FinanceCard(modifier = modifier.testTag(HomeTestTags.GOALS)) {
        SectionHeader(stringResource(R.string.goals_title))
        if (summary.goals.isEmpty()) {
            Text(stringResource(R.string.goals_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        summary.goals.take(4).forEach { goal ->
            val percent = IncomeCalculator.percent(goal.saved, goal.target)
            Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(goal.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.goals_percent, percent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                AnimatedBar(percent / 100f, MaterialTheme.colorScheme.primary, animationKey)
                Row {
                    Text(
                        if (hidden) {
                            stringResource(R.string.balance_hidden)
                        } else {
                            stringResource(R.string.goals_progress, formatMoney(goal.saved, goal.currencyCode), formatMoney(goal.target, goal.currencyCode))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    goal.targetDate?.let {
                        Text(stringResource(R.string.goals_by, it.format(DayFormat)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
