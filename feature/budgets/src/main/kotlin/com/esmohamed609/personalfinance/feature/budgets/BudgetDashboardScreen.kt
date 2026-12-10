package com.esmohamed609.personalfinance.feature.budgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.model.account.Money
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlert
import com.esmohamed609.personalfinance.core.model.budget.BudgetAlertLevel
import com.esmohamed609.personalfinance.core.model.budget.BudgetMonthOverview
import com.esmohamed609.personalfinance.core.model.budget.BudgetTotals
import com.esmohamed609.personalfinance.core.model.budget.CategoryBudgetStatus
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Test tags for the budget screens. */
object BudgetTestTags {
    const val DASHBOARD = "budget_dashboard"
    const val ADD = "budget_add"
    const val MONTH_LABEL = "budget_month_label"
    const val PREVIOUS_MONTH = "budget_previous_month"
    const val NEXT_MONTH = "budget_next_month"
    const val READ_ONLY = "budget_read_only"
    const val ALERTS = "budget_alerts"
    const val AMOUNT = "budget_amount"
    const val SAVE = "budget_save"
    const val DELETE = "budget_delete"
    const val SUMMARY_CARD = "budget_summary_card"
    fun overview(currency: String) = "budget_overview_$currency"
    fun item(categoryId: Long) = "budget_item_$categoryId"
    fun progress(categoryId: Long) = "budget_progress_$categoryId"
    fun alert(categoryId: Long) = "budget_alert_$categoryId"
    fun categoryOption(categoryId: Long) = "budget_category_option_$categoryId"
    fun currencyOption(code: String) = "budget_currency_option_$code"
}

/**
 * The Budget Dashboard with its editor sheet, delete dialog and Undo snackbar. Fits inside a parent
 * Scaffold that supplies the top bar.
 */
@Composable
fun BudgetRoute(viewModel: BudgetViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val deletion = message.deletion
        val text = when (message.kind) {
            BudgetMessage.Kind.SAVED -> context.getString(R.string.budget_message_saved, message.name)
            BudgetMessage.Kind.DELETED -> context.getString(R.string.budget_message_deleted, message.name)
        }
        val result = snackbarHostState.showSnackbar(
            message = text,
            actionLabel = if (deletion != null) context.getString(R.string.budget_message_undo) else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && deletion != null) viewModel.undoDelete(deletion)
    }

    BudgetDashboardScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onPreviousMonth = viewModel::showPreviousMonth,
        onNextMonth = viewModel::showNextMonth,
        onAddBudget = { viewModel.startCreate() },
        onBudgetClick = viewModel::startEdit,
        onRetry = viewModel::retry,
        modifier = modifier,
    )

    overlay.editor?.let { editor ->
        BudgetEditorSheet(
            state = editor,
            onSelectCategory = viewModel::selectCategory,
            onAmountChange = viewModel::onAmountChange,
            onCurrencyChange = viewModel::onCurrencyChange,
            onSave = viewModel::save,
            onDelete = viewModel::requestDeleteFromEditor,
            onDismissRequest = viewModel::closeEditor,
        )
    }
    overlay.pendingDelete?.let { status ->
        DeleteBudgetDialog(
            categoryName = status.category.name,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::cancelDelete,
        )
    }
}

@Composable
fun BudgetDashboardScreen(
    uiState: BudgetUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddBudget: () -> Unit,
    onBudgetClick: (CategoryBudgetStatus) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag(BudgetTestTags.DASHBOARD),
    ) {
        when (uiState) {
            BudgetUiState.Loading -> LoadingState(
                message = stringResource(R.string.budgets_loading),
                modifier = Modifier.fillMaxSize(),
            )
            BudgetUiState.Error -> ErrorState(
                title = stringResource(R.string.budgets_error_title),
                message = stringResource(R.string.budgets_error_message),
                onRetry = onRetry,
                modifier = Modifier.fillMaxSize(),
            )
            is BudgetUiState.Success -> {
                DashboardContent(
                    overview = uiState.overview,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onAddBudget = onAddBudget,
                    onBudgetClick = onBudgetClick,
                )
                val overview = uiState.overview
                if (overview.isEditable && overview.items.isNotEmpty() && overview.availableCategories.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = onAddBudget,
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.budgets_add)) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(FinanceTheme.spacing.lg)
                            .testTag(BudgetTestTags.ADD),
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(FinanceTheme.spacing.lg),
        )
    }
}

