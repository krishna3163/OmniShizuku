package moe.shizuku.manager.labs.signallock

/**
 * Clean data models for SignalLock — OmniShizuku's Android Radio HAL & Modem Lock Lab.
 */
enum class SignalLockTab(val label: String) {
    HOME("Home"),
    BANDS("Bands"),
    CELL_LOCK("Cell lock"),
    TOOLS("Tools"),
    SETTINGS("Settings")
}

enum class RadioRat(val label: String, val badge: String, val ranCode: Int) {
    LTE("4G LTE", "4G", 3),
    NR("5G NR", "5G", 6),
    WCDMA("3G WCDMA", "3G", 2),
    GSM("2G GSM", "2G", 1)
}

enum class NetworkModePreset(val label: String, val bitmask: String) {
    AUTO("Auto", "11001111101111111111"),
    NR_AND_LTE("5G and 4G", "11000001000000000000"),
    NR_ONLY("5G only", "10000000000000000000"),
    LTE_ONLY("4G only", "01000001000000000000"),
    NO_NR("No 5G", "01001111101111111111"),
    WCDMA_ONLY("3G only", "00000000001110000000"),
    GSM_ONLY("2G only", "00000000000000000111")
}

data class BandSpec(
    val number: Int,
    val label: String,
    val freqLabel: String
)

data class SimSlotInfo(
    val slotIndex: Int,
    val carrierName: String,
    val mcc: String,
    val mnc: String,
    val isActive: Boolean
) {
    val plmn: String get() = listOf(mcc, mnc).filter { it.isNotBlank() }.joinToString(" ")
}

data class CellTowerInfo(
    val rat: RadioRat,
    val bandLabel: String,
    val freqMhz: String,
    val arfcn: Int,
    val pci: Int,
    val bandwidthMhz: Int,
    val rsrpDbm: Int,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null,
    val isServing: Boolean = false
)

data class ModemDetails(
    val chipset: String = "Unknown",
    val device: String = "Unknown",
    val platform: String = "Unknown",
    val soc: String = "Unknown",
    val baseband: String = "Unknown",
    val ril: String = "Unknown",
    val androidSdk: Int = 0,
    val qmiAvailable: Boolean = false,
    val halChannelLockPresent: Boolean = false,
    val accessLabel: String = "Shizuku (ADB)",
    val servicesChecked: Int = 0,
    val passthroughStatus: String = "No OEM request passthrough answered on this device."
)

data class SignalLogEntry(
    val timestamp: String,
    val message: String,
    val isError: Boolean = false
)

data class SignalLockUiState(
    val selectedTab: SignalLockTab = SignalLockTab.HOME,
    val sims: List<SimSlotInfo> = emptyList(),
    val selectedSimIndex: Int = 0,
    val shizukuReady: Boolean = false,
    val isRefreshing: Boolean = false,
    val activeMode: NetworkModePreset = NetworkModePreset.AUTO,
    val volteEnabled: Boolean = true,
    val vowifiEnabled: Boolean = false,
    val turnOffUnlockedNetworks: Boolean = false,
    val selectedLteBands: Set<Int> = SignalLockCatalog.LTE_BANDS.map { it.number }.toSet(),
    val selectedNrBands: Set<Int> = SignalLockCatalog.NR_BANDS.map { it.number }.toSet(),
    val selectedWcdmaBands: Set<Int> = SignalLockCatalog.WCDMA_BANDS.map { it.number }.toSet(),
    val selectedGsmBands: Set<Int> = SignalLockCatalog.GSM_BANDS.map { it.number }.toSet(),
    val lockedRats: Set<RadioRat> = emptySet(),
    val lockedPlmn: String? = null,
    val lockedArfcn: Int? = null,
    val lockedPci: Int? = null,
    val lockedRat: RadioRat = RadioRat.LTE,
    val cells: List<CellTowerInfo> = emptyList(),
    val modem: ModemDetails = ModemDetails(),
    val atPorts: List<String> = emptyList(),
    val selectedAtPort: String = "/dev/smd7",
    val logs: List<SignalLogEntry> = emptyList(),
    val statusBanner: String? = null
) {
    val activeSim: SimSlotInfo?
        get() = sims.firstOrNull { it.slotIndex == selectedSimIndex } ?: sims.firstOrNull()

    val servingCell: CellTowerInfo?
        get() = cells.firstOrNull { it.isServing } ?: cells.firstOrNull()

    val isAnythingPinned: Boolean
        get() = lockedRats.isNotEmpty() || lockedArfcn != null || lockedPlmn != null
}

