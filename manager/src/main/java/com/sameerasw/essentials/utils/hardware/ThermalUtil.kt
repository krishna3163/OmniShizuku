/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Hardware Utilities
 * File: ThermalUtil.kt
 * Description: Hardware helper for monitoring device thermal zones and CPU throttling states.
 */

package com.sameerasw.essentials.utils.hardware

import android.content.Context
import com.sameerasw.essentials.utils.ShellUtils

data class ThermalItem(
    val name: String,
    val value: Float,
    val type: Int,
    val status: Int,
)

data class ThermalInfo(
    val items: List<ThermalItem> = emptyList(),
    val maxCpuTemp: Float? = null,
    val maxGpuTemp: Float? = null,
    val batteryTemp: Float? = null,
    val skinTemp: Float? = null,
    val maxThrottlingStatus: Int = 0,
) {
    companion object {
        const val THROTTLING_NONE = 0
        const val THROTTLING_LIGHT = 1
        const val THROTTLING_MODERATE = 2
        const val THROTTLING_SEVERE = 3
        const val THROTTLING_CRITICAL = 4
        const val THROTTLING_EMERGENCY = 5
        const val THROTTLING_SHUTDOWN = 6

        const val TYPE_UNKNOWN = 0
        const val TYPE_CPU = 1
        const val TYPE_GPU = 2
        const val TYPE_BATTERY = 3
        const val TYPE_SKIN = 4
        const val TYPE_USB_PORT = 5
        const val TYPE_POWER_AMPLIFIER = 6
        const val TYPE_BCL_VOLTAGE = 7
        const val TYPE_BCL_CURRENT = 8
        const val TYPE_BCL_PERCENTAGE = 9
        const val TYPE_NPU = 10
        const val TYPE_TPU = 11
        const val TYPE_DISPLAY = 12
        const val TYPE_MODEM = 13
        const val TYPE_SOC = 14
        const val TYPE_WIFI = 15
        const val TYPE_CAMERA = 16
        const val TYPE_FLASHLIGHT = 17
        const val TYPE_SPEAKER = 18
        const val TYPE_AMBIENT = 19
        const val TYPE_POGO = 20
    }
}

object ThermalUtil {
    fun getThermalInfo(context: Context): ThermalInfo? {
        if (!ShellUtils.hasPermission(context)) return null

        val output =
            ShellUtils.runCommandWithOutput(context, "dumpsys thermalservice", notifyOnError = false) ?: return null
        return parseDumpsysThermalService(output)
    }

    fun parseDumpsysThermalService(output: String): ThermalInfo {
        // Format in dumpsys thermalservice:
        // Temperature{mValue=35.2, mType=3, mName=battery, mStatus=0}
        val regex =
            Regex("""Temperature\{mValue=(-?[0-9]+(?:\.[0-9]+)?),\s*mType=(-?[0-9]+),\s*mName=([^,}]+),\s*mStatus=([0-9]+)\}""")

        val halItems = mutableListOf<ThermalItem>()
        val cachedItems = mutableListOf<ThermalItem>()
        var currentSection: String? = null

        output.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.startsWith("Current temperatures from HAL", ignoreCase = true) -> {
                    currentSection = "hal"
                    return@forEach
                }
                trimmed.startsWith("Cached temperatures", ignoreCase = true) -> {
                    currentSection = "cached"
                    return@forEach
                }
                trimmed.startsWith("Temperature thresholds", ignoreCase = true) ||
                    trimmed.startsWith("Overrides", ignoreCase = true) ||
                    trimmed.startsWith("Current cooling devices", ignoreCase = true) ||
                    trimmed.startsWith("Cooling devices", ignoreCase = true) ||
                    trimmed.startsWith("Thermal Event Listeners", ignoreCase = true) ||
                    trimmed.startsWith("Thermal Status Listeners", ignoreCase = true) ||
                    trimmed.startsWith("HAL Ready", ignoreCase = true) ||
                    trimmed.startsWith("IsStatusOverride", ignoreCase = true) -> {
                    currentSection = "other"
                    return@forEach
                }
            }

            if (currentSection != "hal" && currentSection != "cached") return@forEach

            regex.find(rawLine)?.let { match ->
                val (valStr, typeStr, nameRaw, statusStr) = match.destructured
                val value = valStr.toFloatOrNull() ?: return@let
                if (!value.isFinite()) return@let
                val type = typeStr.toIntOrNull() ?: ThermalInfo.TYPE_UNKNOWN
                val status = statusStr.toIntOrNull() ?: ThermalInfo.THROTTLING_NONE
                val item = ThermalItem(name = nameRaw.trim(), value = value, type = type, status = status)
                if (currentSection == "hal") {
                    halItems.add(item)
                } else {
                    cachedItems.add(item)
                }
            }
        }

        // Prefer live HAL readings; fall back to cached only if HAL section had no entries.
        val items = if (halItems.isNotEmpty()) halItems else cachedItems
        if (items.isEmpty()) return ThermalInfo()

        val maxThrottling = items
            .filter {
                it.type != ThermalInfo.TYPE_BCL_VOLTAGE &&
                    it.type != ThermalInfo.TYPE_BCL_CURRENT &&
                    it.type != ThermalInfo.TYPE_BCL_PERCENTAGE
            }
            .maxOfOrNull { it.status }
            ?: ThermalInfo.THROTTLING_NONE

        fun saneTemps(type: Int): List<Float> =
            items.filter { it.type == type && it.value > 0f && it.value <= 150f }.map { it.value }

        val cpuTemps = saneTemps(ThermalInfo.TYPE_CPU)
        val gpuTemps = saneTemps(ThermalInfo.TYPE_GPU)
        val batteryTemps = saneTemps(ThermalInfo.TYPE_BATTERY)
        val skinTemps = saneTemps(ThermalInfo.TYPE_SKIN)

        return ThermalInfo(
            items = items,
            maxCpuTemp = cpuTemps.maxOrNull(),
            maxGpuTemp = gpuTemps.maxOrNull(),
            batteryTemp = batteryTemps.maxOrNull(),
            skinTemp = skinTemps.maxOrNull(),
            maxThrottlingStatus = maxThrottling,
        )
    }
}
