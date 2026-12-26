package moe.shizuku.manager.ai.diagnostics

import android.os.Build
import moe.shizuku.manager.BuildConfig
import java.util.Locale

object DeviceContextProvider {
    fun oemTroubleshootingHint(manufacturer: String): String {
        val m = manufacturer.lowercase(Locale.ROOT)
        return when {
            "samsung" in m -> "Samsung One UI may restrict background processes or secure settings; check Device Care and Auto Blocker."
            "xiaomi" in m || "redmi" in m || "poco" in m -> "Xiaomi MIUI/HyperOS requires enabling 'Install via USB' and 'USB debugging (Security settings)' in Developer Options."
            "realme" in m || "oppo" in m || "oneplus" in m -> "ColorOS/OxygenOS/Realme UI may require disabling permission monitoring in Developer Options."
            "motorola" in m -> "Motorola builds generally follow stock Android closely; verify Shizuku wireless debugging stays paired after Wi-Fi switches."
            "vivo" in m || "iqoo" in m -> "FuntouchOS/OriginOS may restrict background starts and mock locations; review battery optimization."
            else -> ""
        }
    }

    fun capture(
        moduleVersion: String = "",
        pluginVersion: String = "",
        permissionState: Map<String, String> = emptyMap(),
    ): DeviceDiagnosticContext {
        val mfg = runCatching { Build.MANUFACTURER.orEmpty() }.getOrDefault("")
        return DeviceDiagnosticContext(
            manufacturer = mfg,
            model = runCatching { Build.MODEL.orEmpty() }.getOrDefault(""),
            androidVersion = runCatching { Build.VERSION.RELEASE.orEmpty() }.getOrDefault(""),
            apiLevel = runCatching { Build.VERSION.SDK_INT }.getOrDefault(0),
            appVersion = runCatching { BuildConfig.VERSION_NAME }.getOrDefault(""),
            moduleVersion = moduleVersion,
            pluginVersion = pluginVersion,
            oemHint = oemTroubleshootingHint(mfg),
            permissionState = permissionState,
        )
    }
}

object ErrorContextProvider {
    fun buildSummaryHeader(error: StructuredError): String = buildString {
        append("[${error.module.displayName}] ${error.operation}")
        if (error.errorCode.isNotBlank()) append(" (${error.errorCode})")
        if (error.targetPackage.isNotBlank()) append(" • ${error.targetPackage}")
    }
}
