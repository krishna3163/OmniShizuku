package moe.shizuku.manager.essentials.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

private const val ISLAND_PREFS = "essentials_island"
private const val EXPANDED_WIDTH_DP = 300f
private const val DEMO_PEEK_MS = 3500L

class OverlayLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore = ViewModelStore()
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    init {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

private data class IslandConfig(
    val enabled: Boolean = false,
    val position: String = "CENTER",
    val widthDp: Float = 156f,
    val media: Boolean = true,
    val battery: Boolean = true,
    val timer: Boolean = true,
    val notifications: Boolean = true,
) {
    val gravity: Int
        get() = when (position) {
            "LEFT" -> Gravity.START
            "RIGHT" -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
}

/**
 * Floating punch-hole Dynamic Island overlay controller (#1861 screen-off teardown, #1738 safe clamping).
 */
class IslandOverlayController(
    private val context: Context,
    private val useAccessibilityOverlay: () -> Boolean,
) {
    private val prefs = context.applicationContext.getSharedPreferences(ISLAND_PREFS, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val config = mutableStateOf(readConfig())
    private val expanded = mutableStateOf(false)
    private val demoActive = mutableStateOf(false)
    private var owner: OverlayLifecycleOwner? = null
    private var view: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var peekRunnable: Runnable? = null

    private val windowManager: WindowManager?
        get() = context.getSystemService(WindowManager::class.java)

    init {
        refreshFromPrefs()
    }

    fun refreshFromPrefs() = runOnMain {
        config.value = readConfig()
        if (config.value.enabled || demoActive.value) attach() else detach()
    }

    fun triggerDemoPeek() = runOnMain {
        demoActive.value = true
        if (view == null) attach()
        peekRunnable?.let(handler::removeCallbacks)
        expanded.value = true
        updateLayout()
        peekRunnable = Runnable {
            expanded.value = false
            demoActive.value = false
            if (!config.value.enabled) detach() else updateLayout()
        }.also { handler.postDelayed(it, DEMO_PEEK_MS) }
    }

    fun onScreenOff() = runOnMain {
        peekRunnable?.let(handler::removeCallbacks)
        peekRunnable = null
        expanded.value = false
        demoActive.value = false
        // #1861: tear down overlay immediately on SCREEN_OFF so it cannot linger on OneUI AOD.
        detach()
    }

    fun onScreenOn() = refreshFromPrefs()

    fun destroy() = runOnMain {
        onScreenOff()
        handler.removeCallbacksAndMessages(null)
    }

    private fun attach() {
        val wm = windowManager ?: return
        val cv = view ?: run {
            val lifecycleOwner = OverlayLifecycleOwner().also { owner = it }
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                setContent {
                    IslandPill(
                        context = context,
                        config = config.value,
                        expanded = expanded.value,
                        demoMode = demoActive.value,
                        onExpandedChange = {
                            expanded.value = it
                            updateLayout()
                        }
                    )
                }
            }.also { view = it }
        }
        if (params == null) {
            val p = createParams()
            val added = runCatching { wm.addView(cv, p) }.isSuccess
            if (added) {
                params = p
            } else {
                detach()
                return
            }
        }
        updateLayout()
    }

    private fun detach() {
        val cv = view
        if (cv != null) {
            runCatching { windowManager?.removeViewImmediate(cv) }
        }
        view = null
        params = null
        owner?.destroy()
        owner = null
    }

    private fun updateLayout() {
        val cv = view ?: return
        val p = params ?: return
        p.width = clampedWidthPx(if (expanded.value) EXPANDED_WIDTH_DP else config.value.widthDp)
        p.gravity = Gravity.TOP or config.value.gravity
        p.y = topPaddingPx()
        runCatching { windowManager?.updateViewLayout(cv, p) }
    }

    private fun clampedWidthPx(targetDp: Float): Int {
        val dm = context.resources.displayMetrics
        val maxWidthPx = (dm.widthPixels - (24 * dm.density).toInt()).coerceAtLeast(180)
        return (targetDp * dm.density).toInt().coerceIn((96 * dm.density).toInt(), maxWidthPx)
    }

    private fun createParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            clampedWidthPx(config.value.widthDp),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (useAccessibilityOverlay()) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or config.value.gravity
            y = topPaddingPx()
            title = "OmniIslandOverlay"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun topPaddingPx(): Int {
        val res = context.resources
        val density = res.displayMetrics.density
        val id = res.getIdentifier("status_bar_height", "dimen", "android")
        val statusBar = if (id > 0) res.getDimensionPixelSize(id) else (24 * density).toInt()
        return (statusBar / 2).coerceAtLeast((6 * density).toInt())
    }

    private fun readConfig() = IslandConfig(
        enabled = prefs.getBoolean("island_enabled", false),
        position = prefs.getString("island_position", "CENTER") ?: "CENTER",
        widthDp = prefs.getFloat("island_pill_width", 156f),
        media = prefs.getBoolean("island_plugin_media", true),
        battery = prefs.getBoolean("island_plugin_battery", true),
        timer = prefs.getBoolean("island_plugin_timer", true),
        notifications = prefs.getBoolean("island_plugin_notifications", true),
    )

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }
}

@Composable
private fun IslandPill(
    context: Context,
    config: IslandConfig,
    expanded: Boolean,
    demoMode: Boolean,
    onExpandedChange: (Boolean) -> Unit
) {
    val snap by IslandStateStore.state.collectAsStateWithLifecycle()
    val widthDp = if (expanded) EXPANDED_WIDTH_DP else config.widthDp
    val shape = RoundedCornerShape(if (expanded) 24.dp else 32.dp)
    val bm = remember(context) { context.getSystemService(BatteryManager::class.java) }
    val fallbackLevel = remember(bm, snap.battery == null) {
        if (snap.battery == null) {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        } else {
            null
        }
    }

    val mediaSnapshot = snap.media
    val mediaTitle = when {
        config.media && mediaSnapshot != null -> mediaSnapshot.title
        demoMode -> "Dynamic Island Active"
        else -> ""
    }
    val batteryLabel = if (config.battery) {
        val b = snap.battery
        when {
            b != null -> "${if (b.isCharging) "⚡" else ""}${b.level}%"
            fallbackLevel != null -> "$fallbackLevel%"
            else -> ""
        }
    } else ""
    val latestNotif = if (config.notifications) snap.notifications.firstOrNull() else null
    val timer = if (config.timer) snap.activeTimer else null

    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .background(Color.Black, shape)
            .border(1.dp, Color(0xFF2C2C2E), shape)
            .clickable { onExpandedChange(!expanded) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!expanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    mediaTitle.isNotBlank() -> {
                        Text(
                            text = "♫ $mediaTitle",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.weight(1f).basicMarquee(),
                        )
                    }
                    timer != null -> {
                        Text(
                            text = "⏱ ${timer.title.ifBlank { "Timer" }}",
                            color = Color(0xFF76FF03),
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    latestNotif != null -> {
                        Text(
                            text = latestNotif.title.ifBlank { latestNotif.appName },
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    else -> {
                        Text(
                            text = "OmniShizuku",
                            color = Color(0xFFB0B0B0),
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (batteryLabel.isNotBlank()) {
                    Text(batteryLabel, color = Color(0xFF00E5FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        } else {
            val media = snap.media
            if (config.media && (media != null || demoMode)) {
                Text(
                    text = media?.title ?: "Now Playing (Preview)",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val artist = media?.artist
                if (!artist.isNullOrBlank()) {
                    Text(
                        text = artist,
                        color = Color(0xFFB0B0B0),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IslandControl("⏮") { IslandStateStore.performMediaAction(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
                    IslandControl(if (media?.isPlaying == true) "⏸" else "▶") {
                        IslandStateStore.performMediaAction(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    }
                    IslandControl("⏭") { IslandStateStore.performMediaAction(context, KeyEvent.KEYCODE_MEDIA_NEXT) }
                }
            } else if (latestNotif != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            IslandStateStore.openOrDismissNotification(context, latestNotif)
                            onExpandedChange(false)
                        }
                ) {
                    Text(
                        text = latestNotif.appName,
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        text = latestNotif.title.ifBlank { "Notification" },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (latestNotif.text.isNotBlank()) {
                        Text(
                            text = latestNotif.text,
                            color = Color(0xFFD0D0D0),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Text(
                    text = "Dynamic Island Ready${if (batteryLabel.isNotBlank()) " · $batteryLabel" else ""}",
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun IslandControl(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(Color(0xFF1E1E22), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}
