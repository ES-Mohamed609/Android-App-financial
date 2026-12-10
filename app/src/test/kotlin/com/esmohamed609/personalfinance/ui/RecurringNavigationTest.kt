package com.esmohamed609.personalfinance.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.SecondaryDestination
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The recurring screen opens from the Activity tab and Back returns to it. */
@RunWith(AndroidJUnit4::class)
class RecurringNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        composeRule.setContent {
            FinanceApp(
                themeMode = ThemeMode.LIGHT,
                onThemeModeChange = {},
                activityContent = { Text("Activity content") },
                recurringContent = { Text("Recurring content") },
            )
        }
    }

    @Test
    fun opensFromActivityAndGoesBack() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.ACTIVITY)).performClick()
        composeRule.onNodeWithTag(AppTestTags.RECURRING_BUTTON).performClick()

        composeRule.onNodeWithTag(AppTestTags.secondaryScreen(SecondaryDestination.RECURRING)).assertIsDisplayed()
        composeRule.onNodeWithText("Recurring content").assertIsDisplayed()
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.ACTIVITY)).assertIsSelected()

        composeRule.onNodeWithTag(AppTestTags.BACK_BUTTON).performClick()
        composeRule.onNodeWithText("Activity content").assertIsDisplayed()
    }

    @Test
    fun entryPointOnlyShowsOnActivity() {
        composeRule.onNodeWithTag(AppTestTags.RECURRING_BUTTON).assertDoesNotExist()
    }
}
