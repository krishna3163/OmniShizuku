package moe.shizuku.manager.debloater

import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color

enum class UadRemoval(
    val displayName: String,
    val color: Color,
    val description: String
) {
    RECOMMENDED(
        "Recommended",
        Color(0xFF2E7D32),
        "Safe to remove. No system side-effects or easily replaced by better alternatives."
    ),
    ADVANCED(
        "Advanced",
        Color(0xFFF57F17),
        "Safe if you do not use the feature or have an alternative app installed."
    ),
    EXPERT(
        "Expert",
        Color(0xFFD84315),
        "Disables OEM/carrier specific features. May break dependent functions."
    ),
    UNSAFE(
        "Unsafe",
        Color(0xFFC62828),
        "Critical framework or system component. High risk of bootloop or crash!"
    ),
    SYSTEM(
        "System",
        Color(0xFF546E7A),
        "Pre-installed system application not specifically profiled in UAD database."
    ),
    UNKNOWN(
        "User App",
        Color(0xFF78909C),
        "User-installed application."
    );

    companion object {
        fun fromString(value: String?): UadRemoval = when (value?.trim()?.lowercase()) {
            "recommended" -> RECOMMENDED
            "advanced" -> ADVANCED
            "expert" -> EXPERT
            "unsafe" -> UNSAFE
            "system" -> SYSTEM
            else -> UNKNOWN
        }
    }
}

data class UadEntry(
    val packageName: String,
    val list: String = "General",
    val description: String = "",
    val removal: UadRemoval = UadRemoval.SYSTEM,
    val dependencies: List<String> = emptyList(),
    val neededBy: List<String> = emptyList()
)

enum class AppState(val label: String, val color: Color) {
    ACTIVE("Active", Color(0xFF1E88E5)),
    DISABLED("Disabled", Color(0xFFE53935)),
    UNINSTALLED("Uninstalled for user", Color(0xFF8E24AA))
}

enum class RemovalRisk(val displayName: String, val color: Color) {
    LOW("Low risk", Color(0xFF2E7D32)),
    MEDIUM("Medium risk", Color(0xFFF9A825)),
    HIGH("High risk", Color(0xFFEF6C00)),
    CRITICAL("Critical", Color(0xFFC62828)),
    UNKNOWN("Unrated", Color(0xFF78909C))
}

data class DebloatApp(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val state: AppState,
    val uadEntry: UadEntry?,
    val icon: Drawable? = null,
    val versionName: String? = null,
    val installerPackage: String? = null,
    val apkSizeBytes: Long = 0,
    val firstInstallTime: Long = 0
) {
    val removalRisk: RemovalRisk
        get() = when (uadEntry?.removal) {
            UadRemoval.RECOMMENDED -> RemovalRisk.LOW
            UadRemoval.ADVANCED -> RemovalRisk.MEDIUM
            UadRemoval.EXPERT -> RemovalRisk.HIGH
            UadRemoval.UNSAFE -> RemovalRisk.CRITICAL
            UadRemoval.SYSTEM -> if (isSystem) RemovalRisk.HIGH else RemovalRisk.UNKNOWN
            UadRemoval.UNKNOWN, null -> RemovalRisk.UNKNOWN
        }
}
