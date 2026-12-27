// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

import moe.shizuku.manager.ai.diagnostics.DiagnosticModule
import moe.shizuku.manager.ai.diagnostics.OmniErrorCollector

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GhostShellResult(
    val command: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val status: GhostExecutionStatus = if (exitCode == 0) GhostExecutionStatus.SUCCESS else GhostExecutionStatus.COMMAND_FAILED
) {
    val isSuccess: Boolean get() = status == GhostExecutionStatus.SUCCESS && exitCode == 0
}

data class GhostCommandPreset(
    val id: String,
    val title: String,
    val description: String,
    val onCommands: List<String>,
    val offCommands: List<String>,
    val maskCaptureCommand: String?,
    val isBuiltIn: Boolean = true
)

enum class GhostSimSlotMode(val slots: List<Int>, val label: String) {
    ALL(listOf(0, 1), "All SIMs"),
    SIM_1(listOf(0), "SIM 1"),
    SIM_2(listOf(1), "SIM 2");

    companion object {
        fun fromStorage(value: String?): GhostSimSlotMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ALL
    }
}

data class GhostSimCardInfo(
    val slot: Int,
    val carrier: String?,
    val isEmpty: Boolean
) {
    val displayName: String
        get() = carrier?.takeIf { it.isNotBlank() } ?: "SIM ${slot + 1}"
}

data class GhostCommandLogItem(
    val timestampMs: Long,
    val command: String,
    val output: String,
    val exitCode: Int
)

data class GhostSlotDiagnostic(
    val slot: Int,
    val carrierName: String,
    val networkMask: String?,
    val boundImsPackages: List<String>
) {
    val blocksLegacyVoice: Boolean? get() = networkMask?.let(GhostNetworkMask::blocksLegacyVoice)
}

data class GhostDiagnosticsReport(
    val slots: List<GhostSlotDiagnostic>,
    val disabledImsPackages: List<String>,
    val mobileDataLabel: String
) {
    val callsLikelyBlocked: Boolean
        get() = slots.isNotEmpty() && slots.all { it.blocksLegacyVoice == true && it.boundImsPackages.isEmpty() }
}

data class GhostPersistedSnapshot(
    val presetId: String,
    val offCommands: List<String>,
    val slots: List<Int>,
    val settingsOriginals: Map<String, String?>,
    val disabledPackages: List<String>,
    val bootCount: Int,
    val appliedAtMs: Long
) {
    fun toJson(): String = JSONObject()
        .put("presetId", presetId)
        .put("offCommands", JSONArray(offCommands))
        .put("slots", JSONArray(slots))
        .put("settings", JSONObject().apply {
            settingsOriginals.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        })
        .put("disabledPackages", JSONArray(disabledPackages))
        .put("bootCount", bootCount)
        .put("appliedAtMs", appliedAtMs)
        .toString()

    companion object {
        fun fromJson(raw: String?): GhostPersistedSnapshot? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val off = obj.getJSONArray("offCommands")
                val slots = obj.getJSONArray("slots")
                val settings = obj.optJSONObject("settings") ?: JSONObject()
                val disabled = obj.optJSONArray("disabledPackages") ?: JSONArray()
                GhostPersistedSnapshot(
                    presetId = obj.getString("presetId"),
                    offCommands = List(off.length()) { off.getString(it) },
                    slots = List(slots.length()) { slots.getInt(it) },
                    settingsOriginals = settings.keys().asSequence().associateWith { k ->
                        if (settings.isNull(k)) null else settings.getString(k)
                    },
                    disabledPackages = List(disabled.length()) { disabled.getString(it) },
                    bootCount = obj.optInt("bootCount", -1),
                    appliedAtMs = obj.optLong("appliedAtMs", 0L)
                )
            }.getOrNull()
        }
    }
}

sealed interface GhostTurnOutcome {
    val results: List<GhostShellResult>
    data class Success(override val results: List<GhostShellResult>) : GhostTurnOutcome
    data class Partial(
        override val results: List<GhostShellResult>,
        val imsStillActive: Boolean = false,
        val volteForcedOn: Boolean = false
    ) : GhostTurnOutcome
    data class Failure(
        val reason: String,
        override val results: List<GhostShellResult> = emptyList()
    ) : GhostTurnOutcome
}

object GhostBuiltInCommandPresets {
    const val MASK_PLACEHOLDER = "{{SAVED_MASK}}"
    const val IMS_PACKAGES_PLACEHOLDER = "{{IMS_PACKAGES}}"
    const val SLOT_SUFFIX_PLACEHOLDER = "{{SLOT_SUFFIX}}"
    const val SLOT_NUMBER_PLACEHOLDER = "{{SLOT_NUMBER}}"
    const val SLOT_0 = "-s 0"

    const val MASK_CAPTURE = "cmd phone get-allowed-network-types-for-users $SLOT_0"
    const val IMS_DISABLE = "cmd phone ims disable $SLOT_0"
    const val IMS_ENABLE = "cmd phone ims enable $SLOT_0"
    const val GET_IMS_DEVICE = "cmd phone ims get-ims-service $SLOT_0 -d"
    const val GET_IMS_CARRIER = "cmd phone ims get-ims-service $SLOT_0 -c"
    const val UNBIND_CARRIER_IMS = "cmd phone ims set-ims-service $SLOT_0 -c -f 0,1 none"
    const val CLEAR_IMS_OVERRIDE = "cmd phone ims clear-ims-service-override $SLOT_0"

