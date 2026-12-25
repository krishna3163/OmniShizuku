package moe.shizuku.manager.module.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.communication.OmniEmptyState
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniConfirmDialog
import moe.shizuku.manager.ui.components.containment.OmniExpressiveCard
import moe.shizuku.manager.ui.theme.OmniSpacing
import java.io.File

/**
 * Persistent Material 3 Expressive Downloads screen for AxManager plugin packages.
 *
 * Observes [PluginDownloadManager.observeDownloads] (`StateFlow`) directly.
 * No composable coroutine owns any download transfer, so active downloads continue across
 * navigation, rotation, activity recreation, and app backgrounding.
 */
@Composable
fun AxPluginDownloadsScreen(
    modifier: Modifier = Modifier,
    onInstallCompleted: (PluginDownloadRecord, File) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloads by remember(context) {
        PluginDownloadManager.observeDownloads(context)
    }.collectAsStateWithLifecycle()

    var pendingRemove by remember { mutableStateOf<PluginDownloadRecord?>(null) }

    pendingRemove?.let { target ->
        OmniConfirmDialog(
            title = "Remove downloaded package?",
            message = "This removes ${target.pluginName} (v${target.version}) from Downloads and deletes its saved ZIP file.",
            confirmLabel = "Remove",
            dismissLabel = "Cancel",
            onConfirm = {
                val removeId = target.downloadId
                pendingRemove = null
                scope.launch(Dispatchers.IO) {
                    PluginDownloadManager.remove(context, removeId, deleteFiles = true)
                }
            },
            onDismiss = { pendingRemove = null }
        )
    }

    if (downloads.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            OmniEmptyState(
                title = "No plugin downloads yet",
                description = "Active and completed AxManager plugin downloads stay visible here even after restarting OmniShizuku."
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(OmniSpacing.Lg),
        verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
    ) {
        items(downloads, key = { it.downloadId }) { record ->
            DownloadRecordCard(
                record = record,
                onPause = {
                    scope.launch(Dispatchers.IO) {
                        PluginDownloadManager.pause(context, record.downloadId)
                    }
                },
                onResume = {
                    scope.launch(Dispatchers.IO) {
                        PluginDownloadManager.resume(context, record.downloadId)
                    }
                },
                onRetry = {
                    scope.launch(Dispatchers.IO) {
                        PluginDownloadManager.retry(context, record.downloadId)
                    }
                },
                onCancel = {
                    scope.launch(Dispatchers.IO) {
                        PluginDownloadManager.cancel(context, record.downloadId)
                    }
                },
                onInstall = {
                    val file = File(record.destinationPath)
                    if (file.isFile) onInstallCompleted(record, file)
                },
                onRemove = { pendingRemove = record }
            )
        }
    }
}

@Composable
private fun DownloadRecordCard(
    record: PluginDownloadRecord,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onRemove: () -> Unit
) {
    val progressPct = record.progressPercent()
    val sizeSummary = buildString {
        append(AxPluginDetailsModel.formatBytes(record.downloadedBytes))
        if (record.totalBytes > 0L) {
            append(" / ")
            append(AxPluginDetailsModel.formatBytes(record.totalBytes))
        }
        if (progressPct >= 0) {
            append(" ($progressPct%)")
        }
    }

    OmniExpressiveCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(OmniSpacing.CardPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.pluginName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Version ${record.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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

            Spacer(modifier = Modifier.height(10.dp))

            if (record.status.isActive || record.status == PluginDownloadStatus.PAUSED) {
                OmniLinearProgress(
                    progress = if (progressPct >= 0) (progressPct / 100f).coerceIn(0f, 1f) else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(
                text = sizeSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            record.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(OmniSpacing.Md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
            ) {
                when (record.status) {
                    PluginDownloadStatus.QUEUED,
                    PluginDownloadStatus.CONNECTING,
                    PluginDownloadStatus.DOWNLOADING,
                    PluginDownloadStatus.RETRYING -> {
                        OmniOutlinedButton(onClick = onPause) { Text("Pause") }
                        OmniTextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    PluginDownloadStatus.PAUSED -> {
                        OmniPrimaryButton(onClick = onResume) { Text("Resume") }
                        OmniTextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    PluginDownloadStatus.VERIFYING -> {
                        Text(
                            text = "Verifying package integrity…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PluginDownloadStatus.COMPLETED -> {
                        OmniPrimaryButton(onClick = onInstall) { Text("Install") }
                        OmniTextButton(onClick = onRemove) { Text("Remove") }
                    }
                    PluginDownloadStatus.FAILED,
                    PluginDownloadStatus.CANCELLED -> {
                        OmniPrimaryButton(onClick = onRetry) { Text("Retry") }
                        OmniTextButton(onClick = onRemove) { Text("Remove") }
                    }
                }
            }
        }
    }
}
