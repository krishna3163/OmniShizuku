package moe.shizuku.manager.labs.systemuituner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.PermissionStatus
import moe.shizuku.manager.utils.runShellCommand

object SystemUiTunerManager {

    private const val PREFS = "omnishizuku_labs_systemuituner"
    private const val KEY_STORE = "tuner_store_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    val BUILT_IN_PROFILES: List<SystemUiProfile> = listOf(
        SystemUiProfile(
            id = "stock",
            name = "Stock",
            description = "Default Android status bar, no immersive override, 1.0x animations.",
            hiddenIcons = emptySet(),
            showClockSeconds = false,
            showBatteryPercent = true,
            immersiveMode = ImmersiveModeOption.NONE,
            windowAnimationScale = 1.0f,
            transitionAnimationScale = 1.0f,
            animatorDurationScale = 1.0f,
            isBuiltIn = true
        ),
        SystemUiProfile(
            id = "minimal",
            name = "Minimal",
            description = "Hides secondary status icons and keeps clock & battery clean.",
            hiddenIcons = setOf("bluetooth", "alarm_clock", "volume", "nfc", "cast", "location"),
            showClockSeconds = false,
            showBatteryPercent = false,
            immersiveMode = ImmersiveModeOption.NONE,
            windowAnimationScale = 0.5f,
            transitionAnimationScale = 0.5f,
            animatorDurationScale = 0.5f,
            isBuiltIn = true
        ),
        SystemUiProfile(
            id = "clean_statusbar",
            name = "Clean Status Bar",
            description = "Shows only clock, Wi-Fi, mobile, and battery.",
            hiddenIcons = setOf("bluetooth", "alarm_clock", "volume", "zen", "cast", "hotspot", "nfc", "vpn", "headset", "location"),
            showClockSeconds = false,
            showBatteryPercent = true,
            immersiveMode = ImmersiveModeOption.NONE,
            windowAnimationScale = 1.0f,
            transitionAnimationScale = 1.0f,
            animatorDurationScale = 1.0f,
            isBuiltIn = true
        ),
        SystemUiProfile(
            id = "developer",
            name = "Developer",
            description = "Clock seconds enabled, 0.5x snappy animations, battery percentage visible.",
            hiddenIcons = emptySet(),
            showClockSeconds = true,
            showBatteryPercent = true,
            immersiveMode = ImmersiveModeOption.NONE,
            windowAnimationScale = 0.5f,
            transitionAnimationScale = 0.5f,
            animatorDurationScale = 0.5f,
            isBuiltIn = true
        ),
        SystemUiProfile(
            id = "immersive",
            name = "Immersive",
            description = "Full-screen immersive bars where supported by the OS.",
            hiddenIcons = emptySet(),
            showClockSeconds = false,
            showBatteryPercent = true,
            immersiveMode = ImmersiveModeOption.FULL,
            windowAnimationScale = 1.0f,
            transitionAnimationScale = 1.0f,
            animatorDurationScale = 1.0f,
            isBuiltIn = true
        )
    )

    fun loadStore(context: Context): SystemUiTunerStore {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_STORE, null)
            ?: return SystemUiTunerStore()
        return runCatching { json.decodeFromString(SystemUiTunerStore.serializer(), raw) }
            .getOrDefault(SystemUiTunerStore())
    }

    fun saveStore(context: Context, store: SystemUiTunerStore) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORE, json.encodeToString(SystemUiTunerStore.serializer(), store))
            .apply()
    }

    inline fun updateStore(context: Context, block: (SystemUiTunerStore) -> SystemUiTunerStore): SystemUiTunerStore {
        val next = block(loadStore(context))
        saveStore(context, next)
        return next
    }

    fun hasWriteSecureSettings(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun checkCapability(context: Context): LabCapability {
        val env = LabCapabilityDetector.snapshot(context)
        val hasSecure = hasWriteSecureSettings(context)
        return if (hasSecure) {
            LabCapability(
                toolId = LabToolId.SYSTEM_UI_TUNER,
                status = PermissionStatus.AVAILABLE,
                activeMode = ExecutionMode.STANDARD_API,
                supportedModes = env.availableModes,
                statusReason = "WRITE_SECURE_SETTINGS granted. Direct settings API active."
            )
        } else {
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.SYSTEM_UI_TUNER,
                env = env,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            )
        }
    }

    suspend fun readCurrentSnapshot(context: Context): SystemUiSnapshot = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val blacklist = runCatching { Settings.Secure.getString(cr, "icon_blacklist") }.getOrNull().orEmpty()
        val seconds = runCatching { Settings.Secure.getInt(cr, "clock_seconds", 0) }.getOrDefault(0)
        val batteryPct = runCatching { Settings.Secure.getInt(cr, "status_bar_show_battery_percent", 0) }.getOrDefault(0)
        val policy = runCatching { Settings.Global.getString(cr, "policy_control") }.getOrNull().orEmpty()
        val winScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, 1.0f) }.getOrDefault(1.0f)
        val transScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1.0f) }.getOrDefault(1.0f)
        val animScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f) }.getOrDefault(1.0f)
        val timeout = runCatching { Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 60_000) }.getOrDefault(60_000)
        val fontScale = runCatching { Settings.System.getFloat(cr, Settings.System.FONT_SCALE, 1.0f) }.getOrDefault(1.0f)

        SystemUiSnapshot(
            iconBlacklist = blacklist,
            clockSeconds = seconds,
            batteryPercent = batteryPct,
            policyControl = policy,
            windowAnimationScale = winScale,
            transitionAnimationScale = transScale,
            animatorDurationScale = animScale,
            screenOffTimeoutMs = timeout,
            fontScale = fontScale
        )
    }

    fun ensureOriginalSnapshotSavedSync(context: Context) {
        val store = loadStore(context)
        if (store.originalSnapshot == null) {
            val cr = context.contentResolver
            val snap = SystemUiSnapshot(
                iconBlacklist = runCatching { Settings.Secure.getString(cr, "icon_blacklist") }.getOrNull().orEmpty(),
                clockSeconds = runCatching { Settings.Secure.getInt(cr, "clock_seconds", 0) }.getOrDefault(0),
                batteryPercent = runCatching { Settings.System.getInt(cr, "status_bar_show_battery_percent", 0) }.getOrDefault(0),
                policyControl = runCatching { Settings.Global.getString(cr, "policy_control") }.getOrNull().orEmpty(),
                windowAnimationScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.WINDOW_ANIMATION_SCALE, 1f) }.getOrDefault(1f),
                transitionAnimationScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) }.getOrDefault(1f),
                animatorDurationScale = runCatching { Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
            )
            saveStore(context, store.copy(originalSnapshot = snap))
        }
    }

    private suspend fun ensureOriginalSnapshotSaved(context: Context) {
        val store = loadStore(context)
        if (store.originalSnapshot == null) {
            val snap = readCurrentSnapshot(context)
            saveStore(context, store.copy(originalSnapshot = snap))
        }
    }

    suspend fun setIconBlacklist(context: Context, hiddenIcons: Set<String>): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        val validIcons = hiddenIcons.filter { LabOperationEngine.isSafeShellToken(it) }.sorted()
        val value = validIcons.joinToString(",")
        return writeSecureSetting(context, "icon_blacklist", value, "Update Status Bar Icons")
    }

    suspend fun setClockSeconds(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        return writeSecureSetting(context, "clock_seconds", if (enabled) "1" else "0", "Clock Seconds")
    }

    suspend fun setBatteryPercent(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        return writeSecureSetting(context, "status_bar_show_battery_percent", if (enabled) "1" else "0", "Battery Percentage")
    }

    suspend fun setImmersiveMode(context: Context, option: ImmersiveModeOption): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        return if (option == ImmersiveModeOption.NONE) {
            deleteGlobalSetting(context, "policy_control", "Clear Immersive Policy")
        } else {
            writeGlobalSetting(context, "policy_control", option.policyValue, "Immersive Mode (${option.label})")
        }
    }

    suspend fun setAnimationScales(
        context: Context,
        windowScale: Float,
        transitionScale: Float,
        animatorScale: Float
    ): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        val w = windowScale.coerceIn(0f, 5f)
        val t = transitionScale.coerceIn(0f, 5f)
        val a = animatorScale.coerceIn(0f, 5f)
        val r1 = writeGlobalSetting(context, Settings.Global.WINDOW_ANIMATION_SCALE, w.toString(), "Window Animation Scale")
        if (r1 is LabOperationResult.Failure) return r1
        val r2 = writeGlobalSetting(context, Settings.Global.TRANSITION_ANIMATION_SCALE, t.toString(), "Transition Animation Scale")
        if (r2 is LabOperationResult.Failure) return r2
        return writeGlobalSetting(context, Settings.Global.ANIMATOR_DURATION_SCALE, a.toString(), "Animator Duration Scale")
    }

    suspend fun setDemoModeEnabled(context: Context, enabled: Boolean): LabOperationResult<Unit> {
        val allowRes = writeGlobalSetting(context, "sysui_demo_allowed", if (enabled) "1" else "0", "Demo Mode")
        if (allowRes is LabOperationResult.Failure) return allowRes
        val intent = Intent("com.android.systemui.demo").apply {
            if (enabled) {
                putExtra("command", "enter")
            } else {
                putExtra("command", "exit")
            }
        }
        runCatching { context.sendBroadcast(intent) }
        if (enabled) {
            runCatching {
                context.sendBroadcast(Intent("com.android.systemui.demo").apply {
                    putExtra("command", "clock")
                    putExtra("hhmm", "1200")
                })
                context.sendBroadcast(Intent("com.android.systemui.demo").apply {
                    putExtra("command", "battery")
                    putExtra("level", "100")
                    putExtra("plugged", "false")
                })
            }
        }
        return LabOperationResult.Success(Unit, if (enabled) "Demo Mode enabled" else "Demo Mode exited", ExecutionMode.SHIZUKU)
    }

    suspend fun readQuickSettingsTiles(context: Context): String = withContext(Dispatchers.IO) {
        runCatching { Settings.Secure.getString(context.contentResolver, "sysui_qs_tiles") }
            .getOrNull()
            ?: runShellCommand("settings get secure sysui_qs_tiles")
            ?: "Unavailable"
    }

    suspend fun resetQuickSettingsTiles(context: Context): LabOperationResult<Unit> {
        return LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.SYSTEM_UI_TUNER,
            action = "Reset QS Tiles",
            target = "sysui_qs_tiles",
            command = "settings delete secure sysui_qs_tiles"
        ).let { res ->
            when (res) {
                is LabOperationResult.Success -> LabOperationResult.Success(Unit, "Quick Settings tiles reset to system default.", res.mode)
                is LabOperationResult.Failure -> res
            }
        }
    }

    fun getNavigationModeInfo(context: Context): NavigationModeInfo {
        val resId = context.resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        val mode = if (resId != 0) runCatching { context.resources.getInteger(resId) }.getOrDefault(-1) else -1
        return when (mode) {
            0 -> NavigationModeInfo(0, "3-Button Navigation", "Traditional Back, Home, and Recents buttons.")
            1 -> NavigationModeInfo(1, "2-Button Navigation", "Legacy pill Home + Back button.")
            2 -> NavigationModeInfo(2, "Gesture Navigation", "Edge-swipe Back and bottom-bar Home/Recents.")
            else -> NavigationModeInfo(mode, "OEM / Unknown", "Managed by Android System Settings -> Display -> Navigation mode.")
        }
    }

    suspend fun applyProfile(context: Context, profile: SystemUiProfile): LabOperationResult<Unit> {
        ensureOriginalSnapshotSaved(context)
        val r1 = setIconBlacklist(context, profile.hiddenIcons)
        if (r1 is LabOperationResult.Failure) return r1
        setClockSeconds(context, profile.showClockSeconds)
        setBatteryPercent(context, profile.showBatteryPercent)
        setImmersiveMode(context, profile.immersiveMode)
        setAnimationScales(
            context,
            profile.windowAnimationScale,
            profile.transitionAnimationScale,
            profile.animatorDurationScale
        )
        updateStore(context) { it.copy(activeProfileId = profile.id) }
        return LabOperationResult.Success(Unit, "Applied profile \"${profile.name}\".", ExecutionMode.SHIZUKU)
    }

    suspend fun resetToPreviousSnapshot(context: Context): LabOperationResult<Unit> {
        val snap = loadStore(context).originalSnapshot
            ?: return LabOperationResult.Failure(PermissionStatus.OEM_RESTRICTED, "No previous snapshot recorded.")
        writeSecureSetting(context, "icon_blacklist", snap.iconBlacklist, "Restore Icon Blacklist")
        writeSecureSetting(context, "clock_seconds", snap.clockSeconds.toString(), "Restore Clock Seconds")
        writeSecureSetting(context, "status_bar_show_battery_percent", snap.batteryPercent.toString(), "Restore Battery %")
        if (snap.policyControl.isBlank()) {
            deleteGlobalSetting(context, "policy_control", "Restore Policy Control")
        } else {
            writeGlobalSetting(context, "policy_control", snap.policyControl, "Restore Policy Control")
        }
        setAnimationScales(context, snap.windowAnimationScale, snap.transitionAnimationScale, snap.animatorDurationScale)
        return LabOperationResult.Success(Unit, "Restored previous System UI settings.", ExecutionMode.SHIZUKU)
    }

    fun exportProfileJson(profile: SystemUiProfile): String =
        json.encodeToString(SystemUiProfile.serializer(), profile)

    fun importProfileJson(rawJson: String): SystemUiProfile? =
        runCatching { json.decodeFromString(SystemUiProfile.serializer(), rawJson) }.getOrNull()

    private suspend fun writeSecureSetting(
        context: Context,
        key: String,
        value: String,
        action: String
    ): LabOperationResult<Unit> {
        if (hasWriteSecureSettings(context)) {
            val ok = runCatching { Settings.Secure.putString(context.contentResolver, key, value) }.getOrDefault(false)
            if (ok) return LabOperationResult.Success(Unit, "$action updated.", ExecutionMode.STANDARD_API)
        }
        val quoted = if (value.isEmpty()) "\"\"" else value
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.SYSTEM_UI_TUNER,
            action = action,
            target = key,
            command = "settings put secure $key $quoted"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "$action updated.", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    private suspend fun writeGlobalSetting(
        context: Context,
        key: String,
        value: String,
        action: String
    ): LabOperationResult<Unit> {
        if (hasWriteSecureSettings(context)) {
            val ok = runCatching { Settings.Global.putString(context.contentResolver, key, value) }.getOrDefault(false)
            if (ok) return LabOperationResult.Success(Unit, "$action updated.", ExecutionMode.STANDARD_API)
        }
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.SYSTEM_UI_TUNER,
            action = action,
            target = key,
            command = "settings put global $key $value"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "$action updated.", res.mode)
            is LabOperationResult.Failure -> res
        }
    }

    private suspend fun deleteGlobalSetting(
        context: Context,
        key: String,
        action: String
    ): LabOperationResult<Unit> {
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.SYSTEM_UI_TUNER,
            action = action,
            target = key,
            command = "settings delete global $key"
        )
        return when (res) {
            is LabOperationResult.Success -> LabOperationResult.Success(Unit, "$action updated.", res.mode)
            is LabOperationResult.Failure -> res
        }
    }
}
