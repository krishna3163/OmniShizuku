package moe.shizuku.manager.labs.freezer

import kotlinx.serialization.Serializable
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.PermissionStatus

@Serializable
enum class FreezeMethod(val label: String, val description: String) {
    DISABLE_USER("Disable (pm disable-user)", "Disables the app for user 0 without removing app data."),
    SUSPEND("Suspend (pm suspend)", "Suspends app execution and notifications while keeping its icon dimmed."),
    DEVICE_OWNER_HIDE("Device Owner Hide", "Hides the app via DevicePolicyManager when OmniShizuku is Device Owner.")
}

@Serializable
enum class AppCategory(val label: String) {
    ALL("All"),
    DAILY("Daily"),
    SOCIAL("Social"),
    GAMES("Games"),
    WORK("Work"),
    SYSTEM("System"),
    CUSTOM("Custom")
}

enum class FreezerSortOrder(val label: String) {
    NAME_ASC("Name (A–Z)"),
    INSTALL_DATE_DESC("Newest Installed"),
    LAST_USED_DESC("Recently Used"),
    SIZE_DESC("Largest Size")
}

enum class FreezerFilter(val label: String) {
    ALL("All"),
    USER("User Apps"),
    SYSTEM("System Apps"),
    FROZEN("Frozen"),
    UNFROZEN("Active")
}

@Serializable
data class FreezerAutoConfig(
    val enabled: Boolean = false,
    val freezeOnScreenOff: Boolean = true,
    val screenOffDelaySeconds: Int = 30,
    val freezeOnLeaveApp: Boolean = false,
    val inactivityMinutes: Int = 15,
    val skipWhileCharging: Boolean = true,
    val excludeSystemApps: Boolean = true,
    val excludeAlarmApps: Boolean = true,
    val excludeMessagingApps: Boolean = true,
    val excludeNavigationApps: Boolean = true,
    val excludedPackages: Set<String> = emptySet(),
    val targetPackages: Set<String> = emptySet()
)

@Serializable
data class FreezerCustomGroup(
    val id: String,
    val name: String,
    val packages: Set<String> = emptySet()
)

@Serializable
data class FreezerSecurityConfig(
    val pinEnabled: Boolean = false,
    val pinSaltHex: String = "",
    val pinHashHex: String = "",
    val biometricEnabled: Boolean = false,
    val confirmSystemApps: Boolean = true
)

@Serializable
data class FreezerStateStore(
    val freezeMethod: FreezeMethod = FreezeMethod.DISABLE_USER,
    val managedFrozenPackages: Set<String> = emptySet(),
    val managedFreezeMethods: Map<String, FreezeMethod> = emptyMap(),
    val previousEnabledStates: Map<String, Boolean> = emptyMap(),
    val favorites: Set<String> = emptySet(),
    val appCategories: Map<String, AppCategory> = emptyMap(),
    val customGroups: List<FreezerCustomGroup> = emptyList(),
    val customOrder: List<String> = emptyList(),
    val autoConfig: FreezerAutoConfig = FreezerAutoConfig(),
    val securityConfig: FreezerSecurityConfig = FreezerSecurityConfig(),
    val recentFrozenTimestamps: Map<String, Long> = emptyMap()
)

data class FreezableApp(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val installedSizeBytes: Long?,
    val firstInstallTimeMs: Long,
    val lastLaunchTimeMs: Long?,
    val isSystemApp: Boolean,
    val isEnabled: Boolean,
    val isSuspended: Boolean,
    val isFrozen: Boolean,
    val isProtectedCritical: Boolean,
    val protectionReason: String?,
    val installerPackage: String?,
    val category: AppCategory,
    val isFavorite: Boolean
)

data class FreezerDashboardStats(
    val totalInstalled: Int,
    val frozenCount: Int,
    val activeCount: Int,
    val systemCount: Int,
    val userCount: Int,
    val freezeMethod: FreezeMethod,
    val permissionStatus: PermissionStatus,
    val activeMode: ExecutionMode?
)

/**
 * Safeguards critical Android system components from accidental freezing.
 */
object ProtectedSystemPackages {

    private val CRITICAL_EXACT = mapOf(
        "android" to "Android OS Framework",
        "com.android.systemui" to "System UI (status bar, lock screen, navigation)",
        "com.android.settings" to "Android System Settings",
        "com.android.packageinstaller" to "Package Installer",
        "com.google.android.packageinstaller" to "Google Package Installer",
        "com.android.phone" to "Telephony / Mobile Network Service",
        "com.android.providers.telephony" to "Telephony Storage",
        "com.android.server.telecom" to "Telecom Call Management",
        "com.google.android.gms" to "Google Play Services",
        "com.google.android.gsf" to "Google Services Framework",
        "com.android.vending" to "Google Play Store",
        "com.android.launcher" to "System Launcher",
        "com.android.launcher3" to "System Launcher",
        "com.google.android.apps.nexuslauncher" to "Pixel Launcher",
        "com.sec.android.app.launcher" to "One UI Home Launcher",
        "com.miui.home" to "MIUI / HyperOS Launcher",
        "com.oppo.launcher" to "ColorOS / OxygenOS Launcher",
        "com.android.dynsystem" to "Dynamic System Updates",
        "com.google.android.as" to "Android System Intelligence",
        "com.android.managedprovisioning" to "Device Provisioning / Management",
        "com.android.keychain" to "System KeyChain",
        "com.android.inputmethod.latin" to "Default System Keyboard"
    )

    private val CRITICAL_SUBSTRINGS = listOf(
        "systemui",
        "packageinstaller",
        "telephony",
        "accessibility",
        "devicepolicy",
        "managedprovisioning",
        "updater",
        "ota",
        "inputmethod",
        "keyguard"
    )

    fun getProtectionReason(packageName: String, ownPackageName: String? = null): String? {
        if (packageName == ownPackageName) return "OmniShizuku itself cannot be frozen."
        CRITICAL_EXACT[packageName]?.let { return it }
        val lower = packageName.lowercase()
        val matched = CRITICAL_SUBSTRINGS.firstOrNull { it in lower }
        return if (matched != null) {
            "Critical system component ($matched). Freezing may cause bootloops or loss of device control."
        } else {
            null
        }
    }

    fun isCritical(packageName: String, ownPackageName: String? = null): Boolean =
        getProtectionReason(packageName, ownPackageName) != null

    val ALARM_PACKAGES = setOf(
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock",
        "com.miui.clock"
    )

    val MESSAGING_PACKAGES = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.whatsapp",
        "org.telegram.messenger",
        "org.thoughtcrime.securesms",
        "com.facebook.orca"
    )

    val NAVIGATION_PACKAGES = setOf(
        "com.google.android.apps.maps",
        "com.waze",
        "net.osmand",
        "com.here.app.maps"
    )
}
