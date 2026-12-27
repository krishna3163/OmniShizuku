package moe.shizuku.manager.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.ai.diagnostics.DiagnosticHistoryRepository
import moe.shizuku.manager.ai.diagnostics.DiagnosticPrivacyFilter
import moe.shizuku.manager.ai.diagnostics.DiagnosticReport
import moe.shizuku.manager.ai.diagnostics.DiagnosticSeverity
import moe.shizuku.manager.ai.diagnostics.OmniDiagnosticEngine
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.theme.OmniTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Omni AI → Diagnostic History
 * Lists captured structured errors with offline & AI explanations, copy/delete, and clear controls.
 */
@Composable
fun DiagnosticHistoryScreen(
    onNavigateUp: () -> Unit,
    onAskAi: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { DiagnosticHistoryRepository.ensureLoaded() }
    val reports by DiagnosticHistoryRepository.reports.collectAsState()
    var selected by remember { mutableStateOf<DiagnosticReport?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ShizukuExpressiveTheme {
        ShizukuLazyScaffold(
            title = "Diagnostic History",
            onNavigateUp = onNavigateUp,
            actions = {
                if (reports.isNotEmpty()) {
                    TextButton(onClick = { DiagnosticHistoryRepository.clear() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            },
        ) {
            item {
                SettingsGroup(title = "Recent Diagnostics (${reports.size})") {
                    if (reports.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("No diagnostic reports yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Errors from installations, downloads, Shizuku, plugins, and Labs will appear here with instant offline explanations.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        reports.forEachIndexed { idx, report ->
                            if (idx > 0) GroupDivider()
                            val sevColor = when (report.error.severity) {
                                DiagnosticSeverity.CRITICAL, DiagnosticSeverity.HIGH -> OmniTokens.semanticError()
                                DiagnosticSeverity.MEDIUM -> OmniTokens.semanticWarning()
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        aiError = null
                                        selected = report
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = report.error.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${report.error.module.displayName} • ${report.error.operation} • ${fmt.format(Date(report.error.timestampMs))}" +
                                            if (report.occurrenceCount > 1) " (×${report.occurrenceCount})" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = sevColor.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = report.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sevColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val current = selected
    if (current != null) {
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(current.error.title) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OmniAIErrorExplanationCard(
                    report = current,
                    isAnalyzingAi = isAnalyzing,
                    aiErrorMessage = aiError,
                    onRetryAiAnalysis = {
                        if (isAnalyzing) return@OmniAIErrorExplanationCard
                        val targetId = current.error.id
                        scope.launch {
                            isAnalyzing = true
                            aiError = null
                            OmniDiagnosticEngine.enrichWithAi(current)
                                .onSuccess { ai ->
                                    if (selected?.error?.id == targetId) {
                                        selected = current.copy(aiDiagnosis = ai)
                                    }
                                }
                                .onFailure { err ->
                                    if (selected?.error?.id == targetId) {
                                        aiError = err.message ?: "AI analysis failed."
                                    }
                                }
                            isAnalyzing = false
                        }
                    },
                    onExplainMore = onAskAi?.let { cb ->
                        {
                            val payload = DiagnosticPrivacyFilter.buildSafeAiPayload(current.error)
                            selected = null
                            cb("Explain this error in simple terms and suggest safe next steps:\n\n$payload")
                        }
                    },
                )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(
                        ClipData.newPlainText(
                            "OmniShizuku Diagnostic",
                            DiagnosticPrivacyFilter.buildSafeAiPayload(current.error),
                        ),
                    )
                }) {
                    Text("Copy Report")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        DiagnosticHistoryRepository.delete(current.error.id)
                        selected = null
                    }) {
                        Text("Delete", color = OmniTokens.semanticError())
                    }
                    TextButton(onClick = { selected = null }) { Text("Close") }
                }
            },
        )
    }
}
