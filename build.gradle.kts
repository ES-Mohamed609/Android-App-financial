plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// Screenshot tests (see core/screenshot) write PNGs of every screen, in light and dark, to
// build/screenshots/<feature>/ at the repository root. CI uploads that folder as an artifact.
subprojects {
    tasks.withType<Test>().configureEach {
        systemProperty("roborazzi.test.record", "true")
        systemProperty(
            "screenshots.dir",
            rootProject.layout.buildDirectory.dir("screenshots").get().asFile.absolutePath,
        )
    }
}
