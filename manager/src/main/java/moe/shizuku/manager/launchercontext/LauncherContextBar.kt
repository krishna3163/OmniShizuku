package moe.shizuku.manager.launchercontext

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.freezer.FreezeMethod
import moe.shizuku.manager.labs.freezer.FreezerRepository
import moe.shizuku.manager.management.AppDetailActivity
import moe.shizuku.manager.security.AuthManager
import moe.shizuku.manager.security.SecuritySettings
import rikka.shizuku.Shizuku
import kotlin.math.hypot

/**
 * Long-press icons for the user's default home launcher, hosted by the shared
 * OmniShizuku accessibility service (EssentialsAccessibilityService), which hands it only the
 * default launcher's long-press events.
 *
 * A long-press on an app icon shows a small bar in the middle of that icon: the app's own icon, then a
 * snowflake or sun (Freeze / Unfreeze) and a shield. One tap freezes, unfreezes or revokes; the
 * shield opens the app in OmniShizuku to allow access, where the name is shown and consent asked.
 * Launchers draw their own menu and offer apps no way to extend it, so this is a bar beside that
 * menu, not part of it.
 *
 * Safety design:
 * - Only events from the default launcher are used. Another app cannot send an event under the
 *   launcher's package name, so another app cannot summon the bar over its own screen.
 * - The target is found from the icon's label, which can be wrong (a renamed icon, a folder, a
 *   shortcut). The bar therefore shows the matched app's real icon, and appears only when exactly
 *   one app in this profile has that label.
 * - The app-open lock, the permission lock, the Freezer PIN or biometrics, and the system-app
 *   confirmation are honoured: when one applies, OmniShizuku opens instead of acting.
 * - Only the pressed icon's label and position are read, plus the last touch position when the
 *   icon's position is ambiguous. No other window content is read and input is not watched.
 */
