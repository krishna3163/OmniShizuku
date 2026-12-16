package moe.shizuku.manager.install.engine

import android.content.Context
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.ShizukuSettings
import org.json.JSONArray
import org.json.JSONObject

@Serializable
enum class InstallBackendMode(
    val title: String,
    val requiresPrivilege: Boolean,
    val summary: String
) {
    STANDARD(
        title = "Standard Android Installer",
        requiresPrivilege = false,
        summary = "Uses Android PackageInstaller session (user confirmation required unless elevated)."
    ),
    SHIZUKU(
        title = "Shizuku",
        requiresPrivilege = true,
        summary = "Privileged pm/session installer over Shizuku binder."
    ),
    ROOT(
        title = "Root Shell",
        requiresPrivilege = true,
        summary = "Executes package installation via su root shell (libsu)."
    ),
    DHIZUKU(
        title = "Dhizuku Device Owner",
        requiresPrivilege = true,
        summary = "Managed Device Owner PackageInstaller session when Dhizuku authorization is active."
    ),
    LSPOSED(
        title = "LSPosed Extension",
        requiresPrivilege = true,
        summary = "Framework-assisted session when an active LSPosed hook bridge is detected."
    ),
    CUSTOM(
        title = "Custom Authorized Backend",
        requiresPrivilege = true,
        summary = "Runs your custom shell command template ({apk}, {pkg}) via an active privileged backend."
    ),
    NO_PRIVILEGE(
        title = "No Privilege",
        requiresPrivilege = false,
        summary = "Strictly unprivileged user installation flow; never escalates privileges."
    )
}

@Serializable
enum class InstallUiMode(val label: String) {
    SESSION("PackageInstaller Session"),
    DIALOG("System Confirmation Dialog")
}

@Serializable
enum class ToastPreference(val label: String) {
    NEVER("Never"),
    ALWAYS("Always"),
    IMPORTANT_ONLY("Important events only")
}

enum class InstallReasonOption(
    val code: Int,
    val label: String,
    val minApi: Int = Build.VERSION_CODES.O
) {
    UNKNOWN(PackageManager.INSTALL_REASON_UNKNOWN, "Unknown / Unspecified"),
    POLICY(PackageManager.INSTALL_REASON_POLICY, "Policy"),
    DEVICE_RESTORE(PackageManager.INSTALL_REASON_DEVICE_RESTORE, "Device Restore"),
    DEVICE_SETUP(PackageManager.INSTALL_REASON_DEVICE_SETUP, "Device Setup"),
    USER(PackageManager.INSTALL_REASON_USER, "User");

    companion object {
        fun fromCode(code: Int): InstallReasonOption =
            entries.firstOrNull { it.code == code } ?: USER
    }
}

enum class PackageSourceOption(
    val code: Int,
    val label: String,
    val minApi: Int = Build.VERSION_CODES.TIRAMISU
) {
    UNSPECIFIED(0, "Unspecified"),
    OTHER(1, "Other"),
    STORE(2, "App Store"),
    LOCAL_FILE(3, "Local File"),
    DOWNLOADED_FILE(4, "Downloaded File");

    fun isSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= minApi

    fun toPlatformCode(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        when (this) {
            UNSPECIFIED -> PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
            OTHER -> PackageInstaller.PACKAGE_SOURCE_OTHER
            STORE -> PackageInstaller.PACKAGE_SOURCE_STORE
            LOCAL_FILE -> PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE
            DOWNLOADED_FILE -> PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
        }
    } else code

    companion object {
        fun fromCode(code: Int): PackageSourceOption =
            entries.firstOrNull { it.code == code } ?: LOCAL_FILE
    }
}

enum class InstallFailureReason(val label: String) {
    SUCCESS("Success"),
    USER_CANCELLED("User cancelled"),
    PERMISSION_DENIED("Permission denied"),
    SIGNATURE_MISMATCH("Signature mismatch"),
    VERSION_DOWNGRADE_REJECTED("Version downgrade rejected"),
    INSUFFICIENT_STORAGE("Insufficient storage"),
    UNSUPPORTED_PACKAGE("Unsupported package"),
    BACKEND_UNAVAILABLE("Backend unavailable"),
    UNKNOWN_FAILURE("Unknown installation failure")
}

@Serializable
data class InstallProfile(
    val id: String = "default",
    // Main Settings
    val name: String = "Default Shizuku",
    val description: String = "Standard package inspection with Shizuku privileged install",
    val backend: InstallBackendMode = InstallBackendMode.SHIZUKU,
    val installMode: InstallUiMode = InstallUiMode.SESSION,
    val autoApproveSession: Boolean = false,
    val showToast: Boolean = true,
    val toastPreference: ToastPreference = ToastPreference.IMPORTANT_ONLY,
    // Installer Settings
    val userId: String = "current",
    val installReason: Int = PackageManager.INSTALL_REASON_USER,
    val packageSource: Int = PackageSourceOption.LOCAL_FILE.code,
    val installRequester: String = "",
    val installSource: String = "com.android.vending",
    val manualDexOpt: Boolean = false,
    val dexoptFilter: String = "speed-profile",
    val autoDeleteSource: Boolean = false,
    val displaySdkInfo: Boolean = true,
    val displayPackageSize: Boolean = true,
    // Install Options
    val installForAllUsers: Boolean = false,
    val allowTest: Boolean = false,
    val allowDowngrade: Boolean = false,
    val bypassLowTargetSdk: Boolean = false,
    val grantAllPermissions: Boolean = false,
    val requestUpdateOwnership: Boolean = false,
    // Preferences
    val selectAllSplitsDefault: Boolean = true,
    val selectAllApksBatchDefault: Boolean = true,
    val blockSignatureMismatch: Boolean = true,
    val blockUnknownSignature: Boolean = false,
    // Custom backend template
    val customCommandTemplate: String = "pm install -r {apk}"
) {
    fun effectiveToastPreference(): ToastPreference =
        if (!showToast && toastPreference == ToastPreference.IMPORTANT_ONLY) ToastPreference.NEVER else toastPreference
}

