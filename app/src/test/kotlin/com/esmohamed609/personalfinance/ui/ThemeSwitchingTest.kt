package com.esmohamed609.personalfinance.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class ThemeSwitchingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val lightBackground = Color(0xFFFAF8F3)
    private val darkBackground = Color(0xFF0A1530)

    @Test
    fun themePickerShowsCurrentChoiceAndAppliesANewOne() {
        var themeMode by mutableStateOf(ThemeMode.SYSTEM)
        val saved = mutableListOf<ThemeMode>()
        composeRule.setContent {
            FinanceApp(
                themeMode = themeMode,
                onThemeModeChange = {
                    saved += it
                    themeMode = it
                },
            )
        }

        composeRule.onNodeWithTag(AppTestTags.THEME_BUTTON).performClick()
        composeRule.onNodeWithTag(AppTestTags.THEME_PICKER).assertIsDisplayed()
        composeRule.onNodeWithTag(AppTestTags.themeOption(ThemeMode.SYSTEM)).assertIsSelected()

        composeRule.selectThemeOption(ThemeMode.DARK)
        composeRule.onNodeWithTag(AppTestTags.themeOption(ThemeMode.DARK)).assertIsSelected()
        composeRule.onNodeWithTag(AppTestTags.themeOption(ThemeMode.SYSTEM)).assertIsNotSelected()

        composeRule.selectThemeOption(ThemeMode.LIGHT)
        composeRule.onNodeWithTag(AppTestTags.themeOption(ThemeMode.LIGHT)).assertIsSelected()

        assertEquals(listOf(ThemeMode.DARK, ThemeMode.LIGHT), saved)
    }

    @Test
    fun changingThemeKeepsTheSelectedTab() {
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        composeRule.setContent {
            FinanceApp(themeMode = themeMode, onThemeModeChange = { themeMode = it })
        }

        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.GOALS)).performClick()
        themeMode = ThemeMode.DARK
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.GOALS)).assertIsSelected()
        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.GOALS)).assertIsDisplayed()
    }

    @Test
    fun lightAndDarkResolveToTheBrandBackgrounds() {
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        var background = Color.Unspecified
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = themeMode.isDark()) {
                background = MaterialTheme.colorScheme.background
            }
        }
        composeRule.waitForIdle()
        assertEquals(lightBackground, background)

        themeMode = ThemeMode.DARK
        composeRule.waitForIdle()
        assertEquals(darkBackground, background)
    }

    @Test
    fun systemDefaultFollowsADayDevice() {
        assertEquals(lightBackground, backgroundFor(ThemeMode.SYSTEM))
    }

    @Test
    @Config(qualifiers = "night")
    fun systemDefaultFollowsANightDevice() {
        assertEquals(darkBackground, backgroundFor(ThemeMode.SYSTEM))
    }

    private fun backgroundFor(mode: ThemeMode): Color {
        var background = Color.Unspecified
        composeRule.setContent {
            FinanceManagerTheme(darkTheme = mode.isDark()) {
                background = MaterialTheme.colorScheme.background
            }
        }
        composeRule.waitForIdle()
        return background
    }

    /**
     * The picker is a ModalBottomSheet, which lives in its own window. Robolectric doesn't route injected
     * touches into secondary windows, so trigger the row's click action through semantics instead.
     */
    private fun ComposeContentTestRule.selectThemeOption(mode: ThemeMode) {
        onNodeWithTag(AppTestTags.themeOption(mode)).performSemanticsAction(SemanticsActions.OnClick)
    }
}
