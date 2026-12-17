package moe.shizuku.manager.optimizer

import android.content.Context
import android.os.Build
import android.provider.Settings
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.utils.runShellResult
import org.json.JSONObject
import kotlin.math.abs

/**
 * Additional System & Power optimization specs, live Android state parsers,
 * and shared backup/rollback integration for the OmniShizuku Labs Tuning Hub.
 *
 * Uses the exact same SharedPreferences store (`omnishizuku_feature_opt_v1` /
 * `profile_backup_json`) as [DeviceOptimizations] while preserving existing
 * DeviceOptimizations invariants cleanly.
 */
internal object ExtraPowerOptimizationSpecs {

    const val PREFS_OPT = "omnishizuku_feature_opt_v1"
    const val KEY_BACKUP_VALUES = "profile_backup_json"
    const val SENTINEL_ABSENT = "__OMNISHIZUKU_ABSENT__"

    private val SPEC_SETTING_KEYS: Map<String, Pair<String, String>> = mapOf(
        "sys_app_standby" to ("global" to "app_standby_enabled"),
        "sys_disable_netstats" to ("global" to "netstats_enabled"),
        "sys_smart_idle_maint" to ("global" to "smart_idle_maint_enabled")
    )

    fun specs(): List<OptimizationFeatureSpec> = listOf(
        OptimizationFeatureSpec(
            id = "sys_app_standby",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "App Standby & Doze Buckets",
            description = "Restricts idle apps based on usage buckets, covering CPU, network and job scheduling.",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.M,
            readCommand = "settings get global app_standby_enabled",
            applyCommand = "settings put global app_standby_enabled 1",
            resetCommand = "settings put global app_standby_enabled 0",
            expectedAppliedValue = "1",
            expectedImpact = "Improves standby battery life by placing unused apps into restricted Doze buckets.",
            potentialDrawbacks = "Delayed background sync or notifications for rarely used apps."
        ),
        OptimizationFeatureSpec(
            id = "sys_disable_netstats",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Disable Network Stats Collection",
            description = "Stops periodic netstats accounting and its flash writes, lowering background disk I/O.",
            safety = SafetyLevel.MODERATE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            readCommand = "settings get global netstats_enabled",
            applyCommand = "settings put global netstats_enabled 0",
            resetCommand = "settings put global netstats_enabled 1",
            expectedAppliedValue = "0",
            expectedImpact = "Reduces background disk I/O and minor CPU wakeups from periodic traffic accounting.",
            potentialDrawbacks = "Per-app data usage history in System Settings stops updating while disabled."
        ),
        OptimizationFeatureSpec(
            id = "sys_smart_idle_maint",
            category = OptimizationCategory.SYSTEM_POWER,
            title = "Smart Idle Maintenance",
            description = "Schedules system TRIM, DEX maintenance, and cache flushes during natural idle windows (Android 12+).",
            safety = SafetyLevel.SAFE,
            privilege = OptimizationPrivilege.WRITE_SECURE,
            minApi = Build.VERSION_CODES.S,
            readCommand = "settings get global smart_idle_maint_enabled",
            applyCommand = "settings put global smart_idle_maint_enabled 1",
            resetCommand = "settings put global smart_idle_maint_enabled 0",
            expectedAppliedValue = "1",
            expectedImpact = "Keeps storage and ART caches healthy automatically during idle overnight periods.",
            potentialDrawbacks = "Minimal; may briefly run maintenance while charging and idle."
        )
    )

    fun settingScopeAndKey(specId: String): Pair<String, String>? = SPEC_SETTING_KEYS[specId]

    fun backupKeyFor(specId: String): String? =
        SPEC_SETTING_KEYS[specId]?.let { (scope, key) -> "$scope:$key" }

    fun resolveDefaultDebloatAction(defaultDebloatFreeze: Boolean): String =
        if (defaultDebloatFreeze) "Disable" else "Uninstall"

    fun parseActiveRefreshRateHz(rawPeak: String?, supportedRates: List<Int>): Int? {
        val cleaned = rawPeak?.trim()
        if (cleaned.isNullOrEmpty() || cleaned.equals("null", ignoreCase = true)) return null
        val parsed = cleaned.toFloatOrNull() ?: return null
        if (parsed <= 0f || parsed.isNaN() || parsed.isInfinite()) return null
        if (supportedRates.isEmpty()) return parsed.toInt()
        return supportedRates.minByOrNull { abs(it - parsed) }
            ?.takeIf { abs(it - parsed) <= 1.5f }
    }

    fun parseActiveDnsPreset(mode: String?, specifier: String?): DnsPresetOption {
        val normalizedMode = mode?.trim()?.lowercase()
        val normalizedHost = specifier?.trim()?.lowercase()
        if (normalizedMode.isNullOrEmpty() || normalizedMode == "off" || normalizedMode == "opportunistic") {
            return DnsPresetOption.STOCK
        }
        if (normalizedMode == "hostname" && !normalizedHost.isNullOrEmpty()) {
            return DnsPresetOption.entries.firstOrNull {
                it.hostname != null && it.hostname.equals(normalizedHost, ignoreCase = true)
            } ?: DnsPresetOption.STOCK
        }
        return DnsPresetOption.STOCK
    }

