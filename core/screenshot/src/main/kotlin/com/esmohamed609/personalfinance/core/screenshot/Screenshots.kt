package com.esmohamed609.personalfinance.core.screenshot

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File

/**
 * Screenshot tests render real screens on the JVM (Robolectric native graphics) and save one PNG per
 * screen and theme to `build/screenshots/<feature>/<screen>_<light|dark>.png` at the repository root.
 *
 * A screenshot test class:
 * - runs with `ParameterizedRobolectricTestRunner` over [ScreenshotTheme.parameters],
 * - is annotated `@GraphicsMode(GraphicsMode.Mode.NATIVE)` and `@Config(qualifiers = PHONE)`,
 * - calls [screenshot] (or [setScreenshotContent] + [saveScreenshot] when it needs to tap first).
 */
enum class ScreenshotTheme(val isDark: Boolean, val fileSuffix: String) {
    LIGHT(isDark = false, fileSuffix = "light"),
    DARK(isDark = true, fileSuffix = "dark"),
    ;

    companion object {
        /** Use as the `@Parameters` source of a screenshot test. */
        fun parameters(): List<Array<Any>> = entries.map { arrayOf<Any>(it) }
    }
}

/** A typical phone: 411 x 891 dp at xxhdpi (about 1233 x 2673 px). */
const val PHONE = "w411dp-h891dp-xxhdpi"

/** How long animations (sheets sliding in, dialogs fading in) get before the capture. */
private const val SETTLE_MILLIS = 2_000L

/**
 * Shows [content] in the app theme on a full-screen background. The test clock is paused so infinite
 * animations such as progress spinners don't stop the test from settling; call [saveScreenshot] next.
 */
fun ComposeContentTestRule.setScreenshotContent(
    theme: ScreenshotTheme,
    content: @Composable () -> Unit,
) {
    mainClock.autoAdvance = false
    setContent {
        FinanceManagerTheme(darkTheme = theme.isDark) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                content()
            }
        }
    }
    mainClock.advanceTimeBy(SETTLE_MILLIS)
}

/** Lets animations finish, then saves the whole screen, dialogs and sheets included. */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeContentTestRule.saveScreenshot(feature: String, name: String, theme: ScreenshotTheme) {
    mainClock.advanceTimeBy(SETTLE_MILLIS)
    waitForIdle()
    val root = System.getProperty("screenshots.dir") ?: "build/screenshots"
    val file = File(root, "$feature/${name}_${theme.fileSuffix}.png")
    file.parentFile?.mkdirs()
    captureScreenRoboImage(file)
}

/** Renders [content] and saves it as one screenshot. */
fun ComposeContentTestRule.screenshot(
    feature: String,
    name: String,
    theme: ScreenshotTheme,
    content: @Composable () -> Unit,
) {
    setScreenshotContent(theme, content)
    saveScreenshot(feature, name, theme)
}
