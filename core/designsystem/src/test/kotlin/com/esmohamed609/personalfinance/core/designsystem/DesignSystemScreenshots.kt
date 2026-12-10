package com.esmohamed609.personalfinance.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.ErrorState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceAlertDialog
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCardStyle
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceDestructiveButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceModalBottomSheet
import com.esmohamed609.personalfinance.core.designsystem.component.FinancePrimaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceSecondaryButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextButton
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceTextField
import com.esmohamed609.personalfinance.core.designsystem.component.LoadingState
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.screenshot.PHONE
import com.esmohamed609.personalfinance.core.screenshot.ScreenshotTheme
import com.esmohamed609.personalfinance.core.screenshot.screenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Saves every design-system building block, in light and dark, to build/screenshots/1-design-system. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class DesignSystemScreenshots(private val theme: ScreenshotTheme) {

    @get:Rule
    val composeRule = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) =
        composeRule.screenshot(FEATURE, name, theme, content)

    @Test
    fun colorsAndType() = shoot("01-colors-and-type") {
        val colors = FinanceTheme.colors
        val scheme = MaterialTheme.colorScheme
        Page {
            Text("Colors", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
                Swatch("Primary", scheme.primary)
                Swatch("Income", colors.income)
                Swatch("Expense", colors.expense)
                Swatch("Warning", colors.warning)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm)) {
                Swatch("Background", scheme.background)
                Swatch("Surface", scheme.surface)
                Swatch("Container", scheme.surfaceContainer)
                Swatch("Outline", scheme.outline)
            }
            Spacer(Modifier.height(FinanceTheme.spacing.sm))
            Text("Typography", style = MaterialTheme.typography.titleLarge)
            Text("EGP 48,300.50", style = FinanceTheme.textStyles.amountLarge)
            Text("+EGP 3,500.00", style = FinanceTheme.textStyles.amountMedium, color = colors.incomeContent)
            Text("-EGP 150.00", style = FinanceTheme.textStyles.amountMedium, color = colors.expenseContent)
            Text("Headline small", style = MaterialTheme.typography.headlineSmall)
            Text("Title medium", style = MaterialTheme.typography.titleMedium)
            Text("Body large: the quick brown fox jumps over the lazy dog.", style = MaterialTheme.typography.bodyLarge)
            Text("Body medium: the quick brown fox jumps over the lazy dog.", style = MaterialTheme.typography.bodyMedium)
            Text("Label large", style = MaterialTheme.typography.labelLarge)
        }
    }

    @Test
    fun buttonsAndFields() = shoot("02-buttons-and-fields") {
        Page {
            Text("Buttons", style = MaterialTheme.typography.titleLarge)
            FinancePrimaryButton("Add income", onClick = {}, leadingIcon = Icons.Filled.Add, modifier = Modifier.fillMaxWidth())
            FinanceSecondaryButton("Secondary", onClick = {}, modifier = Modifier.fillMaxWidth())
            FinancePrimaryButton("Saving", onClick = {}, loading = true, modifier = Modifier.fillMaxWidth())
            FinanceDestructiveButton("Delete", onClick = {}, leadingIcon = Icons.Filled.Delete, modifier = Modifier.fillMaxWidth())
            FinanceTextButton("Text button", onClick = {})
            Text("Input fields", style = MaterialTheme.typography.titleLarge)
            FinanceTextField(value = "", onValueChange = {}, label = "Account name", placeholder = "e.g. Wallet", modifier = Modifier.fillMaxWidth())
            FinanceTextField(value = "2,500", onValueChange = {}, label = "Amount", prefix = "EGP ", supportingText = "Up to 2 decimals", modifier = Modifier.fillMaxWidth())
            FinanceTextField(value = "abc", onValueChange = {}, label = "Amount", errorText = "Enter a valid number", modifier = Modifier.fillMaxWidth())
        }
    }

    @Test
    fun cards() = shoot("03-cards") {
        Page {
            listOf(FinanceCardStyle.Highlighted, FinanceCardStyle.Filled, FinanceCardStyle.Outlined).forEach { style ->
                FinanceCard(style = style, modifier = Modifier.fillMaxWidth()) {
                    Text(style.name, style = MaterialTheme.typography.labelLarge)
                    Text("EGP 49,400.50", style = FinanceTheme.textStyles.amountLarge)
                    Text("Across 3 accounts", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    @Test
    fun emptyState() = shoot("04-empty-state") {
        Centered {
            EmptyState(title = "Nothing here yet", message = "Add your first record to see it here.", actionText = "Add", onAction = {})
        }
    }

    @Test
    fun loadingState() = shoot("05-loading-state") {
        Centered { LoadingState(message = "Loading…") }
    }

    @Test
    fun errorState() = shoot("06-error-state") {
        Centered { ErrorState(title = "Something went wrong", message = "We couldn't load this screen.", onRetry = {}) }
    }

    @Test
    fun dialog() = shoot("07-dialog") {
        FinanceAlertDialog(
            title = "Delete account?",
            message = "This can't be undone.",
            confirmText = "Delete",
            dismissText = "Cancel",
            icon = Icons.Filled.Info,
            destructive = true,
            onConfirm = {},
            onDismissRequest = {},
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun bottomSheet() = shoot("08-bottom-sheet") {
        FinanceModalBottomSheet(onDismissRequest = {}, title = "Sheet title") {
            Text("Bottom sheets hold short forms and pickers.", style = MaterialTheme.typography.bodyMedium)
            FinancePrimaryButton("Continue", onClick = {}, modifier = Modifier.fillMaxWidth())
        }
    }

    private companion object {
        const val FEATURE = "1-design-system"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ScreenshotTheme.parameters()
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(FinanceTheme.spacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.md),
    ) { content() }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Swatch(label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(1.dp)
                .background(color, RoundedCornerShape(15.dp)),
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