data class InstallHistoryEntry(
    val id: String,
    val packageName: String,
    val label: String,
    val version: String,
    val backend: String,
    val reason: InstallFailureReason,
    val diagnostic: String,
    val logs: String,
    val durationMs: Long,
    val timestampMs: Long
)

object InstallProfileStore {
    private const val KEY_PROFILES = "installer_profiles_v1"
    private const val KEY_ACTIVE_ID = "installer_active_profile_id_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val builtInPresets: List<InstallProfile> = listOf(
        InstallProfile(
            id = "default_shizuku",
            name = "Shizuku Balanced",
            description = "Inspect APK, block mismatched signatures, install with Shizuku.",
            backend = InstallBackendMode.SHIZUKU,
            toastPreference = ToastPreference.IMPORTANT_ONLY
        ),
        InstallProfile(
            id = "standard_safe",
            name = "Standard Session",
            description = "Android PackageInstaller session requiring user approval.",
            backend = InstallBackendMode.STANDARD,
            installMode = InstallUiMode.DIALOG,
            toastPreference = ToastPreference.IMPORTANT_ONLY
        ),
        InstallProfile(
            id = "root_power",
            name = "Root Advanced",
            description = "Root pm install with optional downgrade & all-permissions flags.",
            backend = InstallBackendMode.ROOT,
            autoApproveSession = true,
            grantAllPermissions = true,
            toastPreference = ToastPreference.ALWAYS
        ),
        InstallProfile(
            id = "no_privilege",
            name = "No Privilege (Restricted)",
            description = "Never requests or uses elevated backends.",
            backend = InstallBackendMode.NO_PRIVILEGE,
            installMode = InstallUiMode.DIALOG,
            blockUnknownSignature = true,
            toastPreference = ToastPreference.IMPORTANT_ONLY
        )
    )

    fun loadAll(context: Context? = null): List<InstallProfile> {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val raw = prefs.getString(KEY_PROFILES, null) ?: return builtInPresets
        return runCatching {
            val saved = json.decodeFromString<List<InstallProfile>>(raw)
            if (saved.isEmpty()) builtInPresets else saved
        }.getOrDefault(builtInPresets)
    }

    fun getActive(context: Context? = null): InstallProfile {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val all = loadAll(context)
        val activeId = prefs.getString(KEY_ACTIVE_ID, all.first().id)
        return all.firstOrNull { it.id == activeId } ?: all.first()
    }

    fun saveProfile(context: Context? = null, profile: InstallProfile) {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        if (idx >= 0) current[idx] = profile else current.add(profile)
        prefs.edit()
            .putString(KEY_PROFILES, json.encodeToString(current))
            .putString(KEY_ACTIVE_ID, profile.id)
            .apply()
    }

    fun duplicateProfile(context: Context? = null, profileId: String): InstallProfile? {
        val source = loadAll(context).firstOrNull { it.id == profileId } ?: return null
        val copy = source.copy(
            id = "profile_${System.currentTimeMillis()}",
            name = "${source.name} (Copy)"
        )
        saveProfile(context, copy)
        return copy
    }

    fun setActive(context: Context? = null, profileId: String) {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        prefs.edit().putString(KEY_ACTIVE_ID, profileId).apply()
    }

    fun deleteProfile(context: Context? = null, profileId: String) {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val filtered = loadAll(context).filterNot { it.id == profileId }.ifEmpty { builtInPresets }
        prefs.edit()
            .putString(KEY_PROFILES, json.encodeToString(filtered))
            .putString(KEY_ACTIVE_ID, filtered.first().id)
            .apply()
    }

    fun resetToDefaults(context: Context? = null): List<InstallProfile> {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        prefs.edit()
            .putString(KEY_PROFILES, json.encodeToString(builtInPresets))
            .putString(KEY_ACTIVE_ID, builtInPresets.first().id)
            .apply()
        return builtInPresets
    }
}

object InstallHistoryStore {
    private const val KEY_HISTORY = "installer_history_records_v1"
    private const val MAX_ITEMS = 120

    fun record(entry: InstallHistoryEntry, context: Context? = null) {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val list = load(context).toMutableList()
        list.add(0, entry)
        val trimmed = list.take(MAX_ITEMS)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("packageName", item.packageName)
                    put("label", item.label)
                    put("version", item.version)
                    put("backend", item.backend)
                    put("reason", item.reason.name)
                    put("diagnostic", item.diagnostic)
                    put("logs", item.logs.take(4000))
                    put("durationMs", item.durationMs)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun load(context: Context? = null): List<InstallHistoryEntry> {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val reason = InstallFailureReason.entries.firstOrNull { it.name == o.optString("reason") }
                        ?: InstallFailureReason.UNKNOWN_FAILURE
                    add(
                        InstallHistoryEntry(
                            id = o.optString("id"),
                            packageName = o.optString("packageName"),
                            label = o.optString("label"),
                            version = o.optString("version"),
                            backend = o.optString("backend"),
                            reason = reason,
                            diagnostic = o.optString("diagnostic"),
                            logs = o.optString("logs"),
                            durationMs = o.optLong("durationMs", 0L),
                            timestampMs = o.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context? = null) {
        val prefs = context?.getSharedPreferences("installer_lab", Context.MODE_PRIVATE)
            ?: ShizukuSettings.getPreferences()
        prefs.edit().remove(KEY_HISTORY).apply()
    }
}