@Composable
private fun DashboardContent(
    overview: BudgetMonthOverview,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onAddBudget: () -> Unit,
    onBudgetClick: (CategoryBudgetStatus) -> Unit,
) {
    val spacing = FinanceTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = spacing.screenHorizontal, end = spacing.screenHorizontal, top = spacing.sm, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(key = "month") {
            MonthSwitcher(
                month = overview.month,
                canGoForward = !overview.isCurrentMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
            )
        }
        if (!overview.isEditable) {
            item(key = "readOnly") { ReadOnlyNotice() }
        }
        if (overview.items.isEmpty()) {
            item(key = "empty") {
                if (overview.isEditable) {
                    EmptyState(
                        title = stringResource(R.string.budgets_empty_title),
                        message = stringResource(R.string.budgets_empty_message),
                        icon = Icons.Outlined.Savings,
                        actionText = stringResource(R.string.budgets_add),
                        onAction = onAddBudget,
                        modifier = Modifier.testTag(BudgetTestTags.ADD),
                    )
                } else {
                    EmptyState(
                        title = stringResource(R.string.budgets_empty_past_title),
                        message = stringResource(R.string.budgets_empty_past_message, overview.month.label()),
                        icon = Icons.Outlined.Savings,
                    )
                }
            }
            return@LazyColumn
        }
        items(overview.totals, key = { "total_${it.currencyCode}" }) { totals ->
            OverviewCard(totals = totals, overview = overview)
        }
        if (overview.alerts.isNotEmpty()) {
            item(key = "alerts") { AlertsCard(overview.alerts) }
        }
        item(key = "categoriesHeader") {
            Text(
                stringResource(R.string.budgets_categories_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = spacing.sm),
            )
        }
        items(overview.items, key = { "item_${it.category.id}" }) { status ->
            CategoryBudgetCard(
                status = status,
                onClick = if (overview.isEditable) ({ onBudgetClick(status) }) else null,
            )
        }
    }
}

internal fun YearMonth.label(locale: Locale = Locale.getDefault()): String =
    format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))

@Composable
private fun MonthSwitcher(month: YearMonth, canGoForward: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onPrevious, modifier = Modifier.testTag(BudgetTestTags.PREVIOUS_MONTH)) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.budgets_previous_month))
        }
        Text(
            month.label(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag(BudgetTestTags.MONTH_LABEL),
        )
        IconButton(
            onClick = onNext,
            enabled = canGoForward,
            modifier = Modifier.testTag(BudgetTestTags.NEXT_MONTH),
        ) {
            Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.budgets_next_month))
        }
    }
}

