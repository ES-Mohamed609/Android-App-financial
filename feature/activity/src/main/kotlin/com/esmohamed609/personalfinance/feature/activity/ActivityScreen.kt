package com.esmohamed609.personalfinance.feature.activity

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityCategories
import com.esmohamed609.personalfinance.core.domain.transaction.ActivityListResult
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.expense.Expense
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.Income
import com.esmohamed609.personalfinance.core.model.transaction.SpendingSummary
import com.esmohamed609.personalfinance.core.model.transaction.TransactionFilter
import com.esmohamed609.personalfinance.core.model.transaction.TransactionItem
import com.esmohamed609.personalfinance.core.model.transaction.TransactionKind
import com.esmohamed609.personalfinance.core.model.transaction.TransactionTypeFilter
import java.time.LocalDate

/** Test tags for the Activity screen. */
object ActivityTestTags {
    const val LIST = "activity_list"
    const val SEARCH = "activity_search"
    const val SUMMARY = "activity_summary"
    const val SUMMARY_SPENT = "activity_summary_spent"
    const val SUMMARY_EARNED = "activity_summary_earned"
    const val SUMMARY_NET = "activity_summary_net"
    const val ADD_EXPENSE = "activity_add_expense"
    const val ADD_INCOME = "activity_add_income"
    const val FILTER_TYPE = "activity_filter_type"
    const val FILTER_DATE = "activity_filter_date"
    const val FILTER_CATEGORY = "activity_filter_category"
    const val FILTER_ACCOUNT = "activity_filter_account"
    const val FILTER_CLEAR = "activity_filter_clear"
    fun item(item: TransactionItem) = "activity_item_${item.kind.name}_${item.id}"
}

/**
 * Hooks into the income and expense forms, which live in their own features. The Activity tab
 * hosts their overlays next to this screen and passes these through.
 */
class ActivityActions(
    val onAddExpense: (accountId: Long?, categoryId: Long?) -> Unit,
    val onAddIncome: (accountId: Long?) -> Unit,
    val onEditExpense: (Expense) -> Unit,
    val onEditIncome: (Income) -> Unit,
    val onDeleteExpense: (Long) -> Unit,
    val onDeleteIncome: (Long) -> Unit,
    val onOpenWallets: () -> Unit,
)

/**
 * Combined income and expense list with search, filters, a spending summary and transaction
 * details. Fits inside a parent Scaffold that supplies the top bar.
 *
 * @param snackbarHostState shared with the income and expense overlays so all messages appear in
 * one place.
 */
