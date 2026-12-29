package moe.shizuku.manager.labs.toolkit.ir

/**
 * Pure-Kotlin, bounds-checked IR pulse/space encoder and parser.
 */
object IrPatternCodec {

    const val MIN_CARRIER_HZ = 20_000
    const val MAX_CARRIER_HZ = 100_000
    const val MIN_PULSE_US = 10
    const val MAX_PULSE_US = 100_000
    const val MAX_PATTERN_ENTRIES = 512
    const val MAX_TOTAL_DURATION_US = 2_000_000L

    const val RC5_MAX_ADDRESS = 0x1F
    const val RC5_MAX_COMMAND = 0x3F

    private const val NEC_HEADER_MARK_US = 9_000
    private const val NEC_HEADER_SPACE_US = 4_500
    private const val NEC_BIT_MARK_US = 562
    private const val NEC_ZERO_SPACE_US = 562
    private const val NEC_ONE_SPACE_US = 1_687

    private const val RC5_HALF_BIT_US = 889
    private val HEX_BYTE_REGEX = Regex("^[0-9A-Fa-f]{1,2}$")

    fun isValidCarrierHz(carrierHz: Int): Boolean =
        carrierHz in MIN_CARRIER_HZ..MAX_CARRIER_HZ

    /**
     * Encodes an 8-bit standard NEC frame (address, ~address, command, ~command), LSB-first.
     */
    fun encodeNec(address: Int, command: Int): IntArray {
        val addr = address and 0xFF
        val cmd = command and 0xFF
        val bytes = intArrayOf(addr, addr.inv() and 0xFF, cmd, cmd.inv() and 0xFF)
        val pulses = IntArray(2 + 32 * 2 + 1)
        var index = 0
        pulses[index++] = NEC_HEADER_MARK_US
        pulses[index++] = NEC_HEADER_SPACE_US
        for (byte in bytes) {
            for (bit in 0 until 8) {
                val isOne = ((byte shr bit) and 1) == 1
                pulses[index++] = NEC_BIT_MARK_US
                pulses[index++] = if (isOne) NEC_ONE_SPACE_US else NEC_ZERO_SPACE_US
            }
        }
        pulses[index] = NEC_BIT_MARK_US
        return pulses
    }

    /**
     * Encodes a 14-bit Philips RC5 Manchester frame (start, start, toggle, 5-bit address, 6-bit command).
     * Adjacent identical half-bit levels are merged into pulse/space durations starting with a mark.
     */
    fun encodeRc5(address: Int, command: Int, toggle: Boolean = false): IntArray {
        require(address in 0..RC5_MAX_ADDRESS) {
            "RC5 address must be between 0x00 and 0x%02X.".format(RC5_MAX_ADDRESS)
        }
        require(command in 0..RC5_MAX_COMMAND) {
            "RC5 command must be between 0x00 and 0x%02X.".format(RC5_MAX_COMMAND)
        }
        val toggleBit = if (toggle) 1 else 0
        val frame = (0b11 shl 12) or (toggleBit shl 11) or (address shl 6) or command

        // Build sequence of half-bit levels: true = mark (IR on), false = space (IR off).
        // RC5 convention: bit 1 = space->mark, bit 0 = mark->space.
        val levels = ArrayList<Boolean>(28)
        for (shift in 13 downTo 0) {
            val isOne = ((frame shr shift) and 1) == 1
            if (isOne) {
                levels.add(false)
                levels.add(true)
            } else {
                levels.add(true)
                levels.add(false)
            }
        }

        // Drop leading space so the pulse array always begins with a mark for ConsumerIrManager.
        val firstMarkIndex = levels.indexOf(true)
        if (firstMarkIndex < 0) return intArrayOf()

        val durations = ArrayList<Int>(28)
        var currentLevel = true
        var runLength = 0
        for (i in firstMarkIndex until levels.size) {
            val level = levels[i]
            if (level == currentLevel) {
                runLength += 1
            } else {
                durations.add(runLength * RC5_HALF_BIT_US)
                currentLevel = level
                runLength = 1
            }
        }
        if (runLength > 0) {
            durations.add(runLength * RC5_HALF_BIT_US)
        }
        return durations.toIntArray()
    }

    /**
     * Parses a comma- or whitespace-separated list of microsecond pulse/space durations.
     */
    fun parseRawPattern(
        input: String,
        maxEntries: Int = MAX_PATTERN_ENTRIES
    ): Result<IntArray> {
        val tokens = input.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pattern cannot be empty."))
        }
        if (tokens.size > maxEntries) {
            return Result.failure(IllegalArgumentException("Pattern exceeds max $maxEntries entries."))
        }

        val out = IntArray(tokens.size)
        var totalDuration = 0L
        for (i in tokens.indices) {
            val value = tokens[i].toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid integer '${tokens[i]}'."))
            if (value < MIN_PULSE_US || value > MAX_PULSE_US) {
                return Result.failure(
                    IllegalArgumentException("Pulse #$i ($value us) must be between $MIN_PULSE_US and $MAX_PULSE_US us.")
                )
            }
            totalDuration += value
            if (totalDuration > MAX_TOTAL_DURATION_US) {
                return Result.failure(
                    IllegalArgumentException("Total frame duration exceeds ${MAX_TOTAL_DURATION_US / 1000} ms limit.")
                )
            }
            out[i] = value
        }
        return Result.success(out)
    }

    fun formatPattern(patternUs: IntArray): String =
        patternUs.joinToString(separator = ", ")

    fun parseHexByte(input: String): Result<Int> {
        val cleaned = input.trim().removePrefix("0x").removePrefix("0X")
        if (!HEX_BYTE_REGEX.matches(cleaned)) {
            return Result.failure(IllegalArgumentException("Enter 1-2 hex digits (00-FF)."))
        }
        return Result.success(cleaned.toInt(16))
    }
}