    fun formatDnsStatus(mode: String?, specifier: String?): String {
        val preset = parseActiveDnsPreset(mode, specifier)
        val normalizedMode = mode?.trim()?.lowercase()
        val normalizedHost = specifier?.trim()
        return when {
            preset != DnsPresetOption.STOCK -> "${preset.label} (${preset.hostname})"
            normalizedMode == "hostname" && !normalizedHost.isNullOrEmpty() && !normalizedHost.equals("null", ignoreCase = true) ->
                "Custom ($normalizedHost)"
            normalizedMode == "off" -> "Off"
            else -> "Stock / Automatic"
        }
    }

    fun parseActiveBatteryTriggerPercent(raw: String?): Int? {
        val cleaned = raw?.trim()
        if (cleaned.isNullOrEmpty() || cleaned.equals("null", ignoreCase = true)) return null
        return cleaned.toIntOrNull()?.takeIf { it in 0..100 }
    }

    fun isExtraPowerSpecActive(spec: OptimizationFeatureSpec, rawValue: String?): Boolean {
        val expected = spec.expectedAppliedValue ?: return false
        val cleaned = rawValue?.trim()
        if (cleaned.isNullOrEmpty() || cleaned.equals("null", ignoreCase = true)) return false
        return cleaned == expected
    }

    fun buildRestoreCommand(scope: String, key: String, originalRaw: String?): String {
        val cleaned = originalRaw?.trim()
        return if (cleaned.isNullOrEmpty() || cleaned == SENTINEL_ABSENT || cleaned.equals("null", ignoreCase = true)) {
            "settings delete $scope $key"
        } else {
            "settings put $scope $key $cleaned"
        }
    }

    fun readGlobalSetting(context: Context, key: String): String? =
        runCatching { Settings.Global.getString(context.contentResolver, key) }.getOrNull()

    fun readSystemSetting(context: Context, key: String): String? =
        runCatching { Settings.System.getString(context.contentResolver, key) }.getOrNull()

    fun preloadStates(context: Context): Map<String, String?> = buildMap {
        specs().forEach { spec ->
            val scopeKey = SPEC_SETTING_KEYS[spec.id]
            if (scopeKey != null && Build.VERSION.SDK_INT >= spec.minApi) {
                put(spec.id, readGlobalSetting(context, scopeKey.second))
            } else {
                put(spec.id, null)
            }
        }
    }

    fun readRefreshRateOverrideHz(context: Context, supportedRates: List<Int>): Int? {
        val peak = readSystemSetting(context, "peak_refresh_rate")
        return parseActiveRefreshRateHz(peak, supportedRates)
    }

    fun readPrivateDnsState(context: Context): Pair<DnsPresetOption, String> {
        val mode = readGlobalSetting(context, "private_dns_mode")
        val specifier = readGlobalSetting(context, "private_dns_specifier")
        return parseActiveDnsPreset(mode, specifier) to formatDnsStatus(mode, specifier)
    }

    fun readBatterySaverTriggerPercent(context: Context): Int? =
        parseActiveBatteryTriggerPercent(readGlobalSetting(context, "low_power_trigger_level"))

    /**
     * Captures the exact pre-modification value into the shared `profile_backup_json`
     * store before an extra power optimization spec is modified. Does not overwrite
     * an already recorded original value.
     */
    fun backupOriginalIfNeeded(context: Context, specId: String, currentRaw: String?) {
        val backupKey = backupKeyFor(specId) ?: return
        val prefs = context.getSharedPreferences(PREFS_OPT, Context.MODE_PRIVATE)
        val backup = runCatching {
            JSONObject(prefs.getString(KEY_BACKUP_VALUES, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        if (!backup.has(backupKey)) {
            val valueToStore = currentRaw?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                ?: SENTINEL_ABSENT
            backup.put(backupKey, valueToStore)
            prefs.edit().putString(KEY_BACKUP_VALUES, backup.toString()).apply()
        }
    }

    /**
     * Restores exact pre-modification values for all backed-up extra power specs
     * using the existing Shizuku shell execution helper. Skips specs unsupported on
     * the running Android API level and leaves failed keys intact for retry.
     */
    fun restoreAllBackedUp(context: Context): Pair<Int, Int> {
        if (!ShizukuStateMachine.isRunning()) return 0 to 0
        val prefs = context.getSharedPreferences(PREFS_OPT, Context.MODE_PRIVATE)
        val backup = runCatching {
            JSONObject(prefs.getString(KEY_BACKUP_VALUES, "{}") ?: "{}")
        }.getOrDefault(JSONObject())

        var restored = 0
        var attempted = 0
        specs().forEach { spec ->
            if (Build.VERSION.SDK_INT < spec.minApi) return@forEach
            val scopeKey = SPEC_SETTING_KEYS[spec.id] ?: return@forEach
            val backupKey = "${scopeKey.first}:${scopeKey.second}"
            if (!backup.has(backupKey)) return@forEach
            attempted++
            val original = backup.optString(backupKey, SENTINEL_ABSENT)
            val cmd = buildRestoreCommand(scopeKey.first, scopeKey.second, original)
            val ok = runCatching { runShellResult(cmd)?.isSuccess == true }.getOrDefault(false)
            if (ok) {
                restored++
                backup.remove(backupKey)
            }
        }
        if (attempted > 0) {
            prefs.edit().putString(KEY_BACKUP_VALUES, backup.toString()).apply()
        }
        return restored to attempted
    }
}
