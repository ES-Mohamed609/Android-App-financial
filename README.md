# Personal Finance Manager

Native Android personal finance app foundation built with Kotlin and Jetpack Compose. The project is initialized for a modular Clean Architecture + MVVM approach; it does not yet contain finance features or sample screens.

## Technology decision

Kotlin + Jetpack Compose is selected over Flutter because this project targets Android only and benefits from direct Android platform integration, AndroidX libraries, and a first-class offline persistence stack. See [TECH_STACK.md](TECH_STACK.md) for the comparison and selected versions.

## Project layout

- `app/` — Android application entry point and composition root.
- `core/common/`, `core/model/`, `core/domain/`, `core/data/` — shared code and Clean Architecture boundaries.
- `core/database/`, `core/datastore/` — local persistence foundations (Room and Preferences DataStore).
- `core/designsystem/`, `core/navigation/` — Compose theme and navigation primitives.
- `gradle/libs.versions.toml` — centralized plugin and dependency versions.

Feature modules and their screens are intentionally deferred until implementing real user workflows.

## Build

Open the project in Android Studio or run:

```shell
./gradlew assembleDebug
```

On Windows, use `gradlew.bat assembleDebug`. Android SDK Platform 35 and JDK 17 or newer are required.

## Screenshots

Every screen is rendered on the JVM (Robolectric native graphics + Roborazzi) in light and dark mode
as part of the normal unit tests:

```shell
./gradlew testDebugUnitTest
```

The PNGs land in `build/screenshots/<feature>/<screen>_<light|dark>.png`, and CI uploads that folder
as the `screenshots` artifact on every run. Current folders: `1-design-system`, `2-navigation`,
`3-wallets`, `4-income`, `5-expenses`, `6-transfers`, `7-goals`.

To add a feature's screens:

1. Add `testImplementation(project(":core:screenshot"))` to the feature module.
2. Copy one of the existing `*Screenshots` tests (for example
   `feature/wallets/src/test/.../WalletsScreenshots.kt`): a `ParameterizedRobolectricTestRunner`
   class over `ScreenshotTheme.parameters()`, annotated `@GraphicsMode(GraphicsMode.Mode.NATIVE)`
   and `@Config(qualifiers = PHONE)`.
3. Give it the next folder number (`5-<feature>`) and one test per screen, sheet, dialog and
   empty/loading/error state, each calling `composeRule.screenshot(FEATURE, "NN-name", theme) { ... }`.
   Sheets and dialogs are captured too: render the screen, then the sheet, in the same block.

## Architecture and next steps

Read [ARCHITECTURE.md](ARCHITECTURE.md) for module responsibilities and offline-first boundaries, and [DEVELOPMENT_PLAN.md](DEVELOPMENT_PLAN.md) for the staged implementation roadmap. The app currently launches into an intentionally empty themed content area; no fake dashboard or finance behavior is included.
