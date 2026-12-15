package moe.shizuku.manager.dolphy.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Standard Android BluetoothGatt controller for ELK-BLEDOM / Triones BLE RGB strips.
 */
@SuppressLint("MissingPermission")
class ElkBledomController(private val context: Context) {

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _status = MutableStateFlow("Disconnected")
    val status: StateFlow<String> = _status.asStateFlow()

    private val candidates = listOf(
        UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb") to
            UUID.fromString("0000fff3-0000-1000-8000-00805f9b34fb"),
        UUID.fromString("0000ffd0-0000-1000-8000-00805f9b34fb") to
            UUID.fromString("0000ffd1-0000-1000-8000-00805f9b34fb")
    )

    fun connect(device: BluetoothDevice) {
        disconnect()
        _status.value = "Connecting to ${device.address}..."
        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    _status.value = "Discovering GATT services..."
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    _connected.value = false
                    writeChar = null
                    _status.value = "Disconnected"
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    _status.value = "Service discovery failed ($status)"
                    return
                }
                for ((svcUuid, charUuid) in candidates) {
                    val ch = g.getService(svcUuid)?.getCharacteristic(charUuid)
                    if (ch != null) {
                        writeChar = ch
                        _connected.value = true
                        _status.value = "Connected (${device.address})"
                        return
                    }
                }
                _status.value = "ELK-BLEDOM characteristic not found"
            }
        }
        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, cb)
        }
    }

    fun sendPacket(packet: ByteArray): Boolean {
        val g = gatt ?: return false
        val ch = writeChar ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(ch, packet, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == 0
        } else {
            @Suppress("DEPRECATION")
            ch.value = packet
            @Suppress("DEPRECATION")
            ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            @Suppress("DEPRECATION")
            g.writeCharacteristic(ch)
        }
    }

    fun setPower(on: Boolean): Boolean = sendPacket(if (on) ElkBledomProtocol.powerOn() else ElkBledomProtocol.powerOff())
    fun setRgb(r: Int, g: Int, b: Int): Boolean = sendPacket(ElkBledomProtocol.setColor(r, g, b))
    fun setBrightness(percent: Int): Boolean = sendPacket(ElkBledomProtocol.setBrightness((percent.coerceIn(0, 100) * 255) / 100))

    fun disconnect() {
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
        gatt = null
        writeChar = null
        _connected.value = false
        _status.value = "Disconnected"
    }
}
