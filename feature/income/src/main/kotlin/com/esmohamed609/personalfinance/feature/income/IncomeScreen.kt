package com.esmohamed609.personalfinance.feature.income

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.domain.income.IncomeCalculator
import com.esmohamed609.personalfinance.core.domain.income.IncomeListResult
import com.esmohamed609.personalfinance.core.model.account.AccountWithBalance
import com.esmohamed609.personalfinance.core.model.income.DatePreset
import com.esmohamed609.personalfinance.core.model.income.IncomeCategory
import com.esmohamed609.personalfinance.core.model.income.IncomeDetails
import com.esmohamed609.personalfinance.core.model.income.IncomeFilter
import com.esmohamed609.personalfinance.core.model.income.IncomeSummary
import java.time.LocalDate

/** Test tags for the income screen. */
object IncomeTestTags {
    const val LIST = "income_list"
    const val SEARCH = "income_search"
    const val SUMMARY = "income_summary"
    const val SUMMARY_TOTAL = "income_summary_total"
    const val ADD_BUTTON = "income_add"
    const val FILTER_DATE = "income_filter_date"
    const val FILTER_SOURCE = "income_filter_source"
    const val FILTER_ACCOUNT = "income_filter_account"
    const val FILTER_CLEAR = "income_filter_clear"
    fun item(id: Long) = "income_item_$id"
}

/**
 * Income list with search, filters and summary, plus the form, sheets and dialogs to add, edit and
 * delete income and manage sources. Fits inside a parent Scaffold that supplies the top bar.
 *
 * @param onOpenWallets takes the user to Wallets when there is no account to receive income.
 */
