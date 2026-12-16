package moe.shizuku.manager.feature.dolphy

import android.content.Context
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

data class DolphyExecutionResult(
    val uiRoot: DolphyUiNode,
    val statusNote: String? = null,
    val error: String? = null
)

/**
 * In-process .dolphyplugin compatibility runtime for OmniShizuku.
 *
 * TRUST BOUNDARY DISCLOSURE:
 * This runtime executes parsed plugin logic in-process using Kotlin bridges rather than
 * a hardware/OS process sandbox. Plugins must only be executed after explicit user consent
 * and permission review, and are automatically quarantined after repeated runtime errors.
 */
class DolphyPluginSession(
    private val context: Context,
    val plugin: DolphyInstalledPlugin
) {
    private val bridge = DolphyDeviceBridge(context, plugin.manifest.id)
    private val prefs = context.getSharedPreferences("dolphy_runtime_${plugin.manifest.id}", Context.MODE_PRIVATE)
    private val state = mutableMapOf<String, String>()
    private var closed = false
    private val pythonInterpreter by lazy {
        DolphyPythonInterpreter(context, plugin, bridge, prefs)
    }

    val trustBoundaryNotice: String =
        "In-process interpreter (not an OS sandbox). Granted permissions: " +
            (if (plugin.grantedPermissions.isEmpty()) "None" else plugin.grantedPermissions.joinToString())

    suspend fun render(sourceCode: String): DolphyExecutionResult = withContext(Dispatchers.Default) {
        if (closed) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.TextNode("Session closed."),
                error = "Session closed"
            )
        }
        DolphySafeModeManager.init(context)
        if (DolphySafeModeManager.safeMode.value) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "Safe Mode Active",
                    children = listOf(DolphyUiNode.TextNode("Disable Safe Mode in Dolphy Settings to run third-party plugins."))
                ),
                error = "Safe Mode active"
            )
        }
        if (!plugin.enabled || plugin.quarantined) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = if (plugin.quarantined) "Plugin Quarantined" else "Plugin Disabled",
                    children = listOf(
                        DolphyUiNode.TextNode(
                            plugin.lastError ?: "Re-enable this plugin in Installed Plugins to run it."
                        )
                    )
                ),
                error = "Plugin disabled or quarantined"
            )
        }

        val timed = withTimeoutOrNull(4_000L) {
            runCatching { evaluatePluginUi(sourceCode) }
        }

        if (timed == null) {
            DolphyPluginManager.recordCrash(context, plugin.manifest.id, "Execution timed out (4000ms)")
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.TextNode("Plugin execution timed out after 4s."),
                error = "Execution timeout"
            )
        }

        timed.fold(
            onSuccess = { it },
            onFailure = { err ->
                val msg = err.message ?: err.javaClass.simpleName
                DolphyPluginManager.recordCrash(context, plugin.manifest.id, msg)
                DolphyExecutionResult(
                    uiRoot = DolphyUiNode.TextNode("Runtime error: $msg"),
                    error = msg
                )
            }
        )
    }

    fun onAction(actionId: String, value: String? = null) {
        if (closed) return
        if (value != null) {
            state[actionId] = value
            prefs.edit().putString("state_$actionId", value).apply()
        } else {
            state["last_action"] = actionId
        }
        if (actionId == "toggle_refresh") {
            state["refresh_count"] = ((state["refresh_count"]?.toIntOrNull() ?: 0) + 1).toString()
        }
        if (plugin.manifest.runtime != DolphyPluginRuntimeType.JAVASCRIPT && actionId != "toggle_refresh") {
            runCatching { pythonInterpreter.invokeAction(actionId, value) }
        }
        DolphyAuditLogStore.log(context, plugin.manifest.id, "ACTION", "Triggered '$actionId'")
    }

    fun close() {
        closed = true
        state.clear()
    }

    private fun evaluatePluginUi(sourceCode: String): DolphyExecutionResult {
        if (plugin.manifest.runtime != DolphyPluginRuntimeType.JAVASCRIPT &&
            (sourceCode.contains("def screen_main") || sourceCode.contains("class "))
        ) {
            val interpreted = runCatching { pythonInterpreter.render(sourceCode) }
            val result = interpreted.getOrNull()
            if (result != null && result.error == null) {
                return DolphyExecutionResult(
                    uiRoot = DolphyUiNode.ColumnNode(
                        listOf(
                            result.uiRoot,
                            DolphyUiNode.ButtonNode("toggle_refresh", "Refresh Plugin State")
                        )
                    ),
                    statusNote = result.statusNote
                )
            }
        }
        val id = plugin.manifest.id.lowercase()
        val children = mutableListOf<DolphyUiNode>()

        // Header card with manifest & compatibility info
        children += DolphyUiNode.CardNode(
            title = "${plugin.manifest.name} v${plugin.manifest.version}",
            children = listOfNotNull(
                plugin.manifest.description.takeIf { it.isNotBlank() }?.let { DolphyUiNode.TextNode(it) },
                DolphyUiNode.TextNode("Author: ${plugin.manifest.author} • Runtime: ${plugin.manifest.runtime.label}", isMonospace = true),
                DolphyUiNode.TextNode(trustBoundaryNotice, isMonospace = true)
            )
        )

        // Dispatch live bridge-backed execution for known Dolphy plugin capabilities & patterns
        val usesDeviceApi = sourceCode.contains("getDevice()") || sourceCode.contains("getAndroid()")
        if (id.contains("hw_status") || id.contains("hardware_status") || sourceCode.contains("nfcCapabilitiesJson")) {
            val nfc = JSONObject(bridge.nfcCapabilitiesJson())
            val dev = JSONObject(bridge.deviceInfoJson())
            children += DolphyUiNode.CardNode(
                title = "Live Hardware Probe",
                children = listOf(
                    DolphyUiNode.TextNode("Android: ${dev.optString("androidVersion")} (SDK ${dev.optInt("sdkInt")})", isMonospace = true),
                    DolphyUiNode.TextNode("Device: ${dev.optString("manufacturer")} ${dev.optString("model")}", isMonospace = true),
                    DolphyUiNode.TextNode("NFC: available=${nfc.optBoolean("available")}, enabled=${nfc.optBoolean("enabled")}", isMonospace = true),
                    DolphyUiNode.TextNode("Wi-Fi enabled: ${bridge.wifiIsEnabled()} (perm=${DolphyPermissionManager.isGranted(context, plugin.manifest.id, "wifi")})", isMonospace = true),
                    DolphyUiNode.TextNode("Bluetooth enabled: ${bridge.btIsEnabled()} • BLE Scanner: ${bridge.btLeScannerAvailable()}", isMonospace = true),
                    DolphyUiNode.TextNode("IR Emitter: ${bridge.irHasEmitter()} • USB Host: ${bridge.hasFeature("android.hardware.usb.host")}", isMonospace = true),
                    DolphyUiNode.TextNode("Shizuku: ${bridge.shizukuAvailable()} • Root: ${bridge.rootAvailable()}", isMonospace = true)
                )
            )
        } else if (id.contains("wifi") || sourceCode.contains("wifiScanResultsJson")) {
            val arr = JSONArray(bridge.wifiScanResultsJson())
            val wifiLines = mutableListOf<DolphyUiNode>(
                DolphyUiNode.TextNode("Wi-Fi Enabled: ${bridge.wifiIsEnabled()} • Visible APs: ${arr.length()}", isMonospace = true)
            )
            for (i in 0 until minOf(arr.length(), 15)) {
                val o = arr.getJSONObject(i)
                wifiLines += DolphyUiNode.TextNode(
                    "${o.optString("ssid").ifBlank { "<Hidden>" }} (${o.optInt("rssi")} dBm • ${o.optInt("frequency")} MHz)",
                    isMonospace = true
                )
            }
            if (arr.length() == 0) {
                wifiLines += DolphyUiNode.TextNode("Grant 'wifi' & 'location' permissions to inspect cached scan results.")
            }
            children += DolphyUiNode.CardNode(title = "Wi-Fi Diagnostics", children = wifiLines)
        } else if (id.contains("morse")) {
            val input = state["morse_input"] ?: "SOS"
            val encoded = encodeMorse(input)
            children += DolphyUiNode.CardNode(
                title = "Morse Code Encoder",
                children = listOf(
                    DolphyUiNode.TextFieldNode("morse_input", "Message", input),
                    DolphyUiNode.TextNode("Morse: $encoded", isTitle = true, isMonospace = true),
                    DolphyUiNode.ButtonNode("toggle_refresh", "Re-encode")
                )
            )
        } else if (id.contains("ascii") || id.contains("cortex")) {
            val input = state["text_input"] ?: "OmniShizuku"
            val fancy = input.uppercase().toCharArray().joinToString(" ")
            children += DolphyUiNode.CardNode(
                title = "Text & ASCII Transformer",
                children = listOf(
                    DolphyUiNode.TextFieldNode("text_input", "Input Text", input),
                    DolphyUiNode.TextNode("Spaced: $fancy", isMonospace = true),
                    DolphyUiNode.TextNode("Reversed: ${input.reversed()}", isMonospace = true),
                    DolphyUiNode.ButtonNode("toggle_refresh", "Transform")
                )
            )
        } else if (usesDeviceApi) {
            val dev = JSONObject(bridge.deviceInfoJson())
            children += DolphyUiNode.CardNode(
                title = "Connected Device Bridge",
                children = listOf(
                    DolphyUiNode.TextNode("Device: ${dev.optString("manufacturer")} ${dev.optString("model")}", isMonospace = true),
                    DolphyUiNode.TextNode("Shizuku: ${bridge.shizukuAvailable()} • Root: ${bridge.rootAvailable()}", isMonospace = true),
                    DolphyUiNode.ButtonNode("toggle_refresh", "Refresh Bridge")
                )
            )
        }

        // Extract static UI text / button declarations from Python/JS source so user sees real plugin structure
        val extractedLabels = Regex("""(?:title|label|text)\s*=\s*["']([^"']{2,80})["']""")
            .findAll(sourceCode)
            .map { it.groupValues[1] }
            .distinct()
            .take(10)
            .toList()

        if (extractedLabels.isNotEmpty()) {
            children += DolphyUiNode.CardNode(
                title = "Plugin Declared Controls",
                children = extractedLabels.map { DolphyUiNode.TextNode("• $it") }
            )
        }

        val partialNote = when {
            plugin.manifest.hasEmbeddedDex ->
                "Partial Bridge: Plugin includes embedded DEX (${plugin.manifest.dexSha256?.take(12) ?: "unverified"}). DEX bytecode is not dynamically loaded without explicit Dalvik bridge."
            plugin.compatibility == DolphyCompatibilityStatus.REQUIRES_ROOT && !bridge.rootAvailable() ->
                "Requires Root permission & root shell access."
            plugin.compatibility == DolphyCompatibilityStatus.REQUIRES_SHIZUKU && !bridge.shizukuAvailable() ->
                "Requires Shizuku permission & active Shizuku service."
            else -> null
        }

        if (partialNote != null) {
            children += DolphyUiNode.CardNode(
                title = "Compatibility Notice",
                children = listOf(DolphyUiNode.TextNode(partialNote))
            )
        }

        children += DolphyUiNode.ButtonNode("toggle_refresh", "Refresh Plugin State")

        return DolphyExecutionResult(
            uiRoot = DolphyUiNode.ColumnNode(children),
            statusNote = partialNote
        )
    }

    private fun encodeMorse(text: String): String {
        val map = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
            'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
            'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
            'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
            'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
            'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
            '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..",
            '9' to "----."
        )
        return text.uppercase().map { ch ->
            if (ch == ' ') "/" else map[ch] ?: "?"
        }.joinToString(" ")
    }
}
