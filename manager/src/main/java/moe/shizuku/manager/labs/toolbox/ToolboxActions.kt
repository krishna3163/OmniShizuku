package moe.shizuku.manager.labs.toolbox

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaCodecList
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import moe.shizuku.manager.labs.common.LabsShellHelper
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import kotlin.system.measureTimeMillis

/**
 * Real, safe Android & Shizuku backend engine for Toolbox tools.
 * Uses Settings APIs where allowed and bounded Shizuku commands via LabsShellHelper.
 */
object ToolboxActions {
    private const val PREFS_NAME = "omnishizuku_toolbox_prefs"
    private const val KEY_FAVORITES = "favorite_tool_ids"
    private const val KEY_ACTIVE_TOOLS = "active_tool_ids"
    private const val KEY_CUSTOM_MODES = "custom_modes_json"
    private const val KEY_SNAPSHOT_GLOBAL = "settings_snapshot_global"
    private const val KEY_SNAPSHOT_SYSTEM = "settings_snapshot_system"
    private const val KEY_SNAPSHOT_SECURE = "settings_snapshot_secure"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── Favorites & Active State ─────────────────────────────────────────────

    fun loadFavorites(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(context: Context, toolId: String): Set<String> {
        val next = loadFavorites(context).toMutableSet()
        if (!next.add(toolId)) next.remove(toolId)
        prefs(context).edit().putStringSet(KEY_FAVORITES, next).apply()
        return next
    }

    fun loadActiveTools(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_ACTIVE_TOOLS, emptySet())?.toSet() ?: emptySet()

    fun setToolActive(context: Context, toolId: String, active: Boolean): Set<String> {
        val next = loadActiveTools(context).toMutableSet()
        if (active) next.add(toolId) else next.remove(toolId)
        prefs(context).edit().putStringSet(KEY_ACTIVE_TOOLS, next).apply()
        return next
    }

    // ── Custom Modes Persistence ─────────────────────────────────────────────

    fun loadModes(context: Context): List<ToolboxMode> {
        val custom = mutableListOf<ToolboxMode>()
        val raw = prefs(context).getString(KEY_CUSTOM_MODES, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.getString("name")
                    val iconName = obj.optString("iconName", "star")
                    val toolsArr = obj.getJSONArray("toolIds")
                    val toolIds = (0 until toolsArr.length()).map { toolsArr.getString(it) }
                    custom += ToolboxMode(
                        id = id,
                        name = name,
                        icon = modeIconByName(iconName),
                        iconName = iconName,
                        toolIds = toolIds,
                        isBuiltIn = false,
                    )
                }
            }
        }
        return ToolboxCatalog.defaultModes + custom
    }

    fun saveCustomMode(context: Context, name: String, iconName: String, toolIds: List<String>) {
        val existing = loadModes(context).filter { !it.isBuiltIn }
        val newMode = ToolboxMode(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim(),
            icon = modeIconByName(iconName),
            iconName = iconName,
            toolIds = toolIds,
            isBuiltIn = false,
        )
        persistCustomModes(context, existing + newMode)
    }

    fun deleteCustomMode(context: Context, modeId: String) {
        val remaining = loadModes(context).filter { !it.isBuiltIn && it.id != modeId }
        persistCustomModes(context, remaining)
    }

    private fun persistCustomModes(context: Context, modes: List<ToolboxMode>) {
        val arr = JSONArray()
        modes.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("iconName", m.iconName)
                    put("toolIds", JSONArray(m.toolIds))
                }
            )
        }
        prefs(context).edit().putString(KEY_CUSTOM_MODES, arr.toString()).apply()
    }

    // ── Backup / Export JSON ─────────────────────────────────────────────────

    fun exportSetupJson(context: Context): String {
        val root = JSONObject()
        root.put("favorites", JSONArray(loadFavorites(context).toList()))
        root.put("activeTools", JSONArray(loadActiveTools(context).toList()))
        root.put("customModes", JSONArray(prefs(context).getString(KEY_CUSTOM_MODES, "[]")))
        root.put("exportedAt", System.currentTimeMillis())
        return root.toString(2)
    }

    fun importSetupJson(context: Context, json: String): Boolean = runCatching {
        val root = JSONObject(json)
        val favs = root.optJSONArray("favorites")?.let { arr ->
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } ?: emptySet()
        val modesRaw = root.optJSONArray("customModes")?.toString() ?: "[]"
        prefs(context).edit()
            .putStringSet(KEY_FAVORITES, favs)
            .putString(KEY_CUSTOM_MODES, modesRaw)
            .apply()
        true
    }.getOrDefault(false)

    // ── Safe Shizuku Settings Helpers ────────────────────────────────────────

    private fun putSetting(namespace: String, key: String, value: String): Boolean {
        if (!Regex("^(global|system|secure)$").matches(namespace)) return false
        if (!Regex("^[a-zA-Z0-9_.-]+$").matches(key)) return false
        if (!Regex("^[a-zA-Z0-9_.:/+=-]+$").matches(value)) return false
        return LabsShellHelper.runShizukuShell("settings put $namespace $key $value")
    }

    fun setAnimationScale(scale: Float): Boolean {
        val s = String.format(java.util.Locale.US, "%.2f", scale.coerceIn(0f, 3f))
        return putSetting("global", "window_animation_scale", s) &&
            putSetting("global", "transition_animation_scale", s) &&
            putSetting("global", "animator_duration_scale", s)
    }

    fun setTextSize(scale: Float, boldWeight: Int): Boolean {
        val s = String.format(java.util.Locale.US, "%.2f", scale.coerceIn(0.75f, 2.0f))
        val w = boldWeight.coerceIn(0, 300)
        return putSetting("system", "font_scale", s) &&
            putSetting("secure", "font_weight_adjustment", w.toString())
    }

    fun setNoBlur(enabled: Boolean): Boolean =
        putSetting("global", "disable_window_blurs", if (enabled) "1" else "0")

    fun setDarkTheme(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("cmd uimode night ${if (enabled) "yes" else "no"}")

    fun setNoPopups(enabled: Boolean): Boolean =
        putSetting("global", "heads_up_notifications_enabled", if (enabled) "0" else "1")

    fun setDisplayResolution(width: Int, height: Int): Boolean =
        LabsShellHelper.runShizukuShell("wm size ${width}x${height}")

    fun resetDisplaySize(): Boolean =
        LabsShellHelper.runShizukuShell("wm size reset")

    fun setDisplayDensity(dpi: Int): Boolean =
        LabsShellHelper.runShizukuShell("wm density ${dpi.coerceIn(120, 640)}")

    fun resetDisplayDensity(): Boolean =
        LabsShellHelper.runShizukuShell("wm density reset")

    fun setForceDark(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("setprop debug.hwui.force_dark ${if (enabled) "true" else "false"}")

    fun setForceRotation(enabled: Boolean): Boolean =
        putSetting("system", "accelerometer_rotation", if (enabled) "1" else "0") &&
            putSetting("system", "user_rotation", "0")

    fun setRefreshRate(hz: Int, strict: Boolean): Boolean {
        val rate = hz.coerceIn(30, 144).toFloat()
        val okPeak = putSetting("system", "peak_refresh_rate", rate.toString())
        val okMin = putSetting("system", "min_refresh_rate", if (strict) rate.toString() else "0.0")
        return okPeak && okMin
    }

    fun setScreenTimeoutMs(context: Context, ms: Int): Boolean {
        return try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, ms)
                true
            } else {
                putSetting("system", "screen_off_timeout", ms.toString())
            }
        } catch (_: Exception) {
            putSetting("system", "screen_off_timeout", ms.toString())
        }
    }

    fun setManualBrightness(context: Context, percent: Int): Boolean {
        val level = (percent.coerceIn(1, 100) * 255) / 100
        return try {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, level)
                true
            } else {
                putSetting("system", "screen_brightness_mode", "0") &&
                    putSetting("system", "screen_brightness", level.toString())
            }
        } catch (_: Exception) {
            false
        }
    }

    fun setDaltonizer(mode: Int?): Boolean {
        return if (mode == null) {
            putSetting("secure", "accessibility_display_daltonizer_enabled", "0")
        } else {
            putSetting("secure", "accessibility_display_daltonizer_enabled", "1") &&
                putSetting("secure", "accessibility_display_daltonizer", mode.toString())
        }
    }

    fun setCleanStatusBarDemo(enabled: Boolean): Boolean {
        return if (enabled) {
            LabsShellHelper.runShizukuShell(
                "settings put global sysui_demo_allowed 1 && " +
                    "am broadcast -a com.android.systemui.demo -e command enter && " +
                    "am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1200 && " +
                    "am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false && " +
                    "am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 && " +
                    "am broadcast -a com.android.systemui.demo -e command notifications -e visible false"
            )
        } else {
            LabsShellHelper.runShizukuShell("am broadcast -a com.android.systemui.demo -e command exit")
        }
    }

    fun setDeveloperSwitch(key: String, enabled: Boolean): Boolean = when (key) {
        "show_touches" -> putSetting("system", "show_touches", if (enabled) "1" else "0")
        "pointer_location" -> putSetting("system", "pointer_location", if (enabled) "1" else "0")
        "stay_on_while_plugged_in" -> putSetting("global", "stay_on_while_plugged_in", if (enabled) "7" else "0")
        "debug_layout" -> LabsShellHelper.runShizukuShell("setprop debug.layout ${if (enabled) "true" else "false"}")
        "always_finish_activities" -> putSetting("global", "always_finish_activities", if (enabled) "1" else "0")
        "mobile_data_always_on" -> putSetting("global", "mobile_data_always_on", if (enabled) "1" else "0")
        "app_standby_enabled" -> putSetting("global", "app_standby_enabled", if (enabled) "1" else "0")
        "lock_screen_show_notifications" -> putSetting("secure", "lock_screen_show_notifications", if (enabled) "1" else "0")
        "wifi_scan_always_enabled" -> putSetting("global", "wifi_scan_always_enabled", if (enabled) "1" else "0")
        "ble_scan_always_enabled" -> putSetting("global", "ble_scan_always_enabled", if (enabled) "1" else "0")
        "wifi_wakeup_enabled" -> putSetting("global", "wifi_wakeup_enabled", if (enabled) "1" else "0")
        "sound_effects_enabled" -> putSetting("system", "sound_effects_enabled", if (enabled) "1" else "0")
        "dtmf_tone" -> putSetting("system", "dtmf_tone", if (enabled) "1" else "0")
        "lockscreen_sounds_enabled" -> putSetting("system", "lockscreen_sounds_enabled", if (enabled) "1" else "0")
        "charging_sounds_enabled" -> putSetting("global", "charging_sounds_enabled", if (enabled) "1" else "0")
        "haptic_feedback_enabled" -> putSetting("system", "haptic_feedback_enabled", if (enabled) "1" else "0")
        "adb_wifi_enabled" -> putSetting("global", "adb_wifi_enabled", if (enabled) "1" else "0")
        else -> false
    }

    fun setBatterySaver(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("cmd power set-mode ${if (enabled) "1" else "0"}")

    fun setDataSaver(enabled: Boolean): Boolean =
        LabsShellHelper.runShizukuShell("cmd netpolicy set restrict-background ${if (enabled) "true" else "false"}")

    fun sweepBackground(): Boolean =
        LabsShellHelper.runShizukuShell("am kill-all")

    fun setCaptivePortalMode(mode: String): Boolean = when (mode) {
        "graphene" -> putSetting("global", "captive_portal_http_url", "http://connectivitycheck.grapheneos.network/generate_204")
        "google" -> putSetting("global", "captive_portal_http_url", "http://connectivitycheck.gstatic.com/generate_204")
        "off" -> putSetting("global", "captive_portal_detection_enabled", "0")
        else -> false
    }

    fun setTimezone(zoneId: String): Boolean {
        if (!Regex("^[A-Za-z0-9_/+\\-]+$").matches(zoneId)) return false
        return LabsShellHelper.runShizukuShell("cmd alarm set-timezone $zoneId")
    }

    fun setFakeBattery(level: Int?, unplugged: Boolean = false): Boolean {
        return if (level == null) {
            LabsShellHelper.runShizukuShell("dumpsys battery reset")
        } else {
            val l = level.coerceIn(0, 100)
            LabsShellHelper.runShizukuShell("dumpsys battery set level $l" + if (unplugged) " && dumpsys battery set ac 0 && dumpsys battery set usb 0" else "")
        }
    }

    fun compileAllAppsSpeedProfile(): Boolean =
        LabsShellHelper.runShizukuShell("cmd package bg-dexopt-job", timeoutSeconds = 60L)

    fun setFlashlight(context: Context, enabled: Boolean): Boolean = runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = cm.cameraIdList.firstOrNull() ?: return false
        cm.setTorchMode(camId, enabled)
        true
    }.getOrDefault(false)

    // ── Volume Desk ──────────────────────────────────────────────────────────

    data class StreamVolume(val label: String, val stream: Int, val current: Int, val max: Int)

    fun getVolumeStreams(context: Context): List<StreamVolume> {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return listOf(
            StreamVolume("Media", AudioManager.STREAM_MUSIC, am.getStreamVolume(AudioManager.STREAM_MUSIC), am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),
            StreamVolume("Ringtone", AudioManager.STREAM_RING, am.getStreamVolume(AudioManager.STREAM_RING), am.getStreamMaxVolume(AudioManager.STREAM_RING)),
            StreamVolume("Notifications", AudioManager.STREAM_NOTIFICATION, am.getStreamVolume(AudioManager.STREAM_NOTIFICATION), am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)),
            StreamVolume("Alarms", AudioManager.STREAM_ALARM, am.getStreamVolume(AudioManager.STREAM_ALARM), am.getStreamMaxVolume(AudioManager.STREAM_ALARM)),
            StreamVolume("Calls", AudioManager.STREAM_VOICE_CALL, am.getStreamVolume(AudioManager.STREAM_VOICE_CALL), am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)),
            StreamVolume("Touch and system", AudioManager.STREAM_SYSTEM, am.getStreamVolume(AudioManager.STREAM_SYSTEM), am.getStreamMaxVolume(AudioManager.STREAM_SYSTEM)),
        )
    }

    fun setStreamVolume(context: Context, stream: Int, value: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { am.setStreamVolume(stream, value, 0) }
    }

    // ── Settings Diff ("What changed?") ──────────────────────────────────────

    fun takeSettingsSnapshot(context: Context): Boolean {
        val g = LabsShellHelper.execShell("settings list global").stdout
        val s = LabsShellHelper.execShell("settings list system").stdout
        val sec = LabsShellHelper.execShell("settings list secure").stdout
        if (g.isBlank() && s.isBlank() && sec.isBlank()) return false
        prefs(context).edit()
            .putString(KEY_SNAPSHOT_GLOBAL, g)
            .putString(KEY_SNAPSHOT_SYSTEM, s)
            .putString(KEY_SNAPSHOT_SECURE, sec)
            .apply()
        return true
    }

    fun diffSettingsSnapshot(context: Context): List<String> {
        val out = mutableListOf<String>()
        listOf(
            "global" to (prefs(context).getString(KEY_SNAPSHOT_GLOBAL, "") ?: ""),
            "system" to (prefs(context).getString(KEY_SNAPSHOT_SYSTEM, "") ?: ""),
            "secure" to (prefs(context).getString(KEY_SNAPSHOT_SECURE, "") ?: ""),
        ).forEach { (ns, oldRaw) ->
            val newRaw = LabsShellHelper.execShell("settings list $ns").stdout
            val oldMap = oldRaw.lines().mapNotNull { l ->
                val i = l.indexOf('=')
                if (i > 0) l.substring(0, i) to l.substring(i + 1) else null
            }.toMap()
            val newMap = newRaw.lines().mapNotNull { l ->
                val i = l.indexOf('=')
                if (i > 0) l.substring(0, i) to l.substring(i + 1) else null
            }.toMap()
            (oldMap.keys + newMap.keys).sorted().forEach { k ->
                val ov = oldMap[k]
                val nv = newMap[k]
                if (ov != nv) out += "[$ns] $k: ${ov ?: "<unset>"} → ${nv ?: "<unset>"}"
            }
        }
        return out
    }

    // ── Diagnostics: Connection, Codecs, Sensors, DNS Race ───────────────────

    fun getConnectionInfo(context: Context): List<Pair<String, String>> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(net)
        val lp: LinkProperties? = cm.getLinkProperties(net)
        val type = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val addrs = lp?.linkAddresses?.map { it.address.hostAddress ?: "" } ?: emptyList()
        val dns = lp?.dnsServers?.joinToString(", ") { it.hostAddress ?: "" }.orEmpty()
        val privateDns = if (Build.VERSION.SDK_INT >= 28) lp?.privateDnsServerName ?: "Off" else "N/A"
        val metered = cm.isActiveNetworkMetered
        return listOf(
            "Connected by" to type,
            "Internet works" to if (validated) "Yes" else "No",
            "IPv4 address" to (addrs.firstOrNull { !it.contains(":") } ?: "—"),
            "IPv6 address" to (addrs.firstOrNull { it.contains(":") } ?: "—"),
            "DNS" to dns.ifBlank { "—" },
            "Private DNS" to privateDns,
            "Metered data" to if (metered) "Yes" else "No",
        )
    }

    fun getVideoCodecs(): List<Triple<String, Boolean, String>> {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        val seen = mutableSetOf<String>()
        val result = mutableListOf<Triple<String, Boolean, String>>()
        list.filter { !it.isEncoder }.forEach { info ->
            val hw = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated else !info.name.startsWith("OMX.google.")
            info.supportedTypes.forEach { mime ->
                val shortName = mime.substringAfter("/").uppercase()
                val key = "$shortName:$hw"
                if (seen.add(key)) {
                    result += Triple(shortName, hw, if (hw) "Hardware chip" else "Software CPU")
                }
            }
        }
        return result.sortedWith(compareByDescending<Triple<String, Boolean, String>> { it.second }.thenBy { it.first }).take(24)
    }

    fun getSensorsList(context: Context): List<Pair<String, String>> {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        return sm.getSensorList(Sensor.TYPE_ALL).map { s ->
            s.name to "${s.vendor} · ${s.maximumRange} max"
        }
    }

    fun raceDnsServers(): List<Pair<String, Long>> {
        val hosts = listOf(
            "AdGuard" to "dns.adguard-dns.com",
            "Cloudflare" to "one.one.one.one",
            "Quad9" to "dns.quad9.net",
            "Google" to "dns.google",
            "Mullvad" to "dns.mullvad.net",
        )
        return hosts.map { (name, host) ->
            val ms = runCatching {
                measureTimeMillis { InetAddress.getByName(host) }
            }.getOrDefault(-1L)
            name to ms
        }.sortedBy { if (it.second < 0) Long.MAX_VALUE else it.second }
    }
}
