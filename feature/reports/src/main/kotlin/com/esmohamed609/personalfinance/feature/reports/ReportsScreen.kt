package com.esmohamed609.personalfinance.feature.reports

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.analytics.AnalyticsCalculator
import com.esmohamed609.personalfinance.core.model.analytics.BudgetConsumption
import com.esmohamed609.personalfinance.core.model.analytics.CashFlowTotals
import com.esmohamed609.personalfinance.core.model.analytics.FinancialReport
import com.esmohamed609.personalfinance.core.model.analytics.ReportPeriodType
import com.esmohamed609.personalfinance.feature.reports.chart.BarChart
import com.esmohamed609.personalfinance.feature.reports.chart.BarGroup
import com.esmohamed609.personalfinance.feature.reports.chart.CategoricalPalette
import com.esmohamed609.personalfinance.feature.reports.chart.DonutChart
import com.esmohamed609.personalfinance.feature.reports.chart.DonutSlice
import com.esmohamed609.personalfinance.feature.reports.chart.LineChart
import com.esmohamed609.personalfinance.feature.reports.chart.rememberGrowAnimation
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneOffset

/** Test tags for the Reports screen. */
object ReportsTestTags {
    const val LIST = "reports_list"
    const val NET_WORTH = "reports_net_worth"
    const val PERIOD_TITLE = "reports_period_title"
    const val PERIOD_PREVIOUS = "reports_period_previous"
    const val PERIOD_NEXT = "reports_period_next"
    const val CHART_INCOME_EXPENSES = "reports_chart_income_expenses"
    const val CHART_CATEGORIES = "reports_chart_categories"
    const val CHART_MONTHLY = "reports_chart_monthly"
    const val CHART_SAVINGS = "reports_chart_savings"
    const val CHART_SAVINGS_RATE = "reports_chart_savings_rate"
    const val CHART_ACCOUNTS = "reports_chart_accounts"
    const val CHART_BUDGETS = "reports_chart_budgets"
    fun periodType(type: ReportPeriodType) = "reports_period_${type.name.lowercase()}"
    fun metric(name: String) = "reports_metric_$name"
    fun detail(chart: String) = "${chart}_detail"
    fun plot(chart: String) = "${chart}_plot"
    fun currency(code: String) = "reports_currency_$code"
}

/**
 * Financial analytics for the selected period. Fits inside a parent Scaffold that supplies the top
 * bar.
 *
 * @param headerContent optional card shown under net worth, such as another feature's summary that
 * links to its own screen.
 */
@Composable
fun ReportsRoute(
    viewModel: ReportsViewModel,
    onOpenWallets: () -> Unit,
    modifier: Modifier = Modifier,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val showCustomRange by viewModel.showCustomRange.collectAsStateWithLifecycle()

    ReportsScreen(
        uiState = uiState,
        onSelectPeriodType = viewModel::selectPeriodType,
        onPreviousPeriod = viewModel::previousPeriod,
        onNextPeriod = viewModel::nextPeriod,
        onSelectCurrency = viewModel::selectCurrency,
        onOpenWallets = onOpenWallets,
        onRetry = viewModel::retry,
        modifier = modifier,
        headerContent = headerContent,
    )

    if (showCustomRange) {
        val today = (uiState as? ReportsUiState.Success)?.today ?: LocalDate.now()
        ReportRangeDialog(
            initialStart = selection.period.start,
            initialEnd = selection.period.end.coerceAtMost(today),
            today = today,
            onConfirm = viewModel::setCustomRange,
            onDismissRequest = viewModel::dismissCustomRange,
        )
    }
}

