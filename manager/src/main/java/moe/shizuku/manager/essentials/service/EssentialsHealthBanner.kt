package moe.shizuku.manager.essentials.service

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Unified permission & service-health card for Essentials screens.
 * Uses [EssentialsHealth] (#1895 reconciliation) so users never see stale toggles,
 * and exposes 1-tap Shizuku auto-grant/repair when the daemon is running.
 */
@Composable
fun EssentialsHealthBanner(
    requireAccessibility: Boolean = true,
    requireNotificationListener: Boolean = false,
    requireOverlay: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var accEnabled by remember { mutableStateOf(EssentialsHealth.isAccessibilityEnabled(context)) }
    var notifEnabled by remember { mutableStateOf(EssentialsHealth.isNotificationListenerEnabled(context)) }
    var overlayGranted by remember { mutableStateOf(EssentialsHealth.canDrawOverlays(context)) }
    var repairing by remember { mutableStateOf(false) }

    fun refresh() {
        accEnabled = EssentialsHealth.isAccessibilityEnabled(context)
        notifEnabled = EssentialsHealth.isNotificationListenerEnabled(context)
        overlayGranted = EssentialsHealth.canDrawOverlays(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val missingAcc = requireAccessibility && !accEnabled
    val missingNotif = requireNotificationListener && !notifEnabled
    val missingOverlay = requireOverlay && !overlayGranted && !accEnabled

    if (!missingAcc && !missingNotif && !missingOverlay) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    "System services connected & ready",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
        return
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    "Permission Setup Required",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            if (missingAcc) {
                Text(
                    "• Essentials Accessibility Service is off (needed for system overlays, hardware buttons & screen-off cleanup).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (missingNotif) {
                Text(
                    "• Notification Access is off (needed for live notifications, media info & Edge Lighting).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (missingOverlay) {
                Text(
                    "• Display Over Other Apps permission is needed when Accessibility is off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (EssentialsHealth.shizukuReady() && (missingAcc || missingNotif)) {
                    Button(
                        enabled = !repairing,
                        onClick = {
                            repairing = true
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    if (missingAcc) EssentialsHealth.repairAccessibilityViaShizuku(context)
                                    if (missingNotif) EssentialsHealth.grantNotificationListenerViaShizuku(context)
                                }
                                refresh()
                                EssentialsAccessibilityService.requestRefresh(context)
                                repairing = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (repairing) "Enabling..." else "Auto-Enable via Shizuku")
                    }
                }
                if (missingAcc) {
                    OutlinedButton(onClick = { EssentialsHealth.openAccessibilitySettings(context) }) {
                        Text("Accessibility")
                    }
                }
                if (missingNotif) {
                    OutlinedButton(onClick = { EssentialsHealth.openNotificationListenerSettings(context) }) {
                        Text("Notifications")
                    }
                }
                if (missingOverlay && !missingAcc) {
                    OutlinedButton(onClick = { EssentialsHealth.openOverlaySettings(context) }) {
                        Text("Overlay")
                    }
                }
            }
        }
    }
}
