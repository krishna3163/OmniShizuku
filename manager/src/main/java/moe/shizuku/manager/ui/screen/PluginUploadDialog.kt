package moe.shizuku.manager.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.PluginGuideTemplates
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.utils.CustomTabsHelper

/**
 * Allows contributors and users to publish their own plugin (open-source GitHub repo or ZIP/APK)
 * to the OmniShizuku Labs Store, copy the `plugins/store.json` entry for a PR, or save locally.
 */
@Composable
internal fun PluginUploadDialog(
    onDismiss: () -> Unit,
    onAddLocally: (LabPluginDefinition) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PluginKind.ADB_MODULE) }
    var repoInput by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("") }
    var directUrl by remember { mutableStateOf("") }
    var license by remember { mutableStateOf("GPL-3.0") }
    var description by remember { mutableStateOf("") }
    var requiresShizuku by remember { mutableStateOf(true) }
    var saveLocally by remember { mutableStateOf(true) }
    var testedSafe by remember { mutableStateOf(false) }

    val normalizedRepo = LabPluginStore.normalizeGitHubRepo(repoInput)
    val canSubmit = name.isNotBlank() &&
        description.isNotBlank() &&
        normalizedRepo != null &&
        (kind == PluginKind.ADB_MODULE || LabPluginStore.isValidPackageName(packageName)) &&
        testedSafe

    fun buildRecord() = PluginGuideTemplates.buildSubmissionRecord(
        name = name,
        description = description,
        author = author,
        repoFullName = normalizedRepo.orEmpty(),
        kind = kind,
        packageName = packageName.takeIf { kind == PluginKind.COMPANION_APK },
        directUrl = directUrl,
        license = license,
        requiresShizuku = requiresShizuku,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null) },
        title = { Text("Upload Plugin to Labs Store") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Submit any open-source ADB Module ZIP or Shizuku-compatible Plugin APK to the community store.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == PluginKind.ADB_MODULE,
                        onClick = { kind = PluginKind.ADB_MODULE },
                        label = { Text("ADB Module ZIP") }
                    )
                    FilterChip(
                        selected = kind == PluginKind.COMPANION_APK,
                        onClick = { kind = PluginKind.COMPANION_APK },
                        label = { Text("Plugin APK") }
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Plugin name") }
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Author / maintainer (optional)") }
                )
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = repoInput.isNotBlank() && normalizedRepo == null,
                    label = { Text("GitHub repository (owner/repo or URL)") },
                    supportingText = if (repoInput.isNotBlank() && normalizedRepo == null) {
                        { Text("Provide an open-source GitHub repo so users can audit it.") }
                    } else null
                )
                if (kind == PluginKind.COMPANION_APK) {
                    val pkgErr = packageName.isNotBlank() && !LabPluginStore.isValidPackageName(packageName)
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = pkgErr,
                        label = { Text("Android package ID (e.g. com.example.app)") }
                    )
                }
                OutlinedTextField(
                    value = directUrl,
                    onValueChange = { directUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Direct release .zip/.apk URL (optional)") }
                )
                OutlinedTextField(
                    value = license,
                    onValueChange = { license = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Open-source license (e.g. GPL-3.0, MIT, Apache-2.0)") }
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("What does this plugin do?") }
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = requiresShizuku, onCheckedChange = { requiresShizuku = it })
                    Text("Requires Shizuku / ADB permission", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = saveLocally, onCheckedChange = { saveLocally = it })
                    Text("Also add to my local Labs right now", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = testedSafe, onCheckedChange = { testedSafe = it })
                    Text("Source code is open & safe (no obfuscation or tracking).", style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = canSubmit,
                        onClick = {
                            val jsonText = PluginGuideTemplates.formatSubmissionJson(buildRecord())
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("store.json entry", jsonText))
                            Toast.makeText(context, "store.json entry copied for PR", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy JSON")
                    }
                    FilledTonalButton(
                        enabled = canSubmit,
                        onClick = {
                            val rec = buildRecord()
                            if (saveLocally) {
                                onAddLocally(
                                    LabPluginDefinition(
                                        id = rec.id,
                                        name = rec.name,
                                        description = rec.description,
                                        kind = rec.kind,
                                        packageName = rec.packageName,
                                        moduleId = rec.moduleId,
                                        githubRepo = rec.repoFullName,
                                        apkUrl = rec.apkUrl,
                                        zipUrl = rec.zipUrl,
                                        releaseUrl = "https://github.com/${rec.repoFullName}/releases",
                                        category = rec.category,
                                        requiresShizuku = rec.requiresShizuku,
                                    )
                                )
                            }
                            CustomTabsHelper.launchUrlOrCopy(
                                context,
                                PluginGuideTemplates.buildGitHubSubmissionUrl(rec)
                            )
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Submit GitHub")
                    }
                }
            }
        },
        confirmButton = {
            if (saveLocally) {
                Button(
                    enabled = name.isNotBlank() && normalizedRepo != null &&
                        (kind == PluginKind.ADB_MODULE || LabPluginStore.isValidPackageName(packageName)),
                    onClick = {
                        val rec = buildRecord()
                        onAddLocally(
                            LabPluginDefinition(
                                id = rec.id,
                                name = rec.name,
                                description = rec.description.ifBlank { "User-submitted plugin" },
                                kind = rec.kind,
                                packageName = rec.packageName,
                                moduleId = rec.moduleId,
                                githubRepo = rec.repoFullName,
                                apkUrl = rec.apkUrl,
                                zipUrl = rec.zipUrl,
                                releaseUrl = "https://github.com/${rec.repoFullName}/releases",
                                category = rec.category,
                                requiresShizuku = rec.requiresShizuku,
                            )
                        )
                        onDismiss()
                    }
                ) {
                    Text("Save Local")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
