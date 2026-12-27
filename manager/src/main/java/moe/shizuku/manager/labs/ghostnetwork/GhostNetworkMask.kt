// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

/**
 * Helpers for the allowed-network-types bitmask used by
 * `cmd phone get/set-allowed-network-types-for-users`.
 */
object GhostNetworkMask {

    const val LTE_ONLY = "01000001000000000000"
    const val FALLBACK_ALL = "11001111101111111111"

    private const val MASK_LENGTH = 20
    private val BINARY_PATTERN = Regex("(?<![0-9])[01]{16,32}(?![0-9])")
    private val HEX_PATTERN = Regex("0[xX]([0-9a-fA-F]{1,16})\\b")
    private val DECIMAL_MASK_PATTERN = Regex("(?:bitmask|mask|types|allowed)[\\s:=]+(\\d{4,10})\\b", RegexOption.IGNORE_CASE)

    private val TYPE_TO_LABEL: Map<Int, String> = linkedMapOf(
        1 to "GPRS",
        2 to "EDGE",
        3 to "UMTS",
        4 to "CDMA",
        5 to "EvDo-0",
        6 to "EvDo-A",
        7 to "1xRTT",
        8 to "HSDPA",
        9 to "HSUPA",
        10 to "HSPA",
        11 to "iDEN",
        12 to "EvDo-B",
        13 to "LTE",
        14 to "eHRPD",
        15 to "HSPA+",
        16 to "GSM",
        17 to "TD_SCDMA",
        18 to "IWLAN",
        19 to "LTE-CA",
        20 to "NR"
    )

    private val NETWORK_TYPE_BY_NAME: Map<String, Int> = mapOf(
        "GPRS" to 1,
        "EDGE" to 2,
        "UMTS" to 3,
        "CDMA" to 4,
        "CDMA - EvDo rev. 0" to 5,
        "CDMA - EvDo rev. A" to 6,
        "CDMA - 1xRTT" to 7,
        "HSDPA" to 8,
        "HSUPA" to 9,
        "HSPA" to 10,
        "iDEN" to 11,
        "CDMA - EvDo rev. B" to 12,
        "LTE" to 13,
        "CDMA - eHRPD" to 14,
        "HSPA+" to 15,
        "GSM" to 16,
        "TD_SCDMA" to 17,
        "IWLAN" to 18,
        "LTE_CA" to 19,
        "NR" to 20
    ).mapKeys { (name, _) -> name.lowercase() }

    private val LEGACY_TYPES = setOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 14, 15, 16, 17)

    fun parse(output: String): String? {
        BINARY_PATTERN.findAll(output).lastOrNull()?.let { return it.value }
        HEX_PATTERN.findAll(output).lastOrNull()?.let { match ->
            val value = match.groupValues[1].toLongOrNull(radix = 16)
            if (value != null && value > 0L) {
                return java.lang.Long.toBinaryString(value).padStart(MASK_LENGTH, '0')
            }
        }
        DECIMAL_MASK_PATTERN.findAll(output).lastOrNull()?.let { match ->
            val value = match.groupValues[1].toLongOrNull(radix = 10)
            if (value != null && value > 0L) {
                return java.lang.Long.toBinaryString(value).padStart(MASK_LENGTH, '0')
            }
        }
        val types = output.lineSequence()
            .flatMap { line -> line.split('|', ',').asSequence() }
            .mapNotNull { token -> NETWORK_TYPE_BY_NAME[token.trim().lowercase()] }
            .toSet()
        return if (types.isEmpty()) null else fromTypes(types)
    }

    fun fromTypes(types: Set<Int>): String {
        val value = types.fold(0L) { acc, type -> acc or (1L shl (type - 1)) }
        return java.lang.Long.toBinaryString(value).padStart(MASK_LENGTH, '0')
    }

    fun toTypes(mask: String): Set<Int> {
        val value = mask.toLongOrNull(radix = 2) ?: return emptySet()
        return (1..63).filter { type -> value and (1L shl (type - 1)) != 0L }.toSet()
    }

    fun blocksLegacyVoice(mask: String): Boolean {
        val types = toTypes(mask)
        return types.isNotEmpty() && types.none { it in LEGACY_TYPES }
    }

    fun readableLabels(mask: String): String {
        val types = toTypes(mask)
        if (types.isEmpty()) return "Unknown"
        return types.sorted().mapNotNull { TYPE_TO_LABEL[it] }.joinToString(" · ")
    }
}
