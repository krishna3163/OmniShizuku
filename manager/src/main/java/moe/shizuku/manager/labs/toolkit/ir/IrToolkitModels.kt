package moe.shizuku.manager.labs.toolkit.ir

/**
 * Supported clean-room IR modulation/encoding formats.
 */
enum class IrProtocol(val label: String, val defaultCarrierHz: Int) {
    NEC("NEC", 38_000),
    RC5("RC5", 36_000),
    RAW("Raw", 38_000)
}

/**
 * Transport backend used by the IR Remote Lab.
 */
enum class IrTransportType(val label: String) {
    BUILTIN_IR("Built-in IR"),
    USB_OTG_ADAPTER("USB OTG")
}

/**
 * Immutable IR pulse/space frame (microsecond durations starting with a mark/pulse).
 */
data class IrSignal(
    val id: String,
    val name: String,
    val protocol: IrProtocol,
    val carrierHz: Int,
    val patternUs: IntArray,
    val description: String = ""
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrSignal) return false
        return id == other.id &&
            name == other.name &&
            protocol == other.protocol &&
            carrierHz == other.carrierHz &&
            description == other.description &&
            patternUs.contentEquals(other.patternUs)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + protocol.hashCode()
        result = 31 * result + carrierHz
        result = 31 * result + description.hashCode()
        result = 31 * result + patternUs.contentHashCode()
        return result
    }
}

/**
 * Read-only metadata snapshot for an attached USB OTG device.
 */
data class UsbIrDeviceInfo(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productLabel: String,
    val hasPermission: Boolean
) {
    val formattedId: String
        get() = "%04X:%04X".format(vendorId and 0xFFFF, productId and 0xFFFF)
}

/**
 * UI-observable state for the clean-room IR Remote Lab & USB IR Bridge.
 */
data class IrToolkitState(
    val hasBuiltinIr: Boolean = false,
    val supportedFrequencyRanges: List<String> = emptyList(),
    val selectedTransport: IrTransportType = IrTransportType.BUILTIN_IR,
    val usbDevices: List<UsbIrDeviceInfo> = emptyList(),
    val lastTransmittedName: String? = null,
    val statusMessage: String = "Ready",
    val errorMessage: String? = null
)

/**
 * Benign diagnostic test frames authored clean-room (no vendor remote packs).
 */
object IrSampleSignals {
    val all: List<IrSignal> = listOf(
        IrSignal(
            id = "diag_nec_00_01",
            name = "NEC Test Pulse (0x00 / 0x01)",
            protocol = IrProtocol.NEC,
            carrierHz = 38_000,
            patternUs = IrPatternCodec.encodeNec(address = 0x00, command = 0x01),
            description = "Standard 38 kHz NEC bench frame for verifying IR receiver LEDs."
        ),
        IrSignal(
            id = "diag_nec_10_05",
            name = "NEC Bench Ping (0x10 / 0x05)",
            protocol = IrProtocol.NEC,
            carrierHz = 38_000,
            patternUs = IrPatternCodec.encodeNec(address = 0x10, command = 0x05),
            description = "Alternate address/command NEC frame for logic analyzer checks."
        ),
        IrSignal(
            id = "diag_rc5_00_0c",
            name = "RC5 Toggle Frame (0x00 / 0x0C)",
            protocol = IrProtocol.RC5,
            carrierHz = 36_000,
            patternUs = IrPatternCodec.encodeRc5(address = 0x00, command = 0x0C, toggle = false),
            description = "36 kHz Philips RC5 Manchester-encoded diagnostic pulse train."
        )
    )
}
