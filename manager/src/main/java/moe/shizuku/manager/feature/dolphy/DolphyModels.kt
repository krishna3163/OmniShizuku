package moe.shizuku.manager.feature.dolphy

import kotlinx.serialization.Serializable

enum class DolphyPluginRuntimeType(val label: String) {
    PYTHON("Python (BasePlugin)"),
    PYTHON_WITH_DEX("Python + Embedded DEX"),
    JAVASCRIPT("JavaScript"),
    UNKNOWN("Unknown")
}

enum class DolphyCompatibilityStatus(val label: String, val canRun: Boolean) {
    COMPATIBLE("Compatible", true),
    PARTIAL_BRIDGE("Partial Bridge (Limited APIs)", true),
    REQUIRES_SHIZUKU("Requires Shizuku", true),
    REQUIRES_ROOT("Requires Root", true),
    BLOCKED_SAFETY_POLICY("Blocked by Safety Policy", false),
    UNSUPPORTED_RUNTIME("Unsupported Runtime", false)
}

@Serializable
data class DolphyPluginManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val author: String = "Unknown",
    val icon: String = "extension",
    val permissions: List<String> = emptyList(),
    val dependencies: List<String> = emptyList(),
    val runtime: DolphyPluginRuntimeType = DolphyPluginRuntimeType.PYTHON,
    val hasEmbeddedDex: Boolean = false,
    val dexSha256: String? = null,
    val isLibrary: Boolean = false
)

@Serializable
data class DolphyInstalledPlugin(
    val manifest: DolphyPluginManifest,
    val filePath: String,
    val sha256: String,
    val sizeBytes: Long,
    val enabled: Boolean = true,
    val installedAtMs: Long = System.currentTimeMillis(),
    val sourceRepo: String = "krishna3163/Dolphy-app-Plugins",
    val compatibility: DolphyCompatibilityStatus = DolphyCompatibilityStatus.COMPATIBLE,
    val crashCount: Int = 0,
    val quarantined: Boolean = false,
    val lastError: String? = null,
    val grantedPermissions: List<String> = emptyList(),
    val userConsentAccepted: Boolean = false
)

@Serializable
data class DolphyAuditLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val pluginId: String,
    val action: String,
    val detail: String,
    val isError: Boolean = false
)

data class DolphyCapabilityRow(
    val capability: String,
    val backend: String,
    val available: Boolean,
    val statusDetail: String
)

sealed class DolphyUiNode {
    data class ColumnNode(val children: List<DolphyUiNode>) : DolphyUiNode()
    data class RowNode(val children: List<DolphyUiNode>) : DolphyUiNode()
    data class CardNode(val title: String? = null, val children: List<DolphyUiNode>) : DolphyUiNode()
    data class TextNode(val text: String, val isTitle: Boolean = false, val isMonospace: Boolean = false) : DolphyUiNode()
    data class ButtonNode(val id: String, val label: String, val enabled: Boolean = true) : DolphyUiNode()
    data class SwitchNode(
        val id: String,
        val label: String,
        val checked: Boolean,
        val subtitle: String? = null,
        val enabled: Boolean = true
    ) : DolphyUiNode()
    data class SliderNode(
        val id: String,
        val label: String,
        val value: Float,
        val min: Float = 0f,
        val max: Float = 100f,
        val steps: Int = 0
    ) : DolphyUiNode()
    data class DropdownNode(
        val id: String,
        val label: String,
        val options: List<String>,
        val selectedIndex: Int,
        val enabled: Boolean = true
    ) : DolphyUiNode()
    data class LogPanelNode(val text: String, val maxHeightDp: Int = 220) : DolphyUiNode()
    data class TextFieldNode(val id: String, val label: String, val value: String) : DolphyUiNode()
    data class ProgressNode(val label: String? = null, val progress: Float? = null) : DolphyUiNode()
    data object DividerNode : DolphyUiNode()
}

object DolphySafetyPolicy {
    private val blockedKeywords = listOf(
        "ble_spam",
        "signal_jammer",
        "jammer",
        "wifi_stresser",
        "stresser",
        "bruteforce",
        "icloud_spoof",
        "bt_pwn",
        "pwn",
        "deauth"
    )

    fun evaluateSafetyBlockReason(id: String, name: String, permissions: List<String>, sourceCode: String): String? {
        val idLower = id.lowercase()
        val nameLower = name.lowercase()
        val permsLower = permissions.map { it.lowercase() }

        if ("ble_spam" in permsLower) {
            return "Blocked by OmniShizuku Safety Policy: BLE advertisement spam against third-party devices is disallowed."
        }
        val hit = blockedKeywords.firstOrNull { kw -> idLower.contains(kw) || nameLower.contains(kw) }
        if (hit != null) {
            return "Blocked by OmniShizuku Safety Policy ($hit): unauthorized jamming, stress attacks, credential brute-forcing, or spoofing tools are not permitted."
        }
        if (sourceCode.contains("BleSpamRuntime") || sourceCode.contains("aireplay") || sourceCode.contains("mdk4")) {
            return "Blocked by OmniShizuku Safety Policy: plugin references disallowed RF/BLE disruption routines."
        }
        return null
    }
}
