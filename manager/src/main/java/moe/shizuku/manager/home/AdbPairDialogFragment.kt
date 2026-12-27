@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package moe.shizuku.manager.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.adb.AdbInvalidPairingCodeException
import moe.shizuku.manager.adb.AdbKey
import moe.shizuku.manager.adb.AdbKeyException
import moe.shizuku.manager.adb.AdbMdns
import moe.shizuku.manager.adb.AdbPairingClient
import moe.shizuku.manager.adb.PreferenceAdbKeyStore
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import java.net.ConnectException

@RequiresApi(Build.VERSION_CODES.R)
@Composable
fun AdbPairDialog(
    inPairingWindow: Boolean,
    onDismissRequest: () -> Unit,
    onPairSuccess: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    // 0 = Automatic (Accessibility auto-read), 1 = Manual (type 6-digit code & port)
    var pairingMode by rememberSaveable { mutableIntStateOf(0) }
    var discoveredPort by remember { mutableIntStateOf(-1) }
    var portText by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var portError by remember { mutableStateOf<String?>(null) }
    var pairingCodeError by remember { mutableStateOf<String?>(null) }
    var isPairing by remember { mutableStateOf(false) }

    var accessibilityEnabled by remember { mutableStateOf(context.isAccessibilityEnabled()) }
    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
    }

    // Re-check permissions when returning from Accessibility / System Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityEnabled = context.isAccessibilityEnabled()
                notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(inPairingWindow, pairingMode) {
        if (pairingMode != 1 || !inPairingWindow) return@DisposableEffect onDispose {}

        val adbMdns = AdbMdns(context, AdbMdns.TLS_PAIRING) { port ->
            discoveredPort = port
            if (port in 1..65535) {
                portText = port.toString()
                portError = null
            }
        }
        adbMdns.start()

        onDispose {
            adbMdns.stop()
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_adb_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                when {
                    pairingMode == 0 -> "Wireless ADB Auto-Pair"
                    !inPairingWindow -> stringResource(R.string.adb_pairing_requires_multi_window)
                    discoveredPort !in 1..65535 -> stringResource(R.string.dialog_adb_pairing_discovery)
                    else -> stringResource(R.string.dialog_adb_pairing_title)
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Pill toggle: Automatic vs Manual
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Automatic", "Manual").forEachIndexed { idx, label ->
                        val selected = pairingMode == idx
                        GlassPillSurface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { pairingMode = idx },
                            shape = RoundedCornerShape(999.dp),
                            containerColor = if (selected) {
                                GlassPillDefaults.activePillColor(alpha = 0.34f)
                            } else {
                                GlassPillDefaults.containerColor(alpha = 0.48f)
                            },
                            borderBrush = SolidColor(
                                if (selected) {
                                    GlassPillDefaults.activePillBorderColor(alpha = 0.65f)
                                } else {
                                    GlassPillDefaults.containerBorderColor(alpha = 0.42f)
                                }
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                if (pairingMode == 0) {
                    Text(
                        text = "Works before Shizuku is started. Grant the permissions below, then open Wireless Debugging and tap \"Pair device with pairing code\" — OmniShizuku reads the code and starts automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Permission 1: Accessibility Service
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = GlassPillDefaults.containerColor(alpha = 0.56f),
                        borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.42f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (accessibilityEnabled) Icons.Outlined.CheckCircle else Icons.Outlined.AccessibilityNew,
                                contentDescription = null,
                                tint = if (accessibilityEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Pair Accessibility",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (accessibilityEnabled) "Ready" else "Reads pairing code from Settings",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!accessibilityEnabled) {
                                OmniOutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }.onFailure {
                                            Toast.makeText(context, "Could not open Accessibility Settings", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Enable")
                                }
                            }
                        }
                    }

                    // Permission 2: Notifications (Android 13+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        GlassPillSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.56f),
                            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.42f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (notificationsGranted) Icons.Outlined.CheckCircle else Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (notificationsGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Notifications",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (notificationsGranted) "Granted" else "Shows pairing status & fallback input",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!notificationsGranted) {
                                    OmniOutlinedButton(
                                        onClick = {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    ) {
                                        Text("Allow")
                                    }
                                }
                            }
                        }
                    }

                    if (accessibilityEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Ready! Tap \"Open Wireless Debugging\" below.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Enable Accessibility first, or switch to Manual mode.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (!inPairingWindow) {
                    Text(
                        text = stringResource(R.string.adb_pairing_requires_multi_window_reason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (discoveredPort !in 1..65535) {
                    Text(
                        text = stringResource(R.string.dialog_adb_pairing_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LoadingIndicator(
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = {
                            pairingCode = it.filter(Char::isDigit).take(6)
                            pairingCodeError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text(stringResource(R.string.dialog_adb_pairing_paring_code)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = pairingCodeError != null,
                        supportingText = pairingCodeError?.let { error ->
                            { Text(error) }
                        }
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = {
                            portText = it.filter(Char::isDigit).take(5)
                            portError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        label = { Text(stringResource(R.string.dialog_adb_port)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = portError != null,
                        supportingText = portError?.let { error ->
                            { Text(error) }
                        }
                    )
                    if (isPairing) {
                        LoadingIndicator(
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (pairingMode == 0) {
                    OmniPrimaryButton(
                        enabled = accessibilityEnabled,
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                Toast.makeText(context, "Open Developer Options → Wireless Debugging", Toast.LENGTH_SHORT).show()
                            }
                            onDismissRequest()
                        }
                    ) {
                        Text("Open Wireless Debugging")
                    }
                } else if (!inPairingWindow) {
                    OmniPrimaryButton(onClick = onDismissRequest) {
                        Text(stringResource(android.R.string.ok))
                    }
                } else if (discoveredPort !in 1..65535) {
                    OmniPrimaryButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                            }
                        }
                    ) {
                        Text(stringResource(R.string.development_settings))
                    }
                } else {
                    OmniPrimaryButton(
                        enabled = !isPairing && pairingCode.length == 6 && portText.isNotBlank(),
                        onClick = {
                            val port = portText.toIntOrNull() ?: -1
                            if (port !in 1..65535) {
                                portError = context.getString(R.string.dialog_adb_invalid_port)
                                return@OmniPrimaryButton
                            }

                            isPairing = true
                            scope.launch(Dispatchers.IO) {
                                val host = "127.0.0.1"
                                val key = try {
                                    AdbKey(PreferenceAdbKeyStore(ShizukuSettings.getPreferences()), "shizuku")
                                } catch (e: Throwable) {
                                    withContext(Dispatchers.Main) {
                                        isPairing = false
                                        Toast.makeText(context, context.getString(R.string.adb_error_key_store), Toast.LENGTH_LONG)
                                            .apply { setGravity(Gravity.CENTER, 0, 0) }.show()
                                    }
                                    return@launch
                                }

                                val result = runCatching {
                                    AdbPairingClient(host, port, pairingCode, key).start()
                                }

                                withContext(Dispatchers.Main) {
                                    isPairing = false
                                    result.onSuccess { success ->
                                        if (success) {
                                            onPairSuccess()
                                        }
                                    }.onFailure { err ->
                                        when (err) {
                                            is ConnectException -> {
                                                portError = context.getString(R.string.cannot_connect_port)
                                            }
                                            is AdbInvalidPairingCodeException -> {
                                                pairingCodeError = context.getString(R.string.paring_code_is_wrong)
                                            }
                                            is AdbKeyException -> {
                                                Toast.makeText(context, context.getString(R.string.adb_error_key_store), Toast.LENGTH_LONG)
                                                    .apply { setGravity(Gravity.CENTER, 0, 0) }.show()
                                            }
                                            else -> {
                                                portError = err.message ?: context.getString(R.string.cannot_connect_port)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        Text(stringResource(android.R.string.ok))
                    }
                }
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismissRequest) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}
