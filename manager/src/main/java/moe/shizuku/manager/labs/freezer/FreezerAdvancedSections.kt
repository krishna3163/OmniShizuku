package moe.shizuku.manager.labs.freezer

import android.content.Context
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabConfirmationDialog
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryDialog
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.theme.OmniTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID


@Composable
internal fun FreezerGroupsTab(
    groups: List<FreezerCustomGroup>,
    busy: Boolean,
    onFreezeGroup: (FreezerCustomGroup) -> Unit,
    onDefrostGroup: (FreezerCustomGroup) -> Unit,
    onPinGroup: (FreezerCustomGroup) -> Unit,
    onDeleteGroup: (FreezerCustomGroup) -> Unit
) {
    if (groups.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Select apps in the Apps tab and tap \"Save Group\" to create a batch freeze group.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(groups, key = { it.id }) { group ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(group.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${group.packages.size} app(s)", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { onDeleteGroup(group) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete group")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onFreezeGroup(group) }, enabled = !busy) { Text("Freeze Group") }
                            OutlinedButton(onClick = { onDefrostGroup(group) }, enabled = !busy) { Text("Defrost") }
                            OutlinedButton(onClick = { onPinGroup(group) }) { Text("Pin Shortcut") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FreezerAutomationTab(
    config: FreezerAutoConfig,
    apps: List<FreezableApp>,
    onUpdate: (FreezerAutoConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Automatic Freezer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (config.enabled) "Foreground service active for screen-off rules" else "Disabled",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onUpdate(config.copy(enabled = it)) }
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text("Screen-off freeze delay: ${config.screenOffDelaySeconds}s", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = config.screenOffDelaySeconds.toFloat(),
                onValueChange = { onUpdate(config.copy(screenOffDelaySeconds = it.toInt())) },
                valueRange = 0f..300f
            )
        }

        ToggleRow("Freeze on screen off", config.freezeOnScreenOff) {
            onUpdate(config.copy(freezeOnScreenOff = it))
        }
        ToggleRow("Skip automatic freeze while charging", config.skipWhileCharging) {
            onUpdate(config.copy(skipWhileCharging = it))
        }
        ToggleRow("Exclude critical & system apps", config.excludeSystemApps) {
            onUpdate(config.copy(excludeSystemApps = it))
        }
        ToggleRow("Exclude alarm clock apps", config.excludeAlarmApps) {
            onUpdate(config.copy(excludeAlarmApps = it))
        }
        ToggleRow("Exclude messaging apps", config.excludeMessagingApps) {
            onUpdate(config.copy(excludeMessagingApps = it))
        }
        ToggleRow("Exclude navigation apps", config.excludeNavigationApps) {
            onUpdate(config.copy(excludeNavigationApps = it))
        }

        Text(
            "Target apps for auto-freeze (${config.targetPackages.size} selected)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        apps.filter { !it.isSystemApp && !it.isProtectedCritical }.take(40).forEach { app ->
            val checked = app.packageName in config.targetPackages
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = if (checked) config.targetPackages - app.packageName else config.targetPackages + app.packageName
                        onUpdate(config.copy(targetPackages = next))
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun FreezerRecoveryTab(
    disabledApps: List<FreezableApp>,
    busy: Boolean,
    onEnable: (FreezableApp) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "recovery_info_banner") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Emergency Recovery lists all currently disabled or suspended packages so you can immediately re-enable a launcher or system component.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        itemsIndexed(disabledApps, key = { index, app -> "${app.packageName}#$index" }) { _, app ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(packageName = app.packageName, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.appName, fontWeight = FontWeight.SemiBold)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(onClick = { onEnable(app) }, enabled = !busy) {
                            Text("Re-enable")
                        }
                    }
                }
            }
        }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FreezerAppDetailDialog(
    app: FreezableApp,
    onDismiss: () -> Unit,
    onFreezeOrDefrost: () -> Unit,
    onDefrostAndLaunch: () -> Unit,
    onRestorePrevious: () -> Unit,
    onPinShortcut: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenStore: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.appName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Package: ${app.packageName}", style = MaterialTheme.typography.bodySmall)
                Text("Version: ${app.versionName} (${app.versionCode})", style = MaterialTheme.typography.bodySmall)
                app.installedSizeBytes?.let { bytes ->
                    Text("APK size: ${"%.1f".format(bytes / (1024f * 1024f))} MB", style = MaterialTheme.typography.bodySmall)
                }
                Text("Type: ${if (app.isSystemApp) "System App" else "User App"} · ${app.category.label}", style = MaterialTheme.typography.bodySmall)
                Text("State: ${if (app.isFrozen) "Frozen" else "Active"}", style = MaterialTheme.typography.bodySmall)
                app.protectionReason?.let { reason ->
                    Text("Protection: $reason", style = MaterialTheme.typography.labelSmall, color = OmniTokens.semanticWarning())
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenAppInfo) { Text("App Info") }
                    OutlinedButton(onClick = onOpenStore) { Text("Store") }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (app.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorite"
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPinShortcut) { Text("Pin Shortcut") }
                    OutlinedButton(onClick = onRestorePrevious) { Text("Restore State") }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.isFrozen) {
                    OutlinedButton(onClick = onDefrostAndLaunch) { Text("Defrost & Launch") }
                }
                Button(onClick = onFreezeOrDefrost) {
                    Text(if (app.isFrozen) "Defrost" else "Freeze")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun FreezerSecuritySettingsDialog(
    state: FreezerStateStore,
    onSave: (FreezerStateStore) -> Unit,
    onSetPin: (String) -> Unit,
    onClearPin: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf(state.freezeMethod) }
    var confirmSystem by remember { mutableStateOf(state.securityConfig.confirmSystemApps) }
    var biometric by remember { mutableStateOf(state.securityConfig.biometricEnabled) }
    var newPin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Freezer Method & Security") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Freeze Mechanism", style = MaterialTheme.typography.labelLarge)
                FreezeMethod.entries.forEach { method ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMethod = method },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method }
                        )
                        Column {
                            Text(method.label, style = MaterialTheme.typography.bodyMedium)
                            Text(method.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                ToggleRow("Confirm before freezing system apps", confirmSystem) { confirmSystem = it }
                ToggleRow("Allow Biometric unlock", biometric) { biometric = it }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text(if (state.securityConfig.pinEnabled) "Change PIN" else "Set Freezer PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (newPin.length >= 4) {
                        OutlinedButton(onClick = { onSetPin(newPin); newPin = "" }) {
                            Text("Save PIN")
                        }
                    }
                    if (state.securityConfig.pinEnabled) {
                        OutlinedButton(onClick = onClearPin) { Text("Remove PIN") }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    state.copy(
                        freezeMethod = selectedMethod,
                        securityConfig = state.securityConfig.copy(
                            confirmSystemApps = confirmSystem,
                            biometricEnabled = biometric
                        )
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun CreateGroupDialog(
    initialPackages: Set<String>,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create App Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Creating group with ${initialPackages.size} selected app(s).")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name.trim()) }, enabled = name.trim().isNotEmpty()) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal fun triggerBiometricUnlock(context: Context, onUnlocked: () -> Unit) {
    val activity = context as? FragmentActivity ?: return
    val manager = BiometricManager.from(context)
    val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
    if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
        Toast.makeText(context, "Biometric hardware unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onUnlocked()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock App Freezer")
        .setSubtitle("Authenticate to access frozen apps")
        .setNegativeButtonText("Use PIN")
        .build()
    prompt.authenticate(info)
}

@Composable
internal fun FreezerInfoDialog(
    capability: LabCapability?,
    dashboard: FreezerDashboardStats,
    freezeMethod: FreezeMethod,
    onGrantShizuku: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = { Text("About App Freezer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Freeze, defrost, organize, and automate app states safely without deleting app data.",
                    style = MaterialTheme.typography.bodyMedium
                )
                capability?.let { cap ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (cap.isAvailable) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (cap.isAvailable) {
                                    "Status: Ready${cap.activeMode?.let { " (${it.name})" } ?: ""}"
                                } else {
                                    "Status: Action Required"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(cap.statusReason, style = MaterialTheme.typography.bodySmall)
                            cap.oemNote?.let { note ->
                                Text(note, style = MaterialTheme.typography.labelSmall)
                            }
                            if (!cap.isAvailable) {
                                TextButton(onClick = onGrantShizuku) {
                                    Text("Grant Shizuku")
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Freeze Mechanism", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text("${freezeMethod.label} — ${freezeMethod.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("App Summary", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Total: ${dashboard.totalInstalled} · Frozen: ${dashboard.frozenCount} · Active: ${dashboard.activeCount}\nUser: ${dashboard.userCount} · System: ${dashboard.systemCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "Tip: Use the Recovery tab if any disabled system app or launcher needs to be re-enabled immediately.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun resMessage(result: LabOperationResult<*>): String = when (result) {
    is LabOperationResult.Success -> result.message
    is LabOperationResult.Failure -> result.message
}
