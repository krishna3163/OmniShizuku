package moe.shizuku.manager.ui.components.textinput

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing

@Composable
fun OmniTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    maxLength: Int? = null,
    clearable: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = { next ->
            if (maxLength == null || next.length <= maxLength) {
                onValueChange(next)
            }
        },
        label = { Text(label) },
        singleLine = singleLine,
        isError = isError,
        shape = OmniShapes.InputField,
        leadingIcon = leadingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        supportingText = if (supportingText != null || maxLength != null) {
            {
                val counter = maxLength?.let { "${value.length}/$it" }
                val text = listOfNotNull(supportingText, counter).joinToString(" · ")
                Text(text = text, style = MaterialTheme.typography.bodySmall)
            }
        } else null,
        trailingIcon = trailingIcon ?: if (clearable && value.isNotEmpty()) {
            {
                TextButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier
                        .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
                        .semantics { contentDescription = "Clear $label" }
                ) {
                    Text("Clear")
                }
            }
        } else null,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun OmniSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = OmniShapes.SearchBar,
        leadingIcon = leadingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        trailingIcon = if (query.isNotEmpty()) {
            {
                TextButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier
                        .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
                        .semantics { contentDescription = "Clear search query" }
                ) {
                    Text("Clear")
                }
            }
        } else null,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun OmniPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        shape = OmniShapes.InputField,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        supportingText = supportingText?.let { { Text(it) } },
        trailingIcon = {
            TextButton(
                onClick = { visible = !visible },
                modifier = Modifier
                    .defaultMinSize(minHeight = OmniSpacing.TouchTargetMin)
                    .semantics {
                        contentDescription = if (visible) "Hide $label" else "Show $label"
                    }
            ) {
                Text(if (visible) "Hide" else "Show")
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}