@Composable
fun ActivityRoute(
    viewModel: ActivityViewModel,
    actions: ActivityActions,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accountList.collectAsStateWithLifecycle()

    ActivityScreen(
        uiState = uiState,
        filter = filter,
        categories = categories,
        accounts = accounts,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::onQueryChange,
        onOpenFilter = viewModel::openFilter,
        onClearFilters = viewModel::clearFilters,
        onAddExpense = { actions.onAddExpense(viewModel.prefillAccountId(), viewModel.prefillExpenseCategoryId()) },
        onAddIncome = { actions.onAddIncome(viewModel.prefillAccountId()) },
        onItemClick = { viewModel.openDetails(it.key) },
        onOpenWallets = actions.onOpenWallets,
        onRetry = viewModel::retry,
        modifier = modifier,
    )

    val success = uiState as? ActivityUiState.Success
    val today = success?.result?.today ?: LocalDate.now()
    when (overlay.filterSheet) {
        ActivityFilterSheet.TYPE -> TypeFilterSheet(
            selected = filter.type,
            onSelect = viewModel::selectType,
            onDismissRequest = viewModel::closeFilter,
        )
        ActivityFilterSheet.DATE -> DateFilterSheet(
            selected = filter.datePreset,
            onSelect = viewModel::selectDatePreset,
            onDismissRequest = viewModel::closeFilter,
        )
        ActivityFilterSheet.CATEGORY -> CategoryFilterSheet(
            categories = categories,
            type = filter.type,
            selected = filter.categoryKeys,
            onToggle = viewModel::toggleCategoryFilter,
            onClear = viewModel::clearCategoryFilter,
            onDismissRequest = viewModel::closeFilter,
        )
        ActivityFilterSheet.ACCOUNT -> AccountFilterSheet(
            accounts = accounts,
            selected = filter.accountIds,
            onToggle = viewModel::toggleAccountFilter,
            onClear = viewModel::clearAccountFilter,
            onDismissRequest = viewModel::closeFilter,
        )
        null -> Unit
    }
    if (overlay.showCustomRangePicker) {
        CustomRangeDialog(
            initial = filter.customRange,
            today = today,
            onConfirm = viewModel::setCustomRange,
            onDismissRequest = viewModel::closeCustomRange,
        )
    }

    // Details follow the live list, so an edit shows at once and a delete closes them.
    val details = overlay.detailsKey?.let { key -> success?.result?.items?.firstOrNull { it.key == key } }
    if (details != null) {
        TransactionDetailsSheet(
            item = details,
            today = today,
            showReceiptFullScreen = overlay.showReceiptFullScreen,
            onShowReceipt = viewModel::showReceipt,
            onEdit = {
                viewModel.closeDetails()
                details.expense?.let(actions.onEditExpense)
                details.income?.let(actions.onEditIncome)
            },
            onDelete = {
                viewModel.closeDetails()
                when (details.kind) {
                    TransactionKind.EXPENSE -> actions.onDeleteExpense(details.id)
                    TransactionKind.INCOME -> actions.onDeleteIncome(details.id)
                    TransactionKind.TRANSFER, TransactionKind.SAVINGS -> Unit
                }
            },
            onDismissRequest = viewModel::closeDetails,
        )
    }
}

/** Stateless Activity list, for previews, tests and screenshots. */
@Composable
fun ActivityScreen(
    uiState: ActivityUiState,
    filter: TransactionFilter,
    categories: ActivityCategories,
    accounts: List<AccountWithBalance>,
    onQueryChange: (String) -> Unit,
    onOpenFilter: (ActivityFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onItemClick: (TransactionItem) -> Unit,
    onOpenWallets: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            ActivityUiState.Loading -> LoadingState(
                message = stringResource(R.string.activity_loading),
                modifier = Modifier.align(Alignment.Center),
            )
            ActivityUiState.Error -> ErrorState(
                title = stringResource(R.string.activity_error_title),
                message = stringResource(R.string.activity_error_message),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            is ActivityUiState.Success -> when {
                !uiState.result.hasAnyTransaction && !uiState.hasActiveAccounts -> EmptyState(
                    title = stringResource(R.string.activity_no_accounts_title),
                    message = stringResource(R.string.activity_no_accounts_message),
                    icon = Icons.Outlined.AccountBalanceWallet,
                    actionText = stringResource(R.string.activity_no_accounts_action),
                    onAction = onOpenWallets,
                    modifier = Modifier.align(Alignment.Center),
                )
                !uiState.result.hasAnyTransaction -> {
                    EmptyState(
                        title = stringResource(R.string.activity_empty_title),
                        message = stringResource(R.string.activity_empty_message),
                        icon = Icons.Outlined.ReceiptLong,
                        actionText = stringResource(R.string.activity_add_expense),
                        onAction = onAddExpense,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    AddButtons(onAddExpense, onAddIncome, Modifier.align(Alignment.BottomEnd))
                }
                else -> {
                    TransactionList(
                        result = uiState.result,
                        filter = filter,
                        categories = categories,
                        accounts = accounts,
                        onQueryChange = onQueryChange,
                        onOpenFilter = onOpenFilter,
                        onClearFilters = onClearFilters,
                        onItemClick = onItemClick,
                    )
                    if (uiState.hasActiveAccounts) {
                        AddButtons(onAddExpense, onAddIncome, Modifier.align(Alignment.BottomEnd))
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 136.dp),
        )
    }
}

@Composable
private fun AddButtons(onAddExpense: () -> Unit, onAddIncome: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(FinanceTheme.spacing.lg),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
    ) {
        SmallFloatingActionButton(
            onClick = onAddIncome,
            containerColor = FinanceTheme.colors.incomeContainer,
            contentColor = FinanceTheme.colors.onIncomeContainer,
            modifier = Modifier.testTag(ActivityTestTags.ADD_INCOME),
        ) {
            Icon(Icons.Outlined.TrendingUp, contentDescription = stringResource(R.string.activity_add_income))
        }
        ExtendedFloatingActionButton(
            onClick = onAddExpense,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.activity_add_expense)) },
            modifier = Modifier.testTag(ActivityTestTags.ADD_EXPENSE),
        )
    }
}

