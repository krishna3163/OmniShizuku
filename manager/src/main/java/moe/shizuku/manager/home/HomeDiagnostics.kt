package moe.shizuku.manager.home

import android.content.Context
import android.os.Build
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.compat.DeviceCompatibilityHelper
import moe.shizuku.manager.model.ServiceStatus

internal fun buildDiagnostics(
    context: Context,
    status: ServiceStatus,
    grantedCount: Int,
    localNetworkPermissionState: LocalNetworkPermissionState,
    isRooted: Boolean,
    watchdogEnabled: Boolean = false,
    dhizukuEnabled: Boolean = false,
    tcpMode: Boolean = false,
    launchMode: Int = 0
): String {
    val versionName = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    val localNetwork = if (localNetworkPermissionState.required) {
        "${localNetworkPermissionState.label}: " +
            if (localNetworkPermissionState.granted) context.getString(R.string.diagnostics_granted) else context.getString(R.string.diagnostics_missing)
    } else {
        context.getString(R.string.diagnostics_not_required)
    }
    fun onOff(enabled: Boolean) = if (enabled) {
        context.getString(R.string.diagnostics_enabled)
    } else {
        context.getString(R.string.diagnostics_disabled)
    }
    val lastLaunch = when (launchMode) {
        ShizukuSettings.LaunchMethod.ROOT -> "root"
        ShizukuSettings.LaunchMethod.ADB -> "adb"
        ShizukuSettings.LaunchMethod.DHIZUKU -> "dhizuku"
        else -> context.getString(R.string.diagnostics_unknown)
    }

    val compat = DeviceCompatibilityHelper.inspectCurrentDevice()

    return buildString {
        appendLine("${context.getString(R.string.diagnostics_app)}: ${context.getString(R.string.app_name)} $versionName (${BuildConfig.VERSION_CODE})")
        appendLine("${context.getString(R.string.diagnostics_android)}: ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT} / ${Build.VERSION.CODENAME}")
        appendLine("${context.getString(R.string.diagnostics_device)}: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("${context.getString(R.string.diagnostics_service)}: ${if (status.isRunning) context.getString(R.string.diagnostics_running) else context.getString(R.string.diagnostics_stopped)}")
        appendLine("${context.getString(R.string.diagnostics_server_uid)}: ${status.uid}")
        appendLine("${context.getString(R.string.diagnostics_server_api)}: ${status.apiVersion}.${status.patchVersion}")
        appendLine("${context.getString(R.string.diagnostics_selinux)}: ${status.seContext ?: context.getString(R.string.diagnostics_unknown)}")
        appendLine("${context.getString(R.string.diagnostics_adb_permission)}: ${if (status.permission) context.getString(R.string.diagnostics_full) else context.getString(R.string.diagnostics_limited)}")
        appendLine("${context.getString(R.string.diagnostics_authorized_apps)}: $grantedCount")
        appendLine("${context.getString(R.string.diagnostics_local_network)}: $localNetwork")
        appendLine("${context.getString(R.string.diagnostics_error_protect)}: ${onOff(watchdogEnabled)}")
        appendLine("${context.getString(R.string.diagnostics_dhizuku_mode)}: ${onOff(dhizukuEnabled)}")
        appendLine("${context.getString(R.string.diagnostics_tcp_mode)}: ${onOff(tcpMode)}")
        appendLine("${context.getString(R.string.diagnostics_launch_mode)}: $lastLaunch")
        appendLine("${context.getString(R.string.diagnostics_root)}: ${if (isRooted) context.getString(R.string.diagnostics_available) else context.getString(R.string.diagnostics_unavailable)}")
        appendLine("OEM Profile: ${compat.oemFamily.displayName} (Background risk: ${compat.backgroundRestrictionRisk})")
        appendLine("Wireless ADB: ${if (compat.wirelessAdbSupported) "Supported (API 30+)" else "USB ADB / Root required (< API 30)"}")
    }.trim()
}
