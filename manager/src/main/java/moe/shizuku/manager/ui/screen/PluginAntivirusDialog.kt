package moe.shizuku.manager.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.plugin.PreparedPluginScan
import moe.shizuku.manager.security.safety.AntivirusVerdict
import moe.shizuku.manager.security.safety.SafetyCheckStatus
import moe.shizuku.manager.ui.component.ScrollToBottomButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.selection.OmniCheckboxRow
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing

/**
 * Displays the on-device + cloud Antivirus scan report for any plugin `.zip` or `.apk`
 * downloaded from the Labs Store, GitHub, a URL, or local storage before installation.
 */
@Composable
internal fun PluginAntivirusDialog(
    scanned: PreparedPluginScan.Scanned,
    onDismiss: () -> Unit,
    onConfirmInstall: () -> Unit,
) {
    val report = scanned.report
    val semantic = OmniDesignTokens.colors
    var riskAccepted by remember(report.sha256) {
        mutableStateOf(report.verdict == AntivirusVerdict.CLEAN)
    }

    val icon = when (report.verdict) {
        AntivirusVerdict.CLEAN -> Icons.Outlined.VerifiedUser
        AntivirusVerdict.SUSPICIOUS -> Icons.Outlined.GppMaybe
        AntivirusVerdict.MALICIOUS -> Icons.Outlined.GppBad
    }
    val bannerContainer = when (report.verdict) {
        AntivirusVerdict.CLEAN -> semantic.successContainer
        AntivirusVerdict.SUSPICIOUS -> semantic.warningContainer
        AntivirusVerdict.MALICIOUS -> semantic.errorContainer
    }
    val bannerContent = when (report.verdict) {
        AntivirusVerdict.CLEAN -> semantic.onSuccessContainer
        AntivirusVerdict.SUSPICIOUS -> semantic.onWarningContainer
        AntivirusVerdict.MALICIOUS -> semantic.onErrorContainer
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OmniShapes.Dialog,
        icon = { Icon(icon, contentDescription = null, tint = bannerContent) },
        title = {
            Text(
                when (report.verdict) {
                    AntivirusVerdict.CLEAN -> "Antivirus: Clean"
                    AntivirusVerdict.SUSPICIOUS -> "Antivirus: Warnings Found"
                    AntivirusVerdict.MALICIOUS -> "Antivirus: Threat Blocked"
                }
            )
        },
        text = {
            val scrollState = rememberScrollState()
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
                ) {
                    Surface(
                        color = bannerContainer,
                        shape = OmniShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(OmniSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(OmniSpacing.Xs)
                        ) {
                            Text(
                                text = "${scanned.plugin.name} (${report.entriesScanned} entries scanned)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerContent
                            )
                            Text(
                                text = when (report.verdict) {
                                    AntivirusVerdict.CLEAN ->
                                        "Offline heuristic, Zip-Slip, binary/script, and hash checks found no threats."
                                    AntivirusVerdict.SUSPICIOUS ->
                                        "Suspicious patterns or privileged operations were flagged below. Install only if you trust the author."
                                    AntivirusVerdict.MALICIOUS ->
                                        "Dangerous or malicious patterns were detected. This warning is informational so you can review the findings — you can still tap \"I Want to Proceed\" below at your own risk."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerContent
                            )
                        }
                    }

                    MetadataLine("SHA-256", report.sha256.take(32) + if (report.sha256.length > 32) "…" else "")
                    report.signerSha256?.let { cert ->
                        MetadataLine("APK Signer", cert.take(29) + "…")
                    }
                    MetadataLine("VirusTotal", formatCloudStatus(report.virusTotal))
                    MetadataLine("Pithus", formatCloudStatus(report.pithus))

                    if (report.findings.isNotEmpty()) {
                        Text(
                            text = "Scan Findings (${report.findings.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        report.findings.forEach { finding ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = OmniShapes.CardCompact,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "[${finding.severity.label}] ${finding.category}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.error
                                    )
                                    Text(
                                        text = finding.location,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = finding.detail,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    if (report.verdict != AntivirusVerdict.CLEAN) {
                        OmniCheckboxRow(
                            title = if (report.verdict == AntivirusVerdict.MALICIOUS) {
                                "I reviewed the threat info above, understand the risk, and want to proceed."
                            } else {
                                "I reviewed the antivirus warnings above and trust this plugin."
                            },
                            checked = riskAccepted,
                            onCheckedChange = { riskAccepted = it }
                        )
                    }
                }
                ScrollToBottomButton(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        },
        confirmButton = {
            if (report.verdict != AntivirusVerdict.CLEAN) {
                Button(
                    enabled = riskAccepted,
                    onClick = onConfirmInstall,
                    shape = OmniShapes.Button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.error,
                        contentColor = semantic.onError
                    )
                ) {
                    Text(
                        when (report.verdict) {
                            AntivirusVerdict.SUSPICIOUS -> "Install Anyway"
                            AntivirusVerdict.MALICIOUS -> "I Want to Proceed"
                            AntivirusVerdict.CLEAN -> "Install Safely"
                        }
                    )
                }
            } else {
                OmniPrimaryButton(
                    enabled = riskAccepted,
                    onClick = onConfirmInstall
                ) {
                    Text("Install Safely")
                }
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text(if (report.verdict == AntivirusVerdict.MALICIOUS) "Close & Delete" else "Cancel")
            }
        }
    )
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value.ifBlank { "Unavailable" },
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace
        )
    }
}

private fun formatCloudStatus(status: SafetyCheckStatus): String = when (status) {
    SafetyCheckStatus.Loading -> "Scanning…"
    SafetyCheckStatus.KeyRequired -> "Offline-only (set API key in Settings for cloud scan)"
    is SafetyCheckStatus.Done -> listOfNotNull(status.headline, status.supporting).joinToString(" · ")
    is SafetyCheckStatus.Failed -> "Unavailable (${status.message})"
}
