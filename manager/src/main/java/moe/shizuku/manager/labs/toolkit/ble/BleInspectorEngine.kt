package moe.shizuku.manager.labs.toolkit.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Clean-room Android BLE scanner & diagnostic beacon engine.
 * Designed solely for authorized device inspection and test-bench advertising.
 */
class BleInspectorEngine(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager: BluetoothManager? =
        appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val devicesLock = Any()
    private val seenDevices = HashMap<String, BleScanRecord>()
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<BleToolkitState> = _state.asStateFlow()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            recordResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::recordResult)
        }

        override fun onScanFailed(errorCode: Int) {
            _state.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "Scan stopped",
                    errorMessage = "BLE scan failed (code $errorCode)."
                )
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            _state.update {
                it.copy(
                    isAdvertising = true,
                    statusMessage = "Beacon active",
                    errorMessage = null
                )
            }
        }

        override fun onStartFailure(errorCode: Int) {
            _state.update {
                it.copy(
                    isAdvertising = false,
                    activePresetId = null,
                    statusMessage = "Beacon failed",
                    errorMessage = "BLE advertising failed (code $errorCode)."
                )
            }
        }
    }

    private fun initialState(): BleToolkitState {
        val currentAdapter = adapter
        return BleToolkitState(
            isSupported = currentAdapter != null,
            isBluetoothEnabled = currentAdapter?.isEnabled == true,
            statusMessage = if (currentAdapter == null) {
                "Bluetooth LE unavailable on this device"
            } else {
                "Ready"
            }
        )
    }

    fun refreshAvailability() {
        val currentAdapter = adapter
        _state.update {
            it.copy(
                isSupported = currentAdapter != null,
                isBluetoothEnabled = currentAdapter?.isEnabled == true
            )
        }
    }

    fun hasScanPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasAdvertisePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_ADVERTISE) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Boolean {
        val currentAdapter = adapter
        if (currentAdapter == null) {
            _state.update { it.copy(isSupported = false, errorMessage = "Bluetooth LE is not supported.") }
            return false
        }
        if (!currentAdapter.isEnabled) {
            _state.update { it.copy(isBluetoothEnabled = false, errorMessage = "Turn on Bluetooth before scanning.") }
            return false
        }
        if (!hasScanPermission()) {
            _state.update { it.copy(errorMessage = "Grant Bluetooth scan permission to inspect nearby devices.") }
            return false
        }
        val scanner = currentAdapter.bluetoothLeScanner
        if (scanner == null) {
            _state.update { it.copy(errorMessage = "BLE scanner is temporarily unavailable.") }
            return false
        }

        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, scanCallback)
            _state.update {
                it.copy(
                    isSupported = true,
                    isBluetoothEnabled = true,
                    isScanning = true,
                    statusMessage = "Scanning nearby BLE devices...",
                    errorMessage = null
                )
            }
            true
        } catch (e: SecurityException) {
            _state.update {
                it.copy(isScanning = false, errorMessage = "Bluetooth scan permission denied.")
            }
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner != null && _state.value.isScanning) {
            try {
                scanner.stopScan(scanCallback)
            } catch (_: SecurityException) {
                // Permission revoked while scanning; still clear local state.
            }
        }
        _state.update {
            it.copy(
                isScanning = false,
                statusMessage = if (it.isAdvertising) "Beacon active" else "Ready"
            )
        }
    }

    fun clearDevices() {
        synchronized(devicesLock) {
            seenDevices.clear()
        }
        _state.update { it.copy(devices = emptyList()) }
    }

    @SuppressLint("MissingPermission")
    fun startBeacon(
        presetId: String?,
        manufacturerId: Int,
        payloadHex: String,
        advertiseMode: Int = AdvertiseSettings.ADVERTISE_MODE_LOW_POWER,
        txPowerLevel: Int = AdvertiseSettings.ADVERTISE_TX_POWER_LOW
    ): Boolean {
        val currentAdapter = adapter
        if (currentAdapter == null || !currentAdapter.isEnabled) {
            _state.update { it.copy(errorMessage = "Enable Bluetooth before starting a test beacon.") }
            return false
        }
        if (!hasAdvertisePermission()) {
            _state.update { it.copy(errorMessage = "Grant Bluetooth advertise permission first.") }
            return false
        }
        val advertiser = currentAdapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            _state.update { it.copy(errorMessage = "This device does not support BLE advertising.") }
            return false
        }
        val payloadBytes = BleHexCodec.parseHexBytes(payloadHex).getOrElse { error ->
            _state.update { it.copy(errorMessage = error.message ?: "Invalid hex payload.") }
            return false
        }

        stopBeacon()
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(advertiseMode)
            .setTxPowerLevel(txPowerLevel)
            .setConnectable(false)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addManufacturerData(manufacturerId and 0xFFFF, payloadBytes)
            .build()

        return try {
            _state.update {
                it.copy(
                    activePresetId = presetId,
                    statusMessage = "Starting test beacon...",
                    errorMessage = null
                )
            }
            advertiser.startAdvertising(settings, data, advertiseCallback)
            true
        } catch (e: SecurityException) {
            _state.update {
                it.copy(
                    isAdvertising = false,
                    activePresetId = null,
                    errorMessage = "Bluetooth advertise permission denied."
                )
            }
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopBeacon() {
        val advertiser = adapter?.bluetoothLeAdvertiser
        if (advertiser != null && _state.value.isAdvertising) {
            try {
                advertiser.stopAdvertising(advertiseCallback)
            } catch (_: SecurityException) {
                // Permission revoked while advertising; still clear local state.
            }
        }
        _state.update {
            it.copy(
                isAdvertising = false,
                activePresetId = null,
                statusMessage = if (it.isScanning) "Scanning nearby BLE devices..." else "Ready"
            )
        }
    }

    fun stopAll() {
        stopScan()
        stopBeacon()
    }

    private fun recordResult(result: ScanResult) {
        val device = result.device ?: return
        val address = try {
            device.address
        } catch (_: SecurityException) {
            null
        } ?: return
        val name = try {
            result.scanRecord?.deviceName ?: device.name
        } catch (_: SecurityException) {
            result.scanRecord?.deviceName
        }
        val uuids = result.scanRecord?.serviceUuids
            ?.map { it.uuid.toString() }
            .orEmpty()
        val nowMs = System.currentTimeMillis()

        val record = BleScanRecord(
            address = address,
            name = name?.takeIf { it.isNotBlank() },
            rssiDbm = result.rssi,
            txPowerDbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && result.txPower != ScanResult.TX_POWER_NOT_PRESENT) {
                result.txPower
            } else {
                null
            },
            isConnectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                result.isConnectable
            } else {
                false
            },
            serviceUuids = uuids,
            lastSeenMs = nowMs
        )
        val sorted = synchronized(devicesLock) {
            pruneAndStore(address, record, nowMs)
            seenDevices.values.sortedByDescending { it.rssiDbm }
        }
        _state.update { it.copy(devices = sorted) }
    }

    private fun pruneAndStore(address: String, record: BleScanRecord, nowMs: Long) {
        val iterator = seenDevices.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.lastSeenMs > DEVICE_TTL_MS) {
                iterator.remove()
            }
        }
        if (!seenDevices.containsKey(address) && seenDevices.size >= MAX_TRACKED_DEVICES) {
            val victimKey = seenDevices.entries
                .minWithOrNull(
                    compareBy<Map.Entry<String, BleScanRecord>> { it.value.rssiDbm }
                        .thenBy { it.value.lastSeenMs }
                )
                ?.key
            if (victimKey != null) {
                seenDevices.remove(victimKey)
            }
        }
        seenDevices[address] = record
    }

    companion object {
        private const val MAX_TRACKED_DEVICES = 100
        private const val DEVICE_TTL_MS = 60_000L
    }
}
