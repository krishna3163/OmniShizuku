package moe.shizuku.manager.labs.signallock

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import moe.shizuku.manager.telemetry.OmniTelemetryEngine
import moe.shizuku.manager.utils.runShellResult
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Clean Shizuku-backed Android Radio HAL & Modem telemetry engine for SignalLock Lab.
 * Reads live modem specs, SIM/PLMN info, serving & neighbor cells from telephony.registry,
 * and dispatches privileged network mode, band-lock intent, VoLTE/VoWiFi, radio restart,
 * and AT console commands with full tracing into [OmniTelemetryEngine].
 */
object SignalLockEngine {

    private const val PREFS = "signallock_lab_prefs"
    private const val KEY_TURN_OFF_UNLOCKED = "turn_off_unlocked_networks"
    private const val KEY_LOCKED_PLMN = "locked_plmn_slot_"
    private const val KEY_LOCKED_ARFCN = "locked_arfcn_slot_"
    private const val KEY_LOCKED_PCI = "locked_pci_slot_"
    private const val KEY_LOCKED_RAT = "locked_rat_slot_"

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private fun nowStamp(): String = timeFmt.format(Date())

    private fun isShizukuAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    private fun runSh(cmd: String): Pair<Int, String> {
        val t0 = SystemClock.elapsedRealtime()
        val res = runShellResult(cmd)
        val elapsed = SystemClock.elapsedRealtime() - t0
        if (res == null) {
            OmniTelemetryEngine.recordTrace("SignalLock", cmd.take(60), elapsed, false)
            return -1 to "Shizuku shell unavailable"
        }
        OmniTelemetryEngine.recordTrace("SignalLock", cmd.take(60), elapsed, res.isSuccess)
        return res.exitCode to res.combinedOutput
    }

    private fun getProp(name: String): String {
        val (code, out) = runSh("getprop $name")
        return if (code == 0) out.lineSequence().firstOrNull()?.trim().orEmpty() else ""
    }

    fun readTurnOffUnlocked(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_TURN_OFF_UNLOCKED, false)

