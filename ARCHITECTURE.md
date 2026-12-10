# Architecture

## Principles

Use Clean Architecture to keep presentation, business rules, and persistence replaceable. MVVM is the presentation pattern: a future screen observes immutable UI state from a ViewModel and sends user actions to it. This repository establishes module boundaries but does not yet implement feature ViewModels, repositories, or finance logic.

## Dependency direction

```text
app -> feature modules (added with real features) -> core:domain -> core:model
                                               core:data -> core:domain
                                               core:data -> core:database / core:datastore
app -> core:designsystem / core:navigation
```

Shared utilities may live in `core:common`; domain and model code should remain independent of Android UI and storage frameworks.

## Module responsibilities

| Module | Responsibility |
|---|---|
| `app` | Android application, startup, and dependency composition |
| `core:common` | Small, genuinely cross-cutting primitives |
| `core:model` | Domain-facing finance types as they are introduced |
| `core:domain` | Use cases and repository contracts |
| `core:data` | Repository implementations and coordination of local sources |
| `core:database` | Room database, entities, DAOs, and migrations |
| `core:datastore` | Preferences DataStore for small settings |
| `core:designsystem` | Shared Compose theme and reusable visual foundations |
| `core:navigation` | Destination/navigation primitives shared by future features |

Feature-specific UI and ViewModels belong in `feature:*` modules created when those workflows are implemented. Avoid making `app` depend directly on storage internals.

## Offline-first data flow

Room is intended to be the source of truth for structured finance records; repositories should expose observable local data and persist local writes before any optional remote synchronization. DataStore is for small preferences, not transaction records. No sync engine, remote API, encryption policy, or persistence schema exists yet; those decisions require product/backend requirements and explicit threat modeling.

## Navigation

`core:navigation` supplies a destination contract and controller extension. The navigation dependency is configured, but no start destination or graph is registered until a real feature screen exists. The app entry point intentionally contains no placeholder screen.

## Accounts

Accounts (wallets) are the first persisted feature.

- `core:model` — `Account`, `AccountType` (Cash, Bank account, Vodafone Cash, InstaPay, Savings account, Custom), icons, colors and `Money` helpers. Amounts are `Long` minor units of the account's currency.
- `core:domain` — `AccountRepository` contract and use cases: create/edit with validation, archive, restore, and a guarded delete.
- `core:database` — `accounts` table (added in `FinanceDatabase` v1). The schema is exported to `core/database/schemas` and must be committed; CI fails if it drifts.
- `core:data` — `OfflineAccountRepository`, mapping Room rows to models.
- `feature:wallets` — `WalletsViewModel` and the Wallets screen, account details and editor sheets. `app` wires it into the Wallets tab through `AppContainer`.

### Preserving history

Archiving is the normal way to remove an account: it sets `is_active = 0` and `archived_at`, hides the account from the total balance, and keeps every record. Deleting is only allowed when `AccountHistoryChecker` reports no history. Any future table that references an account (transactions, transfers, goal contributions) must:

1. declare its foreign key with `onDelete = ForeignKey.RESTRICT`,
2. register an `AccountHistorySource` in `AppContainer`, and
3. extend `AccountDao.observeAccountsWithBalance` so the balance includes its movements.

Once an account has history its currency can no longer be changed. Room migrations are required for every schema change; destructive fallback is intentionally not enabled.

## Income

Income is the first record type that references an account. It lives in the Activity tab.

- `core:model` — `Income` (positive `Long` minor units, account currency, `LocalDate`), `IncomeCategory` with the built-in `DefaultIncomeCategory` set (Salary, Freelancing, Teaching, Projects, Gifts, Other Income), and the `IncomeFilter` / `IncomeSummary` types. In the UI a category is called a "source".
- `core:domain` — `IncomeRepository` and use cases: save with validation (`IncomeAmount` parses amounts strictly), delete with exact-record undo, custom categories (add, rename, remove), and `IncomeCalculator`, the pure filter and summary math (overflow-checked `Long` sums, `BigDecimal` half-up rounding for averages and percentages). `IncomeAccountHistorySource` makes accounts with income archive-only.
- `core:database` — `income_categories` and `incomes` tables (`FinanceDatabase` v2, auto-migrated from v1). Both foreign keys use `RESTRICT`. Built-in categories are seeded with `INSERT OR IGNORE` on every open. `AccountDao.observeAccountsWithBalance` adds each account's income to its opening balance in SQL.
- `core:data` — `OfflineIncomeRepository`.
- `feature:income` — `IncomeViewModel`, the income list (search, date/source/account filters, summary), the full-screen income form and the source manager.
- `feature:transfers` — `TransfersViewModel`, the transfer history, the transfer form (source, destination, amount, date, notes, balance preview) and the details sheet with edit, delete and undo. Opened from Wallets. All money movement goes through `core:domain` `TransferEngine`; the rules are in [docs/financial-rules.md](docs/financial-rules.md).

Removing a custom source that has income archives it: it disappears from the form but stays on past income and in filters. Built-in sources can't be removed or renamed.


## Expenses and the Activity list

