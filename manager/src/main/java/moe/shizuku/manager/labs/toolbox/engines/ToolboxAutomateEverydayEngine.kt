package moe.shizuku.manager.labs.toolbox.engines

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabsShellHelper

/**
 * Native backend engine for Automate, Everyday, and System Labs:
 * Pinned note, Screen recorder, Auto tapper, Type for me, Virtual Buttons,
 * Screen names (10s component poller), Color strength / Smart invert / Color vision,
 * Long press, Back gesture, Hide bar parts, and Easy reading bundle.
 */
object ToolboxAutomateEverydayEngine {
    private const val NOTE_CHANNEL = "toolbox_pinned_note"
    private const val NOTE_ID = 7350

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoTapJob: Job? = null
    private var recordJob: Job? = null

    fun pinNote(context: Context, text: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(NOTE_CHANNEL, "Pinned Notes", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, NOTE_CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val n = builder
            .setContentTitle("Pinned note")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOngoing(true)
            .build()
        nm.notify(NOTE_ID, n)
    }

    fun unpinNotes(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTE_ID)
    }

    fun startScreenRecord(bitRateMbps: Int = 12, maxSeconds: Int = 180, fileName: String = "toolbox_clip.mp4") {
        stopScreenRecord()
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val bps = bitRateMbps.coerceIn(2, 30) * 1_000_000
        val limit = maxSeconds.coerceIn(5, 180)
        recordJob = scope.launch {
            LabsShellHelper.runShizukuShell(
                "mkdir -p /sdcard/Movies/OmniShizuku && screenrecord --bit-rate $bps --time-limit $limit /sdcard/Movies/OmniShizuku/$safeName",
                timeoutSeconds = limit.toLong() + 10L
            )
        }
    }

    fun stopScreenRecord() {
        recordJob?.cancel()
        recordJob = null
        scope.launch { LabsShellHelper.runShizukuShell("pkill -INT screenrecord") }
    }

    fun startAutoTapper(x: Int, y: Int, intervalMs: Long = 500L, maxTaps: Int = 50) {
        stopAutoTapper()
        val sx = x.coerceIn(0, 4096)
        val sy = y.coerceIn(0, 4096)
        autoTapJob = scope.launch {
            var count = 0
            while (isActive && (maxTaps <= 0 || count < maxTaps)) {
                LabsShellHelper.runShizukuShell("input tap $sx $sy")
                count++
                delay(intervalMs.coerceIn(80L, 60_000L))
            }
        }
    }

    fun stopAutoTapper() {
        autoTapJob?.cancel()
        autoTapJob = null
    }

    fun typeTextForMe(text: String, delaySeconds: Int = 3, pressEnter: Boolean = false) {
        // Strict printable ASCII shell escaping for input text
        val escaped = text
            .replace("\\", "\\\\")
            .replace(" ", "%s")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace(";", "\\;")
            .replace("&", "\\&")
            .replace("|", "\\|")
            .replace("(", "\\(")
            .replace(")", "\\)")
        scope.launch {
            delay(delaySeconds.coerceIn(0, 15) * 1000L)
            LabsShellHelper.runShizukuShell("input text $escaped")
            if (pressEnter) LabsShellHelper.runShizukuShell("input keyevent 66")
        }
    }

    fun pressVirtualButton(action: String): Boolean = when (action) {
        "lock" -> LabsShellHelper.runShizukuShell("input keyevent 223")
        "power" -> LabsShellHelper.runShizukuShell("input keyevent 26")
        "home" -> LabsShellHelper.runShizukuShell("input keyevent 3")
        "recents" -> LabsShellHelper.runShizukuShell("input keyevent 187")
        "play_pause" -> LabsShellHelper.runShizukuShell("input keyevent 85")
        "next" -> LabsShellHelper.runShizukuShell("input keyevent 87")
        "prev" -> LabsShellHelper.runShizukuShell("input keyevent 88")
        "vol_up" -> LabsShellHelper.runShizukuShell("input keyevent 24")
        "vol_down" -> LabsShellHelper.runShizukuShell("input keyevent 25")
        "mute" -> LabsShellHelper.runShizukuShell("input keyevent 164")
        "screenshot" -> LabsShellHelper.runShizukuShell("screencap -p /sdcard/Pictures/toolbox_shot.png")
        else -> false
    }

    suspend fun watchScreenNames(durationSeconds: Int = 10, onFound: (String) -> Unit) {
        val seen = mutableSetOf<String>()
        val endMs = System.currentTimeMillis() + durationSeconds.coerceIn(2, 30) * 1000L
        while (System.currentTimeMillis() < endMs) {
            val out = LabsShellHelper.execShell("dumpsys window displays | grep 'mCurrentFocus'").stdout
            val m = Regex("([a-zA-Z0-9._]+/[a-zA-Z0-9._\\$]+)").find(out)
            val comp = m?.groupValues?.getOrNull(1)
            if (comp != null && seen.add(comp)) onFound(comp)
            delay(650L)
        }
    }

