// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import kotlinx.serialization.Serializable
import moe.shizuku.manager.labs.common.ExecutionMode

@Serializable
enum class GhostModeState {
    ACTIVE,
    INACTIVE,
    UNKNOWN,
    UNSUPPORTED,
    TRANSITIONING,
    RECOVERY_REQUIRED
}

@Serializable
enum class GhostRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    BLOCKED
}

@Serializable
enum class GhostOemFamily {
    PIXEL_AOSP,
    SAMSUNG_ONE_UI,
    XIAOMI_HYPER_OS,
    ONEPLUS_OXYGEN_OS,
    VIVO_IQOO,
    LEGACY_ANDROID,
    OTHER_AOSP
}

@Serializable
enum class AllowedGhostOperationType {
    QUERY_NETWORK_STATE,
    QUERY_IMS_CAPABILITY,
    SET_PREFERRED_NETWORK_TYPE,
    SET_CELLULAR_CALL_POLICY,
    SET_IMS_VOICE_STATE,
    SET_MOBILE_DATA_KEEP_ALIVE,
    RESTORE_NETWORK_TYPE,
    RESTORE_CELLULAR_CALL_POLICY,
    RESTORE_IMS_VOICE_STATE,
    RESTORE_MOBILE_DATA_KEEP_ALIVE
}

@Serializable
data class GhostOperationSpec(
    val id: String,
    val type: AllowedGhostOperationType,
    val targetSlotIndex: Int? = null,
    val targetValue: String,
    val mandatory: Boolean = true,
    val requiresRoot: Boolean = false,
    val touchesEmergencyPath: Boolean = false
)

@Serializable
data class GhostPreset(
    val id: String,
    val name: String,
    val description: String,
    val supportedOems: Set<GhostOemFamily>,
    val minApiLevel: Int,
    val maxApiLevel: Int,
    val applyOperations: List<GhostOperationSpec>,
    val restoreOperations: List<GhostOperationSpec>,
    val risk: GhostRiskLevel,
    val schemaVersion: Int = 1,
    val isBuiltIn: Boolean = false
)

@Serializable
data class GhostSimSlot(
    val slotIndex: Int,
    val subscriptionId: Int,
    val isEmbedded: Boolean,
    val isPresent: Boolean,
    val carrierLabel: String,
    val mobileDataEnabled: Boolean,
    val volteCapable: Boolean,
    val imsRegistered: Boolean,
    val currentNetworkType: String,
    val fingerprintHash: String
)

@Serializable
data class GhostSnapshot(
    val snapshotId: String,
    val createdAtMs: Long,
    val presetId: String,
    val targetSlots: List<Int>,
    val simFingerprints: Map<Int, String>,
    val capturedValues: Map<String, String>,
    val integritySha256: String,
    val isCommittedActive: Boolean,
    val bootCounter: Long = 0L
)

@Serializable
data class GhostLogEntry(
    val timestampMs: Long,
    val mode: ExecutionMode?,
    val operation: String,
    val succeeded: Boolean,
    val summary: String,
    val errorDetail: String? = null
)

@Serializable
data class GhostSessionEntry(
    val startEpochMs: Long,
    val endEpochMs: Long? = null,
    val presetId: String,
    val targetSlots: List<Int>,
    val succeeded: Boolean = true
)

@Serializable
data class GhostScheduleWindow(
    val id: String,
    val label: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val dayValues: Set<Int>,
    val enabled: Boolean = true,
    val presetId: String = "universal-android",
    val targetSlots: List<Int> = listOf(0)
) {
    val isOvernight: Boolean
        get() = (endHour * 60 + endMinute) <= (startHour * 60 + startMinute)
}

enum class GhostAutomationAction {
    TURN_ON,
    TURN_OFF,
    TOGGLE,
    GET_STATUS,
    RESTORE,
    RUN_DIAGNOSTICS
}

data class GhostDashboardSnapshot(
    val state: GhostModeState,
    val activeMode: ExecutionMode?,
    val selectedPreset: GhostPreset,
    val simSlots: List<GhostSimSlot>,
    val oemFamily: GhostOemFamily,
    val emergencyWarning: String,
    val recentLogs: List<GhostLogEntry>,
    val recoveryRequired: Boolean,
    val recoveryReason: String? = null
)
