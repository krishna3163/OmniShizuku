// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.ghostnetwork

/**
 * Clean-room preset catalog for Ghost Network Controller inside OmniShizuku.
 * Treated as strictly allowlisted operations; imported JSON is untrusted data
 * and may never execute arbitrary shell commands or touch emergency paths.
 */
object GhostNetworkPresetCatalog {

    const val CURRENT_SCHEMA_VERSION = 1
    const val MAX_IMPORT_BYTES = 16_384

    private val idPattern = Regex("^[a-z0-9][a-z0-9-]{1,47}$")
    private val safeValuePattern = Regex("^[A-Za-z0-9_.,:=\\-/]{1,64}$")

    val builtInPresets: List<GhostPreset> = listOf(
        builtIn("universal-android", "Universal Android", "Baseline conservative profile prioritizing mobile data continuity.", GhostOemFamily.entries.toSet(), 31, 36, GhostRiskLevel.MEDIUM, "data_preferred_voice_paused"),
        builtIn("stock-pixel", "Stock Android / Pixel", "Tuned for Google Pixel and near-AOSP telephony stacks with IMS inspection.", setOf(GhostOemFamily.PIXEL_AOSP, GhostOemFamily.OTHER_AOSP), 31, 36, GhostRiskLevel.MEDIUM, "pixel_ims_data_only"),
        builtIn("samsung-one-ui", "Samsung One UI", "Conservative One UI profile avoiding unsupported CSC-specific IMS toggles.", setOf(GhostOemFamily.SAMSUNG_ONE_UI), 31, 36, GhostRiskLevel.MEDIUM, "oneui_call_policy_guarded"),
        builtIn("xiaomi-hyperos", "Xiaomi HyperOS / MIUI", "Accounts for MIUI/HyperOS radio policy resets across reboots.", setOf(GhostOemFamily.XIAOMI_HYPER_OS), 31, 36, GhostRiskLevel.MEDIUM, "hyperos_data_keep_alive"),
        builtIn("oneplus-oxygenos", "OnePlus OxygenOS", "Dual-SIM aware OxygenOS profile with VoLTE verification step.", setOf(GhostOemFamily.ONEPLUS_OXYGEN_OS), 31, 36, GhostRiskLevel.MEDIUM, "oxygen_dual_sim_guarded"),
        builtIn("vivo-iqoo", "vivo / iQOO", "Guarded profile for FuntouchOS and OriginOS builds.", setOf(GhostOemFamily.VIVO_IQOO), 31, 36, GhostRiskLevel.HIGH, "vivo_guarded_policy"),
        builtIn("legacy-android", "Legacy Android (8-11)", "Inspection-focused mode for Android 8-11 devices.", setOf(GhostOemFamily.LEGACY_ANDROID), 26, 30, GhostRiskLevel.LOW, "inspect_only")
    )

    fun validatePreset(preset: GhostPreset): String? {
        if (!idPattern.matches(preset.id)) return "Preset id must be lowercase alphanumeric with hyphens (2-48 chars)."
        if (preset.name.isBlank() || preset.name.length > 64) return "Preset name must be 1-64 characters."
        if (preset.schemaVersion != CURRENT_SCHEMA_VERSION) return "Unsupported schemaVersion: ${preset.schemaVersion}."
        if (preset.minApiLevel < 26 || preset.maxApiLevel > 36 || preset.minApiLevel > preset.maxApiLevel) return "Invalid API range."
        if (preset.risk == GhostRiskLevel.BLOCKED) return "Blocked presets cannot be applied."
        if (preset.applyOperations.isEmpty()) return "Preset must contain at least one allowlisted operation."
        if (preset.applyOperations.any { it.touchesEmergencyPath }) return "Presets may never modify emergency calling paths."
        if (preset.applyOperations.any { !safeValuePattern.matches(it.targetValue) }) return "Preset contains unsafe operation value."
        return null
    }

    fun rejectUnsafeImportJson(rawJson: String): String? {
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) {
            return "Import payload exceeds maximum allowed size ($MAX_IMPORT_BYTES bytes)."
        }
        val forbidden = listOf("\"command\"", "\"shell\"", "\"exec\"", "\"script\"", "rm -rf", ";", "&&", "|", "`", "$(")
        if (forbidden.any { rawJson.contains(it, ignoreCase = true) }) {
            return "Imported preset contains forbidden shell or script directives."
        }
        return null
    }

    private val allowedCustomPrefixes = listOf(
        "cmd phone ",
        "cmd connectivity ",
        "settings put ",
        "settings get ",
        "settings delete ",
        "pm disable-user ",
        "pm enable "
    )

    private val forbiddenCustomTokens = listOf(";", "&&", "`", "$(", ">", "<", "\n", "\r")

    fun validateCustomCommand(rawCommand: String): String? {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return "Command cannot be empty."
        if (cmd.length > 200) return "Command exceeds 200 characters."
        if (forbiddenCustomTokens.any { cmd.contains(it) }) {
            return "Shell chaining, redirection, and subshells are not allowed in custom presets."
        }
        val withoutOptionalIgnore = cmd.removeSuffix("|| true").trim()
        if (withoutOptionalIgnore.contains("|")) {
            return "Piping is not allowed in custom presets (only a trailing '|| true' is supported)."
        }
        if (allowedCustomPrefixes.none { withoutOptionalIgnore.startsWith(it) }) {
            return "Custom commands must start with an allowlisted telephony/settings/pm command."
        }
        return null
    }

    private fun builtIn(
        id: String,
        name: String,
        description: String,
        oems: Set<GhostOemFamily>,
        minApi: Int,
        maxApi: Int,
        risk: GhostRiskLevel,
        value: String
    ): GhostPreset = GhostPreset(
        id = id,
        name = name,
        description = description,
        supportedOems = oems,
        minApiLevel = minApi,
        maxApiLevel = maxApi,
        applyOperations = listOf(
            GhostOperationSpec("$id-query", AllowedGhostOperationType.QUERY_IMS_CAPABILITY, targetValue = "status", mandatory = false),
            GhostOperationSpec(
                id = "$id-apply",
                type = if (value == "inspect_only") AllowedGhostOperationType.QUERY_NETWORK_STATE else AllowedGhostOperationType.SET_CELLULAR_CALL_POLICY,
                targetValue = value,
                mandatory = true
            )
        ),
        restoreOperations = listOf(
            GhostOperationSpec("$id-restore", AllowedGhostOperationType.RESTORE_CELLULAR_CALL_POLICY, targetValue = "original", mandatory = true)
        ),
        risk = risk,
        schemaVersion = CURRENT_SCHEMA_VERSION,
        isBuiltIn = true
    )
}
