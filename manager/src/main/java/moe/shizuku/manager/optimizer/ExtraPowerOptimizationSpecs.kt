package moe.shizuku.manager.optimizer

import android.os.Build

/**
 * Additional System & Power optimization specs displayed in the Labs Tuning Hub.
 * Kept modular to preserve existing DeviceOptimizations invariants cleanly.
 */
internal object ExtraPowerOptimizationSpecs {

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
}
