package moe.shizuku.manager.launchercontext

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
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
import moe.shizuku.manager.management.AppDetailActivity
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import rikka.shizuku.Shizuku

/**
 * Opt-in "context" actions for app icons in the user's default home launcher.
 *
 * When the user long-presses an icon, a small floating bar names the app it matched (icon and
 * label) and offers Freeze/Unfreeze and Allow/Revoke Shizuku access. Launchers draw their own
 * long-press menu and offer no API for other apps to extend it, so this is a best-effort bar
 * next to that menu, not a replacement for it.
 *
 * Safety design:
 * - Only events from the default launcher are used; other apps that merely answer the HOME intent
 *   are ignored before any event text is read.
 * - The target is found from the icon's label alone, which can be wrong (renamed icons, folders,
 *   shortcuts). So the bar shows the matched app's real icon and name, and every change needs a
 *   second, deliberate tap on a Confirm button that only arms after a short delay, so one stray or
 *   stolen tap never changes anything.
 * - Granting Shizuku access never happens from the bar: it opens the app's detail screen in
 *   OmniShizuku, where the normal consent and lock rules apply.
 * - The app-open lock, permission lock, Freezer PIN/biometrics and the system-app confirmation are
 *   all honoured; when one applies, OmniShizuku opens instead of acting.
 * - It never reads window content (`canRetrieveWindowContent` is false) and keeps nothing from the
 *   event except the icon label.
 */
class LauncherContextAccessibilityService : AccessibilityService() {

    private enum class Change { FREEZE, UNFREEZE, REVOKE }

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
     * Narrows event delivery to the installed launchers so a switch of default launcher keeps
     * working. With no launcher found, only this app's own events are delivered. Delivery is not
     * the security gate: [onAccessibilityEvent] accepts only the default launcher.
     */
    private fun applyLauncherRegistration() {
        val launchers = launcherPackages(this)
        val info = serviceInfo ?: return
        info.packageNames = if (launchers.isNotEmpty()) launchers.toTypedArray() else arrayOf(packageName)
        setServiceInfo(info)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) return
        val eventPackage = event.packageName?.toString() ?: return
        val defaultLauncher = defaultLauncherPackage(this) ?: return
        if (eventPackage != defaultLauncher) return

        val label = labelCandidates(event)
        if (label.isEmpty()) return
        val target = resolveUniquePackage(this, label) ?: return
        if (target == packageName || target == defaultLauncher) return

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

    // ---- Bar: step 1 (choose) -------------------------------------------------------------

    private fun showBar(targetPackage: String) {
        val info = appInfo(targetPackage) ?: return
        val frozen = isAppFrozen(info)
        val granted = isGranted(targetPackage, info.uid)

        val row = newRow()
        row.addView(identity(info, getString(R.string.launcher_context_matched_by_name)))
        row.addView(
            chip(getString(if (frozen) R.string.launcher_context_unfreeze else R.string.launcher_context_freeze)) {
                onFreezeTapped(targetPackage, frozen)
            }
        )
        row.addView(
            chip(getString(if (granted) R.string.launcher_context_revoke else R.string.launcher_context_allow)) {
                if (granted) onRevokeTapped(targetPackage) else openAppDetail(targetPackage)
            }
        )
        present(row)
    }

    private fun onFreezeTapped(targetPackage: String, frozen: Boolean) {
        val info = appInfo(targetPackage) ?: return
        if (freezeLocked(info)) {
            openManagerForConfirmation()
            return
        }
        showConfirm(targetPackage, if (frozen) Change.UNFREEZE else Change.FREEZE)
    }

    private fun onRevokeTapped(targetPackage: String) {
        if (permissionsLocked()) {
            openManagerForConfirmation()
            return
        }
        showConfirm(targetPackage, Change.REVOKE)
    }

    // ---- Bar: step 2 (confirm) ------------------------------------------------------------

