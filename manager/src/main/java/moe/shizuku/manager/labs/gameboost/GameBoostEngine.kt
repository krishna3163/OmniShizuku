package moe.shizuku.manager.labs.gameboost

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector
import moe.shizuku.manager.utils.runShellResult

/**
 * Privileged execution engine for OmniShizuku Game Boost tweaks.
 * Every tweak builds explicit Android shell commands, verifies the applied value
 * via read-back where supported, and reports failures to [OmniErrorCollector].
 */
object GameBoostEngine {

    internal fun buildCommands(
        tweak: TweakId,
        enable: Boolean,
        settings: GameBoostSettings,
    ): List<String> {
        val cfg = settings.clamped()
        return when (tweak) {
            TweakId.DATA_SHIELD ->
                listOf("cmd netpolicy set restrict-background ${if (enable) "true" else "false"}")
            TweakId.DEEP_SLEEP ->
                listOf(if (enable) "cmd deviceidle force-idle" else "cmd deviceidle unforce")
            TweakId.MAX_REFRESH_RATE ->
                if (enable) listOf("settings put system min_refresh_rate 120.0", "settings put system peak_refresh_rate 120.0")
                else listOf("settings delete system min_refresh_rate")
            TweakId.FORCE_PEAK_REFRESH_RATE ->
                if (enable) listOf("settings put system peak_refresh_rate 120.0", "settings put system min_refresh_rate 120.0")
                else listOf("settings delete system peak_refresh_rate", "settings delete system min_refresh_rate")
            TweakId.FASTER_ANIMATIONS -> {
                val scale = if (enable) "0.5" else "1.0"
                listOf(
                    "settings put global window_animation_scale $scale",
                    "settings put global transition_animation_scale $scale",
                    "settings put global animator_duration_scale $scale",
                )
            }
            TweakId.DISABLE_WINDOW_BLURS ->
                listOf("settings put global disable_window_blurs ${if (enable) 1 else 0}")
            TweakId.PERFORMANCE_RESOLUTION ->
                if (enable) listOf("wm size 720x1600", "wm density 300")
                else listOf("wm size reset", "wm density reset")
            TweakId.FIXED_PERFORMANCE_MODE ->
                listOf("cmd power set-fixed-performance-mode-enabled ${if (enable) "true" else "false"}")
            TweakId.KEEP_GAMES_ALIVE ->
                listOf("device_config put activity_manager max_phantom_processes ${if (enable) 2147483647 else 32}")
            TweakId.STAY_AWAKE_CHARGING ->
                listOf("settings put global stay_on_while_plugged_in ${if (enable) 3 else 0}")
            TweakId.ANGLE_ON_VULKAN ->
                listOf("settings put global angle_gl_driver_all_angle ${if (enable) 1 else 0}")
            TweakId.BACKGROUND_APP_LIMIT ->
                listOf("device_config put activity_manager max_cached_processes ${if (enable) cfg.backgroundAppLimit else 32}")
            TweakId.STOP_AUTO_DIMMING ->
                listOf("settings put system screen_brightness_mode ${if (enable) 0 else 1}")
            TweakId.KEEP_BATTERY_SAVER_OFF ->
                if (enable) listOf("settings put global low_power 0", "settings put global low_power_trigger_level 0")
                else listOf("settings delete global low_power_trigger_level")
            TweakId.PAUSE_AUTO_SYNC ->
                listOf("settings put global auto_sync ${if (enable) 0 else 1}")
            TweakId.STOP_RADIO_SCANS ->
                listOf(
                    "settings put global wifi_scan_always_enabled ${if (enable) 0 else 1}",
                    "settings put global ble_scan_always_enabled ${if (enable) 0 else 1}",
                )
            TweakId.TURN_OFF_ADAPTIVE_BATTERY ->
                listOf("settings put global adaptive_battery_management_enabled ${if (enable) 0 else 1}")
            TweakId.FASTER_TOUCH_HOLD ->
                listOf("settings put secure long_press_timeout ${if (enable) cfg.touchHoldTimeoutMs else 400}")
            TweakId.TURN_OFF_TOUCH_INDICATORS ->
                listOf(
                    "settings put system show_touches ${if (enable) 0 else 0}",
                    "settings put system pointer_location ${if (enable) 0 else 0}",
                )
            TweakId.GAME_EDGE_GUARD -> {
                val scale = if (enable) "0.0" else "1.0"
                listOf(
                    "settings put secure back_gesture_inset_scale_left $scale",
                    "settings put secure back_gesture_inset_scale_right $scale",
                )
            }
            TweakId.DISABLE_TOUCH_VIBRATION ->
                listOf("settings put system haptic_feedback_enabled ${if (enable) 0 else 1}")
            TweakId.FAST_PRIVATE_DNS ->
                if (enable) listOf("settings put global private_dns_mode hostname", "settings put global private_dns_specifier one.one.one.one")
                else listOf("settings put global private_dns_mode opportunistic")
            TweakId.KEEP_MOBILE_DATA_READY ->
                listOf("settings put global mobile_data_always_on ${if (enable) 1 else 0}")
            TweakId.FORCE_4X_MSAA ->
                listOf("setprop debug.egl.force_msaa ${if (enable) 1 else 0}")
            TweakId.UNLOCK_GAME_FPS ->
                listOf("settings put global game_default_frame_rate_enabled ${if (enable) 0 else 1}")
            TweakId.TURN_OFF_LOGGING ->
                listOf("setprop logd.size ${if (enable) 0 else 262144}")
            TweakId.FORCE_DARK_EVERY_APP ->
                listOf("setprop debug.hwui.force_dark ${if (enable) "true" else "false"}")
            TweakId.READY_APP_PROCESSES ->
                listOf("device_config put runtime_native usap_pool_enabled ${if (enable) "true" else "false"}")
            TweakId.GAMING_DND ->
                listOf("cmd notification set_dnd ${if (enable) "priority" else "off"}")
            TweakId.BLOCK_POPUP_BANNERS ->
                listOf("settings put global heads_up_notifications_enabled ${if (enable) 0 else 1}")
            TweakId.SMALLEST_WIDTH ->
                if (enable) listOf("wm density ${dpiForSmallestWidth(cfg.smallestWidthDp)}")
                else listOf("wm density reset")
        }
    }