class LauncherContextBar(private val service: AccessibilityService) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bar: View? = null
    private var latestPress = 0
    private val hideBar = Runnable { dismiss() }

    /** Called for every accessibility event of the host service; ignores all but launcher long-presses. */
    fun onEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) return
        val eventPackage = event.packageName?.toString() ?: return
        val defaultLauncher = defaultLauncherPackage(service) ?: return
        if (eventPackage != defaultLauncher) return

        val label = labelCandidates(event)
        if (label.isEmpty()) return
        val target = resolveUniquePackage(service, label) ?: return
        if (target == service.packageName || target == defaultLauncher) return

        val press = ++latestPress
        val icons = findIcons(event, label, defaultLauncher)
        if (icons.size == 1) {
            mainHandler.post { if (press == latestPress) show(target, icons.first()) }
            return
        }
        // None or several: ask where the finger was.
        scope.launch {
            val touch = lastTouchPoint()
            // A newer long-press wins over a slow touch read.
            if (press == latestPress) show(target, pickByTouch(icons, touch))
        }
    }

    /** The icon under the finger; without a usable touch position, the first candidate. */
    private fun pickByTouch(icons: List<Rect>, touch: Point?): Rect? {
        if (touch == null) return icons.firstOrNull()
        if (icons.isEmpty()) return Rect(touch.x, touch.y, touch.x, touch.y)
        fun distance(r: Rect) = hypot((r.centerX() - touch.x).toDouble(), (r.centerY() - touch.y).toDouble())
        val nearest = icons.minBy { distance(it) }
        // A position far from every icon is stale or wrongly mapped.
        return if (distance(nearest) <= maxOf(nearest.width(), nearest.height())) nearest else icons.first()
    }

    /** Read once, only after a long-press that left the position open. Needs Shizuku or root. */
    private suspend fun lastTouchPoint(): Point? {
        val result = LabOperationEngine.runPrivilegedShell(
            context = service,
            toolId = LabToolId.FREEZER,
            action = "Locate icon",
            target = "launcher",
            command = "getevent -p",
            timeoutMs = TOUCH_TIMEOUT_MS,
            recordHistory = false
        )
        val output = (result as? LabOperationResult.Success)?.data?.stdout ?: return null
        val natural = LastTouch.parse(output) ?: return null
        val display = service.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val (x, y) = LastTouch.rotate(natural, display.rotation)
        val screen = screenSize()
        return Point((x * screen.first).toInt(), (y * screen.second).toInt())
    }

    /**
     * Where the pressed icon can be on the screen as it is shown now. Launchers often report the
     * long-press on a container (workspace or dock), so a source that is too large is not used as
     * the position: the icon is looked for by its label, first inside that container, then in the
     * launcher's windows. Only visible, on-screen nodes count, so other home pages are ignored.
     * Best candidate first; empty when no such node is found.
     */
    private fun findIcons(event: AccessibilityEvent, labels: List<String>, launcher: String): List<Rect> {
        val screen = screenSize()
        val screenRect = Rect(0, 0, screen.first, screen.second)
        fun small(r: Rect) =
            !r.isEmpty && r.width() <= screen.first / 3 && r.height() <= screen.second / 4
        val names = labels.map { it.substringBefore(',').trim() }.filter { it.isNotEmpty() }.distinct()

        val source = runCatching { event.source }.getOrNull()
        if (source != null) {
            val r = Rect()
            source.getBoundsInScreen(r)
            if (small(r) && Rect.intersects(screenRect, r)) return listOf(r)
        }

        /** Visible icons with exactly this label under [root]; the focused or selected one first. */
        fun iconsUnder(root: AccessibilityNodeInfo): List<Rect> = runCatching {
            val found = mutableListOf<Pair<Rect, Boolean>>()
            for (name in names) {
                for (node in root.findAccessibilityNodeInfosByText(name).orEmpty()) {
                    // The search also returns "Chrome Beta" for "Chrome"; only the same label counts.
                    val same = listOf(node.text, node.contentDescription).any {
                        it?.toString()?.substringBefore(',')?.trim().equals(name, ignoreCase = true)
                    }
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    if (same && node.isVisibleToUser && small(r) && screenRect.contains(r.centerX(), r.centerY())) {
                        found.add(r to (node.isAccessibilityFocused || node.isSelected))
                    }
                }
            }
            // The same label twice (dock and grid): the marked one, else the higher one (the grid).
            found.sortedWith(compareByDescending<Pair<Rect, Boolean>> { it.second }.thenBy { it.first.top })
                .map { it.first }
        }.getOrDefault(emptyList())

        // Inside the pressed container first: that alone tells the dock from the grid.
        source?.let { iconsUnder(it) }?.takeIf { it.isNotEmpty() }?.let { return it }

        // The launcher's own windows, not only the active one: its popup menu may be active by now.
        val roots = runCatching {
            service.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == launcher }
        }.getOrDefault(emptyList()).ifEmpty {
            listOfNotNull(service.rootInActiveWindow?.takeIf { it.packageName?.toString() == launcher })
        }
        return roots.asSequence().map { iconsUnder(it) }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    fun dismiss() {
        mainHandler.removeCallbacks(hideBar)
        val view = bar ?: return
        bar = null
        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        runCatching { wm.removeView(view) }
    }

    fun destroy() {
        dismiss()
        scope.cancel()
    }

    private fun labelCandidates(event: AccessibilityEvent): List<String> {
        val raw = buildList {
            event.contentDescription?.toString()?.let { add(it) }
            event.text?.forEach { it?.toString()?.let { text -> add(text) } }
        }
        return raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    // ---- View ---------------------------------------------------------------------------------

    private fun show(targetPackage: String, anchor: Rect?) {
        dismiss()
        val info = appInfo(targetPackage) ?: return
        val frozen = isAppFrozen(info)
        val granted = isGranted(targetPackage, info.uid)

        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(6)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2202124"))
                cornerRadius = dp(28).toFloat()
            }
            filterTouchesWhenObscured = true
            // Outside touches pass through to the launcher; we only use them to close the bar.
            setOnTouchListener { _, motion ->
                if (motion.actionMasked == MotionEvent.ACTION_OUTSIDE) dismiss()
                false
            }
        }
        // The matched app's own icon, so a wrong match is visible at a glance.
        row.addView(
            ImageView(service).apply {
                setImageDrawable(info.loadIcon(service.packageManager))
                contentDescription = info.loadLabel(service.packageManager)
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(4) }
            }
        )
        row.addView(
            iconButton(
                if (frozen) R.drawable.ic_launcher_ctx_unfreeze else R.drawable.ic_launcher_ctx_freeze,
                service.getString(if (frozen) R.string.launcher_context_unfreeze else R.string.launcher_context_freeze)
            ) { onFreeze(targetPackage, frozen) }
        )
        row.addView(
            iconButton(
                if (granted) R.drawable.ic_shield_off_24dp else R.drawable.ic_shield_24dp,
                service.getString(if (granted) R.string.launcher_context_revoke else R.string.launcher_context_allow)
            ) { onAccess(targetPackage, info.uid, granted) }
        )

        row.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val width = row.measuredWidth
        val height = row.measuredHeight

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            // LEFT, not START: x is measured from the left edge of the screen in every layout direction.
            gravity = Gravity.TOP or Gravity.LEFT
            if (anchor != null) {
                // In the middle of the pressed icon, kept on the screen.
                val screen = screenSize()
                x = (anchor.centerX() - width / 2).coerceIn(0, (screen.first - width).coerceAtLeast(0))
                y = (anchor.centerY() - height / 2).coerceIn(0, (screen.second - height).coerceAtLeast(0))
            } else {
                // Position unknown: the middle of the current screen.
                val screen = screenSize()
                x = ((screen.first - width) / 2).coerceAtLeast(0)
                y = ((screen.second - height) / 2).coerceAtLeast(0)
            }
        }

        val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (runCatching { wm.addView(row, params) }.isSuccess) {
            bar = row
            mainHandler.postDelayed(hideBar, BAR_TIMEOUT_MS)
            if (anchor != null) alignTo(wm, row, params)
        }
    }

    /**
     * The window can land away from the asked position (status bar or cutout insets), while the
     * icon's bounds are in screen coordinates. Measure where it landed and move it by the difference.
     */
    private fun alignTo(wm: WindowManager, view: View, params: WindowManager.LayoutParams) {
        val wantedX = params.x
        val wantedY = params.y
        view.postDelayed({
            if (bar !== view || !view.isLaidOut) return@postDelayed
            val landed = IntArray(2)
            view.getLocationOnScreen(landed)
            if (landed[0] == wantedX && landed[1] == wantedY) return@postDelayed
            params.x = wantedX - (landed[0] - wantedX)
            params.y = wantedY - (landed[1] - wantedY)
            runCatching { wm.updateViewLayout(view, params) }
        }, ALIGN_DELAY_MS)
    }

    /** The whole screen, including the areas under the system bars. */
    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val bounds = wm.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = service.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun iconButton(icon: Int, description: String, onTap: () -> Unit): View =
        ImageView(service).apply {
            setImageResource(icon)
            setColorFilter(Color.WHITE)
            contentDescription = description
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#33FFFFFF"))
            }
            filterTouchesWhenObscured = true
            setOnClickListener {
                dismiss()
                onTap()
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginStart = dp(6) }
        }

    // ---- Locks and hand-off to the manager ------------------------------------------------------

    /** Opens OmniShizuku itself, where its own lock (PIN, biometrics, confirmations) applies. */
    private fun openManagerForConfirmation() {
        toast(service.getString(R.string.launcher_context_locked))
        val launch = service.packageManager.getLaunchIntentForPackage(service.packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { service.startActivity(launch) }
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
        return appOpenLocked() || FreezerRepository.requiresFreezerScreen(service, info.packageName)
    }

    // ---- Actions ------------------------------------------------------------------------------------

    private fun onFreeze(targetPackage: String, frozen: Boolean) {
        val info = appInfo(targetPackage)
        if (info == null || freezeLocked(info)) {
            openManagerForConfirmation()
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                // Restore with the method that froze it. The bar suspends, but the saved method may
                // be something else (for example a Device Owner hide), which would not clear a suspension.
                if (frozen) {
                    FreezerRepository.defrostPackage(service, targetPackage, restoreMethod(targetPackage))
                } else {
                    // Prefer SUSPEND from the bar so the app stays in the launcher with an Unfreeze
                    // button; fall back to Device Owner hide if privileged shell is unavailable.
                    val suspendResult = FreezerRepository.freezePackage(service, targetPackage, FreezeMethod.SUSPEND)
                    if (suspendResult is LabOperationResult.Failure &&
                        FreezerRepository.loadState(service).freezeMethod == FreezeMethod.DEVICE_OWNER_HIDE &&
                        FreezerRepository.isDeviceOwner(service)
                    ) {
                        FreezerRepository.freezePackage(service, targetPackage, FreezeMethod.DEVICE_OWNER_HIDE)
                    } else {
                        suspendResult
                    }
                }
            }
            toast(
                when (result) {
                    is LabOperationResult.Success -> result.message
                    is LabOperationResult.Failure -> result.message
                }
            )
        }
    }

    /** SUSPEND when the app is suspended right now, otherwise the saved Freezer method. */
    private fun restoreMethod(targetPackage: String): FreezeMethod {
        val suspended = appInfo(targetPackage)
            ?.let { (it.flags and ApplicationInfo.FLAG_SUSPENDED) != 0 } == true
        return if (suspended) FreezeMethod.SUSPEND else FreezerRepository.loadState(service).freezeMethod
    }

    private fun onAccess(targetPackage: String, uid: Int, granted: Boolean) {
        if (permissionsLocked()) {
            openManagerForConfirmation()
            return
        }
        if (!granted) {
            // Granting is never done from the bar. The bar sits where launchers draw their own
            // menus and is matched by label, so one stray tap must not hand out Shizuku access.
            // The app's detail screen in OmniShizuku shows the name and asks there.
            toast(service.getString(R.string.launcher_context_confirm_in_app))
            val detail = Intent(service, AppDetailActivity::class.java)
                .putExtra(AppDetailActivity.EXTRA_PACKAGE_NAME, targetPackage)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { service.startActivity(detail) }
            return
        }
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                    return@withContext service.getString(R.string.launcher_context_service_not_running)
                }
                try {
                    if (AuthorizationManager.revoke(targetPackage, uid)) {
                        service.getString(R.string.launcher_context_access_revoked)
                    } else {
                        service.getString(R.string.launcher_context_failed)
                    }
                } catch (_: SecurityException) {
                    service.getString(R.string.launcher_context_not_allowed)
                } catch (_: Throwable) {
                    service.getString(R.string.launcher_context_failed)
                }
            }
            toast(message)
        }
    }

    private fun toast(message: String) {
        Toast.makeText(service.applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    private fun appInfo(targetPackage: String): ApplicationInfo? =
        runCatching { service.packageManager.getApplicationInfo(targetPackage, 0) }.getOrNull()

    private fun isGranted(targetPackage: String, uid: Int): Boolean =
        runCatching {
            Shizuku.pingBinder() && AuthorizationManager.granted(targetPackage, uid)
        }.getOrDefault(false)

    private fun isAppFrozen(info: ApplicationInfo): Boolean =
        !info.enabled || (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), service.resources.displayMetrics
    ).toInt()

    companion object {
        private const val BAR_TIMEOUT_MS = 6000L
        private const val ALIGN_DELAY_MS = 50L
        private const val TOUCH_TIMEOUT_MS = 800L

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