object SignalLockCatalog {
    val LTE_BANDS: List<BandSpec> = listOf(
        BandSpec(1, "B1", "2100"), BandSpec(2, "B2", "1900"), BandSpec(3, "B3", "1800"), BandSpec(4, "B4", "1700"),
        BandSpec(5, "B5", "850"), BandSpec(7, "B7", "2600"), BandSpec(8, "B8", "900"), BandSpec(11, "B11", "1500"),
        BandSpec(12, "B12", "700"), BandSpec(13, "B13", "700"), BandSpec(14, "B14", "700"), BandSpec(17, "B17", "700"),
        BandSpec(18, "B18", "800"), BandSpec(19, "B19", "800"), BandSpec(20, "B20", "800"), BandSpec(21, "B21", "1500"),
        BandSpec(25, "B25", "1900"), BandSpec(26, "B26", "850"), BandSpec(28, "B28", "700"), BandSpec(29, "B29", "700"),
        BandSpec(30, "B30", "2300"), BandSpec(31, "B31", "450"), BandSpec(32, "B32", "1500"), BandSpec(34, "B34", "2000"),
        BandSpec(38, "B38", "2600"), BandSpec(39, "B39", "1900"), BandSpec(40, "B40", "2300"), BandSpec(41, "B41", "2500"),
        BandSpec(42, "B42", "3500"), BandSpec(43, "B43", "3700"), BandSpec(46, "B46", "5 GHz"), BandSpec(48, "B48", "3600"),
        BandSpec(66, "B66", "1700"), BandSpec(67, "B67", "700"), BandSpec(68, "B68", "700"), BandSpec(70, "B70", "2000"),
        BandSpec(71, "B71", "600"), BandSpec(72, "B72", "450"), BandSpec(73, "B73", "450"), BandSpec(74, "B74", "1500"),
        BandSpec(85, "B85", "700"), BandSpec(87, "B87", "410"), BandSpec(88, "B88", "410"), BandSpec(103, "B103", "700"),
        BandSpec(106, "B106", "900")
    )

    val NR_BANDS: List<BandSpec> = listOf(
        BandSpec(1, "n1", "2100"), BandSpec(2, "n2", "1900"), BandSpec(3, "n3", "1800"), BandSpec(5, "n5", "850"),
        BandSpec(7, "n7", "2600"), BandSpec(8, "n8", "900"), BandSpec(12, "n12", "700"), BandSpec(13, "n13", "700"),
        BandSpec(14, "n14", "700"), BandSpec(18, "n18", "800"), BandSpec(20, "n20", "800"), BandSpec(24, "n24", "1500"),
        BandSpec(25, "n25", "1900"), BandSpec(26, "n26", "850"), BandSpec(28, "n28", "700"), BandSpec(29, "n29", "700"),
        BandSpec(30, "n30", "2300"), BandSpec(34, "n34", "2000"), BandSpec(38, "n38", "2600"), BandSpec(39, "n39", "1900"),
        BandSpec(40, "n40", "2300"), BandSpec(41, "n41", "2500"), BandSpec(46, "n46", "5 GHz"), BandSpec(47, "n47", "5.9 GHz"),
        BandSpec(48, "n48", "3600"), BandSpec(50, "n50", "1500"), BandSpec(51, "n51", "1500"), BandSpec(53, "n53", "2500"),
        BandSpec(65, "n65", "2100"), BandSpec(66, "n66", "1700"), BandSpec(67, "n67", "700"), BandSpec(70, "n70", "2000"),
        BandSpec(71, "n71", "600"), BandSpec(74, "n74", "1500"), BandSpec(75, "n75", "1500"), BandSpec(76, "n76", "1500"),
        BandSpec(77, "n77", "3700"), BandSpec(78, "n78", "3500"), BandSpec(79, "n79", "4700"), BandSpec(85, "n85", "700"),
        BandSpec(90, "n90", "2500"), BandSpec(91, "n91", "1500"), BandSpec(92, "n92", "1500"), BandSpec(93, "n93", "1500"),
        BandSpec(94, "n94", "1500"), BandSpec(96, "n96", "6 GHz"), BandSpec(100, "n100", "900"), BandSpec(101, "n101", "1900"),
        BandSpec(102, "n102", "6 GHz"), BandSpec(104, "n104", "6.4 GHz"), BandSpec(105, "n105", "600"), BandSpec(106, "n106", "900"),
        BandSpec(257, "n257", "28 GHz"), BandSpec(258, "n258", "26 GHz"), BandSpec(259, "n259", "41 GHz"), BandSpec(260, "n260", "39 GHz"),
        BandSpec(261, "n261", "28 GHz"), BandSpec(262, "n262", "47 GHz")
    )

    val WCDMA_BANDS: List<BandSpec> = listOf(
        BandSpec(1, "B1", "2100"), BandSpec(2, "B2", "1900"), BandSpec(3, "B3", "1800"), BandSpec(4, "B4", "1700"),
        BandSpec(5, "B5", "850"), BandSpec(6, "B6", "800"), BandSpec(7, "B7", "2600"), BandSpec(8, "B8", "900"),
        BandSpec(9, "B9", "1800"), BandSpec(10, "B10", "1700"), BandSpec(11, "B11", "1500"), BandSpec(12, "B12", "700"),
        BandSpec(13, "B13", "700"), BandSpec(14, "B14", "700"), BandSpec(19, "B19", "800")
    )

    val GSM_BANDS: List<BandSpec> = listOf(
        BandSpec(850, "850", "850"),
        BandSpec(900, "900", "900"),
        BandSpec(1800, "1800", "1800"),
        BandSpec(1900, "1900", "1900")
    )

    val AT_QUICK_COMMANDS: List<String> = listOf(
        "ATI",
        "AT+EPBSE?",
        "AT+EPBSEH?",
        "AT+EMM=?",
        "AT+CSQ",
        "AT+COPS?"
    )
}
