package moe.shizuku.manager.labs.toolkit.ble

/**
 * Pure-Kotlin hex parser/formatter with strict bounds checking for BLE manufacturer payloads.
 */
object BleHexCodec {

    private const val MAX_MANUFACTURER_PAYLOAD_BYTES = 24

    fun parseHexBytes(
        input: String,
        maxBytes: Int = MAX_MANUFACTURER_PAYLOAD_BYTES
    ): Result<ByteArray> {
        val cleaned = input.filterNot { it.isWhitespace() || it == ':' || it == '-' }
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Payload cannot be empty."))
        }
        if (cleaned.length % 2 != 0) {
            return Result.failure(IllegalArgumentException("Hex payload must contain an even number of characters."))
        }
        val byteCount = cleaned.length / 2
        if (byteCount > maxBytes) {
            return Result.failure(IllegalArgumentException("Payload exceeds the $maxBytes-byte BLE advertising limit."))
        }

        val out = ByteArray(byteCount)
        for (i in 0 until byteCount) {
            val hi = cleaned[i * 2].digitToIntOrNull(16)
                ?: return Result.failure(IllegalArgumentException("Invalid hex character at index ${i * 2}."))
            val lo = cleaned[i * 2 + 1].digitToIntOrNull(16)
                ?: return Result.failure(IllegalArgumentException("Invalid hex character at index ${i * 2 + 1}."))
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return Result.success(out)
    }

    fun formatHex(bytes: ByteArray): String =
        bytes.joinToString(separator = " ") { b ->
            "%02X".format(b.toInt() and 0xFF)
        }
}
