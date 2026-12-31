package moe.shizuku.manager.labs.toolkit.ble

import android.bluetooth.le.AdvertiseSettings

/**
 * Immutable snapshot of a single nearby BLE device advertisement.
 */
data class BleScanRecord(
    val address: String,
    val name: String?,
    val rssiDbm: Int,
    val txPowerDbm: Int?,
    val isConnectable: Boolean,
    val serviceUuids: List<String>,
    val lastSeenMs: Long
)

/**
 * Benign, user-controlled diagnostic advertising preset for owned test benches.
 */
data class BleAdvertisePreset(
    val id: String,
    val label: String,
    val description: String,
    val manufacturerId: Int,
    val payloadHex: String,
    val advertiseMode: Int = AdvertiseSettings.ADVERTISE_MODE_LOW_POWER,
    val txPowerLevel: Int = AdvertiseSettings.ADVERTISE_TX_POWER_LOW
)

object BleAdvertisePresets {
    val all: List<BleAdvertisePreset> = listOf(
        BleAdvertisePreset(
            id = "lab_heartbeat",
            label = "Lab Heartbeat",
            description = "Minimal 4-byte test frame under reserved SIG ID 0xFFFF.",
            manufacturerId = 0xFFFF,
            payloadHex = "4F 53 01 00"
        ),
        BleAdvertisePreset(
            id = "rssi_reference",
            label = "RSSI Reference",
            description = "Low-power continuous frame for measuring receiver signal attenuation.",
            manufacturerId = 0xFFFF,
            payloadHex = "4F 53 02 7F",
            advertiseMode = AdvertiseSettings.ADVERTISE_MODE_BALANCED,
            txPowerLevel = AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
        ),
        BleAdvertisePreset(
            id = "range_check",
            label = "Range Check",
            description = "Timestamp-free test marker for indoor BLE range verification.",
            manufacturerId = 0xFFFF,
            payloadHex = "4F 53 03 AA BB",
            advertiseMode = AdvertiseSettings.ADVERTISE_MODE_LOW_POWER,
            txPowerLevel = AdvertiseSettings.ADVERTISE_TX_POWER_ULTRA_LOW
        )
    )
}

/**
 * UI-observable state of the clean-room BLE Device Inspector & Beacon Sandbox.
 */
data class BleToolkitState(
    val isSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val isAdvertising: Boolean = false,
    val activePresetId: String? = null,
    val devices: List<BleScanRecord> = emptyList(),
    val statusMessage: String = "Ready",
    val errorMessage: String? = null
)