    const val SAMSUNG_IMS = "com.sec.imsservice"
    const val SAMSUNG_IMS_NEW = "com.samsung.android.imsservice"
    val SAMSUNG_IMS_PACKAGES = setOf(SAMSUNG_IMS, SAMSUNG_IMS_NEW)
    const val QUALCOMM_IMS = "org.codeaurora.ims"
    const val MEDIATEK_IMS = "com.mediatek.ims"
    const val SAMSUNG_VOLTE_SWITCH = "voicecall_type"

    private const val IGNORE_ERR = " || true"
    private const val PM_DISABLE = "pm disable-user --user 0"

    private fun setMask(mask: String) = "cmd phone set-allowed-network-types-for-users $SLOT_0 $mask"
    private fun prefMode(suffix: String, value: String) = "settings put global preferred_network_mode$suffix $value"

    val ALL: List<GhostCommandPreset> = listOf(
        GhostCommandPreset(
            id = "universal-android",
            title = "Universal",
            description = "Recommended first. Disables IMS (VoLTE) through telephony shell commands, locks the modem to LTE and turns off the IMS service it detects on your device. Everything is restored when you turn the mode off.",
            onCommands = listOf(
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY),
                "$PM_DISABLE $IMS_PACKAGES_PLACEHOLDER"
            ),
            offCommands = listOf(
                setMask(MASK_PLACEHOLDER),
                IMS_ENABLE
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "stock-pixel",
            title = "Stock Android / Pixel",
            description = "Minimal set: IMS off plus LTE-only network types. Works on Pixel, Motorola, Nothing and most near-stock Android 12+ firmware.",
            onCommands = listOf(
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY)
            ),
            offCommands = listOf(
                setMask(MASK_PLACEHOLDER),
                IMS_ENABLE
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "xiaomi-hyperos",
            title = "Xiaomi HyperOS / MIUI",
            description = "Same commands as Stock. The hidden network menu is locked on HyperOS, but telephony shell commands still work.",
            onCommands = listOf(
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY)
            ),
            offCommands = listOf(
                setMask(MASK_PLACEHOLDER),
                IMS_ENABLE
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "samsung-one-ui",
            title = "Samsung One UI",
            description = "Turns off VoLTE, video calls and Wi-Fi Calling with Samsung's own switches and locks the network to LTE. On carriers that require VoLTE (such as Jio) Ghost Mode also unbinds Samsung's IMS service until the next restart. Never disables the IMS app.",
            onCommands = listOf(
                "settings put system voicecall_type$SLOT_SUFFIX_PLACEHOLDER 1",
                "settings put system videocall_type$SLOT_SUFFIX_PLACEHOLDER 1",
                "settings put system wifi_call_enable$SLOT_NUMBER_PLACEHOLDER 0",
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY),
                prefMode("", "11"),
                prefMode("1", "11"),
                prefMode("2", "11"),
                "settings put global volte_vt_enabled 0",
                "settings put global enhanced_4g_mode_enabled 0"
            ),
            offCommands = listOf(
                "settings put system wifi_call_enable$SLOT_NUMBER_PLACEHOLDER 1",
                "settings put system videocall_type$SLOT_SUFFIX_PLACEHOLDER 0",
                "settings put system voicecall_type$SLOT_SUFFIX_PLACEHOLDER 0",
                "settings put global volte_vt_enabled 1",
                "settings put global enhanced_4g_mode_enabled 1",
                "$CLEAR_IMS_OVERRIDE$IGNORE_ERR",
                IMS_ENABLE,
                prefMode("", "10"),
                prefMode("1", "10"),
                prefMode("2", "10"),
                setMask(MASK_PLACEHOLDER)
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "oneplus-oxygenos",
            title = "OnePlus / OxygenOS",
            description = "AOSP commands plus disabling the Qualcomm (org.codeaurora.ims) or MediaTek (com.mediatek.ims) IMS service.",
            onCommands = listOf(
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY),
                "$PM_DISABLE $QUALCOMM_IMS$IGNORE_ERR",
                "$PM_DISABLE $MEDIATEK_IMS$IGNORE_ERR"
            ),
            offCommands = listOf(
                "pm enable $QUALCOMM_IMS$IGNORE_ERR",
                "pm enable $MEDIATEK_IMS$IGNORE_ERR",
                setMask(MASK_PLACEHOLDER),
                IMS_ENABLE
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "vivo-iqoo",
            title = "vivo / iQOO",
            description = "Same approach as OnePlus for OriginOS / Funtouch OS. Not confirmed on every model — try Universal if it does not work.",
            onCommands = listOf(
                IMS_DISABLE,
                setMask(GhostNetworkMask.LTE_ONLY),
                "$PM_DISABLE $QUALCOMM_IMS$IGNORE_ERR",
                "$PM_DISABLE $MEDIATEK_IMS$IGNORE_ERR"
            ),
            offCommands = listOf(
                "pm enable $QUALCOMM_IMS$IGNORE_ERR",
                "pm enable $MEDIATEK_IMS$IGNORE_ERR",
                setMask(MASK_PLACEHOLDER),
                IMS_ENABLE
            ),
            maskCaptureCommand = MASK_CAPTURE
        ),
        GhostCommandPreset(
            id = "legacy-android",
            title = "Android 9–11",
            description = "For phones without Android 12 telephony commands: sets preferred_network_mode to LTE-only and toggles airplane mode to apply it.",
            onCommands = listOf(
                prefMode("", "11"),
                prefMode("1", "11"),
                prefMode("2", "11"),
                "cmd connectivity airplane-mode enable",
                "cmd connectivity airplane-mode disable"
            ),
            offCommands = listOf(
                prefMode("", "10"),
                prefMode("1", "10"),
                prefMode("2", "10"),
                "cmd connectivity airplane-mode enable",
                "cmd connectivity airplane-mode disable"
            ),
            maskCaptureCommand = null
        )
    )

