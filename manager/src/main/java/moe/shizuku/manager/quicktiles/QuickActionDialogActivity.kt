/*
 * Adapted from Quick-Tile-Settings (https://github.com/RBN-Apps/Quick-Tile-Settings)
 * Licensed under GNU General Public License v3.0 (GPL-3.0).
 * Modified for OmniShizuku Compose quick action dialogs and Caffeinate integration.
 */

package moe.shizuku.manager.quicktiles

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.ui.theme.ShizukuTheme

class QuickActionDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        val componentName = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)?.className
                ?: intent?.getStringExtra(Intent.EXTRA_COMPONENT_NAME)
        } else {
            @Suppress("DEPRECATION")
            (intent?.getParcelableExtra<ComponentName>(Intent.EXTRA_COMPONENT_NAME)?.className
                ?: intent?.getStringExtra(Intent.EXTRA_COMPONENT_NAME))
        } ?: intent?.component?.className.orEmpty()

        setContent {
            ShizukuTheme {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    runCatching { reportFullyDrawn() }
                }
                val isUsb = componentName.contains("Usb", ignoreCase = true)
                val isCaffeinate = componentName.contains("Caffeinate", ignoreCase = true)
                val actions = remember(componentName) {
                    when {
                        isCaffeinate -> getCaffeinateActions()
                        isUsb -> getUsbActions()
                        else -> getDnsActions()
                    }
                }
                QuickActionDialog(
                    title = when {
                        isCaffeinate -> "Caffeinate Actions"
                        isUsb -> "USB Debugging Actions"
                        else -> "Private DNS Actions"
                    },
                    actions = actions,
                    onDismiss = { finish() },
                    onOpenApp = {
                        startActivity(Intent(this@QuickActionDialogActivity, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        })
                        finish()
                    },
                    onAction = { action ->
                        action.invoke()
                        if (!isDnsTileAction(isCaffeinate, isUsb)) {
                            finish()
                        }
                    }
                )
            }
        }
    }

    private fun getCaffeinateActions(): List<Pair<String, () -> Unit>> {
        val ctx = this@QuickActionDialogActivity
        val controller = moe.shizuku.manager.essentials.CaffeinateController
        val prefs = ctx.getSharedPreferences("caffeinate_prefs", MODE_PRIVATE)
        val customDefault = prefs.getInt("default_timeout", 5)
        val durations = controller.getEnabledPresets(ctx).toMutableList().apply {
            if (customDefault !in controller.timeoutPresets && customDefault > 0) add(customDefault)
        }
        return durations.map { minutes ->
            val label = when {
                minutes == -1 -> "Infinite"
                minutes % 60 == 0 -> "${minutes / 60} hour${if (minutes == 60) "" else "s"}"
                else -> "$minutes minutes"
            }
            label to { controller.startFor(ctx, minutes) }
        } + ("Turn Off" to { controller.cancelAll(ctx) })
    }

    private fun getUsbActions(): List<Pair<String, () -> Unit>> {
        return listOf(
            "Enable USB Debugging" to {
                QuickTileSettingsManager.setUsbDebuggingEnabled(true)
                Toast.makeText(this@QuickActionDialogActivity, "USB Debugging Enabled", Toast.LENGTH_SHORT).show()
            },
            "Disable USB Debugging" to {
                QuickTileSettingsManager.setUsbDebuggingEnabled(false)
                Toast.makeText(this@QuickActionDialogActivity, "USB Debugging Disabled", Toast.LENGTH_SHORT).show()
            },
            "Toggle Wireless Debugging" to {
                val current = QuickTileSettingsManager.isWirelessDebuggingEnabled(this@QuickActionDialogActivity)
                QuickTileSettingsManager.setWirelessDebuggingEnabled(!current)
                Toast.makeText(this@QuickActionDialogActivity, "Wireless Debugging: " + if (!current) "ON" else "OFF", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun isDnsTileAction(isCaffeinate: Boolean, isUsb: Boolean): Boolean = !isCaffeinate && !isUsb

    private fun runDnsAction(mode: String, specifier: String?, label: String) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                QuickTileSettingsManager.setPrivateDnsModeAsync(mode, specifier, applicationContext)
            }
            Toast.makeText(this@QuickActionDialogActivity, label, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun getDnsActions(): List<Pair<String, () -> Unit>> {
        return listOf(
            "DNS Off" to { runDnsAction("off", null, "Private DNS: Off") },
            "DNS Automatic" to { runDnsAction("opportunistic", null, "Private DNS: Automatic") },
            "Cloudflare (1.1.1.1)" to { runDnsAction("hostname", QuickTileSettingsManager.HOSTNAME_CLOUDFLARE, "Private DNS: Cloudflare") },
            "AdGuard DNS" to { runDnsAction("hostname", QuickTileSettingsManager.HOSTNAME_ADGUARD, "Private DNS: AdGuard") },
            "Quad9" to { runDnsAction("hostname", QuickTileSettingsManager.HOSTNAME_QUAD9, "Private DNS: Quad9") }
        )
    }
}

@Composable
fun QuickActionDialog(
    title: String,
    actions: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
    onOpenApp: () -> Unit,
    onAction: (() -> Unit) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                itemsIndexed(actions, key = { index, item -> "${index}:${item.first}" }) { _, item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(item.second) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(item.first, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenApp) {
                Text("Open App")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
