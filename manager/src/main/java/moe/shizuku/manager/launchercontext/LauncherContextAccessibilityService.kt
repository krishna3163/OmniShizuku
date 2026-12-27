package moe.shizuku.manager.launchercontext

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat

/**
 * Thin host for [LauncherContextBar]. Events are delivered only from the default launcher
 * (narrowed at run time and refreshed when packages change); the bar re-checks the source of
 * every event itself before reading anything.
 */
class LauncherContextAccessibilityService : AccessibilityService() {

    private var bar: LauncherContextBar? = null
    private var receiverRegistered = false

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            applyLauncherRegistration()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        bar = LauncherContextBar(this)
        applyLauncherRegistration()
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

    private fun applyLauncherRegistration() {
        val info = serviceInfo ?: return
        info.packageNames = arrayOf(LauncherContextBar.defaultLauncherPackage(this) ?: packageName)
        setServiceInfo(info)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) bar?.onEvent(event)
    }

    override fun onInterrupt() {
        bar?.dismiss()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(packageChangeReceiver) }
            receiverRegistered = false
        }
        bar?.destroy()
        bar = null
        super.onDestroy()
    }
}