@Composable
fun IncomeRoute(
    viewModel: IncomeViewModel,
    onOpenWallets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accountList.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    IncomeScreen(
        uiState = uiState,
        filter = filter,
        categories = categories,
        accounts = accounts,
        snackbarHostState = snackbarHostState,
        onQueryChange = viewModel::onQueryChange,
        onOpenFilter = viewModel::openFilter,
        onClearFilters = viewModel::clearFilters,
        onAddIncome = viewModel::startCreate,
        onIncomeClick = { viewModel.startEdit(it.income) },
        onOpenWallets = onOpenWallets,
        onRetry = viewModel::retry,
        modifier = modifier,
    )

    val today = (uiState as? IncomeUiState.Success)?.today ?: LocalDate.now()
    when (overlay.filterSheet) {
        IncomeFilterSheet.DATE -> DateFilterSheet(
            selected = filter.datePreset,
            onSelect = viewModel::selectDatePreset,
            onDismissRequest = viewModel::closeFilter,
        )
        IncomeFilterSheet.CATEGORY -> CategoryFilterSheet(
            categories = categories,
            selected = filter.categoryIds,
            onToggle = viewModel::toggleCategoryFilter,
            onClear = viewModel::clearCategoryFilter,
            onDismissRequest = viewModel::closeFilter,
        )
        IncomeFilterSheet.ACCOUNT -> AccountFilterSheet(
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

    IncomeOverlays(viewModel = viewModel, snackbarHostState = snackbarHostState)
}

/**
 * The income form, source manager, delete confirmation and snackbar messages, without the list.
 * Lets another screen, such as the combined Activity list, add, edit and delete income through
 * [viewModel] ([IncomeViewModel.startCreate], [IncomeViewModel.startEdit],
 * [IncomeViewModel.requestDeleteById]). Messages go to [snackbarHostState], which the caller shows.
 */
@Composable
fun IncomeOverlays(viewModel: IncomeViewModel, snackbarHostState: SnackbarHostState) {
    val overlay by viewModel.overlay.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val accounts by viewModel.accountList.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val today = viewModel.today()

    LaunchedEffect(overlay.message) {
        val message = overlay.message ?: return@LaunchedEffect
        viewModel.messageShown()
        val deleted = message.deleted
        val result = snackbarHostState.showSnackbar(
            message = context.getString(message.kind.textRes, message.name),
            actionLabel = if (deleted != null) context.getString(R.string.message_undo) else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && deleted != null) {
            viewModel.undoDelete(deleted)
        }
    }

    overlay.editor?.let { editor ->
        IncomeEditorDialog(
            state = editor,
            categories = categories,
            accounts = accounts,
            today = today,
            onDismissRequest = viewModel::closeEditor,
            onAmountChange = viewModel::onAmountChange,
            onAccountChange = viewModel::onAccountChange,
            onCategoryChange = viewModel::onCategoryChange,
            onAddCategory = { viewModel.startAddCategory(selectInEditor = true) },
            onManageCategories = viewModel::openCategoryManager,
            onDateChange = viewModel::onDateChange,
            onShowDatePicker = viewModel::showDatePicker,
            onDescriptionChange = viewModel::onDescriptionChange,
            onNotesChange = viewModel::onNotesChange,
            onSave = viewModel::save,
            onDelete = viewModel::requestDelete,
        )
    }

    if (overlay.showCategoryManager) {
        CategoryManagerSheet(
            categories = categories.filterNot { it.isArchived },
            onAdd = { viewModel.startAddCategory(selectInEditor = false) },
            onRename = viewModel::startRenameCategory,
            onRemove = viewModel::removeCategory,
            onDismissRequest = viewModel::closeCategoryManager,
        )
    }

    overlay.categoryDialog?.let { dialog ->
        CategoryNameDialog(
            state = dialog,
            onNameChange = viewModel::onCategoryNameChange,
            onConfirm = viewModel::saveCategory,
            onDismissRequest = viewModel::closeCategoryDialog,
        )
    }

    if (overlay.pendingDeleteId != null) {
        FinanceAlertDialog(
            title = stringResource(R.string.delete_title),
            message = stringResource(R.string.delete_message),
            confirmText = stringResource(R.string.delete_confirm),
            dismissText = stringResource(R.string.editor_cancel),
            destructive = true,
            onConfirm = viewModel::confirmDelete,
            onDismissRequest = viewModel::dismissDelete,
        )
    }
}

private val IncomeMessage.Kind.textRes: Int
    get() = when (this) {
        IncomeMessage.Kind.ADDED -> R.string.message_added
        IncomeMessage.Kind.UPDATED -> R.string.message_updated
        IncomeMessage.Kind.DELETED -> R.string.message_deleted
        IncomeMessage.Kind.RESTORE_FAILED -> R.string.message_restore_failed
        IncomeMessage.Kind.NOT_FOUND -> R.string.message_not_found
        IncomeMessage.Kind.CATEGORY_DELETED -> R.string.message_category_deleted
        IncomeMessage.Kind.CATEGORY_ARCHIVED -> R.string.message_category_archived
    }

/** Stateless income list, for previews and tests. */
@Composable
fun IncomeScreen(
    uiState: IncomeUiState,
    filter: IncomeFilter,
    categories: List<IncomeCategory>,
    accounts: List<AccountWithBalance>,
    onQueryChange: (String) -> Unit,
    onOpenFilter: (IncomeFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
    onAddIncome: () -> Unit,
    onIncomeClick: (IncomeDetails) -> Unit,
    onOpenWallets: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            IncomeUiState.Loading -> LoadingState(
                message = stringResource(R.string.income_loading),
                modifier = Modifier.align(Alignment.Center),
            )
            IncomeUiState.Error -> ErrorState(
                title = stringResource(R.string.income_error_title),
                message = stringResource(R.string.income_error_message),
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            is IncomeUiState.Success -> when {
                !uiState.result.hasAnyIncome && !uiState.hasActiveAccounts -> EmptyState(
                    title = stringResource(R.string.income_no_accounts_title),
                    message = stringResource(R.string.income_no_accounts_message),
                    icon = Icons.Outlined.AccountBalanceWallet,
                    actionText = stringResource(R.string.income_no_accounts_action),
                    onAction = onOpenWallets,
                    modifier = Modifier.align(Alignment.Center),
                )
                !uiState.result.hasAnyIncome -> EmptyState(
                    title = stringResource(R.string.income_empty_title),
                    message = stringResource(R.string.income_empty_message),
                    icon = Icons.Outlined.Savings,
                    actionText = stringResource(R.string.income_add),
                    onAction = onAddIncome,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> {
                    IncomeList(
                        result = uiState.result,
                        today = uiState.today,
                        filter = filter,
                        categories = categories,
                        accounts = accounts,
                        onQueryChange = onQueryChange,
                        onOpenFilter = onOpenFilter,
                        onClearFilters = onClearFilters,
                        onIncomeClick = onIncomeClick,
                    )
                    if (uiState.hasActiveAccounts) {
                        ExtendedFloatingActionButton(
                            onClick = onAddIncome,
                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.income_add)) },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(FinanceTheme.spacing.lg)
                                .testTag(IncomeTestTags.ADD_BUTTON),
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp),
        )
    }
}

@Composable
private fun IncomeList(
    result: IncomeListResult,
    today: LocalDate,
    filter: IncomeFilter,
    categories: List<IncomeCategory>,
    accounts: List<AccountWithBalance>,
    onQueryChange: (String) -> Unit,
    onOpenFilter: (IncomeFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
    onIncomeClick: (IncomeDetails) -> Unit,
) {
    val spacing = FinanceTheme.spacing
    val groups = remember(result.items) { result.items.groupBy { it.income.date } }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag(IncomeTestTags.LIST),
        contentPadding = PaddingValues(
            start = spacing.screenHorizontal,
            end = spacing.screenHorizontal,
            top = spacing.sm,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(key = "search") {
            SearchField(query = filter.query, onQueryChange = onQueryChange)
        }
        item(key = "filters") {
            FilterBar(
                filter = filter,
                today = today,
                categories = categories,
                accounts = accounts,
                onOpenFilter = onOpenFilter,
                onClearFilters = onClearFilters,
            )
        }
        if (result.items.isEmpty()) {
            item(key = "no_results") {
                EmptyState(
                    title = stringResource(R.string.income_no_results_title),
                    message = stringResource(R.string.income_no_results_message),
                    icon = Icons.Outlined.SearchOff,
                    actionText = stringResource(R.string.income_clear_filters),
                    onAction = onClearFilters,
                )
            }
        } else {
            item(key = "summary") {
                SummaryCard(summary = result.summary, filtered = filter.isActive)
            }
            groups.forEach { (date, dayItems) ->
                item(key = "date_$date") { DateHeader(date = date, today = today) }
                items(dayItems, key = { it.income.id }) { item ->
                    IncomeRow(item = item, onClick = { onIncomeClick(item) })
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
        label = stringResource(R.string.income_search),
        placeholder = stringResource(R.string.income_search_placeholder),
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.income_search_clear))
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(IncomeTestTags.SEARCH),
    )
}

@Composable
private fun FilterBar(
    filter: IncomeFilter,
    today: LocalDate,
    categories: List<IncomeCategory>,
    accounts: List<AccountWithBalance>,
    onOpenFilter: (IncomeFilterSheet) -> Unit,
    onClearFilters: () -> Unit,
) {
    val dateLabel = if (filter.datePreset == DatePreset.CUSTOM) {
        val range = filter.dateRange(today)
        stringResource(
            R.string.date_range_format,
            range.start?.formatMedium().orEmpty(),
            range.end?.formatMedium().orEmpty(),
        )
    } else {
        stringResource(filter.datePreset.labelRes)
    }
    val sourceLabel = when (filter.categoryIds.size) {
        0 -> stringResource(R.string.filter_source)
        1 -> categories.firstOrNull { it.id in filter.categoryIds }?.name ?: stringResource(R.string.filter_source)
        else -> pluralStringResource(R.plurals.filter_sources_selected, filter.categoryIds.size, filter.categoryIds.size)
    }
    val accountLabel = when (filter.accountIds.size) {
        0 -> stringResource(R.string.filter_account)
        1 -> accounts.firstOrNull { it.account.id in filter.accountIds }?.account?.name
            ?: stringResource(R.string.filter_account)
        else -> pluralStringResource(R.plurals.filter_accounts_selected, filter.accountIds.size, filter.accountIds.size)
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
        item {
            DropdownChip(
                label = dateLabel,
                selected = filter.datePreset != DatePreset.ALL_TIME,
                onClick = { onOpenFilter(IncomeFilterSheet.DATE) },
                modifier = Modifier.testTag(IncomeTestTags.FILTER_DATE),
            )
        }
        item {
            DropdownChip(
                label = sourceLabel,
                selected = filter.categoryIds.isNotEmpty(),
                onClick = { onOpenFilter(IncomeFilterSheet.CATEGORY) },
                modifier = Modifier.testTag(IncomeTestTags.FILTER_SOURCE),
            )
        }
        item {
            DropdownChip(
                label = accountLabel,
                selected = filter.accountIds.isNotEmpty(),
                onClick = { onOpenFilter(IncomeFilterSheet.ACCOUNT) },
                modifier = Modifier.testTag(IncomeTestTags.FILTER_ACCOUNT),
            )
        }
        if (filter.isActive) {
            item {
                AssistChip(
                    onClick = onClearFilters,
                    label = { Text(stringResource(R.string.filter_clear)) },
                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag(IncomeTestTags.FILTER_CLEAR),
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

internal val DatePreset.labelRes: Int
    get() = when (this) {
        DatePreset.ALL_TIME -> R.string.date_preset_all
        DatePreset.THIS_MONTH -> R.string.date_preset_this_month
        DatePreset.LAST_MONTH -> R.string.date_preset_last_month
        DatePreset.LAST_3_MONTHS -> R.string.date_preset_last_3_months
        DatePreset.THIS_YEAR -> R.string.date_preset_this_year
        DatePreset.CUSTOM -> R.string.date_preset_custom
    }

@Composable
internal fun SummaryCard(summary: IncomeSummary, filtered: Boolean, modifier: Modifier = Modifier) {
    val spacing = FinanceTheme.spacing
    val currency = summary.primaryCurrency ?: return
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    FinanceCard(
        style = FinanceCardStyle.Highlighted,
        modifier = modifier
            .fillMaxWidth()
            .testTag(IncomeTestTags.SUMMARY),
    ) {
        Text(
            stringResource(if (filtered) R.string.summary_filtered_total else R.string.summary_total),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            formatMoney(summary.primaryTotal, currency),
            style = FinanceTheme.textStyles.amountLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag(IncomeTestTags.SUMMARY_TOTAL),
        )
        Text(
            pluralStringResource(R.plurals.summary_entries, summary.count, summary.count) + "  ·  " +
                stringResource(R.string.summary_average, formatMoney(summary.averageMinor, currency)),
            style = MaterialTheme.typography.bodyMedium,
        )

        val others = summary.totals.drop(1)
        if (others.isNotEmpty()) {
            Text(stringResource(R.string.summary_other_currencies), style = MaterialTheme.typography.labelLarge)
            others.forEach { total ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(total.currencyCode, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(formatMoney(total.amount, total.currencyCode), style = FinanceTheme.textStyles.amountSmall)
                }
            }
            Text(
                stringResource(R.string.summary_currencies_note),
                style = MaterialTheme.typography.bodySmall,
                color = onContainer.copy(alpha = 0.75f),
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs), color = onContainer.copy(alpha = 0.2f))
        Row(modifier = Modifier.fillMaxWidth()) {
            MonthFigure(stringResource(R.string.summary_this_month), formatMoney(summary.thisMonth, currency), Modifier.weight(1f))
            MonthFigure(stringResource(R.string.summary_last_month), formatMoney(summary.lastMonth, currency), Modifier.weight(1f))
        }
        val change = IncomeCalculator.changePercent(summary.thisMonth, summary.lastMonth)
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
            Text(stringResource(R.string.summary_by_source), style = MaterialTheme.typography.labelLarge)
            summary.byCategory.take(MAX_SUMMARY_CATEGORIES).forEach { share ->
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            share.category.name,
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
                        color = FinanceTheme.colors.income,
                        trackColor = onContainer.copy(alpha = 0.12f),
                    )
                }
            }
        }
    }
}

private const val MAX_SUMMARY_CATEGORIES = 4

@Composable
private fun MonthFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = FinanceTheme.textStyles.amountSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DateHeader(date: LocalDate, today: LocalDate) {
    val text = when (date) {
        today -> stringResource(R.string.income_today)
        today.minusDays(1) -> stringResource(R.string.income_yesterday)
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
private fun IncomeRow(item: IncomeDetails, onClick: () -> Unit) {
    val spacing = FinanceTheme.spacing
    val income = item.income
    val accountLabel = if (item.accountIsActive) {
        item.accountName
    } else {
        stringResource(R.string.income_archived_account, item.accountName)
    }
    FinanceCard(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(IncomeTestTags.item(income.id)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryAvatar(item.category)
            Spacer(Modifier.width(spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    income.description.ifBlank { item.category.name },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.income_item_subtitle, item.category.name, accountLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (income.notes.isNotBlank()) {
                    Text(
                        income.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(spacing.sm))
            Text(
                formatIncome(income.amount, income.currencyCode),
                style = FinanceTheme.textStyles.amountMedium,
                color = FinanceTheme.colors.incomeContent,
                maxLines = 1,
            )
        }
    }
}