@Composable
fun ReportsScreen(
    uiState: ReportsUiState,
    onSelectPeriodType: (ReportPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectCurrency: (String) -> Unit,
    onOpenWallets: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    headerContent: (@Composable () -> Unit)? = null,
) {
    when (uiState) {
        ReportsUiState.Loading -> LoadingState(
            message = stringResource(R.string.reports_loading),
            modifier = modifier.fillMaxSize(),
        )
        ReportsUiState.Error -> ErrorState(
            title = stringResource(R.string.reports_error_title),
            message = stringResource(R.string.reports_error_message),
            retryText = stringResource(R.string.reports_retry),
            onRetry = onRetry,
            modifier = modifier.fillMaxSize(),
        )
        is ReportsUiState.Success -> if (uiState.hasNoData) {
            EmptyState(
                title = stringResource(R.string.reports_empty_title),
                message = stringResource(R.string.reports_empty_message),
                icon = Icons.Outlined.Insights,
                actionText = stringResource(R.string.reports_empty_action),
                onAction = onOpenWallets,
                modifier = modifier.fillMaxSize(),
            )
        } else {
            ReportContent(
                state = uiState,
                onSelectPeriodType = onSelectPeriodType,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod,
                onSelectCurrency = onSelectCurrency,
                listState = listState,
                headerContent = headerContent,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ReportContent(
    state: ReportsUiState.Success,
    onSelectPeriodType: (ReportPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onSelectCurrency: (String) -> Unit,
    listState: LazyListState,
    headerContent: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val report = state.report
    val spacing = FinanceTheme.spacing
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag(ReportsTestTags.LIST),
        contentPadding = PaddingValues(start = spacing.screenHorizontal, end = spacing.screenHorizontal, bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item(key = "period") {
            PeriodPicker(
                state = state,
                onSelectPeriodType = onSelectPeriodType,
                onPreviousPeriod = onPreviousPeriod,
                onNextPeriod = onNextPeriod,
            )
        }
        if (report.availableCurrencies.size > 1) {
            item(key = "currency") { CurrencyPicker(report, onSelectCurrency) }
        }
        item(key = "net_worth") { NetWorthCard(report) }
        if (headerContent != null) {
            item(key = "header") { headerContent() }
        }
        if (!report.hasActivity) {
            item(key = "no_activity") {
                FinanceCard(style = FinanceCardStyle.Outlined) {
                    Text(
                        stringResource(R.string.reports_no_activity),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item(key = "metrics") { MetricsGrid(report, state.today) }
        item(key = "income_expenses") { IncomeVsExpensesCard(report) }
        item(key = "categories") { ExpenseDistributionCard(report) }
        item(key = "monthly") { MonthlySpendingCard(report) }
        item(key = "savings") { SavingsGrowthCard(report) }
        item(key = "savings_rate") { SavingsRateCard(report) }
        item(key = "accounts") { AccountDistributionCard(report) }
        item(key = "budgets") { BudgetCard(report) }
    }
}

// region Period and currency

private val PeriodTypes = listOf(
    ReportPeriodType.WEEK to R.string.reports_period_week,
    ReportPeriodType.MONTH to R.string.reports_period_month,
    ReportPeriodType.QUARTER to R.string.reports_period_quarter,
    ReportPeriodType.YEAR to R.string.reports_period_year,
    ReportPeriodType.CUSTOM to R.string.reports_period_custom,
)

@Composable
private fun PeriodPicker(
    state: ReportsUiState.Success,
    onSelectPeriodType: (ReportPeriodType) -> Unit,
    onPreviousPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
) {
    val period = state.report.period
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
            items(PeriodTypes, key = { it.first.name }) { (type, label) ->
                FilterChip(
                    selected = period.type == type,
                    onClick = { onSelectPeriodType(type) },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.testTag(ReportsTestTags.periodType(type)),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPreviousPeriod, modifier = Modifier.testTag(ReportsTestTags.PERIOD_PREVIOUS)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.reports_period_previous))
            }
            Text(
                text = ReportsFormat.periodTitle(period),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .testTag(ReportsTestTags.PERIOD_TITLE)
                    .semantics { heading() },
            )
            if (period.type == ReportPeriodType.CUSTOM) {
                IconButton(onClick = { onSelectPeriodType(ReportPeriodType.CUSTOM) }) {
                    Icon(Icons.Outlined.EditCalendar, contentDescription = stringResource(R.string.reports_period_edit_custom))
                }
            }
            IconButton(
                onClick = onNextPeriod,
                enabled = state.canGoForward,
                modifier = Modifier.testTag(ReportsTestTags.PERIOD_NEXT),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.reports_period_next))
            }
        }
    }
}

@Composable
private fun CurrencyPicker(report: FinancialReport, onSelectCurrency: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
            items(report.availableCurrencies, key = { it }) { code ->
                FilterChip(
                    selected = code == report.currencyCode,
                    onClick = { onSelectCurrency(code) },
                    label = { Text(code) },
                    modifier = Modifier.testTag(ReportsTestTags.currency(code)),
                )
            }
        }
        Text(
            stringResource(R.string.reports_currency_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportRangeDialog(
    initialStart: LocalDate,
    initialEnd: LocalDate,
    today: LocalDate,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val todayMillis = today.toPickerMillis()
    val selectable = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart.coerceAtMost(today).toPickerMillis(),
        initialSelectedEndDateMillis = initialEnd.toPickerMillis(),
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
            ) { Text(stringResource(R.string.reports_custom_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.reports_custom_cancel)) }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.reports_custom_title),
                    modifier = Modifier.padding(start = FinanceTheme.spacing.xl, top = FinanceTheme.spacing.lg),
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

// The Material date picker works in UTC milliseconds at midnight; dates stay calendar days.
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickerMillisToDate(millis: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))

// endregion

// region Metrics

@Composable
private fun NetWorthCard(report: FinancialReport) {
    val change = report.metrics.monthlyChange
    FinanceCard(style = FinanceCardStyle.Highlighted, modifier = Modifier.testTag(ReportsTestTags.NET_WORTH)) {
        Text(stringResource(R.string.metric_net_worth), style = MaterialTheme.typography.labelLarge)
        Text(
            ReportsFormat.money(report.metrics.netWorth, report.currencyCode),
            style = FinanceTheme.textStyles.amountLarge,
        )
        Text(
            stringResource(R.string.metric_net_worth_as_of, ReportsFormat.range(report.asOf, report.asOf)),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(FinanceTheme.spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.metric_monthly_change) + ": ",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                ReportsFormat.signedMoney(change.amount, report.currencyCode) +
                    (change.percent?.let { " (${ReportsFormat.signedPercent(it)})" } ?: ""),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.testTag(ReportsTestTags.metric("monthly_change")),
            )
        }
        Text(
            stringResource(R.string.metric_in_month, ReportsFormat.month(change.month)),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun MetricsGrid(report: FinancialReport, today: LocalDate) {
    val m = report.metrics
    val savingsRate = m.savingsRate
    val currency = report.currencyCode
    val colors = FinanceTheme.colors
    val noPrevious = stringResource(R.string.metric_no_previous)
    fun change(current: Long, previous: Long): String? =
        AnalyticsCalculator.percentOf(current - previous, previous)
            ?.let { ReportsFormat.signedPercent(it) }

    val tiles = listOf(
        MetricTileData(
            key = "income",
            label = stringResource(R.string.metric_total_income),
            value = ReportsFormat.money(m.totalIncome, currency),
            caption = change(m.totalIncome, m.previousTotals.income)
                ?.let { stringResource(R.string.metric_vs_previous, it) } ?: noPrevious,
            valueColor = colors.incomeContent,
        ),
        MetricTileData(
            key = "expenses",
            label = stringResource(R.string.metric_total_expenses),
            value = ReportsFormat.money(m.totalExpenses, currency),
            caption = change(m.totalExpenses, m.previousTotals.expenses)
                ?.let { stringResource(R.string.metric_vs_previous, it) } ?: noPrevious,
            valueColor = colors.expenseContent,
        ),
        MetricTileData(
            key = "net_savings",
            label = stringResource(R.string.metric_net_savings),
            value = ReportsFormat.signedMoney(m.netSavings, currency),
            caption = change(m.netSavings, m.previousTotals.netSavings)
                ?.let { stringResource(R.string.metric_vs_previous, it) } ?: noPrevious,
            valueColor = if (m.netSavings < 0) colors.expenseContent else colors.incomeContent,
        ),
        MetricTileData(
            key = "savings_rate",
            label = stringResource(R.string.metric_savings_rate),
            value = ReportsFormat.percent(savingsRate),
            caption = stringResource(if (savingsRate == null) R.string.metric_no_income else R.string.metric_of_income),
            valueColor = when {
                savingsRate == null -> null
                savingsRate.signum() < 0 -> colors.expenseContent
                else -> colors.incomeContent
            },
        ),
        MetricTileData(
            key = "average_daily",
            label = stringResource(R.string.metric_average_daily),
            value = ReportsFormat.money(m.averageDailySpending, currency),
            caption = stringResource(R.string.metric_over_days, report.period.elapsedDays(today).toInt()),
        ),
        MetricTileData(
            key = "top_category",
            label = stringResource(R.string.metric_top_category),
            value = m.highestSpendingCategory?.categoryName ?: stringResource(R.string.metric_none),
            caption = m.highestSpendingCategory?.let {
                ReportsFormat.money(it.amount, currency) + " · " + ReportsFormat.percent(it.percent)
            } ?: "",
        ),
        MetricTileData(
            key = "best_month",
            label = stringResource(R.string.metric_best_month),
            value = m.bestSavingMonth?.let { ReportsFormat.month(it.month) } ?: stringResource(R.string.metric_none),
            caption = m.bestSavingMonth?.let { ReportsFormat.signedMoney(it.totals.netSavings, currency) } ?: "",
        ),
        MetricTileData(
            key = "monthly_change_tile",
            label = stringResource(R.string.metric_monthly_change),
            value = ReportsFormat.signedMoney(m.monthlyChange.amount, currency),
            caption = ReportsFormat.signedPercent(m.monthlyChange.percent) + " · " + ReportsFormat.shortMonth(m.monthlyChange.month),
            valueColor = when {
                m.monthlyChange.amount < 0 -> colors.expenseContent
                m.monthlyChange.amount > 0 -> colors.incomeContent
                else -> null
            },
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
                row.forEach { tile -> MetricTile(tile, Modifier.weight(1f)) }
            }
        }
    }
}

private data class MetricTileData(
    val key: String,
    val label: String,
    val value: String,
    val caption: String,
    val valueColor: Color? = null,
)

@Composable
private fun MetricTile(data: MetricTileData, modifier: Modifier = Modifier) {
    FinanceCard(
        modifier = modifier.testTag(ReportsTestTags.metric(data.key)),
        contentPadding = PaddingValues(FinanceTheme.spacing.lg),
    ) {
        Text(
            data.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            data.value,
            style = FinanceTheme.textStyles.amountMedium,
            color = data.valueColor ?: MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            data.caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// endregion

// region Charts

@Composable
private fun ChartCard(
    title: String,
    tag: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    FinanceCard(modifier = Modifier.testTag(tag).animateContentSize()) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(FinanceTheme.spacing.md))
        content()
    }
}

/** The line under a chart that describes the tapped value, or the whole period when nothing is tapped. */
@Composable
private fun DetailLine(tag: String, title: String, lines: List<Pair<String, Color?>>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = FinanceTheme.spacing.md)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(FinanceTheme.spacing.md)
            .testTag(ReportsTestTags.detail(tag)),
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        lines.forEach { (text, color) ->
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Legend(items: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.lg)) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Spacer(Modifier.size(FinanceTheme.spacing.xs))
                Text(label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** Tapped index per chart, reset when the period or currency changes. */
@Composable
private fun rememberSelection(report: FinancialReport) =
    rememberSaveable(report.period.start.toEpochDay(), report.period.end.toEpochDay(), report.currencyCode) {
        mutableStateOf<Int?>(null)
    }

@Composable
private fun IncomeVsExpensesCard(report: FinancialReport) {
    val colors = FinanceTheme.colors
    var selected by rememberSelection(report)
    val currency = report.currencyCode
    val groups = report.buckets.map {
        BarGroup(ReportsFormat.bucketLabel(it), listOf(it.totals.income, it.totals.expenses))
    }
    val title = stringResource(R.string.chart_income_vs_expenses)
    ChartCard(title = title, tag = ReportsTestTags.CHART_INCOME_EXPENSES) {
        Legend(listOf(stringResource(R.string.legend_income) to colors.income, stringResource(R.string.legend_expenses) to colors.expense))
        Spacer(Modifier.height(FinanceTheme.spacing.sm))
        BarChart(
            groups = groups,
            seriesColors = listOf(colors.income, colors.expense),
            selectedIndex = selected,
            onSelect = { selected = if (selected == it) null else it },
            description = stringResource(R.string.chart_desc_bars, title, groups.size),
            modifier = Modifier.testTag(ReportsTestTags.plot(ReportsTestTags.CHART_INCOME_EXPENSES)),
        )
        val bucket = selected?.let { report.buckets.getOrNull(it) }
        val totals = bucket?.totals ?: CashFlowTotals(report.metrics.totalIncome, report.metrics.totalExpenses)
        DetailLine(
            tag = ReportsTestTags.CHART_INCOME_EXPENSES,
            title = bucket?.let { ReportsFormat.bucketTitle(it) } ?: stringResource(R.string.detail_total),
            lines = listOf(
                stringResource(R.string.detail_income, ReportsFormat.money(totals.income, currency)) to colors.incomeContent,
                stringResource(R.string.detail_expenses, ReportsFormat.money(totals.expenses, currency)) to colors.expenseContent,
                stringResource(R.string.detail_net, ReportsFormat.signedMoney(totals.netSavings, currency)) to null,
            ),
        )
    }
}

private data class Entry(val name: String, val amount: Long, val percent: BigDecimal, val count: Int)

/** Largest five categories, the rest folded into "Other" so the donut stays readable. */
private const val MAX_SLICES = 5

@Composable
private fun ExpenseDistributionCard(report: FinancialReport) {
    var selected by rememberSelection(report)
    val currency = report.currencyCode
    val other = stringResource(R.string.chart_other)
    val categories = report.expenseByCategory
    val entries = if (categories.size <= MAX_SLICES + 1) {
        categories.map { Entry(it.categoryName, it.amount, it.percent, it.count) }
    } else {
        val rest = categories.drop(MAX_SLICES)
        categories.take(MAX_SLICES).map { Entry(it.categoryName, it.amount, it.percent, it.count) } +
            Entry(other, rest.sumOf { it.amount }, rest.fold(BigDecimal.ZERO) { a, c -> a + c.percent }, rest.sumOf { it.count })
    }
    val title = stringResource(R.string.chart_expense_distribution)
    ChartCard(title = title, tag = ReportsTestTags.CHART_CATEGORIES) {
        if (entries.isEmpty()) {
            NoChartData()
            return@ChartCard
        }
        val slices = entries.mapIndexed { i, e -> DonutSlice(e.amount, CategoricalPalette[i % CategoricalPalette.size]) }
        val focus = selected?.let { entries.getOrNull(it) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(
                slices = slices,
                selectedIndex = selected,
                onSelect = { selected = if (selected == it) null else it },
                description = stringResource(R.string.chart_desc_donut, title, slices.size),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        focus?.name ?: stringResource(R.string.detail_total),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ReportsFormat.compact(focus?.amount ?: report.metrics.totalExpenses, currency),
                        style = FinanceTheme.textStyles.amountMedium,
                    )
                    if (focus != null) {
                        Text(ReportsFormat.percent(focus.percent), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.height(FinanceTheme.spacing.md))
        entries.forEachIndexed { i, entry ->
            LegendRow(
                color = slices[i].color,
                name = entry.name,
                value = ReportsFormat.money(entry.amount, currency),
                trailing = ReportsFormat.percent(entry.percent),
                selected = selected == i,
                onClick = { selected = if (selected == i) null else i },
            )
        }
        focus?.let {
            DetailLine(
                tag = ReportsTestTags.CHART_CATEGORIES,
                title = it.name,
                lines = listOf(
                    stringResource(R.string.detail_spent, ReportsFormat.money(it.amount, currency)) to null,
                    stringResource(R.string.detail_transactions, it.count) to null,
                ),
            )
        }
    }
}

@Composable
private fun LegendRow(
    color: Color,
    name: String,
    value: String,
    trailing: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = FinanceTheme.spacing.xs, horizontal = FinanceTheme.spacing.xs),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(FinanceTheme.spacing.sm))
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = FinanceTheme.textStyles.amountSmall)
        Spacer(Modifier.size(FinanceTheme.spacing.sm))
        Text(
            trailing,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = FinanceTheme.spacing.xs),
        )
    }
}

@Composable
private fun NoChartData() {
    Text(
        stringResource(R.string.reports_chart_no_data),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = FinanceTheme.spacing.lg),
    )
}

@Composable
private fun MonthlySpendingCard(report: FinancialReport) {
    val colors = FinanceTheme.colors
    var selected by rememberSelection(report)
    val currency = report.currencyCode
    val months = report.monthlyTrend
    val title = stringResource(R.string.chart_monthly_spending)
    ChartCard(title = title, tag = ReportsTestTags.CHART_MONTHLY) {
        BarChart(
            groups = months.map { BarGroup(ReportsFormat.shortMonth(it.month), listOf(it.totals.expenses)) },
            seriesColors = listOf(colors.expense),
            selectedIndex = selected,
            onSelect = { selected = if (selected == it) null else it },
            description = stringResource(R.string.chart_desc_bars, title, months.size),
        )
        val month = (selected?.let { months.getOrNull(it) }) ?: months.lastOrNull()
        if (month != null) {
            val index = months.indexOf(month)
            val before = months.getOrNull(index - 1)?.totals?.expenses
            val change = before?.let {
                AnalyticsCalculator.percentOf(month.totals.expenses - it, it)
            }
            DetailLine(
                tag = ReportsTestTags.CHART_MONTHLY,
                title = ReportsFormat.month(month.month),
                lines = listOfNotNull(
                    stringResource(R.string.detail_spent, ReportsFormat.money(month.totals.expenses, currency)) to colors.expenseContent,
                    change?.let { stringResource(R.string.metric_vs_previous, ReportsFormat.signedPercent(it)) to null },
                ),
            )
        }
    }
}

@Composable
private fun SavingsGrowthCard(report: FinancialReport) {
    val primary = MaterialTheme.colorScheme.primary
    var selected by rememberSelection(report)
    val currency = report.currencyCode
    val title = stringResource(R.string.chart_savings_growth)
    ChartCard(title = title, tag = ReportsTestTags.CHART_SAVINGS, subtitle = stringResource(R.string.chart_savings_growth_hint)) {
        LineChart(
            values = report.buckets.map { it.cumulativeSavings },
            labels = report.buckets.map { ReportsFormat.bucketLabel(it) },
            color = primary,
            selectedIndex = selected,
            onSelect = { selected = if (selected == it) null else it },
            description = stringResource(R.string.chart_desc_bars, title, report.buckets.size),
        )
        val bucket = selected?.let { report.buckets.getOrNull(it) } ?: report.buckets.lastOrNull()
        if (bucket != null) {
            DetailLine(
                tag = ReportsTestTags.CHART_SAVINGS,
                title = ReportsFormat.bucketTitle(bucket),
                lines = listOf(
                    stringResource(R.string.detail_saved_so_far, ReportsFormat.signedMoney(bucket.cumulativeSavings, currency)) to null,
                    stringResource(R.string.detail_net, ReportsFormat.signedMoney(bucket.totals.netSavings, currency)) to null,
                ),
            )
        }
    }
}

@Composable
private fun SavingsRateCard(report: FinancialReport) {
    val colors = FinanceTheme.colors
    var selected by rememberSelection(report)
    val months = report.monthlyTrend
    val title = stringResource(R.string.chart_savings_rate)
    ChartCard(title = title, tag = ReportsTestTags.CHART_SAVINGS_RATE) {
        BarChart(
            // Tenths of a percent, so one-decimal rates draw exactly.
            groups = months.map {
                BarGroup(ReportsFormat.shortMonth(it.month), listOf(it.savingsRate?.movePointRight(1)?.toLong() ?: 0L))
            },
            seriesColors = listOf(colors.income),
            negativeColor = colors.expense,
            selectedIndex = selected,
            onSelect = { selected = if (selected == it) null else it },
            description = stringResource(R.string.chart_desc_bars, title, months.size),
        )
        val month = (selected?.let { months.getOrNull(it) }) ?: months.lastOrNull()
        if (month != null) {
            DetailLine(
                tag = ReportsTestTags.CHART_SAVINGS_RATE,
                title = ReportsFormat.month(month.month),
                lines = listOf(
                    (
                        month.savingsRate?.let { stringResource(R.string.detail_rate, ReportsFormat.percent(it)) }
                            ?: stringResource(R.string.metric_no_income)
                        ) to null,
                    stringResource(R.string.detail_net, ReportsFormat.signedMoney(month.totals.netSavings, report.currencyCode)) to null,
                ),
            )
        }
    }
}

@Composable
private fun AccountDistributionCard(report: FinancialReport) {
    var selected by rememberSelection(report)
    val currency = report.currencyCode
    val accounts = report.accountBalances
    val title = stringResource(R.string.chart_account_distribution)
    ChartCard(title = title, tag = ReportsTestTags.CHART_ACCOUNTS) {
        if (accounts.isEmpty()) {
            NoChartData()
            return@ChartCard
        }
        val slices = accounts.map { DonutSlice(it.balance, Color(it.colorArgb.toInt())) }
        val focus = selected?.let { accounts.getOrNull(it) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(
                slices = slices,
                selectedIndex = selected,
                onSelect = { selected = if (selected == it) null else it },
                description = stringResource(R.string.chart_desc_donut, title, slices.size),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        focus?.name ?: stringResource(R.string.metric_net_worth),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ReportsFormat.compact(focus?.balance ?: report.metrics.netWorth, currency),
                        style = FinanceTheme.textStyles.amountMedium,
                    )
                }
            }
        }
        Spacer(Modifier.height(FinanceTheme.spacing.md))
        accounts.forEachIndexed { i, account ->
            LegendRow(
                color = slices[i].color,
                name = account.name,
                value = ReportsFormat.money(account.balance, currency),
                trailing = ReportsFormat.percent(account.percent),
                selected = selected == i,
                onClick = { selected = if (selected == i) null else i },
            )
        }
        focus?.let {
            DetailLine(
                tag = ReportsTestTags.CHART_ACCOUNTS,
                title = it.name,
                lines = listOf(
                    ReportsFormat.money(it.balance, currency) to null,
                    stringResource(R.string.detail_share, ReportsFormat.percent(it.percent)) to null,
                ),
            )
        }
    }
}

@Composable
private fun BudgetCard(report: FinancialReport) {
    ChartCard(
        title = stringResource(R.string.chart_budget_consumption, ReportsFormat.month(report.budgetMonth)),
        tag = ReportsTestTags.CHART_BUDGETS,
    ) {
        if (report.budgets.isEmpty()) {
            Text(
                stringResource(R.string.chart_budget_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@ChartCard
        }
        Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
            report.budgets.forEach { BudgetRow(it, report.currencyCode) }
        }
    }
}

@Composable
private fun BudgetRow(budget: BudgetConsumption, currency: String) {
    val colors = FinanceTheme.colors
    val fraction = budget.percentUsed.toFloat() / 100f
    val animated = rememberGrowAnimation(budget)
    val color = when {
        budget.isOverBudget -> colors.expense
        fraction >= 0.8f -> colors.warning
        else -> colors.income
    }
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(budget.categoryName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(ReportsFormat.percent(budget.percentUsed), style = MaterialTheme.typography.labelLarge, color = color)
        }
        LinearProgressIndicator(
            progress = { (fraction * animated).coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
        )
        Text(
            stringResource(R.string.budget_spent_of, ReportsFormat.money(budget.spent, currency), ReportsFormat.money(budget.limit, currency)) +
                " · " +
                if (budget.isOverBudget) {
                    stringResource(R.string.budget_over, ReportsFormat.money(-budget.remaining, currency))
                } else {
                    stringResource(R.string.budget_left, ReportsFormat.money(budget.remaining, currency))
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// endregion
