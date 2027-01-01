package moe.shizuku.manager.dfroot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.utils.RootBinaryDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku
import java.io.File

/**
 * Root & Privilege Environment Inspector (clean-room GPL-3.0 implementation).
 * Note: Upstream DFRoot (GPL-2.0-only) exploit code was completely removed for GPL-3.0 compliance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DFRootScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf("Tap Check Environment to inspect su / Shizuku status.") }
    var checked by remember { mutableStateOf(false) }
    var rootBadge by remember { mutableStateOf("Not checked") }
    var rootFound by remember { mutableStateOf(false) }
    var shizukuBadge by remember { mutableStateOf("Not checked") }
    var shizukuOk by remember { mutableStateOf(false) }
    var selinuxBadge by remember { mutableStateOf("Not checked") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Root & Privilege Check", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            }
                        }
                        Text("Environment Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        shape = RoundedCornerShape(999.dp),
                        onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    val shizukuRunning = ShizukuStateMachine.isRunning()
                                    val uid = if (shizukuRunning) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
                                    val suPaths = RootBinaryDetector.findSuBinaryPaths()
                                    val hasRootShell = uid == 0 || suPaths.isNotEmpty()
                                    val mode = if (uid == 0) "Root (UID 0)" else if (uid >= 0) "ADB (UID $uid)" else "Unprivileged"
                                    val suLabel = when {
                                        suPaths.isNotEmpty() -> suPaths.joinToString()
                                        uid == 0 -> "Root shell (UID 0)"
                                        else -> "None"
                                    }
                                    val summary = buildString {
                                        append("Shizuku: ${if (shizukuRunning) "Running" else "Stopped"}")
                                        if (uid >= 0) append(" (UID $uid)")
                                        append(" · su: $suLabel")
                                    }
                                    val badge = when {
                                        suPaths.isNotEmpty() -> "Found (${suPaths.size})"
                                        uid == 0 -> "Root shell"
                                        else -> "Not found"
                                    }
                                    Triple(
                                        hasRootShell to badge,
                                        shizukuRunning to if (shizukuRunning) "Running" else "Stopped",
                                        mode to summary
                                    )
                                }
                                checked = true
                                rootFound = res.first.first
                                rootBadge = res.first.second
                                shizukuOk = res.second.first
                                shizukuBadge = res.second.second
                                selinuxBadge = res.third.first
                                statusText = res.third.second
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.ManageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Check Environment")
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AssignmentTurnedIn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text("Checks included", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    EnvCheckRow(Icons.Outlined.Terminal, "Root Binary (su)", rootBadge, checked && rootFound)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EnvCheckRow(Icons.Outlined.Extension, "Shizuku Service", shizukuBadge, checked && shizukuOk)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    EnvCheckRow(Icons.Outlined.Security, "SELinux & Shell Mode", selinuxBadge, checked && shizukuOk)
                }
            }
        }
    }
}

@Composable
private fun EnvCheckRow(icon: ImageVector, label: String, status: String, positive: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (positive) Color(0xFF166534) else MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                status,
                style = MaterialTheme.typography.labelSmall,
                color = if (positive) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}