    internal fun dpiForSmallestWidth(swDp: Int): Int = when (swDp) {
        330 -> 480
        350 -> 440
        380 -> 400
        else -> 420
    }

    suspend fun applyTweak(
        tweak: TweakId,
        enable: Boolean,
        settings: GameBoostSettings,
    ): Result<TweakState> = withContext(Dispatchers.IO) {
        val commands = buildCommands(tweak, enable, settings)
        for (cmd in commands) {
            val res = runShellResult(cmd)
            if (res == null || !res.isSuccess) {
                val msg = res?.combinedOutput?.ifBlank { "Command failed (exit ${res.exitCode})" }
                    ?: "Shizuku shell unavailable or timed out."
                runCatching {
                    OmniErrorCollector.capture(
                        module = DiagnosticModule.LABS_GENERIC,
                        operation = "gameboost_${tweak.name.lowercase()}",
                        message = msg,
                        errorCode = "GAMEBOOST_CMD_FAILED",
                    )
                }
                return@withContext Result.failure(IllegalStateException(msg))
            }
        }
        val badge = verifyBadge(tweak, enable, settings)
        Result.success(TweakState(enabled = enable, verifiedText = badge))
    }

    private fun verifyBadge(tweak: TweakId, enable: Boolean, settings: GameBoostSettings): String {
        if (!enable) return "Restored"
        val checkCmd = when (tweak) {
            TweakId.MAX_REFRESH_RATE -> "settings get system min_refresh_rate"
            TweakId.FASTER_ANIMATIONS -> "settings get global window_animation_scale"
            TweakId.BLOCK_POPUP_BANNERS -> "settings get global heads_up_notifications_enabled"
            TweakId.FASTER_TOUCH_HOLD -> "settings get secure long_press_timeout"
            else -> return "On • applied"
        }
        val out = runShellResult(checkCmd)?.stdout?.trim().orEmpty()
        return when (tweak) {
            TweakId.MAX_REFRESH_RATE -> if (out.isNotBlank() && out != "null") "On • min $out Hz" else "On"
            TweakId.FASTER_ANIMATIONS -> if (out == "0.5") "On • 0.50x" else "On • $out"
            TweakId.BLOCK_POPUP_BANNERS -> if (out == "0") "On • verified" else "On"
            TweakId.FASTER_TOUCH_HOLD -> "On • ${settings.touchHoldTimeoutMs} ms"
            else -> "On"
        }
    }

    suspend fun runQuickAction(action: QuickActionType): Result<String> = withContext(Dispatchers.IO) {
        val cmd = when (action) {
            QuickActionType.RAM_BOOST -> "am kill-all && free -m"
            QuickActionType.CLEAR_CACHES -> "pm trim-caches 1024M"
            QuickActionType.COMPILE_ALL_APPS -> "cmd package compile -m speed-profile -a"
            QuickActionType.SYSTEM_DEXOPT -> "cmd package bg-dexopt-job"
            QuickActionType.STORAGE_TRIM -> "sm fstrim"
        }
        val res = runShellResult(cmd)
        if (res != null && res.isSuccess) {
            Result.success(res.combinedOutput.ifBlank { "${action.label} completed." })
        } else {
            val msg = res?.combinedOutput?.ifBlank { "${action.label} failed." }
                ?: "Shizuku shell unavailable."
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.LABS_GENERIC,
                    operation = "gameboost_${action.name.lowercase()}",
                    message = msg,
                    errorCode = "GAMEBOOST_ACTION_FAILED",
                )
            }
            Result.failure(IllegalStateException(msg))
        }
    }

    suspend fun applyGpuRenderer(renderer: GpuRenderer): Result<String> = withContext(Dispatchers.IO) {
        val res = runShellResult("setprop debug.hwui.renderer ${renderer.propValue}")
        if (res != null && res.isSuccess) {
            Result.success("GPU renderer set to ${renderer.label}. Restart apps to apply (resets on reboot).")
        } else {
            Result.failure(IllegalStateException(res?.combinedOutput ?: "Shizuku shell unavailable."))
        }
    }

    suspend fun setSmallWindows(enabled: Boolean): Result<String> = withContext(Dispatchers.IO) {
        val v = if (enabled) 1 else 0
        val r1 = runShellResult("settings put global enable_freeform_support $v")
        val r2 = runShellResult("settings put global force_resizable_activities $v")
        if (r1?.isSuccess == true && r2?.isSuccess == true) {
            Result.success(if (enabled) "Small windows enabled (restart device to apply)." else "Small windows restored.")
        } else {
            Result.failure(IllegalStateException("Failed to toggle small windows switches."))
        }
    }
}
