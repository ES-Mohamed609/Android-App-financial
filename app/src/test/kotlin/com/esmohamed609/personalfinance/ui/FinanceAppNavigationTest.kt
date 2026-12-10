package com.esmohamed609.personalfinance.ui

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceAppNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        composeRule.setContent {
            FinanceApp(themeMode = ThemeMode.LIGHT, onThemeModeChange = {})
        }
    }

    @Test
    fun opensOnHome() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.HOME)).assertIsSelected()
        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.HOME)).assertIsDisplayed()
        composeRule.onNodeWithText("Your overview lives here").assertIsDisplayed()
    }

    @Test
    fun showsAllFiveTabsInOrder() {
        listOf("Home", "Activity", "Wallets", "Goals", "Reports").zip(TopLevelDestination.entries)
            .forEach { (label, destination) ->
                composeRule.onNodeWithTag(AppTestTags.navItem(destination))
                    .assertIsDisplayed()
                    .assert(hasText(label))
            }
    }

    @Test
    fun tappingEachTabShowsItsScreenAndSelectsIt() {
        TopLevelDestination.entries.forEach { destination ->
            composeRule.onNodeWithTag(AppTestTags.navItem(destination)).performClick()

            composeRule.onNodeWithTag(AppTestTags.navItem(destination)).assertIsSelected()
            composeRule.onNodeWithTag(AppTestTags.screen(destination)).assertIsDisplayed()
            TopLevelDestination.entries.filter { it != destination }.forEach { other ->
                composeRule.onNodeWithTag(AppTestTags.navItem(other)).assertIsNotSelected()
                composeRule.onNodeWithTag(AppTestTags.screen(other)).assertDoesNotExist()
            }
        }
    }

    @Test
    fun topBarTitleFollowsTheSelectedTab() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.GOALS)).performClick()
        composeRule.onNodeWithText("No goals yet").assertIsDisplayed()
        // "Goals" appears in both the top bar title and the nav item label.
        composeRule.onAllNodesWithText("Goals").assertCountEquals(2)
    }

    @Test
    fun switchingBackToHomeAfterOtherTabsRestoresHome() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.WALLETS)).performClick()
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.REPORTS)).performClick()
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.HOME)).performClick()

        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.HOME)).assertIsSelected()
        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.HOME)).assertIsDisplayed()
    }
}
