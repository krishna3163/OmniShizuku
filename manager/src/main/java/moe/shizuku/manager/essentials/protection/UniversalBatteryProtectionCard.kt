// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.essentials.protection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow

/**
 * Material 3 Battery Protection capability & status card showing truthful protection state,
 * OEM compatibility details, device profile, and sliding threshold selector (60%–100%).
 */
@Composable
fun UniversalBatteryProtectionCard(
    profile: DeviceBatteryProfile,
    capability: ChargingControlCapability,
    selectedThresholdPercent: Int,
    onThresholdSelected: (Int) -> Unit,
    lastVerifiedLabel: String?,
    modifier: Modifier = Modifier
) {
    val oemEntry = OemBatteryCompatibilityRegistry.match(profile)
    val thresholds = OemBatteryCompatibilityRegistry.SUPPORTED_THRESHOLDS
    val selectedIdx = thresholds.indexOf(selectedThresholdPercent).coerceAtLeast(0)

    val badgeContainer = when (capability.status) {
        ProtectionStatus.HARDWARE_PROTECTION_ACTIVE,
        ProtectionStatus.SYSTEM_PROTECTION_ACTIVE -> MaterialTheme.colorScheme.primaryContainer
        ProtectionStatus.PERMISSION_REQUIRED,
        ProtectionStatus.VERIFICATION_FAILED -> MaterialTheme.colorScheme.errorContainer
        ProtectionStatus.MONITORING_ONLY,
        ProtectionStatus.UNSUPPORTED_DEVICE -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeContent = when (capability.status) {
        ProtectionStatus.HARDWARE_PROTECTION_ACTIVE,
        ProtectionStatus.SYSTEM_PROTECTION_ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
        ProtectionStatus.PERMISSION_REQUIRED,
        ProtectionStatus.VERIFICATION_FAILED -> MaterialTheme.colorScheme.onErrorContainer
        ProtectionStatus.MONITORING_ONLY,
        ProtectionStatus.UNSUPPORTED_DEVICE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Battery Protection",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Surface(shape = RoundedCornerShape(999.dp), color = badgeContainer) {
                    Text(
                        text = capability.status.label,
                        color = badgeContent,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "${oemEntry.displayName} • ${profile.model} (Android ${profile.androidVersion}, API ${profile.apiLevel})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = capability.failureReason ?: oemEntry.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SlidingPillFilterChipRow(
                chips = thresholds.take(5).map { "$it%" },
                selectedIndex = selectedIdx.coerceIn(0, 4),
                onChipSelected = { idx -> onThresholdSelected(thresholds[idx]) }
            )

            if (!lastVerifiedLabel.isNullOrBlank()) {
                Text(
                    text = "Last verified: $lastVerifiedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
