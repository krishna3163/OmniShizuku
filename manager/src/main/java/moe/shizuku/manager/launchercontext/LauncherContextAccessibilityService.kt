package moe.shizuku.manager.launchercontext

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import androidx.core.content.ContextCompat
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.freezer.FreezerRepository
import rikka.shizuku.Shizuku

/**
 * Opt-in, launcher-agnostic "context" actions for app icons.
 *
 * When the user long-presses an icon in any home launcher, this service shows a small floating
 * bar with Freeze/Unfreeze and Allow/Revoke Shizuku access for that app. Launchers draw their own
 * long-press menu and offer no API for other apps to extend it, so this is a best-effort overlay
 * next to that menu, not a replacement for it.
 *
 * Least privilege: it listens only to long-click events, only from the launcher packages (the
 * apps that answer the HOME intent), never reads window content (`canRetrieveWindowContent` is
 * false), keeps nothing from the event except the icon label, and does nothing for an icon whose
 * label matches zero or several launchable apps.
 */
class LauncherContextAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bar: View? = null
    private val hideBar = Runnable { dismissBar() }

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            applyLauncherRegistration()
        }
    }
    private var receiverRegistered = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        applyLauncherRegistration()
        // A launcher installed, removed or changed later must be picked up without a reconnect.
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(this, packageChangeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    /**
     * Narrows delivery from "every app" to the launcher packages. When no launcher is found the
     * registration stays unrestricted, so every event is still checked against the launcher set
     * in [onAccessibilityEvent] before any of its text is read.
     */
    private fun applyLauncherRegistration() {
        val launchers = launcherPackages(this)
        val info = serviceInfo ?: return
        info.packageNames = if (launchers.isNotEmpty()) launchers.toTypedArray() else null
        setServiceInfo(info)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) return
        val eventPackage = event.packageName?.toString() ?: return
        if (eventPackage !in launcherPackages(this)) return

        val label = labelCandidates(event)
        if (label.isEmpty()) return
        val target = resolveUniquePackage(this, label) ?: return
        if (target == packageName || target == eventPackage) return

        mainHandler.post { showBar(target) }
    }

    override fun onInterrupt() {
        dismissBar()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(packageChangeReceiver) }
            receiverRegistered = false
        }
        dismissBar()
        scope.cancel()
        super.onDestroy()
    }

    private fun labelCandidates(event: AccessibilityEvent): List<String> {
        val raw = buildList {
            event.contentDescription?.toString()?.let { add(it) }
            event.text?.forEach { it?.toString()?.let { text -> add(text) } }
        }
        return raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    private fun showBar(targetPackage: String) {
        dismissBar()
        val info = runCatching { packageManager.getApplicationInfo(targetPackage, 0) }.getOrNull() ?: return
        val appLabel = info.loadLabel(packageManager).toString()
        val frozen = isAppFrozen(info)
        val granted = isGranted(targetPackage, info.uid)

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2202124"))
                cornerRadius = dp(24).toFloat()
            }
        }
        row.addView(
            TextView(this).apply {
                text = appLabel
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxLines = 1
                maxWidth = dp(110)
                setPadding(dp(8), 0, dp(8), 0)
            }
        )
        row.addView(
            chip(getString(if (frozen) R.string.launcher_context_unfreeze else R.string.launcher_context_freeze)) {
                runFreeze(targetPackage, frozen)
            }
        )
        row.addView(
            chip(getString(if (granted) R.string.launcher_context_revoke else R.string.launcher_context_allow)) {
                runAccess(targetPackage, info.uid, granted)
            }
        )
        // Outside touches pass through to the launcher; we only use them to close the bar.
        row.setOnTouchListener { _, motion ->
            if (motion.actionMasked == MotionEvent.ACTION_OUTSIDE) dismissBar()
            false
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
        }

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val added = runCatching { wm.addView(row, params) }.isSuccess
        if (added) {
            bar = row
            mainHandler.postDelayed(hideBar, BAR_TIMEOUT_MS)
        }
    }

    private fun chip(label: String, onTap: () -> Unit): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        maxLines = 1
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#33FFFFFF"))
            cornerRadius = dp(16).toFloat()
        }
        setOnClickListener {
            dismissBar()
            onTap()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) }
    }

    /** Opens OmniShizuku itself, where its own lock (PIN, biometrics, confirmations) applies. */
    private fun openManagerForConfirmation() {
        toast(getString(R.string.launcher_context_locked))
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(launch) }
    }

    private fun freezeNeedsManager(info: ApplicationInfo): Boolean {
        val security = runCatching { FreezerRepository.loadState(this).securityConfig }.getOrNull()
            ?: return true
        val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return security.pinEnabled || security.biometricEnabled || (isSystem && security.confirmSystemApps)
    }

    private fun accessNeedsManager(): Boolean {
        val action = SecuritySettings.ProtectedAction.PERMISSIONS
        return SecuritySettings.isActionProtected(action) && !AuthManager.isActionAuthenticatedInSession(action)
    }

    private fun runFreeze(targetPackage: String, frozen: Boolean) {
        val info = runCatching { packageManager.getApplicationInfo(targetPackage, 0) }.getOrNull()
        if (info == null || freezeNeedsManager(info)) {
            openManagerForConfirmation()
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                if (frozen) FreezerRepository.defrostPackage(this@LauncherContextAccessibilityService, targetPackage)
                else FreezerRepository.freezePackage(this@LauncherContextAccessibilityService, targetPackage)
            }
            val message = when (result) {
                is LabOperationResult.Success -> result.message
                is LabOperationResult.Failure -> result.message
            }
            toast(message)
        }
    }

    private fun runAccess(targetPackage: String, uid: Int, granted: Boolean) {
        if (accessNeedsManager()) {
            openManagerForConfirmation()
            return
        }
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    return@withContext getString(R.string.launcher_context_service_not_running)
                }
                try {
                    val changed = if (granted) AuthorizationManager.revoke(targetPackage, uid)
                    else AuthorizationManager.grant(targetPackage, uid)
                    if (!changed) {
                        getString(R.string.launcher_context_failed)
                    } else {
                        getString(
                            if (granted) R.string.launcher_context_access_revoked
                            else R.string.launcher_context_access_granted
                        )
                    }
                } catch (_: SecurityException) {
                    getString(R.string.launcher_context_not_allowed)
                } catch (_: Throwable) {
                    getString(R.string.launcher_context_failed)
                }
            }
            toast(message)
        }
    }

    private fun toast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    private fun isGranted(targetPackage: String, uid: Int): Boolean =
        runCatching {
            Shizuku.pingBinder() && AuthorizationManager.granted(targetPackage, uid)
        }.getOrDefault(false)

    private fun isAppFrozen(info: ApplicationInfo): Boolean =
        !info.enabled || (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0

    private fun dismissBar() {
        mainHandler.removeCallbacks(hideBar)
        val view = bar ?: return
        bar = null
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        runCatching { wm.removeView(view) }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    companion object {
        private const val BAR_TIMEOUT_MS = 6000L

        /** Packages that answer the HOME intent: the launchers installed on this phone. */
        fun launcherPackages(context: Context): Set<String> {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return context.packageManager
                .queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }

        /**
         * The single launchable app whose label equals one of [candidates]; null when none or
         * several match, so the bar is never shown for a guess. A launcher may append badge text
         * after a comma ("Chrome, 2 notifications"), so the part before the first comma counts too.
         */
        fun resolveUniquePackage(context: Context, candidates: List<String>): String? {
            val names = candidates.flatMap { listOf(it, it.substringBefore(',').trim()) }
                .filter { it.isNotEmpty() }
                .map { it.lowercase() }
                .toSet()
            if (names.isEmpty()) return null
            val apps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val profiles = runCatching { apps?.profiles }.getOrNull().orEmpty()
            if (apps != null && profiles.size > 1) {
                // Work or clone profiles: the same label can belong to another profile's copy and
                // the event does not say which icon was pressed. Act only when exactly one copy
                // matches across all profiles, and only when that copy is in this user's profile.
                val found = mutableSetOf<Pair<String, android.os.UserHandle>>()
                for (profile in profiles) {
                    val list = runCatching { apps.getActivityList(null, profile) }.getOrNull() ?: return null
                    list.filter { it.label.toString().trim().lowercase() in names }
                        .forEach { found.add(it.applicationInfo.packageName to profile) }
                }
                val only = found.singleOrNull() ?: return null
                return if (only.second == Process.myUserHandle()) only.first else null
            }
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val matches = pm.queryIntentActivities(launcher, 0)
                .filter { it.loadLabel(pm).toString().trim().lowercase() in names }
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
            return matches.singleOrNull()
        }
    }
}
