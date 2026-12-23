/*
 * Adapted from Quick-Tile-Settings (https://github.com/RBN-Apps/Quick-Tile-Settings)
 * Licensed under GNU General Public License v3.0 (GPL-3.0).
 * Preserves com.rbn.qtsettings.action.* compatibility shortcuts for OmniShizuku.
 */

package moe.shizuku.manager.quicktiles

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShortcutActionActivity : Activity() {

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        const val ACTION_DNS_OFF = "com.rbn.qtsettings.action.DNS_OFF"
        const val ACTION_DNS_AUTO = "com.rbn.qtsettings.action.DNS_AUTO"
        const val ACTION_DNS_CLOUDFLARE = "com.rbn.qtsettings.action.DNS_CLOUDFLARE"
        const val ACTION_DNS_ADGUARD = "com.rbn.qtsettings.action.DNS_ADGUARD"
        const val ACTION_DNS_QUAD9 = "com.rbn.qtsettings.action.DNS_QUAD9"
        const val ACTION_USB_ON = "com.rbn.qtsettings.action.USB_ON"
        const val ACTION_USB_OFF = "com.rbn.qtsettings.action.USB_OFF"

        // OmniShizuku specific actions
        const val ACTION_OMNI_DNS_OFF = "moe.shizuku.manager.action.DNS_OFF"
        const val ACTION_OMNI_DNS_AUTO = "moe.shizuku.manager.action.DNS_AUTO"
        const val ACTION_OMNI_DNS_CLOUDFLARE = "moe.shizuku.manager.action.DNS_CLOUDFLARE"
        const val ACTION_OMNI_DNS_ADGUARD = "moe.shizuku.manager.action.DNS_ADGUARD"
        const val ACTION_OMNI_DNS_QUAD9 = "moe.shizuku.manager.action.DNS_QUAD9"
        const val ACTION_OMNI_USB_ON = "moe.shizuku.manager.action.USB_ON"
        const val ACTION_OMNI_USB_OFF = "moe.shizuku.manager.action.USB_OFF"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAction(intent?.action)
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    private fun handleAction(action: String?) {
        activityScope.launch {
            val message = withContext(Dispatchers.IO) {
                when (action) {
                    ACTION_DNS_OFF, ACTION_OMNI_DNS_OFF -> {
                        QuickTileSettingsManager.setPrivateDnsModeAsync("off", null, applicationContext)
                        "Private DNS disabled"
                    }
                    ACTION_DNS_AUTO, ACTION_OMNI_DNS_AUTO -> {
                        QuickTileSettingsManager.setPrivateDnsModeAsync("opportunistic", null, applicationContext)
                        "Private DNS set to Auto"
                    }
                    ACTION_DNS_CLOUDFLARE, ACTION_OMNI_DNS_CLOUDFLARE -> {
                        QuickTileSettingsManager.setPrivateDnsModeAsync("hostname", QuickTileSettingsManager.HOSTNAME_CLOUDFLARE, applicationContext)
                        "Private DNS: Cloudflare (1.1.1.1)"
                    }
                    ACTION_DNS_ADGUARD, ACTION_OMNI_DNS_ADGUARD -> {
                        QuickTileSettingsManager.setPrivateDnsModeAsync("hostname", QuickTileSettingsManager.HOSTNAME_ADGUARD, applicationContext)
                        "Private DNS: AdGuard"
                    }
                    ACTION_DNS_QUAD9, ACTION_OMNI_DNS_QUAD9 -> {
                        QuickTileSettingsManager.setPrivateDnsModeAsync("hostname", QuickTileSettingsManager.HOSTNAME_QUAD9, applicationContext)
                        "Private DNS: Quad9"
                    }
                    ACTION_USB_ON, ACTION_OMNI_USB_ON -> {
                        QuickTileSettingsManager.setUsbDebuggingEnabled(true)
                        "USB Debugging enabled"
                    }
                    ACTION_USB_OFF, ACTION_OMNI_USB_OFF -> {
                        QuickTileSettingsManager.setUsbDebuggingEnabled(false)
                        "USB Debugging disabled"
                    }
                    else -> null
                }
            }
            if (message != null) {
                Toast.makeText(this@ShortcutActionActivity, message, Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }
}