@Composable
private fun TransactionList(
    result: ActivityListResult,
    filter: TransactionFilter,
    categories: ActivityCategories,
    accounts: List<AccountWithBalance>,
    onQueryChange: (String) -> Unit,
    onOpenFilter: (ActivityFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
    onItemClick: (TransactionItem) -> Unit,
) {
    val spacing = FinanceTheme.spacing
    val groups = remember(result.items) { result.items.groupBy { it.date } }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(ActivityTestTags.LIST),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.sm,
            bottom = 168.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(key = "search") { SearchField(query = filter.query, onQueryChange = onQueryChange) }
        item(key = "filters") {
            FilterBar(
                filter = filter,
                today = result.today,
                categories = categories,
                accounts = accounts,
                onOpenFilter = onOpenFilter,
                onClearFilters = onClearFilters,
            )
        }
        if (result.items.isEmpty()) {
            item(key = "no_results") {
                EmptyState(
                    title = stringResource(R.string.activity_no_results_title),
                    message = stringResource(R.string.activity_no_results_message),
                    icon = Icons.Outlined.SearchOff,
                    actionText = stringResource(R.string.activity_clear_filters),
                    onAction = onClearFilters,
                )
            }
        } else {
            item(key = "summary") {
                SpendingSummaryCard(summary = result.summary, type = filter.type, filtered = filter.isActive)
            }
            groups.forEach { (date, dayItems) ->
                item(key = "date_$date") { DateHeader(date = date, today = result.today) }
                items(dayItems, key = { "${it.kind.name}_${it.id}" }) { item ->
                    TransactionRow(item = item, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    FinanceTextField(
        value = query,
        onValueChange = onQueryChange,
        label = stringResource(R.string.activity_search),
        placeholder = stringResource(R.string.activity_search_placeholder),
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.activity_search_clear))
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ActivityTestTags.SEARCH),
    )
}

@Composable
private fun FilterBar(
    filter: TransactionFilter,
    today: LocalDate,
    categories: ActivityCategories,
    accounts: List<AccountWithBalance>,
    onOpenFilter: (ActivityFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
) {
    val typeLabel = if (filter.type == TransactionTypeFilter.ALL) {
        stringResource(R.string.filter_type)
    } else {
        stringResource(filter.type.labelRes)
    }
    val dateLabel = if (filter.datePreset == DatePreset.CUSTOM) {
        val range = filter.dateRange(today)
        stringResource(R.string.date_range_format, range.start?.formatMedium().orEmpty(), range.end?.formatMedium().orEmpty())
    } else {
        stringResource(filter.datePreset.labelRes)
    }
    val categoryLabel = when (filter.categoryKeys.size) {
        0 -> stringResource(R.string.filter_category)
        1 -> {
            val key = filter.categoryKeys.first()
            when (key.kind) {
                TransactionKind.EXPENSE -> categories.expense.firstOrNull { it.id == key.id }?.name
                TransactionKind.INCOME -> categories.income.firstOrNull { it.id == key.id }?.name
                else -> null
            } ?: stringResource(R.string.filter_category)
        }
        else -> pluralStringResource(R.plurals.filter_categories_selected, filter.categoryKeys.size, filter.categoryKeys.size)
    }
    val accountLabel = when (filter.accountIds.size) {
        0 -> stringResource(R.string.filter_account)
        1 -> accounts.firstOrNull { it.account.id in filter.accountIds }?.account?.name ?: stringResource(R.string.filter_account)
        else -> pluralStringResource(R.plurals.filter_accounts_selected, filter.accountIds.size, filter.accountIds.size)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        item {
            DropdownChip(
                label = typeLabel,
                selected = filter.type != TransactionTypeFilter.ALL,
                onClick = { onOpenFilter(ActivityFilterSheet.TYPE) },
                modifier = Modifier.testTag(ActivityTestTags.FILTER_TYPE),
            )
        }
        item {
            DropdownChip(
                label = dateLabel,
                selected = filter.datePreset != DatePreset.ALL_TIME,
                onClick = { onOpenFilter(ActivityFilterSheet.DATE) },
                modifier = Modifier.testTag(ActivityTestTags.FILTER_DATE),
            )
        }
        item {
            DropdownChip(
                label = categoryLabel,
                selected = filter.categoryKeys.isNotEmpty(),
                onClick = { onOpenFilter(ActivityFilterSheet.CATEGORY) },
                modifier = Modifier.testTag(ActivityTestTags.FILTER_CATEGORY),
            )
        }
        item {
            DropdownChip(
                label = accountLabel,
                selected = filter.accountIds.isNotEmpty(),
                onClick = { onOpenFilter(ActivityFilterSheet.ACCOUNT) },
                modifier = Modifier.testTag(ActivityTestTags.FILTER_ACCOUNT),
            )
        }
        if (filter.isActive) {
            item {
                AssistChip(
                    onClick = onClearFilters,
                    label = { Text(stringResource(R.string.filter_clear)) },
                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag(ActivityTestTags.FILTER_CLEAR),
                )
            }
        }
    }
}

@Composable
private fun DropdownChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        modifier = modifier,
    )
}

/** Spending first; income and net beside it. Transfers and savings never count. */
@Composable
internal fun SpendingSummaryCard(
    summary: SpendingSummary,
    type: TransactionTypeFilter,
    filtered: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = FinanceTheme.spacing
    val currency = summary.currencyCode ?: return
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val incomeOnly = type == TransactionTypeFilter.INCOME
    val showIncome = type == TransactionTypeFilter.ALL || incomeOnly
    FinanceCard(
        style = FinanceCardStyle.Highlighted,
        modifier = modifier
            .fillMaxWidth()
            .testTag(ActivityTestTags.SUMMARY),
    ) {
        if (incomeOnly) {
            Text(
                stringResource(if (filtered) R.string.summary_earned_filtered else R.string.summary_earned),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                formatMoney(summary.earned, currency),
                style = FinanceTheme.textStyles.amountLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(ActivityTestTags.SUMMARY_EARNED),
            )
        } else {
            Text(
                stringResource(if (filtered) R.string.summary_spent_filtered else R.string.summary_spent),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                formatMoney(summary.spent, currency),
                style = FinanceTheme.textStyles.amountLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(ActivityTestTags.SUMMARY_SPENT),
            )
            Text(
                pluralStringResource(R.plurals.summary_expenses, summary.expenseCount, summary.expenseCount) + "  ·  " +
                    stringResource(R.string.summary_average, formatMoney(summary.averageExpense, currency)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (showIncome && !incomeOnly) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Figure(
                    stringResource(R.string.summary_earned),
                    formatMoney(summary.earned, currency),
                    Modifier
                        .weight(1f)
                        .testTag(ActivityTestTags.SUMMARY_EARNED),
                )
                Figure(
                    stringResource(R.string.summary_net),
                    formatNet(summary.net, currency),
                    Modifier
                        .weight(1f)
                        .testTag(ActivityTestTags.SUMMARY_NET),
                )
            }
        }

        if (!incomeOnly && summary.spent > 0) {
            HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs), color = onContainer.copy(alpha = 0.2f))
            NecessitySplit(summary = summary, currency = currency)

            HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs), color = onContainer.copy(alpha = 0.2f))
            Row(modifier = Modifier.fillMaxWidth()) {
                Figure(stringResource(R.string.summary_this_month), formatMoney(summary.thisMonthSpent, currency), Modifier.weight(1f))
                Figure(stringResource(R.string.summary_last_month), formatMoney(summary.lastMonthSpent, currency), Modifier.weight(1f))
            }
            val change = IncomeCalculator.changePercent(summary.thisMonthSpent, summary.lastMonthSpent)
            if (change != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (change != 0) {
                        Icon(
                            if (change > 0) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(spacing.xs))
                    }
                    Text(
                        when {
                            change > 0 -> stringResource(R.string.summary_change_up, change)
                            change < 0 -> stringResource(R.string.summary_change_down, -change)
                            else -> stringResource(R.string.summary_change_same)
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            if (summary.byCategory.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs), color = onContainer.copy(alpha = 0.2f))
                Text(stringResource(R.string.summary_by_category), style = MaterialTheme.typography.labelLarge)
                summary.byCategory.take(MAX_SUMMARY_CATEGORIES).forEach { share ->
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                share.categoryName,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(R.string.summary_share, share.percent, formatMoney(share.amount, currency)),
                                style = FinanceTheme.textStyles.amountSmall,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { share.percent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(MaterialTheme.shapes.extraSmall),
                            color = FinanceTheme.colors.expense,
                            trackColor = onContainer.copy(alpha = 0.12f),
                        )
                    }
                }
            }
        }

        if (summary.otherCurrencies.isNotEmpty()) {
            Text(
                stringResource(R.string.summary_other_currencies, summary.otherCurrencies.joinToString()),
                style = MaterialTheme.typography.bodySmall,
                color = onContainer.copy(alpha = 0.75f),
            )
        }
    }
}