    fun setLongPressTimeoutMs(ms: Int): Boolean =
        LabsShellHelper.runShizukuShell("settings put secure long_press_timeout ${ms.coerceIn(150, 1500)}")

    fun setBackGestureScale(leftPercent: Int, rightPercent: Int): Boolean {
        val l = (leftPercent.coerceIn(0, 150) / 100f)
        val r = (rightPercent.coerceIn(0, 150) / 100f)
        return LabsShellHelper.runShizukuShell(
            "settings put secure back_gesture_inset_scale_left $l && settings put secure back_gesture_inset_scale_right $r"
        )
    }

    fun setEasyReadingBundle(enabled: Boolean): Boolean {
        val v = if (enabled) "1" else "0"
        val anim = if (enabled) "0" else "1"
        return LabsShellHelper.runShizukuShell(
            "settings put secure high_text_contrast_enabled $v && " +
                "settings put global animator_duration_scale $anim"
        )
    }

    fun setColorInversion(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("settings put secure accessibility_display_inversion_enabled ${if (enabled) "1" else "0"}")

    data class SaturationResult(
        val applied: Boolean,
        val method: String,
        val message: String? = null,
    )

    fun setDisplaySaturation(saturation: Float): Boolean =
        setDisplaySaturationDetailed(saturation).applied

    fun setDisplaySaturationDetailed(saturation: Float, skipScreenshots: Boolean = false): SaturationResult {
        val clamped = saturation.coerceIn(0f, 2f)
        if (LabsShellHelper.hasShizukuPermission()) {
            val matrixOutcome = kotlinx.coroutines.runBlocking {
                if (clamped in 0.99f..1.01f) {
                    moe.shizuku.manager.labs.toolbox.display.ToolboxDisplayController.clearMatrix()
                    moe.shizuku.manager.labs.toolbox.display.ToolboxDisplayController.ApplyOutcome(true, "reset")
                } else {
                    val m = moe.shizuku.manager.labs.toolbox.display.ToolboxDisplayController.buildSaturationMatrix(clamped)
                    moe.shizuku.manager.labs.toolbox.display.ToolboxDisplayController.applyMatrix(m, skipScreenshots)
                }
            }
            if (matrixOutcome.success) {
                if (clamped > 0.05f) {
                    LabsShellHelper.runShizukuShell("settings put secure accessibility_display_daltonizer_enabled 0")
                }
                return SaturationResult(true, matrixOutcome.path)
            }
        }
        val s = String.format(java.util.Locale.US, "%.2f", clamped)
        val sfResult = LabsShellHelper.execShell("service call SurfaceFlinger 1022 f $s")
        val sfBlocked = !sfResult.success ||
            sfResult.stdout.contains("Error:", ignoreCase = true) ||
            sfResult.stdout.contains("Operation not permitted", ignoreCase = true)
        if (!sfBlocked) {
            if (clamped > 0.05f) {
                LabsShellHelper.runShizukuShell("settings put secure accessibility_display_daltonizer_enabled 0")
            }
            return SaturationResult(true, "SurfaceFlinger")
        }
        // Fallback for non-root ADB Shizuku on Android 11+: Gray (0%) and Normal (100%) work via daltonizer.
        if (clamped <= 0.05f) {
            val ok = LabsShellHelper.runShizukuShell(
                "settings put secure accessibility_display_daltonizer_enabled 1 && " +
                    "settings put secure accessibility_display_daltonizer 0"
            )
            return if (ok) {
                SaturationResult(true, "Daltonizer", "Applied grayscale via system Monochromacy.")
            } else {
                SaturationResult(false, "Blocked", "Shizuku permission required.")
            }
        }
        if (clamped in 0.95f..1.05f) {
            val ok = LabsShellHelper.runShizukuShell("settings put secure accessibility_display_daltonizer_enabled 0")
            return SaturationResult(ok, "Reset")
        }
        LabsShellHelper.runShizukuShell("settings put secure accessibility_display_daltonizer_enabled 0")
        return SaturationResult(
            applied = false,
            method = "Blocked",
            message = "Display surface color transform was refused by this ROM; Gray (0%) still works via Monochromacy.",
        )
    }

    fun setExtraDimSystem(enabled: Boolean, darkerPercent: Int): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 31 || !LabsShellHelper.hasShizukuPermission()) return false
        val on = if (enabled) "1" else "0"
        val level = darkerPercent.coerceIn(5, 95)
        return LabsShellHelper.runShizukuShell(
            "settings put secure reduce_bright_colors_activated $on && " +
                "settings put secure reduce_bright_colors_level $level"
        )
    }
}
