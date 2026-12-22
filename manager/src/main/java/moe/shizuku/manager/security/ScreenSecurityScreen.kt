package moe.shizuku.manager.security

import android.content.Context
import android.content.Intent
import android.hardware.SensorPrivacyManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenSecurityScreen(
    bottomPadding: Dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var disableSecureWindows by remember { mutableStateOf(false) }
    var usbDebugging by remember { mutableStateOf(false) }
    var cameraToggleSupported by remember { mutableStateOf<Boolean?>(null) }
    var microphoneToggleSupported by remember { mutableStateOf<Boolean?>(null) }
    var loading by remember { mutableStateOf(true) }

    fun refresh() {
        loading = true
        scope.launch {
            val values = withContext(Dispatchers.IO) {
                Triple(
                    ScreenSecurityManager.isSecureWindowsDisabled() to ScreenSecurityManager.isUsbDebuggingEnabled(),
                    sensorToggleSupported(context, SensorPrivacyManager.Sensors.CAMERA),
                    sensorToggleSupported(context, SensorPrivacyManager.Sensors.MICROPHONE)
                )
            }
            disableSecureWindows = values.first.first
            usbDebugging = values.first.second
            cameraToggleSupported = values.second
            microphoneToggleSupported = values.third
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text("Screen Security & DRM"); Text("View supported capture/security controls. No universal bypass is provided.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (loading) {
                OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    // FLAG_SECURE Bypass Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("DRM & Banking Screenshots", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Bypasses WindowManager FLAG_SECURE restrictions. Allows screenshots and screen recording in banking apps, streaming services, and incognito tabs.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Switch(
                                checked = disableSecureWindows,
                                onCheckedChange = { checked ->
                                    disableSecureWindows = checked
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            ScreenSecurityManager.setDisableSecureWindows(checked)
                                        }
                                        if (ok) {
                                            Toast.makeText(context, if (checked) "FLAG_SECURE bypassed!" else "Restored secure windows", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    // USB Debugging Auto-Guard Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Usb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("USB Debugging Switch", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Quick toggle to enable or disable adb debugging interface on demand without entering Developer Options.",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Switch(
                                checked = usbDebugging,
                                onCheckedChange = { checked ->
                                    usbDebugging = checked
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            ScreenSecurityManager.setUsbDebugging(checked)
                                        }
                                        if (ok) {
                                            Toast.makeText(context, if (checked) "USB Debugging Enabled" else "USB Debugging Disabled", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Privacy indicators", fontWeight = FontWeight.Bold)
                            Text(
                                "This reports whether Android exposes a camera or microphone privacy control, not whether a sensor is currently active or blocked. Android's system privacy indicators are authoritative for live access.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PrivacyStateRow("Camera control", cameraToggleSupported)
                            PrivacyStateRow("Microphone control", microphoneToggleSupported)
                            OmniTextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_PRIVACY_SETTINGS))
                                    }
                                }
                            ) {
                                Text("Open Android privacy settings")
                            }
                        }
                    }
                }

                item {
                    // In-App Biometric Protection Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Biometric Authentication Gate", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Hardware-backed biometric or device PIN verification protects OmniShizuku settings, privileged shell executions, and device owner delegation.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun sensorToggleSupported(context: Context, sensor: Int): Boolean? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val manager = context.getSystemService(SensorPrivacyManager::class.java) ?: return null
    return runCatching {
        manager.supportsSensorToggle(sensor)
    }.getOrNull()
}

@Composable
private fun PrivacyStateRow(label: String, blocked: Boolean?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            when (blocked) {
                true -> "Available in Android"
                false -> "Not exposed by Android"
                null -> "Unavailable on this Android version"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
