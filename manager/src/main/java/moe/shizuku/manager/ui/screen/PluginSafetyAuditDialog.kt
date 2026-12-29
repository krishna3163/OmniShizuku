package moe.shizuku.manager.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.feature.plugin.LabsPluginStoreCatalog
import moe.shizuku.manager.feature.plugin.PluginGuideTemplates
import moe.shizuku.manager.feature.plugin.StorePluginEntry
import moe.shizuku.manager.ui.component.ScrollToBottomButton
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniCircularProgress
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.selection.OmniCheckboxRow
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing
import moe.shizuku.manager.utils.CustomTabsHelper

/**
 * Mandatory safety gate shown before installing a plugin from the Labs Store.
 *
 * Encourages preferring high-star repositories and downloading/sharing the plugin ZIP to an
 * AI agent alongside [PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT] before installing.
 */
@Composable
internal fun PluginSafetyAuditDialog(
    entry: StorePluginEntry,
    onDismiss: () -> Unit,
    onConfirmInstall: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var acknowledged by remember(entry.id) { mutableStateOf(false) }
    var workingZip by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun copyAuditPrompt() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("AI Security Audit Prompt", PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT))
        Toast.makeText(context, "AI security audit prompt copied", Toast.LENGTH_SHORT).show()
    }

    val semantic = OmniDesignTokens.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OmniShapes.Dialog,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = if (entry.isHighTrustStars) {
                    MaterialTheme.colorScheme.primary
                } else {
                    semantic.error
                }
            )
        },
        title = { Text("Security Audit Before Install") },
        text = {
            val scrollState = rememberScrollState()
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
                ) {
                    Surface(
                        color = if (entry.isHighTrustStars) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            semantic.errorContainer
                        },
                        contentColor = if (entry.isHighTrustStars) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            semantic.onErrorContainer
                        },
                        shape = OmniShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(OmniSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(OmniSpacing.Xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (entry.stars > 0) "${entry.stars} GitHub stars" else "Star count not synced",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (entry.verifiedByCurator) {
                                    OmniStatusBadge(
                                        label = "Verified",
                                        tone = OmniStatusTone.SUCCESS
                                    )
                                } else if (!entry.isHighTrustStars) {
                                    OmniStatusBadge(
                                        label = if (entry.stars > 0) "< 50 stars" else "Unverified stars",
                                        tone = OmniStatusTone.WARNING
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    entry.isHighTrustStars ->
                                        "Recommended: always prefer high-star plugins, download the ZIP first, and ask an AI agent to audit it before installing."
                                    entry.stars == 0 ->
                                        "Star count has not been synced from GitHub yet. Download the ZIP and audit every script/file with an AI agent before installing."
                                    else ->
                                        "Caution: this plugin has fewer than 50 stars. Download the ZIP and audit every script/file with an AI agent before installing."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Text(
                        text = "Step 1: Download the ZIP and inspect it with any AI agent",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    OmniTonalButton(
                        enabled = !workingZip && entry.sourceArchiveUrl.isNotBlank(),
                        onClick = {
                            workingZip = true
                            statusText = "Fetching plugin ZIP..."
                            scope.launch {
                                val zipUrl = LabsPluginStoreCatalog.resolveAuditZipUrl(entry)
                                val shareRes = LabsPluginStoreCatalog.downloadAndShareAuditZip(context, entry, zipUrl)
                                workingZip = false
                                statusText = shareRes.fold(
                                    onSuccess = { file -> "Ready to share ${file.name} with your AI agent." },
                                    onFailure = { err -> err.message ?: "Could not prepare ZIP." }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (workingZip) {
                            OmniCircularProgress(modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Download & Share ZIP to AI Agent")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                    ) {
                        OmniOutlinedButton(
                            enabled = !workingZip && entry.sourceArchiveUrl.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    val zipUrl = LabsPluginStoreCatalog.resolveAuditZipUrl(entry)
                                    val res = LabsPluginStoreCatalog.enqueueZipDownload(context, entry, zipUrl)
                                    statusText = res.fold(
                                        onSuccess = { "Downloading ZIP to Downloads..." },
                                        onFailure = { err -> err.message ?: "Download failed." }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save ZIP")
                        }
                        OmniOutlinedButton(
                            onClick = { copyAuditPrompt() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Audit Prompt")
                        }
                    }

                    if (entry.htmlUrl.isNotBlank()) {
                        OmniTextButton(
                            onClick = { CustomTabsHelper.launchUrlOrCopy(context, entry.htmlUrl) }
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Inspect source on GitHub (${entry.repoFullName})")
                        }
                    }

                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    OmniCheckboxRow(
                        title = "I verified the star count / audited the ZIP with an AI agent and want to install ${entry.name}.",
                        checked = acknowledged,
                        onCheckedChange = { acknowledged = it }
                    )
                }
                ScrollToBottomButton(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        },
        confirmButton = {
            OmniPrimaryButton(
                enabled = acknowledged,
                onClick = {
                    onDismiss()
                    onConfirmInstall()
                }
            ) {
                Text("Install Plugin")
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
