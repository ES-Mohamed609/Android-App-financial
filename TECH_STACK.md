# Technology Stack

## Selected: Kotlin + Jetpack Compose

Kotlin with Jetpack Compose is the best fit for this Android-only, offline-first application. It offers direct access to Android lifecycle/storage APIs, first-party AndroidX architecture and persistence libraries, and avoids adding a cross-platform runtime when no iOS target has been requested.

| Consideration | Kotlin + Compose | Flutter |
|---|---|---|
| Android-only product | Native platform and AndroidX integration | Adds a cross-platform toolkit/runtime |
| Offline persistence | Room and DataStore fit Android storage conventions | Strong local database options, with additional platform/tooling layer |
| UI | Declarative Compose UI in Kotlin | Declarative UI in Dart |
| Cross-platform reuse | Android-focused | Better when iOS/other platforms are planned |
| Decision here | **Selected** | Reconsider if cross-platform delivery becomes a product requirement |

This choice does not claim that offline finance workflows are already implemented; it establishes suitable libraries and module boundaries.

## Initial dependencies

Versions are centrally managed in `gradle/libs.versions.toml`; Compose UI dependencies use the Compose BOM.

- Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle wrapper 8.9.
- Jetpack Compose BOM 2024.09.03, Activity Compose, Material 3, and lifecycle Compose/ViewModel integration.
- Navigation Compose 2.8.2 for future feature destinations.
- Kotlin Coroutines 1.9.0 for asynchronous domain/data APIs.
- Room 2.6.1 for structured local records and Preferences DataStore 1.1.1 for small settings.

The project intentionally does not add dependency injection, networking, analytics, or synchronization libraries before their use cases and requirements are defined.

## Android baseline

- Application ID: `com.esmohamed609.personalfinance`
- Minimum SDK: 26 (Android 8.0)
- Compile/target SDK: 35
- Java bytecode target: 17