    private fun showConfirm(targetPackage: String, change: Change) {
        val info = appInfo(targetPackage) ?: return
        val appLabel = info.loadLabel(packageManager).toString()
        val question = getString(
            when (change) {
                Change.FREEZE -> R.string.launcher_context_confirm_freeze
                Change.UNFREEZE -> R.string.launcher_context_confirm_unfreeze
                Change.REVOKE -> R.string.launcher_context_confirm_revoke
            },
            appLabel
        )

        val row = newRow()
        row.addView(identity(info, question))
        row.addView(chip(getString(R.string.launcher_context_cancel)) { })
        val confirm = chip(getString(R.string.launcher_context_confirm)) { applyChange(targetPackage, change) }
        // Arms after a short delay so a tap meant for something else cannot land on it.
        confirm.isEnabled = false
        confirm.alpha = 0.4f
        mainHandler.postDelayed({
            if (bar === row) {
                confirm.isEnabled = true
                confirm.alpha = 1f
            }
        }, CONFIRM_ARM_DELAY_MS)
        row.addView(confirm)
        present(row)
    }

    private fun applyChange(targetPackage: String, change: Change) {
        val info = appInfo(targetPackage) ?: return
        // The locks may have closed while the confirmation was on screen.
        when (change) {
            Change.FREEZE, Change.UNFREEZE -> {
                if (freezeLocked(info)) {
                    openManagerForConfirmation()
                    return
                }
                runFreeze(targetPackage, frozen = change == Change.UNFREEZE)
            }
            Change.REVOKE -> {
                if (permissionsLocked()) {
                    openManagerForConfirmation()
                    return
                }
                runRevoke(targetPackage, info.uid)
            }
        }
    }

    // ---- Views -------------------------------------------------------------------------------

