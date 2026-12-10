package com.esmohamed609.personalfinance.ui

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.esmohamed609.personalfinance.core.model.ThemeMode
import com.esmohamed609.personalfinance.core.navigation.SecondaryDestination
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Wallets opens the transfers screen on top of the tab, and Back returns to Wallets. */
@RunWith(AndroidJUnit4::class)
class TransfersNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun walletsOpensTransfersAndBackReturns() {
        composeRule.setContent {
            FinanceApp(
                themeMode = ThemeMode.LIGHT,
                onThemeModeChange = {},
                walletsContent = { openTransfers -> Button(onClick = openTransfers) { Text("Open transfers") } },
                transfersContent = { Text("Transfer history") },
            )
        }
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.WALLETS)).performClick()
        composeRule.onNodeWithText("Open transfers").performClick()

        composeRule.onNodeWithTag(AppTestTags.secondaryScreen(SecondaryDestination.TRANSFERS)).assertIsDisplayed()
        composeRule.onNodeWithText("Transfer history").assertIsDisplayed()
        composeRule.onAllNodesWithText("Transfers").assertCountEquals(1)
        // Wallets stays highlighted while the transfers screen is open.
        composeRule.onNodeWithTag(AppTestTags.navItem(TopLevelDestination.WALLETS)).assertIsSelected()

        composeRule.onNodeWithTag(AppTestTags.BACK_BUTTON).performClick()

        composeRule.onNodeWithTag(AppTestTags.screen(TopLevelDestination.WALLETS)).assertIsDisplayed()
        composeRule.onNodeWithTag(AppTestTags.BACK_BUTTON).assertDoesNotExist()
    }
}
