package moe.shizuku.manager.labs.toolkit.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import android.hardware.usb.UsbManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Clean-room wrapper around Android [ConsumerIrManager] and read-only [UsbManager] discovery.
 * Never claims USB interfaces automatically or bundles third-party offensive payloads.
 */
class IrTransmitterEngine(context: Context) {

    private val appContext = context.applicationContext
    private val irManager: ConsumerIrManager? =
        appContext.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    private val usbManager: UsbManager? =
        appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _state = MutableStateFlow(readInitialState())
    val state: StateFlow<IrToolkitState> = _state.asStateFlow()

    private fun readInitialState(): IrToolkitState {
        val hasEmitter = try {
            irManager?.hasIrEmitter() == true
        } catch (_: SecurityException) {
            false
        }
        val ranges = readFrequencyRanges(hasEmitter)
        val usbDevices = readUsbDevices()
        return IrToolkitState(
            hasBuiltinIr = hasEmitter,
            supportedFrequencyRanges = ranges,
            selectedTransport = IrTransportType.BUILTIN_IR,
            usbDevices = usbDevices,
            statusMessage = when {
                hasEmitter -> "Built-in IR emitter ready"
                usbDevices.isNotEmpty() -> "No built-in IR · ${usbDevices.size} USB device(s) detected"
                else -> "No built-in IR emitter on this device"
            }
        )
    }

    private fun readFrequencyRanges(hasEmitter: Boolean): List<String> {
        if (!hasEmitter) return emptyList()
        return try {
            irManager?.carrierFrequencies
                ?.map { "${it.minFrequency / 1000}–${it.maxFrequency / 1000} kHz" }
                .orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: UnsupportedOperationException) {
            emptyList()
        }
    }

    private fun readUsbDevices(): List<UsbIrDeviceInfo> {
        val manager = usbManager ?: return emptyList()
        return try {
            manager.deviceList.values.map { device ->
                UsbIrDeviceInfo(
                    deviceName = device.deviceName,
                    vendorId = device.vendorId,
                    productId = device.productId,
                    productLabel = device.productName?.takeIf { it.isNotBlank() } ?: "USB Device",
                    hasPermission = manager.hasPermission(device)
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    fun refreshCapabilities() {
        val hasEmitter = try {
            irManager?.hasIrEmitter() == true
        } catch (_: SecurityException) {
            false
        }
        val ranges = readFrequencyRanges(hasEmitter)
        val usbDevices = readUsbDevices()
        _state.update {
            it.copy(
                hasBuiltinIr = hasEmitter,
                supportedFrequencyRanges = ranges,
                usbDevices = usbDevices,
                errorMessage = null,
                statusMessage = when {
                    it.selectedTransport == IrTransportType.USB_OTG_ADAPTER ->
                        if (usbDevices.isEmpty()) "No USB OTG devices attached"
                        else "${usbDevices.size} USB device(s) detected"
                    hasEmitter -> "Built-in IR emitter ready"
                    else -> "No built-in IR emitter on this device"
                }
            )
        }
    }

    fun selectTransport(transport: IrTransportType) {
        _state.update {
            it.copy(
                selectedTransport = transport,
                errorMessage = null
            )
        }
        refreshCapabilities()
    }

    fun transmit(signal: IrSignal): Boolean {
        if (_state.value.selectedTransport == IrTransportType.USB_OTG_ADAPTER) {
            _state.update {
                it.copy(
                    errorMessage = "USB IR adapter framing requires a supported driver profile; use Built-in IR when available."
                )
            }
            return false
        }
        if (!IrPatternCodec.isValidCarrierHz(signal.carrierHz)) {
            _state.update {
                it.copy(errorMessage = "Carrier frequency ${signal.carrierHz} Hz is out of bounds.")
            }
            return false
        }
        if (signal.patternUs.isEmpty()) {
            _state.update { it.copy(errorMessage = "IR pattern cannot be empty.") }
            return false
        }
        val manager = irManager
        if (manager == null || !_state.value.hasBuiltinIr) {
            _state.update {
                it.copy(errorMessage = "Built-in IR emitter is unavailable on this device.")
            }
            return false
        }

        return try {
            manager.transmit(signal.carrierHz, signal.patternUs)
            _state.update {
                it.copy(
                    lastTransmittedName = signal.name,
                    statusMessage = "Sent: ${signal.name}",
                    errorMessage = null
                )
            }
            true
        } catch (e: SecurityException) {
            _state.update { it.copy(errorMessage = "IR transmit permission denied.") }
            false
        } catch (e: IllegalArgumentException) {
            _state.update {
                it.copy(errorMessage = e.message ?: "Rejected IR carrier or pulse pattern.")
            }
            false
        } catch (_: UnsupportedOperationException) {
            _state.update { it.copy(errorMessage = "IR transmission is unsupported by this HAL.") }
            false
        }
    }

    fun transmitNecHex(addressHex: String, commandHex: String, carrierHz: Int = 38_000): Boolean {
        val address = IrPatternCodec.parseHexByte(addressHex).getOrElse { error ->
            _state.update { it.copy(errorMessage = "Address: ${error.message}") }
            return false
        }
        val command = IrPatternCodec.parseHexByte(commandHex).getOrElse { error ->
            _state.update { it.copy(errorMessage = "Command: ${error.message}") }
            return false
        }
        val signal = IrSignal(
            id = "custom_nec_${address}_${command}",
            name = "NEC 0x%02X / 0x%02X".format(address, command),
            protocol = IrProtocol.NEC,
            carrierHz = carrierHz,
            patternUs = IrPatternCodec.encodeNec(address, command)
        )
        return transmit(signal)
    }

    fun transmitRc5Hex(addressHex: String, commandHex: String, toggle: Boolean, carrierHz: Int = 36_000): Boolean {
        val address = IrPatternCodec.parseHexByte(addressHex).getOrElse { error ->
            _state.update { it.copy(errorMessage = "Address: ${error.message}") }
            return false
        }
        val command = IrPatternCodec.parseHexByte(commandHex).getOrElse { error ->
            _state.update { it.copy(errorMessage = "Command: ${error.message}") }
            return false
        }
        val signal = IrSignal(
            id = "custom_rc5_${address}_${command}_${toggle}",
            name = "RC5 0x%02X / 0x%02X".format(address and 0x1F, command and 0x3F),
            protocol = IrProtocol.RC5,
            carrierHz = carrierHz,
            patternUs = IrPatternCodec.encodeRc5(address, command, toggle)
        )
        return transmit(signal)
    }

    fun transmitRaw(patternInput: String, carrierHz: Int = 38_000): Boolean {
        val pattern = IrPatternCodec.parseRawPattern(patternInput).getOrElse { error ->
            _state.update { it.copy(errorMessage = error.message ?: "Invalid raw IR pattern.") }
            return false
        }
        val signal = IrSignal(
            id = "custom_raw",
            name = "Raw Pattern (${pattern.size} pulses)",
            protocol = IrProtocol.RAW,
            carrierHz = carrierHz,
            patternUs = pattern
        )
        return transmit(signal)
    }
}