    fun byId(id: String): GhostCommandPreset? = ALL.firstOrNull { it.id == id }
}

/**
 * Real privileged shell engine & state store for OmniShizuku Ghost Mode (Labs).
 * Properly captures stdout/stderr/exitCode via Shizuku.newProcess or Root su.
 */
object GhostShellEngine {
    private const val PREFS_NAME = "ghost_mode_labs_prefs"
    private const val KEY_IS_ON = "is_on"
    private const val KEY_ACTIVE_PRESET = "active_preset_id"
    private const val KEY_SIM_MODE = "sim_slot_mode"
    private const val KEY_SNAPSHOT = "applied_snapshot"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"
    private const val KEY_COMMAND_LOGS = "command_logs_json"
    private const val KEY_SESSIONS = "sessions_json"
    private const val KEY_SCHEDULES = "schedules_json"
    private const val KEY_AUTO_OFF_AT = "auto_off_at_ms"
    private const val KEY_NOTIF_ENABLED = "status_notification_enabled"
    private const val KEY_AUTOMATION_ENABLED = "automation_enabled"
    private const val KEY_MASK_PREFIX = "saved_mask_slot_"
    private const val KEY_MASK_CARRIER_PREFIX = "saved_mask_carrier_slot_"
    private const val MAX_LOGS = 120
    private const val TIMEOUT_SECONDS = 12L

    private val SLOT_MARKER = Regex("(?<=\\s)-s 0(?=\\s|$)")
    private val SLOT_PLACEHOLDER = Regex(
        Regex.escape(GhostBuiltInCommandPresets.SLOT_SUFFIX_PLACEHOLDER) + "|" +
            Regex.escape(GhostBuiltInCommandPresets.SLOT_NUMBER_PLACEHOLDER)
    )
    private val SLOT_ARG = Regex("(?<=\\s)-s (\\d+)(?=\\s|$)")
    private val SETTINGS_PUT = Regex("^settings put (global|secure|system) (\\S+) (\\S+)(\\s*\\|\\|\\s*true)?\\s*$")
    private val PM_DISABLE = Regex("^pm disable-user(?: --user \\d+)? ([A-Za-z][\\w.]*)(?:\\s*\\|\\|\\s*true)?\\s*$")
    private val PM_ENABLE = Regex("^pm enable(?: --user \\d+)? ([A-Za-z][\\w.]*)(?:\\s*\\|\\|\\s*true)?\\s*$")
    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val IMS_PACKAGE = Regex("(^|[.:])ims", RegexOption.IGNORE_CASE)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isShizukuReady(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isRootReady(): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        val drain = Thread({
            runCatching { p.inputStream.bufferedReader().use { it.readText() } }
        }, "ghost-root-check").apply { isDaemon = true; start() }
        val finished = p.waitFor(3, TimeUnit.SECONDS)
        val ok = finished && p.exitValue() == 0
        if (!finished) runCatching { p.destroyForcibly() }
        runCatching { drain.join(500L) }
        ok
    }.getOrDefault(false)

    fun detectProviderLabel(): String = when {
        isShizukuReady() -> "Shizuku"
        runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> "Permission needed"
        isRootReady() -> "Root"
        else -> "Disconnected"
    }

    fun readBootCount(context: Context): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    fun readSimCards(): List<GhostSimCardInfo> {
        val carriers = readProp("gsm.sim.operator.alpha").split(",").map { it.trim() }
        val states = readProp("gsm.sim.state").split(",").map { it.trim() }
        val count = maxOf(carriers.size, states.size).takeIf { it > 0 && (carriers.any { c -> c.isNotEmpty() } || states.any { s -> s.isNotEmpty() }) }
            ?: return listOf(GhostSimCardInfo(0, null, false), GhostSimCardInfo(1, null, false))
        return List(count.coerceAtMost(2)) { slot ->
            val empty = states.getOrNull(slot).equals("ABSENT", ignoreCase = true)
            GhostSimCardInfo(
                slot = slot,
                carrier = if (empty) null else carriers.getOrNull(slot)?.ifEmpty { null },
                isEmpty = empty
            )
        }
    }

    private fun readProp(name: String): String = try {
        val p = ProcessBuilder("getprop", name).redirectErrorStream(true).start()
        val buf = StringBuilder()
        val reader = Thread({
            runCatching { p.inputStream.bufferedReader().use { buf.append(it.readText()) } }
        }, "ghost-getprop").apply { isDaemon = true; start() }
        val finished = p.waitFor(2, TimeUnit.SECONDS)
        if (!finished) runCatching { p.destroyForcibly() }
        runCatching { reader.join(500L) }
        if (finished) buf.toString().trim() else ""
    } catch (_: IOException) {
        ""
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        ""
    }

