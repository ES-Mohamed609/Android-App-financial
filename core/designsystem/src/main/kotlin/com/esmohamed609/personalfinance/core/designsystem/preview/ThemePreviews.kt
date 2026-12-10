package com.esmohamed609.personalfinance.core.designsystem.preview

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceManagerTheme

/** Renders a preview in both light and dark mode. */
@Preview(name = "Light", showBackground = true, backgroundColor = 0xFFFAF8F3)
@Preview(name = "Dark", showBackground = true, backgroundColor = 0xFF0A1530, uiMode = Configuration.UI_MODE_NIGHT_YES)
annotation class ThemePreviews

/** Wraps preview content in the app theme on a background surface. */
@Composable
fun FinancePreviewSurface(content: @Composable () -> Unit) {
    FinanceManagerTheme(darkTheme = isSystemInDarkTheme()) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}
