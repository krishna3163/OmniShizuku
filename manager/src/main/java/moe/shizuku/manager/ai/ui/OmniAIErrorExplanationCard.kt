package moe.shizuku.manager.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ai.diagnostics.DiagnosticReport
import moe.shizuku.manager.ai.diagnostics.FixSafetyLevel
import moe.shizuku.manager.ui.theme.OmniTokens

/**
 * Reusable M3 Expressive card displaying the original error immediately,
 * paired with the instant offline diagnosis and optional AI enrichment.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OmniAIErrorExplanationCard(
    report: DiagnosticReport,
    isAnalyzingAi: Boolean = false,
    aiErrorMessage: String? = null,
    onRetryAiAnalysis: (() -> Unit)? = null,
    onExplainMore: (() -> Unit)? = null,
    onRetryOperation: (() -> Unit)? = null,
    onViewHistory: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showTechnical by remember { mutableStateOf(false) }
    val explanation = report.aiDiagnosis ?: report.localDiagnosis

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, OmniTokens.semanticError().copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = OmniTokens.semanticError().copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = OmniTokens.semanticError(),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = report.error.category.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = OmniTokens.semanticError(),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = explanation.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (explanation.isAiGenerated) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (report.error.errorCode.isNotBlank()) {
                Text(
                    text = "Error: ${report.error.errorCode}",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "What happened?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = explanation.simpleExplanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Why did this happen?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = explanation.whyItHappened,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (explanation.recommendations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Recommended solution",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    explanation.recommendations.forEachIndexed { idx, rec ->
                        val badgeColor = when (rec.safetyLevel) {
                            FixSafetyLevel.POTENTIALLY_DESTRUCTIVE -> OmniTokens.semanticError()
                            FixSafetyLevel.PERMISSION_ACTION, FixSafetyLevel.ADVANCED_TECHNICAL -> OmniTokens.semanticWarning()
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${idx + 1}. ${rec.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = badgeColor,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = rec.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (rec.potentialImpact.isNotBlank()) {
                                    Text(
                                        text = "Impact: ${rec.potentialImpact}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OmniTokens.semanticWarning(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Confidence: ${explanation.confidence.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isAnalyzingAi) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "Analyzing with Omni AI...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else if (!aiErrorMessage.isNullOrBlank()) {
                Text(
                    text = "AI analysis unavailable: $aiErrorMessage",
                    style = MaterialTheme.typography.bodySmall,
                    color = OmniTokens.semanticWarning(),
                )
            }

            AnimatedVisibility(visible = showTechnical) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Module: ${report.error.module.displayName} • Op: ${report.error.operation}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = report.error.sanitizedMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        if (report.error.sanitizedLogs.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = report.error.sanitizedLogs,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onRetryAiAnalysis != null) {
                    AssistChip(
                        onClick = onRetryAiAnalysis,
                        enabled = !isAnalyzingAi,
                        label = { Text(if (report.aiDiagnosis == null) "Analyze with AI" else "Retry AI") },
                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp)) },
                    )
                }
                if (onExplainMore != null) {
                    TextButton(onClick = onExplainMore) {
                        Text("Explain More")
                    }
                }
                TextButton(onClick = { showTechnical = !showTechnical }) {
                    Icon(
                        if (showTechnical) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showTechnical) "Hide Details" else "Technical Details")
                }
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val text = "${report.error.title}\n${report.error.errorCode}\n${report.error.sanitizedMessage}"
                    cm?.setPrimaryClip(ClipData.newPlainText("OmniShizuku Error", text))
                }) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                if (onRetryOperation != null) {
                    OutlinedButton(onClick = onRetryOperation) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
                if (onViewHistory != null) {
                    TextButton(onClick = onViewHistory) {
                        Icon(Icons.Rounded.History, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("History")
                    }
                }
            }
        }
    }
}
