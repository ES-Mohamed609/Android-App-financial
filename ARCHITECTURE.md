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

Removing a custom source that has income archives it: it disappears from the form but stays on past income and in filters. Built-in sources can't be removed or renamed.


## Budgets

Monthly spending limits per expense category, built-in or custom. The Budget Dashboard is a full screen (`SecondaryDestination.BUDGETS`, route `budgets`) opened from a budget card on the Reports tab; Reports stays selected in the bottom bar while it is open.

- `core:model` — `BudgetPlan` (one version of a category's limit), `BudgetPeriod`, `BudgetAlertLevel` (50, 75, 90, 100%), and the dashboard types `BudgetMonthOverview`, `CategoryBudgetStatus`, `BudgetTotals`, `BudgetAlert`.
- `core:domain` — `BudgetRepository`, `BudgetCalculator` (pure math) and `BudgetUseCases`: observe a month, save, delete and undo. `BudgetClock.observeToday()` re-emits after each local midnight, so an open dashboard rolls into a new month by itself.
- `core:database` — `budgets` table (auto-migrated). `BudgetDao.observeSpending` sums the `expenses` table per category and currency.
- `core:data` — `OfflineBudgetRepository`.
- `feature:budgets` — `BudgetViewModel`, the dashboard, editor sheet, delete dialog and `BudgetSummaryCard` for other screens.

Rules:

1. **Periods** are calendar months in the device's current time zone. Expense dates are stored as local days, so a month is the inclusive range of its first to last day (leap years and 28 to 31 day months included).
2. **Spending** is the sum of persisted expenses only. Transfers and savings deposits or withdrawals live in their own tables, so they never count. Only expenses in the budget's currency count toward it.
3. **Versions.** A budget applies from the month it was set until the next version for that category. Creating, editing or deleting only changes the current month onward: edits write a version for this month, and deleting a budget that existed before this month writes a removal marker. Past months are read-only and keep the limit they really had, so the previous month comparison stays honest.
4. **Thresholds** are compared exactly in minor units (`spent * 100 >= limit * threshold`). The percentage shown is rounded down, so 100% only appears once the budget is really reached.
5. **Alerts** are in-app: an Alerts card on the dashboard lists every category at 50% or more, most severe first, and progress bars turn amber at 75% and rose at 90%. No system notifications are sent.
6. The category foreign key cascades. A budget is a plan, not history, so it never blocks removing an unused custom category; categories with expenses are archived and keep their budget.
