package com.esmohamed609.personalfinance.ui

import androidx.compose.material3.Button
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

/** The Budget Dashboard opens from Reports, keeps Reports selected and goes back with Back. */
@RunWith(AndroidJUnit4::class)
class BudgetNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        composeRule.setContent {
            FinanceApp(
                themeMode = ThemeMode.LIGHT,
                onThemeModeChange = {},
                reportsContent = { openBudgets ->
                    Button(onClick = openBudgets) { Text("Open budgets") }
                },
                budgetsContent = { Text("Budget dashboard body") },
            )
        }
    }

    @Test
    fun reportsOpensBudgetDashboardAndBackReturns() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.REPORTS)).performClick()
        composeRule.onNodeWithText("Open budgets").performClick()

        composeRule.onNodeWithTag(AppTestTags.secondaryScreen(SecondaryDestination.BUDGETS)).assertIsDisplayed()
        composeRule.onNodeWithText("Budget dashboard body").assertIsDisplayed()
        composeRule.onNodeWithText("Budgets").assertIsDisplayed()
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.REPORTS)).assertIsSelected()

        composeRule.onNodeWithTag(AppTestTags.BACK_BUTTON).performClick()
        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.REPORTS)).assertIsDisplayed()
        composeRule.onNodeWithTag(AppTestTags.BACK_BUTTON).assertDoesNotExist()
    }

    @Test
    fun tabsStillWorkFromTheDashboard() {
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.REPORTS)).performClick()
        composeRule.onNodeWithText("Open budgets").performClick()
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.HOME)).performClick()
        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.HOME)).assertIsDisplayed()
    }
}