    suspend fun executeCommand(context: Context, command: String, recordLog: Boolean = true): GhostShellResult =
        withContext(Dispatchers.IO) {
            val result = when {
                isShizukuReady() -> execViaShizuku(command)
                isRootReady() -> execViaRoot(command)
                else -> GhostShellResult(
                    command,
                    "",
                    "No authorized Shizuku or Root provider",
                    -1,
                    if (runCatching { Shizuku.pingBinder() }.getOrDefault(false))
                        GhostExecutionStatus.PERMISSION_DENIED
                    else
                        GhostExecutionStatus.SHIZUKU_DISCONNECTED
                )
            }
            if (recordLog) {
                appendLog(
                    context,
                    GhostCommandLogItem(
                        timestampMs = System.currentTimeMillis(),
                        command = GhostNetworkManager.redactTelephonyLog(command),
                        output = GhostNetworkManager.redactTelephonyLog(
                            (result.stdout + if (result.stderr.isNotBlank()) "\n${result.stderr}" else "").trim()
                        ).take(2000),
                        exitCode = result.exitCode
                    )
                )
            }
            result
        }

    private fun execViaShizuku(command: String): GhostShellResult {
        return try {
            if (!Shizuku.pingBinder()) {
                return GhostShellResult(command, "", "Shizuku binder disconnected", -1, GhostExecutionStatus.SHIZUKU_DISCONNECTED)
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return GhostShellResult(command, "", "Shizuku permission denied", -1, GhostExecutionStatus.PERMISSION_DENIED)
            }
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val proc = method.invoke(null, arrayOf("sh", "-c", command), null, null) as? Process
                ?: return GhostShellResult(command, "", "Shizuku.newProcess returned null", -1, GhostExecutionStatus.PROCESS_START_FAILED)
            GhostProcessCollector.collect(proc, command, timeoutMs = TIMEOUT_SECONDS * 1000L)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SecurityException) {
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.GHOST_NETWORK,
                    operation = "shizuku_shell",
                    message = e.message ?: "SecurityException",
                    errorCode = GhostExecutionStatus.PERMISSION_DENIED.name,
                    throwable = e
                )
            }
            GhostShellResult(command, "", e.message ?: "SecurityException", -1, GhostExecutionStatus.PERMISSION_DENIED)
        } catch (e: Exception) {
            val root = if (e is java.lang.reflect.InvocationTargetException) e.targetException ?: e else e
            val status = when {
                root is SecurityException -> GhostExecutionStatus.PERMISSION_DENIED
                !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> GhostExecutionStatus.SHIZUKU_DISCONNECTED
                else -> GhostExecutionStatus.PROCESS_START_FAILED
            }
            runCatching {
                OmniErrorCollector.capture(
                    module = DiagnosticModule.GHOST_NETWORK,
                    operation = "shizuku_shell",
                    message = root.message ?: root.javaClass.simpleName,
                    errorCode = status.name,
                    throwable = root
                )
            }
            GhostShellResult(command, "", root.message ?: root.javaClass.simpleName, -1, status)
        }
    }

    private fun execViaRoot(command: String): GhostShellResult {
        return try {
            val proc = ProcessBuilder("su", "-c", command).start()
            GhostProcessCollector.collect(proc, command, timeoutMs = TIMEOUT_SECONDS * 1000L)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SecurityException) {
            GhostShellResult(command, "", e.message ?: "SecurityException", -1, GhostExecutionStatus.PERMISSION_DENIED)
        } catch (e: Exception) {
            GhostShellResult(command, "", e.message ?: e.javaClass.simpleName, -1, GhostExecutionStatus.PROCESS_START_FAILED)
        }
    }

        suspend fun turnOn(context: Context, preset: GhostCommandPreset, simMode: GhostSimSlotMode): GhostTurnOutcome {
        if (!isShizukuReady() && !isRootReady()) {
            return GhostTurnOutcome.Failure("Shizuku or Root is not ready.")
        }
        if (!GhostNetworkManager.tryAcquireExecutionLock()) {
            return GhostTurnOutcome.Failure("Another Ghost Network operation is already running.")
        }
        try {
            return turnOnInternal(context, preset, simMode)
        } finally {
            GhostNetworkManager.releaseExecutionLock()
        }
    }

    private suspend fun turnOnInternal(context: Context, preset: GhostCommandPreset, simMode: GhostSimSlotMode): GhostTurnOutcome {
        val cards = readSimCards()
        val slots = simMode.slots.filter { slot ->
            cards.isEmpty() || cards.getOrNull(slot)?.isEmpty != true
        }.ifEmpty { simMode.slots }

        // 1. Capture original network masks per slot — abort safely if capture fails on all slots
        preset.maskCaptureCommand?.let { capCmd ->
            var capturedAny = false
            val captureResults = mutableListOf<GhostShellResult>()
            for (slot in slots) {
                val res = executeCommand(context, forSlot(capCmd, slot))
                captureResults += res
                val parsed = if (res.isSuccess) GhostNetworkMask.parse(res.stdout.ifBlank { res.stderr }) else null
                val carrierKey = cards.getOrNull(slot)?.carrier?.trim().orEmpty()
                val existing = getSavedMask(context, slot)
                val existingCarrier = getSavedMaskCarrier(context, slot)
                val sameCarrier = existingCarrier.isNullOrEmpty() || carrierKey.isEmpty() || existingCarrier == carrierKey
                if (parsed != null && parsed != GhostNetworkMask.LTE_ONLY) {
                    setSavedMask(context, slot, parsed, carrierKey)
                    capturedAny = true
                } else if (existing != null && sameCarrier && res.isSuccess) {
                    capturedAny = true
                }
            }
            if (!capturedAny) {
                val detail = captureResults.firstOrNull { !it.isSuccess }
                    ?.let { "${it.status}: ${(it.stderr.ifBlank { it.stdout }).take(120)}" }
                    ?: "Could not verify original network mask"
                return GhostTurnOutcome.Failure(
                    "Aborted before changing network settings — failed to capture original mask ($detail).",
                    captureResults
                )
            }
        }

        // 2. Expand slot placeholders & discover bound IMS packages
        val expanded = expandSlots(preset.onCommands, slots)
        val resolved = resolveImsPackages(context, expanded, slots, includeSamsung = preset.id == "universal-android")

        // 3. Capture original settings values
        val originals = mutableMapOf<String, String?>()
        for (cmd in resolved) {
            val match = SETTINGS_PUT.matchEntire(cmd) ?: continue
            val (ns, key) = match.destructured
            val id = "$ns/$key"
            if (id in originals) continue
            val res = executeCommand(context, "settings get $ns $key", recordLog = false)
            if (res.isSuccess) {
                val v = res.stdout.lineSequence().firstOrNull()?.trim().orEmpty()
                if (v.isNotEmpty()) originals[id] = v.takeUnless { it == "null" }
            }
        }

        // 4. Execute ON commands
        val results = mutableListOf<GhostShellResult>()
        val adjustedCommands = mutableListOf<String>()
        val disabledByUs = mutableSetOf<String>()
        var anyDisabled = false
        var hadDisableTarget = false

        for (cmd in resolved) {
            val adjusted = matchPerModemFormat(cmd, originals)
            adjustedCommands += adjusted
            val res = executeCommand(context, adjusted)
            results += res
            val pkg = PM_DISABLE.matchEntire(adjusted)?.groupValues?.get(1)
            if (pkg != null) {
                hadDisableTarget = true
                if (res.isSuccess && !hasShellError(res)) {
                    disabledByUs += pkg
                    anyDisabled = true
                }
            }
        }

        val changed = results.any { r -> r.isSuccess && !hasShellError(r) }
        if (!changed) {
            val firstErr = results.firstOrNull { !it.isSuccess }
                ?.let { (it.stderr.ifBlank { it.stdout }).trim() }
                ?.takeIf { it.isNotBlank() }
                ?.let { GhostNetworkManager.redactTelephonyLog(it).take(140) }
            val reason = if (firstErr != null) {
                "All commands failed ($firstErr). Check Command log."
            } else {
                "All commands failed. Check Command log."
            }
            return GhostTurnOutcome.Failure(reason, results)
        }

        val now = System.currentTimeMillis()
        val snap = GhostPersistedSnapshot(
            presetId = preset.id,
            offCommands = preset.offCommands,
            slots = slots,
            settingsOriginals = originals,
            disabledPackages = disabledByUs.sorted(),
            bootCount = readBootCount(context),
            appliedAtMs = now
        )
        setSnapshot(context, snap)
        setAutoOffAtMs(context, 0L)
        setIsOn(context, true)
        recordSessionStart(context, now)

        // Check Samsung VoLTE forced-on fallback
        var volteForced = false
        val volteSwitches = adjustedCommands.mapNotNull { SETTINGS_PUT.matchEntire(it) }
            .filter { it.groupValues[2].startsWith(GhostBuiltInCommandPresets.SAMSUNG_VOLTE_SWITCH) }
        if (volteSwitches.isNotEmpty()) {
            delay(2500L)
            volteForced = volteSwitches.any { m ->
                val (ns, key, expected) = m.destructured
                val r = executeCommand(context, "settings get $ns $key", recordLog = false)
                r.isSuccess && r.stdout.trim().isNotEmpty() && r.stdout.trim() != expected
            }
            if (volteForced) {
                for (slot in slots) {
                    val carrier = executeCommand(context, forSlot(GhostBuiltInCommandPresets.GET_IMS_CARRIER, slot), recordLog = false)
                        .stdout.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
                    if (carrier != null && PACKAGE_NAME.matches(carrier)) {
                        val unbind = executeCommand(context, forSlot(GhostBuiltInCommandPresets.UNBIND_CARRIER_IMS, slot))
                        if (unbind.isSuccess && unbind.stdout.trim() == "true") volteForced = false
                    }
                }
            }
        }

        val imsStillActive = hadDisableTarget && !anyDisabled
        return if (imsStillActive || volteForced || results.any { !it.isSuccess }) {
            GhostTurnOutcome.Partial(results, imsStillActive, volteForced)
        } else {
            GhostTurnOutcome.Success(results)
        }
    }

    suspend fun turnOff(context: Context): GhostTurnOutcome {
        if (!isShizukuReady() && !isRootReady()) {
            return GhostTurnOutcome.Failure("Shizuku or Root is not ready.")
        }
        if (!GhostNetworkManager.tryAcquireExecutionLock()) {
            return GhostTurnOutcome.Failure("Another Ghost Network operation is already running.")
        }
        try {
            val snap = getSnapshot(context)
            val preset = snap?.let { findPreset(context, it.presetId) } ?: findPreset(context, getActivePresetId(context))
            val slots = snap?.slots ?: getSimMode(context).slots
            val offCommands = expandSlots(snap?.offCommands ?: preset?.offCommands.orEmpty(), slots)
            val reEnables = snap?.disabledPackages.orEmpty()
                .filter { pkg -> offCommands.none { PM_ENABLE.matchEntire(it)?.groupValues?.get(1) == pkg } }
                .map { "pm enable $it" }

            val results = mutableListOf<GhostShellResult>()
            for (cmd in (reEnables + offCommands)) {
                val resolved = resolveRestoreCommand(context, cmd, snap)
                results += executeCommand(context, resolved)
            }

            if (results.all { it.isSuccess && !hasShellError(it) }) {
                setIsOn(context, false)
                setSnapshot(context, null)
                setAutoOffAtMs(context, 0L)
                recordSessionEnd(context, System.currentTimeMillis())
                return GhostTurnOutcome.Success(results)
            }
            // Keep recovery snapshot intact when restoration only partially succeeded or failed
            return if (results.any { it.isSuccess && !hasShellError(it) }) {
                GhostTurnOutcome.Partial(results)
            } else {
                GhostTurnOutcome.Failure("Restoration failed — saved recovery snapshot was preserved.", results)
            }
        } finally {
            GhostNetworkManager.releaseExecutionLock()
        }
    }

    suspend fun runDiagnostics(context: Context): GhostDiagnosticsReport {
        val cards = readSimCards()
        val slots = getSnapshot(context)?.slots ?: getSimMode(context).slots.filter {
            cards.isEmpty() || cards.getOrNull(it)?.isEmpty != true
        }.ifEmpty { listOf(0) }

        val slotReports = slots.map { slot ->
            val maskRes = executeCommand(context, forSlot(GhostBuiltInCommandPresets.MASK_CAPTURE, slot))
            val mask = if (maskRes.isSuccess) GhostNetworkMask.parse(maskRes.stdout) else null
            val ims = discoverImsPackages(context, listOf(slot))
            GhostSlotDiagnostic(
                slot = slot,
                carrierName = cards.getOrNull(slot)?.displayName ?: "SIM ${slot + 1}",
                networkMask = mask,
                boundImsPackages = ims
            )
        }

        val disabledRes = executeCommand(context, "pm list packages -d --user 0", recordLog = false)
        val disabledIms = if (disabledRes.isSuccess) {
            disabledRes.stdout.lineSequence()
                .map { it.trim().removePrefix("package:") }
                .filter { PACKAGE_NAME.matches(it) && IMS_PACKAGE.containsMatchIn(it) }
                .sorted().toList()
        } else emptyList()

        // Extra safe diagnostics entries matching GhostMode-main Command Log
        val extraCmds = listOf(
            "dumpsys -l | grep -i ims",
            "dumpsys phone | grep -i -o -E \"ims[a-z_]*regist[a-z_]*[ ]?[=:][ ]?[a-z0-9_]+\" | sort -u",
            "dumpsys telephony.registry | grep -o -E \"mVoiceRegState=[^,]*|mDataRegState=[^,]*|nrState=[^,]*\" | sort -u",
            "settings list global | grep -i -E \"^[^=]*(volte|ims|preferred_network|hd_voice)[^=]*=\"",
            "settings list secure | grep -i -E \"^[^=]*(volte|ims)[^=]*=\"",
            "settings list system | grep -i -E \"^[^=]*(volte|ims|voicecall|videocall|wifi_call)[^=]*=\""
        )
        extraCmds.forEach { cmd ->
            try {
                val diagRes = executeCommand(context, cmd, recordLog = false)
                val normalized = if (GhostProcessCollector.isBenignGrepNoMatch(cmd, diagRes)) {
                    diagRes.copy(exitCode = 0, status = GhostExecutionStatus.SUCCESS, stdout = "(no matches)")
                } else {
                    diagRes
                }
                appendLog(
                    context,
                    GhostCommandLogItem(
                        timestampMs = System.currentTimeMillis(),
                        command = GhostNetworkManager.redactTelephonyLog(cmd),
                        output = GhostNetworkManager.redactTelephonyLog(
                            (normalized.stdout + if (normalized.stderr.isNotBlank()) "\n${normalized.stderr}" else "").trim()
                        ).take(800),
                        exitCode = normalized.exitCode
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Optional diagnostic command failure must not crash diagnostics refresh
            }
        }

        val mobileDataLabel = detectMobileDataLabel(context)
        return GhostDiagnosticsReport(slotReports, disabledIms, mobileDataLabel)
    }

    private fun detectMobileDataLabel(context: Context): String = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        when {
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Connected"
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true -> "Available (Wi-Fi in use)"
            else -> "Disconnected"
        }
    }.getOrDefault("Unknown")

    private suspend fun discoverImsPackages(context: Context, slots: List<Int>): List<String> =
        slots.flatMap { slot ->
            listOf(GhostBuiltInCommandPresets.GET_IMS_DEVICE, GhostBuiltInCommandPresets.GET_IMS_CARRIER)
                .mapNotNull { base ->
                    val r = executeCommand(context, forSlot(base, slot), recordLog = false)
                    r.stdout.lineSequence().map { it.trim() }
                        .firstOrNull { PACKAGE_NAME.matches(it) }
                        ?.takeIf { r.isSuccess }
                }
        }.distinct()

    private suspend fun resolveImsPackages(
        context: Context,
        commands: List<String>,
        slots: List<Int>,
        includeSamsung: Boolean = false
    ): List<String> {
        if (commands.none { it.contains(GhostBuiltInCommandPresets.IMS_PACKAGES_PLACEHOLDER) }) return commands
        val discovered = discoverImsPackages(context, slots)
            .let { list -> if (includeSamsung) list else list.filterNot { it in GhostBuiltInCommandPresets.SAMSUNG_IMS_PACKAGES } }
        return commands.flatMap { cmd ->
            if (!cmd.contains(GhostBuiltInCommandPresets.IMS_PACKAGES_PLACEHOLDER)) listOf(cmd)
            else discovered.map { pkg -> cmd.replace(GhostBuiltInCommandPresets.IMS_PACKAGES_PLACEHOLDER, pkg) }
        }
    }

    private fun resolveRestoreCommand(context: Context, command: String, snap: GhostPersistedSnapshot?): String {
        SETTINGS_PUT.matchEntire(command)?.let { match ->
            val (ns, key) = match.destructured
            val id = "$ns/$key"
            if (snap != null && id in snap.settingsOriginals) {
                val orig = snap.settingsOriginals[id]
                return if (orig == null) "settings delete $ns $key" else "settings put $ns $key $orig"
            }
        }
        if (command.contains(GhostBuiltInCommandPresets.MASK_PLACEHOLDER)) {
            val slot = SLOT_ARG.find(command)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val mask = getSavedMask(context, slot) ?: getSavedMask(context, 0) ?: GhostNetworkMask.FALLBACK_ALL
            return command.replace(GhostBuiltInCommandPresets.MASK_PLACEHOLDER, mask)
        }
        return command
    }

    private fun matchPerModemFormat(command: String, originals: Map<String, String?>): String {
        val m = SETTINGS_PUT.matchEntire(command) ?: return command
        val (ns, key, value) = m.destructured
        val modems = originals["$ns/$key"]?.split(',')?.size ?: return command
        if (modems < 2 || ',' in value) return command
        return "settings put $ns $key ${List(modems) { value }.joinToString(",")}${m.groupValues[4]}"
    }

    fun expandSlots(commands: List<String>, slots: List<Int>): List<String> =
        commands.flatMap { cmd ->
            if (SLOT_MARKER.containsMatchIn(cmd) || SLOT_PLACEHOLDER.containsMatchIn(cmd)) {
                slots.map { slot -> forSlot(cmd, slot) }
            } else listOf(cmd)
        }

    fun forSlot(command: String, slot: Int): String = command
        .replace(SLOT_MARKER, "-s $slot")
        .replace(GhostBuiltInCommandPresets.SLOT_SUFFIX_PLACEHOLDER, if (slot == 0) "" else "${slot + 1}")
        .replace(GhostBuiltInCommandPresets.SLOT_NUMBER_PLACEHOLDER, "${slot + 1}")

    // --- Persistence helpers ---
    fun getIsOn(context: Context): Boolean = prefs(context).getBoolean(KEY_IS_ON, false)
    fun setIsOn(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_IS_ON, on).apply()

    fun getActivePresetId(context: Context): String =
        prefs(context).getString(KEY_ACTIVE_PRESET, null)
            ?: autoDetectDefaultPresetId()

    fun setActivePresetId(context: Context, id: String) =
        prefs(context).edit().putString(KEY_ACTIVE_PRESET, id).apply()

    fun autoDetectDefaultPresetId(): String {
        if (Build.VERSION.SDK_INT < 31) return "legacy-android"
        val m = Build.MANUFACTURER.orEmpty().lowercase()
        return when {
            m.contains("samsung") -> "samsung-one-ui"
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> "xiaomi-hyperos"
            m.contains("oneplus") -> "oneplus-oxygenos"
            m.contains("vivo") || m.contains("iqoo") -> "vivo-iqoo"
            m.contains("google") || m.contains("motorola") || m.contains("nothing") -> "stock-pixel"
            else -> "universal-android"
        }
    }

    fun getSimMode(context: Context): GhostSimSlotMode =
        GhostSimSlotMode.fromStorage(prefs(context).getString(KEY_SIM_MODE, null))

    fun setSimMode(context: Context, mode: GhostSimSlotMode) =
        prefs(context).edit().putString(KEY_SIM_MODE, mode.name).apply()

    fun getSnapshot(context: Context): GhostPersistedSnapshot? =
        GhostPersistedSnapshot.fromJson(prefs(context).getString(KEY_SNAPSHOT, null))

    fun setSnapshot(context: Context, snapshot: GhostPersistedSnapshot?) {
        prefs(context).edit().apply {
            if (snapshot == null) remove(KEY_SNAPSHOT) else putString(KEY_SNAPSHOT, snapshot.toJson())
        }.apply()
    }

    private fun hasShellError(r: GhostShellResult): Boolean {
        val combined = (r.stderr + "\n" + r.stdout).lowercase()
        return combined.contains("securityexception") ||
            combined.contains("permission denied") ||
            combined.contains("not allowed") ||
            combined.contains("cannot disable")
    }

    fun getSavedMask(context: Context, slot: Int): String? =
        prefs(context).getString("$KEY_MASK_PREFIX$slot", null)

    fun getSavedMaskCarrier(context: Context, slot: Int): String? =
        prefs(context).getString("$KEY_MASK_CARRIER_PREFIX$slot", null)

    fun setSavedMask(context: Context, slot: Int, mask: String, carrier: String? = null) =
        prefs(context).edit().apply {
            putString("$KEY_MASK_PREFIX$slot", mask)
            if (!carrier.isNullOrBlank()) putString("$KEY_MASK_CARRIER_PREFIX$slot", carrier)
            else remove("$KEY_MASK_CARRIER_PREFIX$slot")
        }.apply()

    fun getAutoOffAtMs(context: Context): Long = prefs(context).getLong(KEY_AUTO_OFF_AT, 0L)
    fun setAutoOffAtMs(context: Context, atMs: Long) = prefs(context).edit().putLong(KEY_AUTO_OFF_AT, atMs).apply()

    fun isStatusNotifEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_NOTIF_ENABLED, true)
    fun setStatusNotifEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_NOTIF_ENABLED, enabled).apply()

    fun isAutomationEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTOMATION_ENABLED, false)
    fun setAutomationEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean(KEY_AUTOMATION_ENABLED, enabled).apply()

    fun allPresets(context: Context): List<GhostCommandPreset> =
        GhostBuiltInCommandPresets.ALL + getCustomPresets(context)

    fun findPreset(context: Context, id: String): GhostCommandPreset? =
        allPresets(context).firstOrNull { it.id == id }

    fun getCustomPresets(context: Context): List<GhostCommandPreset> {
        val raw = prefs(context).getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                GhostCommandPreset(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    description = o.optString("description"),
                    onCommands = o.getJSONArray("onCommands").let { a -> List(a.length()) { a.getString(it) } },
                    offCommands = o.getJSONArray("offCommands").let { a -> List(a.length()) { a.getString(it) } },
                    maskCaptureCommand = o.optString("maskCaptureCommand").takeIf { it.isNotBlank() },
                    isBuiltIn = false
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomPreset(context: Context, preset: GhostCommandPreset) {
        val list = getCustomPresets(context).filterNot { it.id == preset.id } + preset
        val arr = JSONArray().apply {
            list.forEach { p ->
                put(
                    JSONObject()
                        .put("id", p.id)
                        .put("title", p.title)
                        .put("description", p.description)
                        .put("onCommands", JSONArray(p.onCommands))
                        .put("offCommands", JSONArray(p.offCommands))
                        .put("maskCaptureCommand", p.maskCaptureCommand ?: "")
                )
            }
        }
        prefs(context).edit().putString(KEY_CUSTOM_PRESETS, arr.toString()).apply()
    }

    fun deleteCustomPreset(context: Context, id: String) {
        val list = getCustomPresets(context).filterNot { it.id == id }
        val arr = JSONArray().apply {
            list.forEach { p ->
                put(
                    JSONObject()
                        .put("id", p.id)
                        .put("title", p.title)
                        .put("description", p.description)
                        .put("onCommands", JSONArray(p.onCommands))
                        .put("offCommands", JSONArray(p.offCommands))
                        .put("maskCaptureCommand", p.maskCaptureCommand ?: "")
                )
            }
        }
        prefs(context).edit().putString(KEY_CUSTOM_PRESETS, arr.toString()).apply()
    }

    fun getCommandLogs(context: Context): List<GhostCommandLogItem> {
        val raw = prefs(context).getString(KEY_COMMAND_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                GhostCommandLogItem(
                    timestampMs = o.getLong("t"),
                    command = o.getString("c"),
                    output = o.optString("o"),
                    exitCode = o.getInt("e")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun appendLog(context: Context, item: GhostCommandLogItem) {
        val updated = (listOf(item) + getCommandLogs(context)).take(MAX_LOGS)
        val arr = JSONArray().apply {
            updated.forEach { e ->
                put(JSONObject().put("t", e.timestampMs).put("c", e.command).put("o", e.output).put("e", e.exitCode))
            }
        }
        prefs(context).edit().putString(KEY_COMMAND_LOGS, arr.toString()).apply()
    }

    fun clearLogs(context: Context) {
        prefs(context).edit().remove(KEY_COMMAND_LOGS).apply()
    }

    fun getSessions(context: Context): List<Pair<Long, Long>> {
        val raw = prefs(context).getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                o.getLong("s") to o.optLong("e", 0L)
            }
        }.getOrDefault(emptyList())
    }

    private fun recordSessionStart(context: Context, startMs: Long) {
        val updated = (getSessions(context) + (startMs to 0L)).takeLast(500)
        saveSessions(context, updated)
    }

    private fun recordSessionEnd(context: Context, endMs: Long) {
        val current = getSessions(context).toMutableList()
        val idx = current.indexOfLast { it.second == 0L }
        if (idx >= 0) {
            current[idx] = current[idx].first to endMs
            saveSessions(context, current)
        }
    }

    private fun saveSessions(context: Context, sessions: List<Pair<Long, Long>>) {
        val arr = JSONArray().apply {
            sessions.forEach { (s, e) -> put(JSONObject().put("s", s).put("e", e)) }
        }
        prefs(context).edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    fun getSchedules(context: Context): List<GhostScheduleWindow> {
        val raw = prefs(context).getString(KEY_SCHEDULES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val days = o.getJSONArray("days")
                GhostScheduleWindow(
                    id = o.getString("id"),
                    label = o.optString("label", "Window"),
                    startHour = o.getInt("sh"),
                    startMinute = o.getInt("sm"),
                    endHour = o.getInt("eh"),
                    endMinute = o.getInt("em"),
                    dayValues = List(days.length()) { days.getInt(it) }.toSet(),
                    enabled = o.optBoolean("en", true),
                    presetId = o.optString("preset", "universal-android"),
                    targetSlots = o.optJSONArray("slots")?.let { s ->
                        List(s.length()) { s.getInt(it) }.ifEmpty { listOf(0) }
                    } ?: listOf(0)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveSchedules(context: Context, list: List<GhostScheduleWindow>) {
        val arr = JSONArray().apply {
            list.forEach { w ->
                put(
                    JSONObject()
                        .put("id", w.id)
                        .put("label", w.label)
                        .put("sh", w.startHour)
                        .put("sm", w.startMinute)
                        .put("eh", w.endHour)
                        .put("em", w.endMinute)
                        .put("days", JSONArray(w.dayValues.sorted()))
                        .put("en", w.enabled)
                        .put("preset", w.presetId)
                        .put("slots", JSONArray(w.targetSlots))
                )
            }
        }
        prefs(context).edit().putString(KEY_SCHEDULES, arr.toString()).apply()
    }
}
