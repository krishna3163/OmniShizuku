package moe.shizuku.manager.adb

import android.app.AppOpsManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.R
import moe.shizuku.manager.essentials.service.EssentialsAccessibilityService
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.ui.compose.ExpressiveCard
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.compose.StepRow
import rikka.compatibility.DeviceCompatibility

@RequiresApi(Build.VERSION_CODES.R)
class AdbPairingTutorialActivity : AppActivity() {

    private enum class PairingMode { AUTO, MANUAL }

    private var notificationEnabled by mutableStateOf(false)
    private var accessibilityEnabled by mutableStateOf(false)
    private var pairingMode by mutableStateOf(PairingMode.AUTO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        notificationEnabled = isNotificationEnabled()
        accessibilityEnabled = isEssentialsAccessibilityEnabled()
        pairingMode = if (accessibilityEnabled) PairingMode.AUTO else PairingMode.MANUAL
        syncPairingMode()

        setContent {
            ShizukuExpressiveTheme {
                ShizukuLazyScaffold(
                    title = stringResource(R.string.adb_pairing_tutorial_title),
                    onNavigateUp = { finish() }
                ) {
                    item {
                        ExpressiveCard(
                            icon = R.drawable.ic_outline_info_24,
                            title = "Pairing Mode",
                            body = "Choose Automatic (reads pairing code from the dialog with zero typing) or Manual (enter the 6-digit code in the notification)."
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = pairingMode == PairingMode.AUTO,
                                    onClick = {
                                        pairingMode = PairingMode.AUTO
                                        syncPairingMode()
                                    },
                                    label = { Text("Automatic") }
                                )
                                FilterChip(
                                    selected = pairingMode == PairingMode.MANUAL,
                                    onClick = {
                                        pairingMode = PairingMode.MANUAL
                                        syncPairingMode()
                                    },
                                    label = { Text("Manual") }
                                )
                            }
                        }
                    }

                    if (pairingMode == PairingMode.AUTO) {
                        if (accessibilityEnabled) {
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_outline_notifications_active_24,
                                    title = "Automatic Pairing Armed",
                                    body = "Open Developer options → Wireless debugging → Pair device with pairing code. OmniShizuku will read the code and pair automatically."
                                )
                            }
                            item {
                                StepRow(
                                    number = 1,
                                    title = stringResource(R.string.adb_pairing_tutorial_content_steps),
                                    body = "Tap Developer options → enable Wireless debugging → tap 'Pair device with pairing code'.",
                                    action = {
                                        Button(onClick = ::openDeveloperOptions) {
                                            Text(stringResource(R.string.development_settings))
                                        }
                                    }
                                )
                            }
                            item {
                                StepRow(
                                    number = 2,
                                    title = "Wait for automatic pairing",
                                    body = "Keep the pairing code dialog open for 1-2 seconds. OmniShizuku pairs and starts automatically.",
                                    action = {
                                        FilledTonalButton(onClick = { finish() }) {
                                            Text(stringResource(android.R.string.ok))
                                        }
                                    }
                                )
                            }
                        } else {
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_outline_info_24,
                                    title = "Enable Accessibility Auto-Pair",
                                    body = "Automatic pairing uses OmniShizuku's Accessibility Service ONLY while pairing to read the Settings pairing dialog. Or switch to Manual mode above.",
                                    danger = false
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = ::openAccessibilitySettings) {
                                            Text("Accessibility Settings")
                                        }
                                        OutlinedButton(onClick = {
                                            pairingMode = PairingMode.MANUAL
                                            syncPairingMode()
                                        }) {
                                            Text("Use Manual")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (notificationEnabled) {
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_outline_notifications_active_24,
                                    title = stringResource(R.string.notification_channel_adb_pairing),
                                    body = stringResource(R.string.adb_pairing_tutorial_content_notification)
                                )
                            }
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_help_outline_24dp,
                                    title = stringResource(R.string.home_local_network_title),
                                    body = stringResource(R.string.adb_pairing_tutorial_content_network) +
                                            "\n\n" +
                                            stringResource(R.string.adb_pairing_tutorial_content_network_limation_not_foreground)
                                )
                            }
                        } else {
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_outline_info_24,
                                    title = stringResource(R.string.notification_settings),
                                    body = stringResource(R.string.adb_pairing_tutorial_content_notification_blocked),
                                    danger = true
                                ) {
                                    Button(onClick = ::openNotificationSettings) {
                                        Text(stringResource(R.string.notification_settings))
                                    }
                                }
                            }
                        }

                        if (DeviceCompatibility.isMiui()) {
                            item {
                                ExpressiveCard(
                                    icon = R.drawable.ic_warning_24,
                                    title = "MIUI",
                                    body = stringResource(R.string.adb_pairing_tutorial_content_miui) +
                                            "\n\n" +
                                            stringResource(R.string.adb_pairing_tutorial_content_miui_2),
                                    danger = true
                                )
                            }
                        }

                        if (notificationEnabled) {
                            item {
                                StepRow(
                                    number = 1,
                                    title = stringResource(R.string.adb_pairing_tutorial_content_steps),
                                    body = stringResource(R.string.adb_pairing_tutorial_content_left_is_clickable),
                                    action = {
                                        Button(onClick = ::openDeveloperOptions) {
                                            Text(stringResource(R.string.development_settings))
                                        }
                                    }
                                )
                            }
                            item {
                                StepRow(
                                    number = 2,
                                    title = stringResource(R.string.adb_pairing_tutorial_content_enter_pairing_code),
                                    body = stringResource(R.string.adb_pairing_tutorial_content_notification)
                                )
                            }
                            item {
                                StepRow(
                                    number = 3,
                                    title = stringResource(R.string.adb_pairing_tutorial_content_finish),
                                    action = {
                                        FilledTonalButton(onClick = { finish() }) {
                                            Text(stringResource(android.R.string.ok))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openDeveloperOptions() {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        intent.putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
        }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
        }
    }

    private fun isEssentialsAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = ComponentName(this, EssentialsAccessibilityService::class.java).flattenToString()
        val shortName = ComponentName(this, EssentialsAccessibilityService::class.java).flattenToShortString()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) || it.equals(shortName, ignoreCase = true) }
    }

    private fun isNotificationEnabled(): Boolean {
        val nm = getSystemService(NotificationManager::class.java) ?: return false
        val channel = runCatching { nm.getNotificationChannel(AdbPairingService.notificationChannel) }.getOrNull()
        return nm.areNotificationsEnabled() &&
                (channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE)
    }

    override fun onResume() {
        super.onResume()
        notificationEnabled = isNotificationEnabled()
        accessibilityEnabled = isEssentialsAccessibilityEnabled()
        syncPairingMode()
    }

    private fun syncPairingMode() {
        if (pairingMode == PairingMode.AUTO) {
            runCatching { stopService(AdbPairingService.stopIntent(this)) }
            if (accessibilityEnabled) {
                AdbPairingHandler.requestPairingSession()
            } else {
                AdbPairingHandler.clearPairingSession()
            }
        } else {
            AdbPairingHandler.clearPairingSession()
            if (notificationEnabled) {
                startPairingService()
            }
        }
    }

    private fun startPairingService() {
        val intent = AdbPairingService.startIntent(this)
        try {
            startForegroundService(intent)
        } catch (e: Throwable) {
            Log.e(AppConstants.TAG, "startForegroundService", e)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && e is ForegroundServiceStartNotAllowedException
            ) {
                val mode = getSystemService(AppOpsManager::class.java)
                    ?.noteOpNoThrow("android:start_foreground", android.os.Process.myUid(), packageName, null, null)
                if (mode == AppOpsManager.MODE_ERRORED) {
                    Toast.makeText(this, "OP_START_FOREGROUND is denied. What are you doing?", Toast.LENGTH_LONG).show()
                }
                runCatching { startService(intent) }
            }
        }
    }
}
