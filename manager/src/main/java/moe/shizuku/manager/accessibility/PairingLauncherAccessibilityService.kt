package moe.shizuku.manager.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import moe.shizuku.manager.adb.AdbPairingHandler
import moe.shizuku.manager.adb.TrustedSettingsPackages
import moe.shizuku.manager.adb.WirelessAdbPinHandler
import moe.shizuku.manager.launchercontext.LauncherContextBar

/**
 * OmniShizuku's accessibility service for wireless ADB pairing, automatic PIN entry and the
 * launcher long-press bar. The system only delivers it events from the two system settings apps
 * and from the user's default launcher (see accessibility_pairing_launcher_config.xml, narrowed
 * further at run time), so a mistake in the handlers cannot turn into reading every app. The
 * handlers still check the source of each event themselves.
 *
 * The Essentials service stays separate and keeps its own, narrower capabilities.
 */
class PairingLauncherAccessibilityService : AccessibilityService() {

    private var launcherBar: LauncherContextBar? = null
    private var pairingHandler: AdbPairingHandler? = null
    private var pinHandler: WirelessAdbPinHandler? = null
    private var receiverRegistered = false

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            applyPackageRegistration()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        launcherBar = LauncherContextBar(this)
        pairingHandler = AdbPairingHandler(this).also { it.onConnected() }
        pinHandler = WirelessAdbPinHandler(this)
        applyPackageRegistration()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(this, packageChangeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    /** The settings apps plus whichever launcher is the default now. Nothing else is delivered. */
    private fun applyPackageRegistration() {
        val info = serviceInfo ?: return
        val packages = TrustedSettingsPackages.all().toMutableSet()
        LauncherContextBar.defaultLauncherPackage(this)?.let { packages.add(it) }
        info.packageNames = packages.toTypedArray()
        setServiceInfo(info)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            runCatching { launcherBar?.onEvent(event) }
            return
        }
        if (TrustedSettingsPackages.isTrusted(pkg)) {
            runCatching { pairingHandler?.onEvent(event) }
            runCatching { pinHandler?.onEvent(event) }
        }
    }

    override fun onInterrupt() {
        launcherBar?.dismiss()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        release()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    private fun release() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(packageChangeReceiver) }
            receiverRegistered = false
        }
        runCatching { launcherBar?.destroy() }
        runCatching { pairingHandler?.release() }
        runCatching { pinHandler?.release() }
        launcherBar = null
        pairingHandler = null
        pinHandler = null
    }
}
