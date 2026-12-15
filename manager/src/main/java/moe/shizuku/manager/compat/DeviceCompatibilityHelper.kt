package moe.shizuku.manager.compat

import android.os.Build

enum class OemFamily(val displayName: String) {
    GOOGLE_PIXEL("Google Pixel"),
    SAMSUNG("Samsung"),
    XIAOMI("Xiaomi / Redmi / POCO"),
    BBK("OnePlus / OPPO / Realme"),
    MOTOROLA("Motorola"),
    OTHER("Other / AOSP")
}

data class OemCompatibilityGuidance(
    val oemFamily: OemFamily,
    val manufacturer: String,
    val model: String,
    val sdkInt: Int,
    val wirelessAdbSupported: Boolean,
    val backgroundRestrictionRisk: String,
    val recommendations: List<String>
)

object DeviceCompatibilityHelper {

    const val MIN_SUPPORTED_SDK = 26
    const val TARGET_SDK = 37

    fun classifyOem(manufacturer: String?, brand: String? = null): OemFamily {
        val norm = listOfNotNull(manufacturer, brand)
            .joinToString(" ")
            .trim()
            .lowercase()
        return when {
            "google" in norm -> OemFamily.GOOGLE_PIXEL
            "samsung" in norm -> OemFamily.SAMSUNG
            "xiaomi" in norm || "redmi" in norm || "poco" in norm -> OemFamily.XIAOMI
            "oneplus" in norm || "oppo" in norm || "realme" in norm -> OemFamily.BBK
            "motorola" in norm || "moto" in norm -> OemFamily.MOTOROLA
            else -> OemFamily.OTHER
        }
    }

    fun inspectCurrentDevice(): OemCompatibilityGuidance = inspectDevice(
        manufacturer = Build.MANUFACTURER,
        brand = Build.BRAND,
        model = Build.MODEL,
        sdkInt = Build.VERSION.SDK_INT
    )

    fun inspectDevice(
        manufacturer: String?,
        brand: String?,
        model: String?,
        sdkInt: Int
    ): OemCompatibilityGuidance {
        val family = classifyOem(manufacturer, brand)
        val wirelessAdbSupported = sdkInt >= Build.VERSION_CODES.R // Android 11+ (API 30)
        val (risk, tips) = when (family) {
            OemFamily.XIAOMI -> "High" to listOf(
                "Enable 'USB debugging (Security settings)' in Developer Options for Shizuku shell grants.",
                "Set OmniShizuku battery saver to 'No restrictions' and enable Autostart in MIUI/HyperOS Security.",
                "Disable MIUI Optimization only if package installer sessions fail."
            )
            OemFamily.SAMSUNG -> "Medium" to listOf(
                "Exclude OmniShizuku from One UI 'Sleeping apps' and 'Deep sleeping apps'.",
                "Set battery usage to 'Unrestricted' in App Info -> Battery.",
                "On Android 14+, re-verify Wireless Debugging after Wi-Fi network changes."
            )
            OemFamily.BBK -> "High" to listOf(
                "Enable 'Disable permission monitoring' in Developer Options if ADB permission/input injection fails.",
                "Allow 'Auto-launch' and 'Allow background activity' in Battery settings.",
                "Lock OmniShizuku in recent tasks on ColorOS/OxygenOS/Realme UI if watchdog is active."
            )
            OemFamily.MOTOROLA -> "Low-Medium" to listOf(
                "Set Battery usage to 'Unrestricted' to prevent Adaptive Battery from killing Wireless ADB watchdog.",
                "Keep Wireless Debugging paired on trusted home Wi-Fi networks."
            )
            OemFamily.GOOGLE_PIXEL -> "Low" to listOf(
                "Standard AOSP Wireless Debugging (API 30+) and Battery Unrestricted mode are supported.",
                "If Shizuku disconnects after reboot, re-enable Wireless Debugging or use Boot Autostart."
            )
            OemFamily.OTHER -> "Medium" to listOf(
                "Set Battery optimization to 'Unrestricted' for reliable background service and watchdog recovery.",
                if (wirelessAdbSupported) "Wireless Debugging (API 30+) is supported." else "Android < 11 requires USB ADB (`adb tcpip 5555`) or Root."
            )
        }

        return OemCompatibilityGuidance(
            oemFamily = family,
            manufacturer = manufacturer?.takeIf { it.isNotBlank() } ?: "Unknown",
            model = model?.takeIf { it.isNotBlank() } ?: "Unknown",
            sdkInt = sdkInt,
            wirelessAdbSupported = wirelessAdbSupported,
            backgroundRestrictionRisk = risk,
            recommendations = tips
        )
    }
}
