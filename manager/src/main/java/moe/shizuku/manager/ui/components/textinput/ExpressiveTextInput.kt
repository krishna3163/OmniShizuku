package moe.shizuku.manager.ui.components.textinput

import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import moe.shizuku.manager.ui.theme.OmniShapes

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
    clearable: Boolean = false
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
        supportingText = if (supportingText != null || maxLength != null) {
            {
                val counter = maxLength?.let { "${value.length}/$it" }
                val text = listOfNotNull(supportingText, counter).joinToString(" · ")
                Text(text = text, style = MaterialTheme.typography.bodySmall)
            }
        } else null,
        trailingIcon = if (clearable && value.isNotEmpty()) {
            {
                TextButton(onClick = { onValueChange("") }) {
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
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = OmniShapes.SearchBar,
        trailingIcon = if (query.isNotEmpty()) {
            {
                TextButton(onClick = { onQueryChange("") }) {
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
    supportingText: String? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        shape = OmniShapes.InputField,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        supportingText = supportingText?.let { { Text(it) } },
        trailingIcon = {
            TextButton(onClick = { visible = !visible }) {
                Text(if (visible) "Hide" else "Show")
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}
