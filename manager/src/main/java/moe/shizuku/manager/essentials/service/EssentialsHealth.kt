package moe.shizuku.manager.essentials.service

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.accessibility.AccessibilityManager
import moe.shizuku.manager.agy.AgyCliEngine
import rikka.shizuku.Shizuku

/**
 * Runtime permission, service-health, and screen-state helper for Essentials features.
 * - #1895 fix: queries both AccessibilityManager and Settings.Secure instead of trusting cached flags.
 * - #1899 fix: tracks screen-off / screen-on elapsed timestamps so wake-on-notification races don't suppress edge lighting.
 */
object EssentialsHealth {
    @Volatile var lastScreenOffElapsedMs = 0L
    @Volatile var lastScreenOnElapsedMs = 0L

    fun isAccessibilityEnabled(context: Context): Boolean {
        val component = ComponentName(context, EssentialsAccessibilityService::class.java)
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val listed = runCatching {
            manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val si = info.resolveInfo?.serviceInfo ?: return@any false
                    ComponentName(si.packageName, si.name) == component
                } == true
        }.getOrDefault(false)
        if (listed) return true
        return secureAccessibilityServices(context).any {
            ComponentName.unflattenFromString(it) == component
        }
    }

    private fun secureAccessibilityServices(context: Context): List<String> = runCatching {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.filter { it.isNotBlank() } ?: emptyList()
    }.getOrDefault(emptyList())

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        }.getOrNull() ?: return false
        val target = ComponentName(context, EssentialsNotificationListener::class.java)
        return raw.split(':').any { value ->
            ComponentName.unflattenFromString(value) == target
        }
    }

    fun canDrawOverlays(context: Context): Boolean = runCatching {
        Settings.canDrawOverlays(context)
    }.getOrDefault(false)

    fun openAccessibilitySettings(context: Context) =
        launch(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openNotificationListenerSettings(context: Context) =
        launch(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    fun openOverlaySettings(context: Context) = launch(
        context,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
    )

    private fun launch(context: Context, intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun shizukuReady(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun repairAccessibilityViaShizuku(context: Context): Boolean {
        if (!shizukuReady()) return false
        val flat = ComponentName(context, EssentialsAccessibilityService::class.java).flattenToString()
        val cmd = "s=\$(settings get secure enabled_accessibility_services); " +
            "if [ -z \"\$s\" ] || [ \"\$s\" = \"null\" ]; then " +
            "settings put secure enabled_accessibility_services \"$flat\"; " +
            "else case \":\$s:\" in *\":$flat:\"*) ;; *) " +
            "settings put secure enabled_accessibility_services \"\$s:$flat\";; esac; fi; " +
            "settings put secure accessibility_enabled 1"
        runCatching { AgyCliEngine.executePrivilegedShell(cmd) }
        return isAccessibilityEnabled(context)
    }

    fun grantNotificationListenerViaShizuku(context: Context): Boolean {
        if (!shizukuReady()) return false
        val flat = ComponentName(context, EssentialsNotificationListener::class.java).flattenToString()
        val cmd = "cmd notification allow_listener $flat"
        runCatching { AgyCliEngine.executePrivilegedShell(cmd) }
        return isNotificationListenerEnabled(context)
    }

    fun recordScreenOff() {
        lastScreenOffElapsedMs = SystemClock.elapsedRealtime()
    }

    fun recordScreenOn() {
        lastScreenOnElapsedMs = SystemClock.elapsedRealtime()
    }

    /**
     * #1899 fix: treats notifications posted within [windowMs] of wake-on-notification
     * as having arrived while the screen was off.
     */
    fun isScreenOffOrWithinWakeWindow(
        isInteractive: Boolean,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        windowMs: Long = 2500L
    ): Boolean {
        if (!isInteractive) return true
        val off = lastScreenOffElapsedMs
        val on = lastScreenOnElapsedMs
        if (off <= 0L) return false
        return on > off && (nowElapsedMs - on) in 0..windowMs
    }
}