private const val MAX_SUMMARY_CATEGORIES = 4

/** Essential vs optional spending as a two-part bar with a legend. */
@Composable
private fun NecessitySplit(summary: SpendingSummary, currency: String) {
    val essentialColor = MaterialTheme.colorScheme.primary
    val optionalColor = FinanceTheme.colors.warning
    val optionalPercent = 100 - summary.essentialPercent
    Column(verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.xs)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(MaterialTheme.shapes.extraSmall),
        ) {
            if (summary.essential > 0) {
                Box(
                    Modifier
                        .weight(summary.essential.toFloat())
                        .fillMaxSize()
                        .background(essentialColor),
                )
            }
            if (summary.optional > 0) {
                Box(
                    Modifier
                        .weight(summary.optional.toFloat())
                        .fillMaxSize()
                        .background(optionalColor),
                )
            }
        }
        LegendRow(essentialColor, stringResource(R.string.summary_essential_share, summary.essentialPercent, formatMoney(summary.essential, currency)))
        LegendRow(optionalColor, stringResource(R.string.summary_optional_share, optionalPercent, formatMoney(summary.optional, currency)))
    }
}

@Composable
private fun LegendRow(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(10.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.width(FinanceTheme.spacing.sm))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = FinanceTheme.textStyles.amountSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DateHeader(date: LocalDate, today: LocalDate) {
    val text = when (date) {
        today -> stringResource(R.string.activity_today)
        today.minusDays(1) -> stringResource(R.string.activity_yesterday)
        else -> date.formatFull()
    }
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = FinanceTheme.spacing.sm)
            .semantics { heading() },
    )
}

@Composable
private fun TransactionRow(item: TransactionItem, onClick: () -> Unit) {
    val spacing = FinanceTheme.spacing
    val accountLabel = if (item.accountIsActive) {
        item.accountName
    } else {
        stringResource(R.string.activity_archived_account, item.accountName)
    }
    val subtitle = buildList {
        add(item.categoryName)
        add(accountLabel)
        item.necessity?.let { add(stringResource(it.labelRes)) }
    }.joinToString("  ·  ")
    FinanceCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(ActivityTestTags.item(item)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TransactionAvatar(item)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.description.ifBlank { item.categoryName },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.notes.isNotBlank()) {
                    Text(
                        item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(spacing.sm))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatSigned(item),
                    style = FinanceTheme.textStyles.amountMedium,
                    color = kindColors(item.kind).content,
                    maxLines = 1,
                )
                if (item.receiptUri != null) {
                    Icon(
                        Icons.Outlined.ReceiptLong,
                        contentDescription = stringResource(R.string.activity_receipt_attached),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