    private fun newRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val pad = dp(8)
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#F2202124"))
            cornerRadius = dp(24).toFloat()
        }
        filterTouchesWhenObscured = true
        // Outside touches pass through to the launcher; we only use them to close the bar.
        setOnTouchListener { _, motion ->
            if (motion.actionMasked == MotionEvent.ACTION_OUTSIDE) dismissBar()
            false
        }
    }

    /** The matched app's real icon and name, with a caption, so a wrong match is visible. */
    private fun identity(info: ApplicationInfo, caption: String): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        column.addView(
            TextView(this).apply {
                text = info.loadLabel(packageManager)
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxLines = 1
                maxWidth = dp(130)
            }
        )
        column.addView(
            TextView(this).apply {
                text = caption
                setTextColor(Color.parseColor("#B3FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 2
                maxWidth = dp(130)
            }
        )
        val holder = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        holder.addView(
            ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
            }
        )
        holder.addView(column)
        return holder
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
        filterTouchesWhenObscured = true
        setOnClickListener {
            dismissBar()
            onTap()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) }
    }

    private fun present(row: View) {
        dismissBar()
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
        if (runCatching { wm.addView(row, params) }.isSuccess) {
            bar = row
            mainHandler.postDelayed(hideBar, BAR_TIMEOUT_MS)
        }
    }

    private fun dismissBar() {
        mainHandler.removeCallbacks(hideBar)
        val view = bar ?: return
        bar = null
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        runCatching { wm.removeView(view) }
    }

    // ---- Locks and hand-off to the manager -----------------------------------------------------

    /** Opens OmniShizuku itself, where its own lock (PIN, biometrics, confirmations) applies. */
    private fun openManagerForConfirmation() {
        toast(getString(R.string.launcher_context_locked))
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(launch) }
    }

    /** Granting access is never done from the bar: the app's detail screen asks for it. */
    private fun openAppDetail(targetPackage: String) {
        toast(getString(R.string.launcher_context_confirm_in_app))
        val detail = Intent(this, AppDetailActivity::class.java)
            .putExtra(AppDetailActivity.EXTRA_PACKAGE_NAME, targetPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(detail) }
    }

    private fun appOpenLocked(): Boolean =
        SecuritySettings.isActionProtected(SecuritySettings.ProtectedAction.APP_OPEN) &&
            !AuthManager.isAppOpenSessionValid()

    private fun permissionsLocked(): Boolean {
        val action = SecuritySettings.ProtectedAction.PERMISSIONS
        return appOpenLocked() ||
            (SecuritySettings.isActionProtected(action) && !AuthManager.isActionAuthenticatedInSession(action))
    }

    private fun freezeLocked(info: ApplicationInfo): Boolean {
        if (appOpenLocked()) return true
        val security = runCatching { FreezerRepository.loadState(this).securityConfig }.getOrNull()
            ?: return true
        val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return security.pinEnabled || security.biometricEnabled || (isSystem && security.confirmSystemApps)
    }

    // ---- Actions -------------------------------------------------------------------------------

    private fun runFreeze(targetPackage: String, frozen: Boolean) {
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

    private fun runRevoke(targetPackage: String, uid: Int) {
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    return@withContext getString(R.string.launcher_context_service_not_running)
                }
                try {
                    if (AuthorizationManager.revoke(targetPackage, uid)) {
                        getString(R.string.launcher_context_access_revoked)
                    } else {
                        getString(R.string.launcher_context_failed)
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

    private fun appInfo(targetPackage: String): ApplicationInfo? =
        runCatching { packageManager.getApplicationInfo(targetPackage, 0) }.getOrNull()

    private fun isGranted(targetPackage: String, uid: Int): Boolean =
        runCatching {
            Shizuku.pingBinder() && AuthorizationManager.granted(targetPackage, uid)
        }.getOrDefault(false)

    private fun isAppFrozen(info: ApplicationInfo): Boolean =
        !info.enabled || (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    companion object {
        private const val BAR_TIMEOUT_MS = 6000L
        private const val CONFIRM_ARM_DELAY_MS = 700L

        /** Packages that answer the HOME intent: used only to narrow event delivery. */
        fun launcherPackages(context: Context): Set<String> {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return context.packageManager
                .queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }

        /**
         * The launcher the user actually chose. Any app can add a HOME intent filter, so only this
         * one is trusted as the source of long-press events. Null when no default is set (the
         * system then resolves to its chooser, package "android").
         */
        fun defaultLauncherPackage(context: Context): String? {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val pkg = context.packageManager
                .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            return pkg?.takeIf { it.isNotEmpty() && it != "android" }
        }

        private fun labelMatches(label: CharSequence?, names: Set<String>): Boolean =
            label != null && label.toString().trim().lowercase() in names

        /**
         * The single launchable app whose label equals one of [candidates]; null when none or
         * several match, so the bar is never shown for a guess. A launcher may append badge text
         * after a comma ("Chrome, 2 notifications"), so the part before the first comma counts too.
         *
         * Apps frozen with the disable method are included (they are hidden from the normal
         * launcher query), so their Unfreeze shortcut still resolves. Copies of the label in other
         * profiles count as matches, and a match outside this user's profile yields null.
         */
        fun resolveUniquePackage(context: Context, candidates: List<String>): String? {
            val names = candidates.flatMap { listOf(it, it.substringBefore(',').trim()) }
                .filter { it.isNotEmpty() }
                .map { it.lowercase() }
                .toSet()
            if (names.isEmpty()) return null

            val pm = context.packageManager
            val me = Process.myUserHandle()
            val found = mutableSetOf<Pair<String, UserHandle>>()

            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launcher, PackageManager.MATCH_DISABLED_COMPONENTS)
                .filter { labelMatches(it.loadLabel(pm), names) }
                .forEach { match -> match.activityInfo?.packageName?.let { found.add(it to me) } }

            val apps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            val profiles = runCatching { apps?.profiles }.getOrNull().orEmpty()
            if (apps != null) {
                for (profile in profiles) {
                    if (profile == me) continue
                    // If another profile cannot be listed, a clone of this label cannot be ruled out.
                    val list = runCatching { apps.getActivityList(null, profile) }.getOrNull() ?: return null
                    list.filter { labelMatches(it.label, names) }
                        .forEach { found.add(it.applicationInfo.packageName to profile) }
                }
            }

            val only = found.singleOrNull() ?: return null
            return if (only.second == me) only.first else null
        }
    }
}
