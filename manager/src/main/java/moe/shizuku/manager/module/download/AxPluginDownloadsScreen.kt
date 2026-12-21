package moe.shizuku.manager.module.download

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import java.io.File

/**
 * Persistent Material 3 Downloads screen for AxManager plugin packages.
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
    }.collectAsState()

    var pendingRemove by remember { mutableStateOf<PluginDownloadRecord?>(null) }

    if (pendingRemove != null) {
        val target = pendingRemove!!
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("Remove downloaded package?") },
            text = {
                Text("This removes ${target.pluginName} (v${target.version}) from Downloads and deletes its saved ZIP file.")
            },
            confirmButton = {
                Button(onClick = {
                    val removeId = target.downloadId
                    pendingRemove = null
                    scope.launch(Dispatchers.IO) {
                        PluginDownloadManager.remove(context, removeId, deleteFiles = true)
                    }
                }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (downloads.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "No plugin downloads yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Active and completed AxManager plugin downloads stay visible here even after restarting OmniShizuku.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = when (record.status) {
                        PluginDownloadStatus.COMPLETED -> MaterialTheme.colorScheme.primaryContainer
                        PluginDownloadStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = record.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (record.status.isActive || record.status == PluginDownloadStatus.PAUSED) {
                if (progressPct >= 0) {
                    LinearProgressIndicator(
                        progress = { (progressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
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

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (record.status) {
                    PluginDownloadStatus.QUEUED,
                    PluginDownloadStatus.CONNECTING,
                    PluginDownloadStatus.DOWNLOADING,
                    PluginDownloadStatus.RETRYING -> {
                        OutlinedButton(onClick = onPause) { Text("Pause") }
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    PluginDownloadStatus.PAUSED -> {
                        Button(onClick = onResume) { Text("Resume") }
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    PluginDownloadStatus.VERIFYING -> {
                        Text(
                            text = "Verifying package integrity…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    PluginDownloadStatus.COMPLETED -> {
                        Button(onClick = onInstall) { Text("Install") }
                        TextButton(onClick = onRemove) { Text("Remove") }
                    }
                    PluginDownloadStatus.FAILED,
                    PluginDownloadStatus.CANCELLED -> {
                        Button(onClick = onRetry) { Text("Retry") }
                        TextButton(onClick = onRemove) { Text("Remove") }
                    }
                }
            }
        }
    }
}
