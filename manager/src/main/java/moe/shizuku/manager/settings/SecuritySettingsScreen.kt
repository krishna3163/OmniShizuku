package moe.shizuku.manager.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import java.io.File
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.compat.DeviceCompatibilityHelper
import moe.shizuku.manager.utils.Diag
import moe.shizuku.manager.utils.FirebaseTelemetry
import moe.shizuku.manager.utils.launchBugReportByGmail
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.SettingsRow
import moe.shizuku.manager.ui.compose.SwitchSettingsRow
import moe.shizuku.manager.ui.components.actions.OmniTextButton

@Composable
fun SecuritySettingsContent() {
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    var isAuthEnabled by remember { mutableStateOf(SecuritySettings.isAuthEnabled) }
    var timeoutSeconds by remember { mutableIntStateOf(SecuritySettings.timeoutSeconds) }
    var authAppOpen by remember { mutableStateOf(SecuritySettings.authOnAppOpen) }
    var authPermissions by remember { mutableStateOf(SecuritySettings.authOnPermissions) }
    var authServer by remember { mutableStateOf(SecuritySettings.authOnServer) }
    var authDeviceOwner by remember { mutableStateOf(SecuritySettings.authOnDeviceOwner) }
    var authStubs by remember { mutableStateOf(SecuritySettings.authOnStubs) }
    var authShell by remember { mutableStateOf(SecuritySettings.authOnShell) }
    var authModules by remember { mutableStateOf(SecuritySettings.authOnModules) }
    var clipboardAutoClearSec by remember { mutableIntStateOf(SecuritySettings.clipboardAutoClearSeconds) }
    var restrictUsbLockscreen by remember { mutableStateOf(SecuritySettings.restrictUsbAdbOnLockscreen) }
    var localCrashCapture by remember { mutableStateOf(ShizukuSettings.isCrashReportsEnabled()) }
    var showOemTipsDialog by remember { mutableStateOf(false) }
    val compat = remember { DeviceCompatibilityHelper.inspectCurrentDevice() }
    val authorizedAppsCount = remember {
        runCatching {
            AuthorizationManager.getPackages().count { pi ->
                val uid = pi.applicationInfo?.uid ?: return@count false
                AuthorizationManager.granted(pi.packageName, uid)
            }
        }.getOrDefault(0)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroup(title = stringResource(R.string.settings_security_title)) {
            SwitchSettingsRow(
                icon = R.drawable.ic_security_24dp,
                title = stringResource(R.string.security_require_auth_title),
                summary = stringResource(R.string.security_require_auth_summary),
                checked = isAuthEnabled,
                onCheckedChange = { desiredState ->
                    if (desiredState) {
                        if (activity != null) {
                            AuthManager.authenticate(
                                activity = activity,
                                title = context.getString(R.string.security_auth_prompt_title),
                                onResult = { success ->
                                    if (success) {
                                        SecuritySettings.isAuthEnabled = true
                                        isAuthEnabled = true
                                    } else {
                                        Toast.makeText(context, "Authentication failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        } else {
                            SecuritySettings.isAuthEnabled = true
                            isAuthEnabled = true
                        }
                    } else {
                        if (activity != null) {
                            AuthManager.authenticate(
                                activity = activity,
                                title = context.getString(R.string.security_auth_prompt_title),
                                onResult = { success ->
                                    if (success) {
                                        SecuritySettings.isAuthEnabled = false
                                        isAuthEnabled = false
                                        AuthManager.invalidateSession()
                                    }
                                }
                            )
                        } else {
                            SecuritySettings.isAuthEnabled = false
                            isAuthEnabled = false
                            AuthManager.invalidateSession()
                        }
                    }
                }
            )

            if (isAuthEnabled) {
                GroupDivider()
                val timeoutSummary = when (timeoutSeconds) {
                    60 -> stringResource(R.string.security_timeout_1min)
                    300 -> stringResource(R.string.security_timeout_5min)
                    900 -> stringResource(R.string.security_timeout_15min)
                    1800 -> stringResource(R.string.security_timeout_30min)
                    3600 -> stringResource(R.string.security_timeout_1hour)
                    else -> stringResource(R.string.security_timeout_immediately)
                }

                SettingsRow(
                    icon = R.drawable.ic_schedule_24dp,
                    title = stringResource(R.string.security_timeout_title),
                    summary = timeoutSummary,
                    onClick = {
                        val next = when (timeoutSeconds) {
                            0 -> 60
                            60 -> 300
                            300 -> 900
                            900 -> 1800
                            1800 -> 3600
                            else -> 0
                        }
                        timeoutSeconds = next
                        SecuritySettings.timeoutSeconds = next
                    }
                )
            }
        }

        if (isAuthEnabled) {
            Spacer(modifier = Modifier.height(16.dp))
            SettingsGroup(title = stringResource(R.string.security_protected_actions_title)) {
                SwitchSettingsRow(
                    icon = null,
                    title = stringResource(R.string.security_action_app_open),
                    summary = null,
                    checked = authAppOpen,
                    onCheckedChange = {
                        authAppOpen = it
                        SecuritySettings.authOnAppOpen = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = stringResource(R.string.security_action_permissions),
                    summary = null,
                    checked = authPermissions,
                    onCheckedChange = {
                        authPermissions = it
                        SecuritySettings.authOnPermissions = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = stringResource(R.string.security_action_server),
                    summary = null,
                    checked = authServer,
                    onCheckedChange = {
                        authServer = it
                        SecuritySettings.authOnServer = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = stringResource(R.string.security_action_device_owner),
                    summary = null,
                    checked = authDeviceOwner,
                    onCheckedChange = {
                        authDeviceOwner = it
                        SecuritySettings.authOnDeviceOwner = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = stringResource(R.string.security_action_stubs),
                    summary = null,
                    checked = authStubs,
                    onCheckedChange = {
                        authStubs = it
                        SecuritySettings.authOnStubs = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = "Shell & Terminal Execution",
                    summary = null,
                    checked = authShell,
                    onCheckedChange = {
                        authShell = it
                        SecuritySettings.authOnShell = it
                    }
                )
                GroupDivider()
                SwitchSettingsRow(
                    icon = null,
                    title = "ADB Modules Management",
                    summary = null,
                    checked = authModules,
                    onCheckedChange = {
                        authModules = it
                        SecuritySettings.authOnModules = it
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "Hardening & Privacy") {
            SettingsRow(
                icon = R.drawable.ic_schedule_24dp,
                title = "Clipboard Auto-Clear",
                summary = if (clipboardAutoClearSec == 0) "Disabled" else "Clear sensitive copies after ${clipboardAutoClearSec}s",
                onClick = {
                    val next = when (clipboardAutoClearSec) {
                        0 -> 15
                        15 -> 30
                        30 -> 60
                        else -> 0
                    }
                    clipboardAutoClearSec = next
                    SecuritySettings.clipboardAutoClearSeconds = next
                }
            )
            GroupDivider()
            SwitchSettingsRow(
                icon = R.drawable.ic_adb_24dp,
                title = "Restrict USB/ADB on Lockscreen",
                summary = "Require unlock before allowing USB/ADB automation actions",
                checked = restrictUsbLockscreen,
                onCheckedChange = {
                    restrictUsbLockscreen = it
                    SecuritySettings.restrictUsbAdbOnLockscreen = it
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "Privacy & Telemetry Dashboard") {
            SwitchSettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = "Local-Only Crash Capture",
                summary = "Stores crash summaries on-device only (zero analytics SDKs; logs scrubbed by LogRedactor before export)",
                checked = localCrashCapture,
                onCheckedChange = { enabled ->
                    localCrashCapture = enabled
                    FirebaseTelemetry.setEnabled(context, enabled)
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_security_24dp,
                title = "Permissions & Data Footprint",
                summary = "$authorizedAppsCount Shizuku-authorized apps • Storage: filesDir & cacheDir only",
                onClick = {
                    Toast.makeText(
                        context,
                        "All settings, logs, and modules are stored locally on-device.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_dark_mode_24,
                title = "Export Redacted Diagnostic Log",
                summary = "Scrubs tokens, DSNs, Wi-Fi PSKs, serials, and emails before sharing",
                onClick = { launchBugReportByGmail(context, "Privacy Dashboard diagnostic export") }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_warning_24,
                title = "Clear Cached Logs & Crash Data",
                summary = "Deletes cached logcat exports and local crash summaries",
                onClick = {
                    Diag.clear()
                    runCatching { File(context.cacheDir, "shizuku-log.txt").delete() }
                    runCatching {
                        context.getSharedPreferences("crash_reporter", Context.MODE_PRIVATE)
                            .edit()
                            .clear()
                            .apply()
                    }
                    Toast.makeText(context, "Diagnostic logs and crash data cleared", Toast.LENGTH_SHORT).show()
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        SettingsGroup(title = "OEM & Android Compatibility") {
            SettingsRow(
                icon = R.drawable.ic_system_icon,
                title = "${compat.oemFamily.displayName} (API ${compat.sdkInt})",
                summary = "Background restriction risk: ${compat.backgroundRestrictionRisk} • " +
                    if (compat.wirelessAdbSupported) "Wireless ADB supported" else "USB ADB / Root required",
                onClick = { showOemTipsDialog = true }
            )
        }
    }

    if (showOemTipsDialog) {
        AlertDialog(
            onDismissRequest = { showOemTipsDialog = false },
            title = { Text("${compat.oemFamily.displayName} Compatibility") },
            text = {
                Text(
                    "Device: ${compat.manufacturer} ${compat.model} (API ${compat.sdkInt})\n" +
                        "Background Risk: ${compat.backgroundRestrictionRisk}\n\n" +
                        compat.recommendations.joinToString("\n• ", prefix = "• ")
                )
            },
            confirmButton = {
                OmniTextButton(onClick = { showOemTipsDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }
}
