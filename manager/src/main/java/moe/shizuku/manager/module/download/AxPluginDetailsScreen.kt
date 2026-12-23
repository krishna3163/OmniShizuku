package moe.shizuku.manager.module.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.communication.OmniErrorState
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniConfirmDialog
import moe.shizuku.manager.ui.components.containment.OmniExpressiveCard
import moe.shizuku.manager.ui.theme.OmniSpacing
import java.io.File

/**
 * Material 3 Expressive Plugin Details screen displaying verified catalog/README/`module.prop`
 * metadata with explicit `Not specified` fallbacks.
 *
 * Primary Install / Update actions enqueue downloads directly through [PluginDownloadManager]
 * instead of redirecting to an external browser. **View Source** remains a separate optional action.
 */
@Composable
fun AxPluginDetailsScreen(
    details: AxPluginDetailsModel,
    modifier: Modifier = Modifier,
    onViewSource: (String) -> Unit = {},
    onConfirmInstall: (PluginInstallPreflightResult.ReadyToConfirm) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloads by remember(context) {
        PluginDownloadManager.observeDownloads(context)
    }.collectAsStateWithLifecycle()

    val downloadId = remember(details.pluginId, details.version) {
        PluginDownloadKeys.dedupeKey(details.pluginId, details.version)
    }
    val activeRecord = downloads.firstOrNull { it.downloadId == downloadId }

    var inlineError by remember { mutableStateOf<String?>(null) }
    var isCheckingPreflight by remember { mutableStateOf(false) }
    var preflightReady by remember { mutableStateOf<PluginInstallPreflightResult.ReadyToConfirm?>(null) }

    preflightReady?.let { ready ->
        val summaryMessage = buildString {
            appendLine("${ready.moduleProp.name} (${ready.moduleProp.version ?: "unknown"})")
            appendLine("Package size: ${AxPluginDetailsModel.formatBytes(ready.sizeBytes)}")
            append("SHA-256: ${ready.sha256.take(16)}…")
            if (ready.warnings.isNotEmpty()) {
                appendLine()
                ready.warnings.forEach { warning ->
                    append("\n• $warning")
                }
            }
        }
        OmniConfirmDialog(
            title = "Confirm plugin installation",
            message = summaryMessage,
            confirmLabel = "Install",
            dismissLabel = "Cancel",
            onConfirm = {
                val accepted = ready
                preflightReady = null
                onConfirmInstall(accepted)
            },
            onDismiss = { preflightReady = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(OmniSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = details.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            activeRecord?.let { record ->
                OmniStatusBadge(
                    label = record.status.name,
                    tone = when (record.status) {
                        PluginDownloadStatus.COMPLETED -> OmniStatusTone.SUCCESS
                        PluginDownloadStatus.FAILED,
                        PluginDownloadStatus.CANCELLED -> OmniStatusTone.ERROR
                        PluginDownloadStatus.PAUSED -> OmniStatusTone.WARNING
                        else -> OmniStatusTone.INFO
                    }
                )
            }
        }
        Text(
            text = "Latest: ${details.version} · Installed: ${details.installedVersion} · Size: ${details.packageSize}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (activeRecord != null && (activeRecord.status.isActive || activeRecord.status == PluginDownloadStatus.PAUSED)) {
            val pct = activeRecord.progressPercent()
            OmniLinearProgress(
                progress = if (pct >= 0) (pct / 100f).coerceIn(0f, 1f) else null,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${activeRecord.status.name} · ${AxPluginDetailsModel.formatBytes(activeRecord.downloadedBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        inlineError?.let { err ->
            OmniErrorState(
                title = "Action failed",
                message = err
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
        ) {
            when (activeRecord?.status) {
                PluginDownloadStatus.QUEUED,
                PluginDownloadStatus.CONNECTING,
                PluginDownloadStatus.DOWNLOADING,
                PluginDownloadStatus.RETRYING -> {
                    OmniOutlinedButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            PluginDownloadManager.pause(context, activeRecord.downloadId)
                        }
                    }) { Text("Pause") }
                    OmniTextButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            PluginDownloadManager.cancel(context, activeRecord.downloadId)
                        }
                    }) { Text("Cancel") }
                }
                PluginDownloadStatus.PAUSED -> {
                    OmniPrimaryButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            PluginDownloadManager.resume(context, activeRecord.downloadId)
                        }
                    }) { Text("Resume") }
                    OmniTextButton(onClick = {
                        scope.launch(Dispatchers.IO) {
                            PluginDownloadManager.cancel(context, activeRecord.downloadId)
                        }
                    }) { Text("Cancel") }
                }
                PluginDownloadStatus.COMPLETED -> {
                    OmniPrimaryButton(
                        enabled = !isCheckingPreflight,
                        onClick = {
                            if (isCheckingPreflight) return@OmniPrimaryButton
                            inlineError = null
                            isCheckingPreflight = true
                            val file = File(activeRecord.destinationPath)
                            val expectedSha = activeRecord.expectedSha256
                            val expectedSize = activeRecord.totalBytes
                            scope.launch {
                                val check = withContext(Dispatchers.IO) {
                                    AxPluginNativeInstaller.preflight(
                                        packageFile = file,
                                        expectedSha256 = expectedSha,
                                        expectedSize = expectedSize
                                    )
                                }
                                isCheckingPreflight = false
                                when (check) {
                                    is PluginInstallPreflightResult.ReadyToConfirm -> preflightReady = check
                                    is PluginInstallPreflightResult.ShizukuUnavailable -> inlineError = check.message
                                    is PluginInstallPreflightResult.PermissionDenied -> inlineError = check.message
                                    is PluginInstallPreflightResult.IncompatibleAndroidVersion ->
                                        inlineError = "Requires Android API ${check.requiredSdk}+ (device is API ${check.currentSdk})."
                                    is PluginInstallPreflightResult.InvalidPackage -> inlineError = check.reason
                                }
                            }
                        }
                    ) {
                        Text(
                            when {
                                isCheckingPreflight -> "Checking…"
                                details.updateAvailable -> "Install Update"
                                else -> "Install"
                            }
                        )
                    }
                }
                PluginDownloadStatus.FAILED,
                PluginDownloadStatus.CANCELLED -> {
                    OmniPrimaryButton(onClick = {
                        inlineError = null
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                PluginDownloadManager.retry(context, activeRecord.downloadId)
                            }
                            if (res is EnqueueDownloadResult.Rejected) inlineError = res.reason
                        }
                    }) { Text("Retry") }
                }
                PluginDownloadStatus.VERIFYING -> {
                    OmniPrimaryButton(onClick = {}, enabled = false) { Text("Verifying…") }
                }
                null -> {
                    OmniPrimaryButton(onClick = {
                        inlineError = null
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                PluginDownloadManager.enqueue(
                                    context = context,
                                    pluginId = details.pluginId,
                                    pluginName = details.name,
                                    version = details.version,
                                    downloadUrl = details.downloadUrl
                                )
                            }
                            if (res is EnqueueDownloadResult.Rejected) inlineError = res.reason
                        }
                    }) { Text(if (details.updateAvailable) "Update" else "Install") }
                }
            }

            if (details.sourceUrl.startsWith("https://") || details.sourceUrl.startsWith("http://")) {
                OmniOutlinedButton(onClick = { onViewSource(details.sourceUrl) }) {
                    Text("View Source")
                }
            }
        }

        DetailsSectionCard("Overview", details.overview)
        DetailsSectionCard("Features", details.features)
        DetailsSectionCard("Permissions", details.permissions)
        DetailsSectionCard("Compatibility", details.compatibility)
        DetailsSectionCard("Version & Changelog", "Version: ${details.version}\nInstalled: ${details.installedVersion}\nPackage size: ${details.packageSize}\n\n${details.changelog}")
        DetailsSectionCard("Developer Information", "Author: ${details.developer}\nSource: ${details.sourceUrl}")
        Spacer(modifier = Modifier.height(OmniSpacing.Lg))
    }
}

@Composable
private fun DetailsSectionCard(title: String, body: String) {
    OmniExpressiveCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(OmniSpacing.CardPadding)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body.ifBlank { AxPluginDetailsModel.NOT_SPECIFIED },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
