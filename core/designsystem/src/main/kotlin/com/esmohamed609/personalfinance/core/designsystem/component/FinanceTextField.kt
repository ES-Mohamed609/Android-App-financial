package com.esmohamed609.personalfinance.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import com.esmohamed609.personalfinance.core.designsystem.preview.FinancePreviewSurface
import com.esmohamed609.personalfinance.core.designsystem.preview.ThemePreviews
import com.esmohamed609.personalfinance.core.designsystem.theme.FinanceTheme

/**
 * Standard text input.
 *
 * @param errorText when not null the field shows its error state with this message, replacing
 * [supportingText].
 */
@Composable
fun FinanceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    errorText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    prefix: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val colors = MaterialTheme.colorScheme
    val helper = errorText ?: supportingText
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        label = { Text(label) },
        placeholder = if (placeholder != null) { { Text(placeholder) } } else null,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        prefix = if (prefix != null) { { Text(prefix) } } else null,
        supportingText = if (helper != null) { { Text(helper) } } else null,
        isError = errorText != null,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerLowest,
            unfocusedContainerColor = colors.surfaceContainerLowest,
            disabledContainerColor = colors.surfaceContainer,
            errorContainerColor = colors.surfaceContainerLowest,
            unfocusedBorderColor = colors.outlineVariant,
        ),
    )
}

@ThemePreviews
@Composable
private fun FinanceTextFieldPreview() {
    FinancePreviewSurface {
        Column(
            modifier = Modifier.padding(FinanceTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(FinanceTheme.spacing.sm),
        ) {
            FinanceTextField(
                value = "",
                onValueChange = {},
                label = "Search",
                placeholder = "Search activity",
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
            )
            FinanceTextField(
                value = "250.00",
                onValueChange = {},
                label = "Amount",
                prefix = "$",
                supportingText = "Helper text",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            FinanceTextField(
                value = "",
                onValueChange = {},
                label = "Name",
                errorText = "This field is required",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
