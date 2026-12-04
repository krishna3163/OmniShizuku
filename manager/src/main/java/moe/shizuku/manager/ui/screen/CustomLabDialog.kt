package moe.shizuku.manager.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.R
import moe.shizuku.manager.feature.custom.CustomLabAction
import moe.shizuku.manager.feature.custom.CustomLabEntry
import moe.shizuku.manager.feature.custom.CustomLabStore

/**
 * Adds and removes the user's own Labs rows.
 *
 * One dialog rather than a screen: adding a service is three short fields, and a page for it would
 * be a page to leave. The list of what has been added sits above the form so removing one is the
 * same trip as adding another.
 */
@Composable
internal fun CustomLabDialog(
    entries: List<CustomLabEntry>,
    onDismiss: () -> Unit,
    onAdd: (CustomLabEntry) -> Unit,
    onDelete: (CustomLabEntry) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(CustomLabAction.APP) }
    var target by remember { mutableStateOf("") }

    val canAdd = label.isNotBlank() && target.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.labs_custom_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (entries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.labs_custom_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    entries.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = entry.target,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDelete(entry) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.labs_custom_delete)
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }

                Text(
                    text = stringResource(R.string.labs_custom_new_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.labs_custom_name)) }
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.labs_custom_description)) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CustomLabAction.entries.forEach { option ->
                        FilterChip(
                            selected = action == option,
                            onClick = { action = option },
                            label = { Text(stringResource(option.labelRes())) }
                        )
                    }
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(action.targetLabelRes())) },
                    supportingText = {
                        Text(stringResource(action.targetHintRes()))
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canAdd,
                onClick = {
                    onAdd(
                        CustomLabEntry(
                            id = CustomLabStore.newId(),
                            label = label.trim(),
                            description = description.trim(),
                            action = action,
                            target = target.trim()
                        )
                    )
                    label = ""
                    description = ""
                    target = ""
                }
            ) {
                Text(stringResource(R.string.labs_custom_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.labs_custom_close))
            }
        }
    )
}

private fun CustomLabAction.labelRes(): Int = when (this) {
    CustomLabAction.APP -> R.string.labs_custom_kind_app
    CustomLabAction.URL -> R.string.labs_custom_kind_url
    CustomLabAction.SHELL -> R.string.labs_custom_kind_shell
}

private fun CustomLabAction.targetLabelRes(): Int = when (this) {
    CustomLabAction.APP -> R.string.labs_custom_target_app
    CustomLabAction.URL -> R.string.labs_custom_target_url
    CustomLabAction.SHELL -> R.string.labs_custom_target_shell
}

private fun CustomLabAction.targetHintRes(): Int = when (this) {
    CustomLabAction.APP -> R.string.labs_custom_target_app_hint
    CustomLabAction.URL -> R.string.labs_custom_target_url_hint
    CustomLabAction.SHELL -> R.string.labs_custom_target_shell_hint
}
