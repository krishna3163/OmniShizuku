// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import android.content.Context
import moe.shizuku.manager.labs.common.EnvironmentSnapshot
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.utils.LogRedactor
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Host-side Ghost Network Controller integrated with OmniShizuku's existing
 * [LabCapabilityDetector] and [LogRedactor] without duplicating Shizuku binding.
 *
 * Emergency calling must remain available. Actual cellular/IMS behavior varies
 * by manufacturer, Android version, modem firmware, and carrier.
 */
object GhostNetworkManager {

    const val EMERGENCY_WARNING =
        "Emergency calling must remain available. Cellular call and LTE/5G data behavior varies by manufacturer, Android version, modem, and carrier."

    private val inFlight = AtomicBoolean(false)
    private val longIdRegex = Regex("\\b\\d{10,22}\\b")
    private val phoneRegex = Regex("\\+?\\d{1,3}[\\s-]?(?:\\d[\\s-]?){7,12}\\d")

    fun classifyOem(manufacturer: String, apiLevel: Int): GhostOemFamily {
        if (apiLevel < 31) return GhostOemFamily.LEGACY_ANDROID
        val m = manufacturer.trim().lowercase()
        return when {
            m.contains("google") -> GhostOemFamily.PIXEL_AOSP
            m.contains("samsung") -> GhostOemFamily.SAMSUNG_ONE_UI
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> GhostOemFamily.XIAOMI_HYPER_OS
            m.contains("oneplus") -> GhostOemFamily.ONEPLUS_OXYGEN_OS
            m.contains("vivo") || m.contains("iqoo") -> GhostOemFamily.VIVO_IQOO
            else -> GhostOemFamily.OTHER_AOSP
        }
    }

    /**
     * Matches FeatureRegistry's provider policy for GHOST_NETWORK_CONTROLLER:
     * only authorized Shizuku or Root satisfies provider readiness (unauthenticated
     * ADB ports or wireless debugging flags do not imply an authorized session).
     */
    fun selectBestExecutionMode(snapshot: EnvironmentSnapshot): ExecutionMode? {
        return when {
            snapshot.shizukuRunning && snapshot.shizukuPermissionGranted -> ExecutionMode.SHIZUKU
            snapshot.rootAvailable -> ExecutionMode.ROOT
            else -> null
        }
    }

    suspend fun inspectEnvironment(context: Context): EnvironmentSnapshot =
        LabCapabilityDetector.snapshot(context)

    fun tryAcquireExecutionLock(): Boolean = inFlight.compareAndSet(false, true)

    fun releaseExecutionLock() {
        inFlight.set(false)
    }

    fun computeSnapshotIntegritySha256(
        presetId: String,
        targetSlots: List<Int>,
        capturedValues: Map<String, String>
    ): String {
        val payload = buildString {
            append(presetId).append('|')
            append(targetSlots.sorted().joinToString(",")).append('|')
            capturedValues.toSortedMap().forEach { (k, v) -> append(k).append('=').append(v).append(';') }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifySnapshotIntegrity(snapshot: GhostSnapshot): Boolean =
        computeSnapshotIntegritySha256(
            snapshot.presetId,
            snapshot.targetSlots,
            snapshot.capturedValues
        ) == snapshot.integritySha256

    fun redactTelephonyLog(raw: String): String {
        val base = LogRedactor.redact(raw)
        return base.replace(longIdRegex, "[REDACTED_ID]")
            .replace(phoneRegex, "[REDACTED_NUMBER]")
    }

    fun isScheduleWindowActive(
        window: GhostScheduleWindow,
        dayOfWeekValue: Int,
        hour: Int,
        minute: Int
    ): Boolean {
        if (!window.enabled) return false
        val nowMin = hour * 60 + minute
        val startMin = window.startHour * 60 + window.startMinute
        val endMin = window.endHour * 60 + window.endMinute
        return if (!window.isOvernight) {
            dayOfWeekValue in window.dayValues && nowMin in startMin until endMin
        } else {
            val evening = dayOfWeekValue in window.dayValues && nowMin >= startMin
            val prevDay = if (dayOfWeekValue == 1) 7 else dayOfWeekValue - 1
            val morning = prevDay in window.dayValues && nowMin < endMin
            evening || morning
        }
    }
}
