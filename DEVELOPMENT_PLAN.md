# Development Plan

This plan describes future product implementation. The repository currently contains only the Android project and architecture foundation.

## Foundation (current)

- Native Android app using Kotlin, Jetpack Compose, Clean Architecture, and MVVM boundaries.
- Modular Gradle setup, centralized dependency catalog, Compose theme wrapper, and navigation destination primitive.
- Room and Preferences DataStore dependencies isolated in dedicated core modules.
- No feature screens, finance data, or synchronization behavior has been implemented.

## Implementation sequence

1. **Define product and domain rules** — confirm currencies, account types, transaction semantics, privacy requirements, and backup expectations; add domain models and repository contracts in `core:model` and `core:domain`.
2. **Build local persistence** — add Room entities/DAOs and migrations in `core:database`; use DataStore for small user preferences; define a single source of truth behind repositories in `core:data`.
3. **Implement first vertical feature** — add a real feature module, ViewModel state/events, and Compose UI; register its actual start destination through `core:navigation`.
4. **Add reliable offline workflows** — ensure reads are local-first, writes persist locally, and expose explicit loading/error/empty states; add synchronization only after a remote backend and conflict policy are defined.
5. **Validate quality and privacy** — add unit, migration, and UI tests; review backup/encryption decisions and sensitive-data handling before release.

## Working agreements

- Keep UI dependent on domain contracts, not on Room or DataStore.
- Keep repository interfaces in the domain layer and implementations in the data layer.
- Add modules when they have real code; avoid placeholder feature modules and demo screens.
- Record schema changes with Room migrations and test them.