@Composable
private fun ReadOnlyNotice() {
    FinanceCard(style = FinanceCardStyle.Outlined, modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.READ_ONLY)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md)) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.budgets_past_read_only),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OverviewCard(totals: BudgetTotals, overview: BudgetMonthOverview) {
    val spacing = FinanceTheme.spacing
    FinanceCard(
        style = FinanceCardStyle.Highlighted,
        modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.overview(totals.currencyCode)),
    ) {
        Text(
            if (overview.isCurrentMonth) {
                stringResource(R.string.budgets_overview_label)
            } else {
                stringResource(R.string.budgets_overview_label_past, overview.month.label())
            },
            style = MaterialTheme.typography.labelLarge,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(Money.format(totals.spent, totals.currencyCode), style = FinanceTheme.textStyles.amountLarge)
            Text(
                stringResource(R.string.budgets_of_limit, Money.format(totals.limit, totals.currencyCode)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = spacing.xs),
            )
        }
        BudgetProgressBar(
            progress = totals.progress,
            level = totals.alertLevel,
            height = 14.dp,
            trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            modifier = Modifier.padding(vertical = spacing.xs),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(remainingText(totals.remaining, totals.currencyCode), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.budgets_percent_used, totals.percentUsed), style = MaterialTheme.typography.titleSmall)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComparisonLabel(totals.changeFromPrevious, totals.previousSpent)
            if (overview.isCurrentMonth) {
                Text(
                    pluralStringResource(R.plurals.budgets_days_left, overview.daysLeft, overview.daysLeft),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun remainingText(remaining: Long, currencyCode: String): String =
    if (remaining >= 0) {
        stringResource(R.string.budgets_remaining, Money.format(remaining, currencyCode))
    } else {
        stringResource(R.string.budgets_over, Money.format(-remaining, currencyCode))
    }

/** "12% more than last month", with an arrow. More spending is shown in the expense color. */
@Composable
private fun ComparisonLabel(change: Int?, previousSpent: Long) {
    val (text, icon, color) = when {
        previousSpent <= 0L -> Triple(stringResource(R.string.budgets_vs_last_month_none), null, MaterialTheme.colorScheme.onSurfaceVariant)
        change == null || change == 0 -> Triple(stringResource(R.string.budgets_vs_last_month_same), null, MaterialTheme.colorScheme.onSurfaceVariant)
        change > 0 -> Triple(stringResource(R.string.budgets_vs_last_month_up, change), Icons.Outlined.ArrowUpward, FinanceTheme.colors.expenseContent)
        else -> Triple(stringResource(R.string.budgets_vs_last_month_down, abs(change)), Icons.Outlined.ArrowDownward, FinanceTheme.colors.incomeContent)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

@Composable
private fun AlertsCard(alerts: List<BudgetAlert>) {
    val spacing = FinanceTheme.spacing
    // Slides in once when alerts first appear.
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(visibleState = visibility, enter = fadeIn() + slideInVertically { it / 3 }) {
        FinanceCard(modifier = Modifier.fillMaxWidth().testTag(BudgetTestTags.ALERTS)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = FinanceTheme.colors.warningContent)
                Text(stringResource(R.string.budgets_alerts_title), style = MaterialTheme.typography.titleMedium)
            }
            alerts.forEach { alert -> AlertRow(alert) }
        }
    }
}

@Composable
private fun AlertRow(alert: BudgetAlert) {
    val container: Color
    val content: Color
    when (alert.level) {
        BudgetAlertLevel.HALF -> {
            container = MaterialTheme.colorScheme.primaryContainer
            content = MaterialTheme.colorScheme.onPrimaryContainer
        }
        BudgetAlertLevel.THREE_QUARTERS -> {
            container = FinanceTheme.colors.warningContainer
            content = FinanceTheme.colors.onWarningContainer
        }
        BudgetAlertLevel.NINETY, BudgetAlertLevel.EXCEEDED -> {
            container = FinanceTheme.colors.expenseContainer
            content = FinanceTheme.colors.onExpenseContainer
        }
    }
    val title = when (alert.level) {
        BudgetAlertLevel.HALF -> stringResource(R.string.budgets_alert_half, alert.category.name)
        BudgetAlertLevel.THREE_QUARTERS -> stringResource(R.string.budgets_alert_three_quarters, alert.category.name)
        BudgetAlertLevel.NINETY -> stringResource(R.string.budgets_alert_ninety, alert.category.name)
        BudgetAlertLevel.EXCEEDED -> stringResource(R.string.budgets_alert_exceeded, alert.category.name)
    }
    val detail = if (alert.remaining >= 0) {
        stringResource(R.string.budgets_alert_left, Money.format(alert.remaining, alert.currencyCode))
    } else {
        stringResource(R.string.budgets_alert_over, Money.format(-alert.remaining, alert.currencyCode))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, MaterialTheme.shapes.medium)
            .padding(horizontal = FinanceTheme.spacing.md, vertical = FinanceTheme.spacing.sm)
            .testTag(BudgetTestTags.alert(alert.category.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(levelColor(alert.level), CircleShape))
        Spacer(Modifier.width(FinanceTheme.spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = content)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
        }
        Text("${alert.percentUsed}%", style = MaterialTheme.typography.titleSmall, color = content)
    }
}

@Composable
internal fun CategoryBudgetCard(status: CategoryBudgetStatus, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val spacing = FinanceTheme.spacing
    FinanceCard(
        modifier = modifier.fillMaxWidth().testTag(BudgetTestTags.item(status.category.id)),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(status.category, status.alertLevel)
            Spacer(Modifier.width(spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    if (status.category.isArchived) {
                        stringResource(R.string.budgets_archived, status.category.name)
                    } else {
                        status.category.name
                    },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.budgets_spent_of,
                        Money.format(status.spent, status.currencyCode),
                        Money.format(status.limit, status.currencyCode),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                "${status.percentUsed}%",
                style = MaterialTheme.typography.titleMedium,
                color = levelContentColor(status.alertLevel),
            )
        }
        BudgetProgressBar(
            progress = status.progress,
            level = status.alertLevel,
            modifier = Modifier.padding(vertical = spacing.xs).testTag(BudgetTestTags.progress(status.category.id)),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                remainingText(status.remaining, status.currencyCode),
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.remaining < 0) FinanceTheme.colors.expenseContent else MaterialTheme.colorScheme.onSurface,
            )
            val previousLimit = status.previousLimit
            Text(
                if (previousLimit != null) {
                    stringResource(
                        R.string.budgets_last_month_with_limit,
                        Money.format(status.previousSpent, status.currencyCode),
                        Money.format(previousLimit, status.currencyCode),
                    )
                } else {
                    stringResource(R.string.budgets_last_month, Money.format(status.previousSpent, status.currencyCode))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ComparisonLabel(status.changeFromPrevious, status.previousSpent)
    }
}

/**
 * A compact card for another screen (Reports or Home): the month's total progress and a link to
 * the full dashboard.
 */
@Composable
fun BudgetSummaryCard(uiState: BudgetUiState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val overview = (uiState as? BudgetUiState.Success)?.overview
    FinanceCard(modifier = modifier.fillMaxWidth().testTag(BudgetTestTags.SUMMARY_CARD), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
            Icon(Icons.Outlined.Savings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.budgets_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            FinanceTextButton(text = stringResource(R.string.budgets_open_dashboard), onClick = onOpen)
        }
        val totals = overview?.totals?.firstOrNull()
        if (totals == null) {
            Text(
                stringResource(R.string.budgets_summary_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(
                    R.string.budgets_spent_of,
                    Money.format(totals.spent, totals.currencyCode),
                    Money.format(totals.limit, totals.currencyCode),
                ),
                style = FinanceTheme.textStyles.amountMedium,
            )
            BudgetProgressBar(progress = totals.progress, level = totals.alertLevel, showThresholds = false)
            Text(
                remainingText(totals.remaining, totals.currencyCode) + " · " +
                    stringResource(R.string.budgets_percent_used, totals.percentUsed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
