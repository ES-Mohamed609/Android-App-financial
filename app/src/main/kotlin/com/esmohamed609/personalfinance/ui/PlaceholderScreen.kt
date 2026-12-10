package com.esmohamed609.personalfinance.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.esmohamed609.personalfinance.core.designsystem.component.EmptyState
import com.esmohamed609.personalfinance.core.designsystem.component.FinanceCard
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme
import com.esmohamed609.personalfinance.core.navigation.TopLevelDestination

/** Stand-in for a tab until its feature is built. Uses the design system's card and empty state. */
@Composable
internal fun PlaceholderScreen(
    destination: TopLevelDestination,
    modifier: Modifier = Modifier,
) {
    val ui = destination.ui
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = FinanceTheme.spacing.screenHorizontal, vertical = FinanceTheme.spacing.lg)
            .testTag(AppTestTags.screen(destination)),
        contentAlignment = Alignment.TopCenter,
    ) {
        FinanceCard {
            EmptyState(
                title = stringResource(ui.placeholderTitleRes),
                message = stringResource(ui.placeholderMessageRes),
                icon = ui.selectedIcon,
            )
        }
    }
}
