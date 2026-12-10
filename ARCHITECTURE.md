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

## Savings goals

Savings goals live in the Goals tab. Rules: `docs/financial-rules.md`, rule 10.

- `core:model` — `SavingsGoal` (target in `Long` minor units, start and optional target date, `GoalIcon`, color, `GoalStatus`), `SavingsMovement`, `SavingsGoalProgress`, `CompletionEstimate`, `SavingsOverview`. `AccountType.SAVINGS_FUND` marks the hidden account that holds a goal's money (`isUserSelectable = false`).
- `core:domain` — `SavingsRepository` and `SavingsUseCases`: save goal (creates its fund account), deposit and withdraw (`MoveSavingsUseCase`, through `TransferEngine` with a savings `TransferPurpose`), archive, restore, guarded delete, overview and details. `SavingsCalculator` is the pure progress, estimate and status math.
- `core:database` — `savings_goals` (`FinanceDatabase` v5, auto-migrated from v4). No balance is stored; `SavingsDao` reads it from the ledger and reads history from `transfers`.
- `core:data` — `OfflineSavingsRepository`; goal and fund account are written in one transaction.
- `core:designsystem` — `AnimatedProgressBar` and `AnimatedProgressRing`, reusable animated progress indicators.
- `feature:goals` — `GoalsViewModel`, the goals list with totals, the details sheet with history, the goal editor, the deposit/withdraw sheet, and the one-shot completion celebration.

Fund accounts are filtered out of `ObserveAccountsOverviewUseCase`, so Wallets, its total and every account picker ignore them, and income, expenses and plain transfers refuse them.
