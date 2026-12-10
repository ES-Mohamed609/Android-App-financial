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
- `core:database` — `accounts` table (`FinanceDatabase` v1). The schema is exported to `core/database/schemas` and must be committed; CI fails if it drifts.
- `core:data` — `OfflineAccountRepository`, mapping Room rows to models.
- `feature:wallets` — `WalletsViewModel` and the Wallets screen, account details and editor sheets. `app` wires it into the Wallets tab through `AppContainer`.

### Preserving history

Archiving is the normal way to remove an account: it sets `is_active = 0` and `archived_at`, hides the account from the total balance, and keeps every record. Deleting is only allowed when `AccountHistoryChecker` reports no history. Any future table that references an account (transactions, transfers, goal contributions) must:

1. declare its foreign key with `onDelete = ForeignKey.RESTRICT`,
2. register an `AccountHistorySource` in `AppContainer`, and
3. extend `AccountDao.observeAccountsWithBalance` so the balance includes its movements.

Once an account has history its currency can no longer be changed. Room migrations are required for every schema change; destructive fallback is intentionally not enabled.
