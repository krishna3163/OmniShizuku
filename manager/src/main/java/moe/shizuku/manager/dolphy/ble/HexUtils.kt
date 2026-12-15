package moe.shizuku.manager.dolphy.ble

/** Small helpers for hex input from the UI. */
object HexUtils {

    private val WHITESPACE = Regex("\\s+")
    private val HEX_ONLY = Regex("^[0-9a-fA-F]+$")

    /** Parses "0x0a ff", "0AFF" or "a b" into bytes. Throws on bad input. */
    fun hexToByteArray(input: String): ByteArray {
        val clean = input
            .trim()
            .removePrefix("0x")
            .removePrefix("0X")
            .replace(WHITESPACE, "")

        require(clean.isNotEmpty()) { "Hex payload is empty" }
        require(clean.length % 2 == 0) { "Hex payload must contain an even number of digits" }
        require(clean.matches(HEX_ONLY)) { "Hex payload contains a non-hex character" }

        return ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    /** Parses a Bluetooth company identifier such as "0x004C". */
    fun parseCompanyCode(input: String): Int {
        val clean = input
            .trim()
            .removePrefix("0x")
            .removePrefix("0X")

        require(clean.isNotEmpty()) { "Company code is required" }
        require(clean.matches(HEX_ONLY)) { "Company code must be hexadecimal" }
        require(clean.length <= 8) { "Company code is too large" }

        return clean.toLong(16).toInt()
    }
}