Expenses mirror income and share its rules (positive `Long` minor units in the account's currency, no future dates, archive-only accounts and categories once used, exact-record Undo).

- `core:model` — `Expense` (with `Necessity`: ESSENTIAL or OPTIONAL, and an optional `receiptUri`), `ExpenseCategory` with the built-in `DefaultExpenseCategory` set (Food, Transportation, Shopping, Bills, Education, Entertainment, Health, Family, Subscriptions, Other; each suggests a necessity). `core.model.transaction` holds the combined list types: `TransactionKind` (INCOME, EXPENSE, TRANSFER, SAVINGS), `TransactionItem`, `TransactionFilter` and `SpendingSummary`.
- `core:domain` — `ExpenseRepository`, `ReceiptStore` and `ExpenseUseCases` (validated save, delete/restore, custom categories, receipt import). `TransactionCalculator` merges income and expenses, filters them and computes the spending summary. **Only `TransactionKind.EXPENSE` counts as spending and only `INCOME` as earnings**, so transfers and savings movements can appear in the list without ever changing a total. `ObserveActivityUseCase` feeds the Activity tab.
- `core:database` — `expense_categories` and `expenses` (`FinanceDatabase` v3, auto-migrated from v2). Both foreign keys use `RESTRICT`. Every row in `expenses` is real spending: transfers and savings live in their own tables. `AccountDao.observeAccountsWithBalance` subtracts each account's expenses in SQL.
- `core:data` — `OfflineExpenseRepository` and `FileReceiptStore`, which copies a picked image into `files/receipts/` and stores its `file:` URI. `FinanceApplication` prunes receipt files no expense references on start, so replaced or discarded receipts don't pile up and Undo never loses a photo.
- `feature:expense` — `ExpenseViewModel`, the full-screen expense form (amount, category, essential/optional, account with an overdraft warning, date, description, notes, receipt photo via the system photo picker), the category manager and `ExpenseOverlays`.
- `feature:activity` — `ActivityViewModel` and the Activity tab: one list of income and expenses with search, type (all, expenses, essential, optional, income), date, category and account filters, the spending summary and a details sheet with Edit and Delete. It doesn't own any form: `app` hosts `IncomeOverlays` and `ExpenseOverlays` next to it and connects them through `ActivityActions`.

Expenses may take an account below zero (cards and overdrafts exist); the form warns before saving instead of blocking.

## Home dashboard

The Home tab summarizes everything already recorded, for a calendar month or a custom date range.

- `core:model` — `DashboardPeriod` (month or custom range, with `previous()` for comparisons), `DashboardEntry` (one movement of kind INCOME, EXPENSE or TRANSFER), `BudgetUsage`, `GoalProgress` and the `DashboardSummary` the screen renders.
- `core:domain` — `DashboardCalculator` (pure, exact `Long` sums, half-up percentages) and `ObserveDashboardUseCase`, which combines account balances with every registered source for the selected period.
- Extension points — each feature plugs in without the dashboard re-implementing its rules: a `DashboardEntrySource` per record type (income and expenses today; transfers next), a `BudgetUsageSource` and a `SavingsGoalsSource` (both `None` until those features exist). Register them in `AppContainer.dashboardUseCases`.
- `core:datastore` — `PrivacySettingsStore` persists the hide-balances choice in the shared settings DataStore.
- `feature:home` — `HomeViewModel` and the dashboard UI: animated counters that always settle on the exact value, animated cash-flow chart and progress bars, pull to refresh, and a two-column layout from 600dp.

Rules the figures follow:

1. Total balance = sum of active account balances in the primary currency (the one the Wallets totals list first). Currencies are never added together; other currencies are listed separately.
2. Savings accounts are part of the total balance once. Total savings is that part, never added on top.
3. Income and expenses come only from income and expense records. Transfers, including savings deposits and withdrawals, are neither.
4. Savings rate = (income − expenses) / income, rounded half up; shown as "—" when there is no income.

`DashboardDatabaseTest` (core:data) and `HomeDashboardDatabaseTest` (app) seed Room and compare the summary and the rendered screen with independent SQL sums.

## Budgets

Monthly spending limits per expense category, built-in or custom. The Budget Dashboard is a full screen (`SecondaryDestination.BUDGETS`, route `budgets`) opened from a budget card on the Reports tab; Reports stays selected in the bottom bar while it is open.

- `core:model` — `BudgetPlan` (one version of a category's limit), `BudgetPeriod`, `BudgetAlertLevel` (50, 75, 90, 100%), and the dashboard types `BudgetMonthOverview`, `CategoryBudgetStatus`, `BudgetTotals`, `BudgetAlert`.
- `core:domain` — `BudgetRepository`, `BudgetCalculator` (pure math) and `BudgetUseCases`: observe a month, save, delete and undo. `BudgetClock.observeToday()` re-emits after each local midnight, so an open dashboard rolls into a new month by itself.
- `core:database` — `budgets` table (auto-migrated). `BudgetDao.observeSpending` sums the `expenses` table per category and currency.
- `core:data` — `OfflineBudgetRepository`.
- `feature:budgets` — `BudgetViewModel`, the dashboard, editor sheet, delete dialog and `BudgetSummaryCard` for other screens.
- Home reads the same numbers through `BudgetDashboardSource`, registered as the dashboard's `BudgetUsageSource` in `AppContainer`.

Rules:

1. **Periods** are calendar months in the device's current time zone. Expense dates are stored as local days, so a month is the inclusive range of its first to last day (leap years and 28 to 31 day months included).
2. **Spending** is the sum of persisted expenses only. Transfers and savings deposits or withdrawals live in their own tables, so they never count. Only expenses in the budget's currency count toward it.
3. **Versions.** A budget applies from the month it was set until the next version for that category. Creating, editing or deleting only changes the current month onward: edits write a version for this month, and deleting a budget that existed before this month writes a removal marker. Past months are read-only and keep the limit they really had, so the previous month comparison stays honest.
4. **Thresholds** are compared exactly in minor units (`spent * 100 >= limit * threshold`). The percentage shown is rounded down, so 100% only appears once the budget is really reached.
5. **Alerts** are in-app: an Alerts card on the dashboard lists every category at 50% or more, most severe first, and progress bars turn amber at 75% and rose at 90%. No system notifications are sent.
6. The category foreign key cascades. A budget is a plan, not history, so it never blocks removing an unused custom category; categories with expenses are archived and keep their budget.
