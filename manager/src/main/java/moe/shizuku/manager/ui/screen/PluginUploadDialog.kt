package moe.shizuku.manager.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.LabPluginStore
import moe.shizuku.manager.feature.plugin.PluginGuideTemplates
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.selection.OmniCheckboxRow
import moe.shizuku.manager.ui.components.selection.OmniFilterChipRow
import moe.shizuku.manager.ui.components.textinput.OmniTextField
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.theme.OmniSpacing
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
    val canSaveLocal = name.isNotBlank() &&
        normalizedRepo != null &&
        (kind == PluginKind.ADB_MODULE || LabPluginStore.isValidPackageName(packageName))
    val canSubmit = canSaveLocal && description.isNotBlank() && testedSafe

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

    val kindLabels = listOf("ADB Module ZIP", "Plugin APK")
    val selectedKindLabel = if (kind == PluginKind.ADB_MODULE) kindLabels[0] else kindLabels[1]

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassPillSurface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(28.dp),
            containerColor = GlassPillDefaults.containerColor(alpha = 0.88f),
            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.56f),
            borderWidth = 1.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Upload Plugin to Labs Store",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Open-source GitHub repo, ZIP, or Plugin APK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(color = GlassPillDefaults.containerBorderColor(alpha = 0.28f))

                // Scrollable form body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                ) {
                    OmniFilterChipRow(
                        items = kindLabels,
                        selectedItem = selectedKindLabel,
                        onSelect = { label ->
                            kind = if (label == kindLabels[0]) PluginKind.ADB_MODULE else PluginKind.COMPANION_APK
                        }
                    )

                    OmniTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = "Plugin name"
                    )
                    OmniTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = "Author / maintainer (optional)"
                    )
                    OmniTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        isError = repoInput.isNotBlank() && normalizedRepo == null,
                        label = "GitHub repository (owner/repo or URL)",
                        supportingText = if (repoInput.isNotBlank() && normalizedRepo == null) {
                            "Provide an open-source GitHub repo so users can audit it."
                        } else null
                    )
                    if (kind == PluginKind.COMPANION_APK) {
                        val pkgErr = packageName.isNotBlank() && !LabPluginStore.isValidPackageName(packageName)
                        OmniTextField(
                            value = packageName,
                            onValueChange = { packageName = it },
                            isError = pkgErr,
                            label = "Android package ID (e.g. com.example.app)"
                        )
                    }
                    OmniTextField(
                        value = directUrl,
                        onValueChange = { directUrl = it },
                        label = "Direct release .zip/.apk URL (optional)"
                    )
                    OmniTextField(
                        value = license,
                        onValueChange = { license = it },
                        label = "Open-source license (e.g. GPL-3.0, MIT, Apache-2.0)"
                    )
                    OmniTextField(
                        value = description,
                        onValueChange = { description = it },
                        singleLine = false,
                        label = "What does this plugin do?"
                    )

                    GlassPillSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.35f),
                        borderWidth = 0.75.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            OmniCheckboxRow(
                                title = "Requires Shizuku / ADB permission",
                                checked = requiresShizuku,
                                onCheckedChange = { requiresShizuku = it }
                            )
                            OmniCheckboxRow(
                                title = "Also add to my local Labs right now",
                                checked = saveLocally,
                                onCheckedChange = { saveLocally = it }
                            )
                            OmniCheckboxRow(
                                title = "Source code is open & safe (no obfuscation or tracking).",
                                checked = testedSafe,
                                onCheckedChange = { testedSafe = it }
                            )
                        }
                    }
                }

                HorizontalDivider(color = GlassPillDefaults.containerBorderColor(alpha = 0.28f))

                // Pinned footer actions
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OmniOutlinedButton(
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
                            Spacer(Modifier.width(6.dp))
                            Text("Copy JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OmniTonalButton(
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
                            Text("Submit GitHub", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (saveLocally) {
                        OmniPrimaryButton(
                            enabled = canSaveLocal,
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
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Local", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