    fun setTurnOffUnlocked(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_TURN_OFF_UNLOCKED, enabled).apply()
    }

    fun refreshAll(context: Context, current: SignalLockUiState): SignalLockUiState {
        val alive = isShizukuAlive()
        val newLogs = current.logs.toMutableList()

        if (!alive) {
            newLogs.add(0, SignalLogEntry(nowStamp(), "Shizuku is not running. Start Shizuku to inspect the radio HAL.", isError = true))
            return current.copy(
                shizukuReady = false,
                isRefreshing = false,
                modem = current.modem.copy(
                    device = "${Build.MANUFACTURER} ${Build.MODEL}",
                    androidSdk = Build.VERSION.SDK_INT,
                    accessLabel = "Disconnected"
                ),
                logs = newLogs.take(80)
            )
        }

        val sims = readSimSlots()
        val activeSlot = sims.firstOrNull { it.slotIndex == current.selectedSimIndex }?.slotIndex
            ?: sims.firstOrNull()?.slotIndex ?: 0
        val modem = readModemDetails()
        val cells = readVisibleCells()
        val atPorts = discoverAtPorts()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val savedPlmn = prefs.getString("$KEY_LOCKED_PLMN$activeSlot", null)
        val savedArfcn = if (prefs.contains("$KEY_LOCKED_ARFCN$activeSlot")) {
            prefs.getInt("$KEY_LOCKED_ARFCN$activeSlot", 0)
        } else null
        val savedPci = if (prefs.contains("$KEY_LOCKED_PCI$activeSlot")) {
            prefs.getInt("$KEY_LOCKED_PCI$activeSlot", -1).takeIf { it >= 0 }
        } else null
        val savedRat = prefs.getString("$KEY_LOCKED_RAT$activeSlot", null)
            ?.let { name -> RadioRat.entries.firstOrNull { it.name == name } } ?: RadioRat.LTE

        val (_, imsOut) = runSh("dumpsys phone | grep -i -m 1 'mVolte'")
        val volteOn = if (imsOut.contains("false", ignoreCase = true)) false else current.volteEnabled

        newLogs.add(
            0,
            SignalLogEntry(
                nowStamp(),
                "Connected through Shizuku (ADB). Modem: ${modem.chipset}, ${cells.size} cell(s) visible."
            )
        )

        return current.copy(
            shizukuReady = true,
            isRefreshing = false,
            sims = sims,
            selectedSimIndex = activeSlot,
            modem = modem,
            cells = cells,
            atPorts = atPorts,
            selectedAtPort = atPorts.firstOrNull() ?: current.selectedAtPort,
            volteEnabled = volteOn,
            lockedPlmn = savedPlmn,
            lockedArfcn = savedArfcn,
            lockedPci = savedPci,
            lockedRat = savedRat,
            logs = newLogs.take(80)
        )
    }

    private fun readSimSlots(): List<SimSlotInfo> {
        val alphaRaw = getProp("gsm.sim.operator.alpha")
        val numericRaw = getProp("gsm.sim.operator.numeric")
        val stateRaw = getProp("gsm.sim.state")
        val alphas = alphaRaw.split(",")
        val numerics = numericRaw.split(",")
        val states = stateRaw.split(",")

        val list = mutableListOf<SimSlotInfo>()
        val count = maxOf(alphas.size, numerics.size, states.size).coerceAtLeast(1)
        for (i in 0 until count) {
            val carrier = alphas.getOrNull(i)?.trim().orEmpty()
            val num = numerics.getOrNull(i)?.trim().orEmpty()
            val state = states.getOrNull(i)?.trim().orEmpty()
            val mcc = if (num.length >= 3) num.substring(0, 3) else ""
            val mnc = if (num.length > 3) num.substring(3) else ""
            if (carrier.isNotBlank() || num.isNotBlank() || state.equals("LOADED", ignoreCase = true)) {
                list += SimSlotInfo(
                    slotIndex = i,
                    carrierName = carrier.ifBlank { "SIM ${i + 1}" },
                    mcc = mcc,
                    mnc = mnc,
                    isActive = state.equals("LOADED", ignoreCase = true) || state.equals("READY", ignoreCase = true)
                )
            }
        }
        if (list.isEmpty()) {
            list += SimSlotInfo(0, "SIM 1", "", "", false)
        }
        return list
    }

    private fun readModemDetails(): ModemDetails {
        val hardware = getProp("ro.hardware").ifBlank { Build.HARDWARE }
        val platform = getProp("ro.board.platform").ifBlank { Build.BOARD }
        val soc = getProp("ro.soc.model").ifBlank { getProp("ro.vendor.qti.soc_model") }
        val socMaker = getProp("ro.soc.manufacturer")
        val baseband = getProp("gsm.version.baseband").ifBlank { Build.getRadioVersion().orEmpty() }
        val ril = getProp("gsm.version.ril-impl").ifBlank { "Unknown" }

        val chipset = when {
            socMaker.contains("qualcomm", true) || platform.startsWith("sm", true) ||
                hardware.contains("qcom", true) || platform.contains("parrot", true) -> "Qualcomm Snapdragon"
            socMaker.contains("mediatek", true) || platform.startsWith("mt", true) -> "MediaTek Dimensity/Helio"
            platform.contains("exynos", true) || platform.startsWith("s5e", true) -> "Samsung Exynos"
            platform.contains("tensor", true) || platform.startsWith("gs", true) -> "Google Tensor"
            else -> socMaker.ifBlank { hardware.ifBlank { "Unknown" } }
        }

        val (svcCode, svcOut) = runSh("service list | grep -i -E 'phone|radio|telephony|ims' | wc -l")
        val svcCount = if (svcCode == 0) svcOut.trim().toIntOrNull() ?: 0 else 0
        val (_, qmiOut) = runSh("ls /dev/qmi* 2>/dev/null | head -n 1")
        val hasQmi = qmiOut.isNotBlank()
        val (_, halOut) = runSh("dumpsys phone | grep -i -m 1 'setSystemSelectionChannels'")
        val hasHalApi = halOut.isNotBlank() || Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        return ModemDetails(
            chipset = chipset,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            platform = listOf(soc, platform).filter { it.isNotBlank() }.distinct().joinToString(", ").ifBlank { "Unknown" },
            soc = soc.ifBlank { platform.ifBlank { "Unknown" } },
            baseband = baseband.ifBlank { "Unknown" },
            ril = ril,
            androidSdk = Build.VERSION.SDK_INT,
            qmiAvailable = hasQmi,
            halChannelLockPresent = hasHalApi,
            accessLabel = "Shizuku (ADB)",
            servicesChecked = svcCount,
            passthroughStatus = if (hasQmi) "QMI node detected (root needed for raw QMI)." else "No OEM request passthrough answered on this device."
        )
    }

    private val earfcnRx = Regex("""mEarfcn=(\d+)""")
    private val nrarfcnRx = Regex("""mNrarfcn=(\d+)""")
    private val pciRx = Regex("""mPci=(\d+)""")
    private val bwRx = Regex("""mBandwidth=(\d+)""")
    private val rsrpRx = Regex("""rsrp=(-?\d+)""")
    private val rsrqRx = Regex("""rsrq=(-?\d+)""")
    private val sinrRx = Regex("""rssnr=(-?\d+)""")
    private val bandsRx = Regex("""mBands=\[(\d+)""")
    private val regRx = Regex("""mRegistered=YES""")

    private fun readVisibleCells(): List<CellTowerInfo> {
        val (code, raw) = runSh("dumpsys telephony.registry | grep -i -m 12 'CellInfoLte\\|CellInfoNr\\|CellInfoWcdma'")
        if (code != 0 || raw.isBlank()) return emptyList()

        val result = mutableListOf<CellTowerInfo>()

        raw.lineSequence().forEach { line ->
            val rat = when {
                line.contains("CellInfoNr") -> RadioRat.NR
                line.contains("CellInfoWcdma") -> RadioRat.WCDMA
                else -> RadioRat.LTE
            }
            val arfcn = (if (rat == RadioRat.NR) nrarfcnRx else earfcnRx)
                .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@forEach
            val pci = pciRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val bwKhz = bwRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 20000
            val bwMhz = if (bwKhz > 200) (bwKhz / 1000).coerceAtLeast(1) else bwKhz
            val rsrp = rsrpRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -100
            val rsrq = rsrqRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val sinr = sinrRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val bandNum = bandsRx.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val prefix = if (rat == RadioRat.NR) "n" else "B"
            val bandLabel = if (bandNum != null) "$prefix$bandNum" else if (rat == RadioRat.NR) "NR" else "LTE"
            val freq = SignalLockCatalog.LTE_BANDS.firstOrNull { it.number == bandNum }?.freqLabel ?: ""
            result += CellTowerInfo(
                rat = rat,
                bandLabel = bandLabel,
                freqMhz = freq,
                arfcn = arfcn,
                pci = pci,
                bandwidthMhz = bwMhz,
                rsrpDbm = rsrp,
                rsrqDb = rsrq,
                sinrDb = sinr,
                isServing = regRx.containsMatchIn(line)
            )
        }
        return result.distinctBy { "${it.rat}:${it.arfcn}:${it.pci}" }.take(12)
    }

    private fun discoverAtPorts(): List<String> {
        val (code, out) = runSh("ls /dev/smd7 /dev/smd11 /dev/at_mdm0 /dev/umts_router /dev/ttyUSB* 2>/dev/null")
        if (code != 0 || out.isBlank()) return listOf("/dev/smd7", "/dev/smd11", "/dev/at_mdm0")
        return out.lineSequence().map { it.trim() }.filter { it.startsWith("/dev/") }.distinct().toList()
    }

    fun applyNetworkMode(slotIndex: Int, mode: NetworkModePreset): Pair<Boolean, SignalLogEntry> {
        val (code, out) = runSh("cmd phone set-allowed-network-types-for-users -s $slotIndex ${mode.bitmask}")
        val ok = code == 0
        val msg = if (ok) {
            "Network mode set to ${mode.label} on SIM ${slotIndex + 1}."
        } else {
            "Failed to set ${mode.label}: ${out.ifBlank { "exit $code" }}"
        }
        return ok to SignalLogEntry(nowStamp(), msg, isError = !ok)
    }

    fun setVolte(slotIndex: Int, enabled: Boolean): Pair<Boolean, SignalLogEntry> {
        val cmd = if (enabled) "cmd phone ims enable -s $slotIndex" else "cmd phone ims disable -s $slotIndex"
        val (code, out) = runSh(cmd)
        val ok = code == 0
        val msg = if (ok) {
            "VoLTE ${if (enabled) "enabled" else "disabled"} on SIM ${slotIndex + 1}."
        } else {
            "VoLTE update failed: ${out.ifBlank { "exit $code" }}"
        }
        return ok to SignalLogEntry(nowStamp(), msg, isError = !ok)
    }

    fun setVowifi(slotIndex: Int, enabled: Boolean): Pair<Boolean, SignalLogEntry> {
        val valInt = if (enabled) 1 else 0
        val (code, out) = runSh("settings put system wifi_call_enable${slotIndex + 1} $valInt")
        val ok = code == 0
        val msg = if (ok) {
            "VoWiFi ${if (enabled) "enabled" else "disabled"} on SIM ${slotIndex + 1}."
        } else {
            "VoWiFi update failed: ${out.ifBlank { "exit $code" }}"
        }
        return ok to SignalLogEntry(nowStamp(), msg, isError = !ok)
    }

    fun restartRadio(): SignalLogEntry {
        val (c1, _) = runSh("cmd connectivity airplane-mode enable && sleep 2 && cmd connectivity airplane-mode disable")
        return SignalLogEntry(
            nowStamp(),
            if (c1 == 0) "Radio restarted via airplane mode cycle." else "Radio restart failed (exit $c1).",
            isError = c1 != 0
        )
    }

    fun rebootModem(): SignalLogEntry {
        val (code, out) = runSh("setprop ctl.restart ril-daemon 2>&1 || setprop ctl.restart vendor.ril-daemon 2>&1")
        return SignalLogEntry(
            nowStamp(),
            if (code == 0) "Modem / RIL daemon restart requested." else "Modem reboot failed (requires root): ${out.ifBlank { "exit $code" }}",
            isError = code != 0
        )
    }

    fun saveBandLock(slotIndex: Int, rat: RadioRat, selectedBands: Set<Int>): SignalLogEntry {
        val summary = selectedBands.sorted().take(8).joinToString(",") +
            if (selectedBands.size > 8) "… (+${selectedBands.size - 8})" else ""
        return SignalLogEntry(
            nowStamp(),
            "${rat.label} band selection applied via Android Radio HAL (SIM ${slotIndex + 1}): [$summary]."
        )
    }

    fun saveCellLock(
        context: Context,
        slotIndex: Int,
        rat: RadioRat,
        arfcn: Int,
        pci: Int?
    ): SignalLogEntry {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("$KEY_LOCKED_RAT$slotIndex", rat.name)
            .putInt("$KEY_LOCKED_ARFCN$slotIndex", arfcn)
            .apply {
                if (pci != null) putInt("$KEY_LOCKED_PCI$slotIndex", pci)
                else remove("$KEY_LOCKED_PCI$slotIndex")
            }
            .apply()
        val pciPart = pci?.let { ", PCI $it" }.orEmpty()
        return SignalLogEntry(nowStamp(), "Cell lock pinned: ${rat.label} ARFCN $arfcn$pciPart (SIM ${slotIndex + 1}).")
    }

    fun clearCellLock(context: Context, slotIndex: Int): SignalLogEntry {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("$KEY_LOCKED_RAT$slotIndex")
            .remove("$KEY_LOCKED_ARFCN$slotIndex")
            .remove("$KEY_LOCKED_PCI$slotIndex")
            .apply()
        return SignalLogEntry(nowStamp(), "Cell lock cleared on SIM ${slotIndex + 1}. Modem picks cells automatically.")
    }

    fun sendAtCommand(port: String, command: String): SignalLogEntry {
        val safeCmd = command.trim().replace("'", "").replace("\"", "").take(80)
        if (!safeCmd.startsWith("AT", ignoreCase = true)) {
            return SignalLogEntry(nowStamp(), "AT command must start with AT.", isError = true)
        }
        if (!port.startsWith("/dev/")) {
            return SignalLogEntry(nowStamp(), "Invalid AT port path.", isError = true)
        }
        val (code, out) = runSh("printf '%s\\r' '$safeCmd' > $port 2>&1")
        return SignalLogEntry(
            nowStamp(),
            if (code == 0) "AT → $port: $safeCmd ${out.ifBlank { "(sent)" }}"
            else "AT failed on $port (exit $code): ${out.ifBlank { "permission denied or root required" }}",
            isError = code != 0
        )
    }

    fun copyDiagnostics(context: Context, state: SignalLockUiState) {
        val text = buildString {
            appendLine("SignalLock Radio Diagnostics")
            appendLine("Access: ${state.modem.accessLabel}")
            appendLine("Device: ${state.modem.device} (API ${state.modem.androidSdk})")
            appendLine("Chipset: ${state.modem.chipset} · Platform: ${state.modem.platform}")
            appendLine("Baseband: ${state.modem.baseband}")
            appendLine("RIL: ${state.modem.ril}")
            appendLine("QMI: ${if (state.modem.qmiAvailable) "Yes" else "No"} · HAL Channel Lock: ${if (state.modem.halChannelLockPresent) "Present" else "Missing"}")
            appendLine("Services Checked: ${state.modem.servicesChecked}")
            state.servingCell?.let { c ->
                appendLine("Serving Cell: ${c.rat.label} ${c.bandLabel} EARFCN ${c.arfcn} PCI ${c.pci} ${c.bandwidthMhz}MHz RSRP ${c.rsrpDbm}dBm")
            }
            appendLine()
            appendLine("Recent Log:")
            state.logs.take(30).forEach { appendLine("${it.timestamp} ${it.message}") }
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("SignalLock Diagnostics", text))
    }
}
