package moe.shizuku.manager.module

sealed class ModulePropParseResult {
    data class Valid(val prop: ModuleProp) : ModulePropParseResult()
    data class Invalid(val reason: String) : ModulePropParseResult()
}

/**
 * Canonical `module.prop` representation, parser, and validator shared across catalog
 * inspection, installation, update detection, listing, and execution.
 */
data class ModuleProp(
    val id: String,
    val name: String,
    val version: String?,
    val versionCode: Long?,
    val author: String?,
    val description: String?,
    /** The banner file the module named, or null to fall back to the conventional names. */
    val banner: String?,
    /** The WebUI directory the module named, or null to fall back to the conventional names. */
    val webUi: String?,
    /** The script an action runs, relative to the module directory. Defaults to `action.sh`. */
    val action: String,
    /** Whether the module asks for the WebUI's shell bridge; a module without it gets no bridge. */
    val usesShellBridge: Boolean,
    /** AxManager plugin API version code if declared via `axeronPlugin=...`. */
    val axeronPlugin: Long? = null,
    /** Minimum Android SDK version if declared via `minSdk=...` or `minAndroid=...`. */
    val minSdk: Int? = null,
) {
    /** True only when `axeronPlugin` is a positive integer and `id` matches the official regex. */
    val isAxManagerPlugin: Boolean
        get() = axeronPlugin != null && axeronPlugin > 0L && ID_PATTERN.matches(id)

    companion object {
        const val FILE_NAME = "module.prop"

        const val DEFAULT_ACTION = "action.sh"
        const val SERVICE_SCRIPT = "service.sh"
        const val MAX_ID_LENGTH = 64
        const val MAX_FIELD_LENGTH = 1024

        val ID_PATTERN = AxBridgeProtocol.AXERON_ID_REGEX
        val BANNER_NAMES = listOf("banner.png", "banner.jpg", "banner.jpeg", "banner.webp")
        val WEB_UI_NAMES = listOf("webroot", "webui", "web")
        val WEB_UI_ENTRY = "index.html"

        /**
         * Parses `module.prop` deterministically (BOM-stripped, CRLF-normalized, duplicate keys
         * resolved last-write-wins) and returns an explicit [ModulePropParseResult].
         */
        fun parseDetailed(text: String): ModulePropParseResult {
            val normalized = text
                .removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace("\r", "\n")

            val values = linkedMapOf<String, String>()
            normalized.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach

                val separator = line.indexOf('=')
                if (separator <= 0) return@forEach

                val key = line.substring(0, separator).trim().lowercase()
                if (key.isEmpty()) return@forEach

                val value = line.substring(separator + 1).trim()
                values[key] = value.take(MAX_FIELD_LENGTH)
            }

            val id = values["id"].orEmpty().trim()
            if (id.isEmpty()) {
                return ModulePropParseResult.Invalid("Missing required 'id' field in module.prop.")
            }
            if (id.length > MAX_ID_LENGTH) {
                return ModulePropParseResult.Invalid("Module id exceeds maximum length of $MAX_ID_LENGTH characters.")
            }
            if (id.contains("..") || id.contains('/') || id.contains('\\')) {
                return ModulePropParseResult.Invalid("Module id contains forbidden path traversal characters: '$id'.")
            }
            if (!ID_PATTERN.matches(id)) {
                return ModulePropParseResult.Invalid(
                    "Invalid module id '$id'. Must match ${ID_PATTERN.pattern}."
                )
            }

            val name = values["name"].orEmpty().trim()
            if (name.isEmpty()) {
                return ModulePropParseResult.Invalid("Missing required 'name' field in module.prop.")
            }

            val minSdk = values["minsdk"]?.toIntOrNull()?.takeIf { it in 1..99 }
                ?: values["minandroid"]?.toIntOrNull()?.takeIf { it in 1..99 }

            val rawAction = values["action"]?.takeIf { it.isNotBlank() } ?: DEFAULT_ACTION
            val safeAction = if (rawAction.contains("..") || rawAction.startsWith("/")) {
                return ModulePropParseResult.Invalid("Invalid 'action' script path: '$rawAction'.")
            } else {
                rawAction
            }

            return ModulePropParseResult.Valid(
                ModuleProp(
                    id = id,
                    name = name,
                    version = values["version"]?.takeIf { it.isNotBlank() },
                    versionCode = values["versioncode"]?.toLongOrNull(),
                    author = values["author"]?.takeIf { it.isNotBlank() },
                    description = values["description"]?.takeIf { it.isNotBlank() },
                    banner = values["banner"]?.takeIf { it.isNotBlank() },
                    webUi = values["webui"]?.takeIf { it.isNotBlank() },
                    action = safeAction,
                    usesShellBridge = values["usesshellbridge"]?.equals("true", ignoreCase = true) == true ||
                        values["shellbridge"]?.equals("true", ignoreCase = true) == true,
                    axeronPlugin = values["axeronplugin"]?.toLongOrNull()?.takeIf { it > 0L },
                    minSdk = minSdk
                )
            )
        }

        fun parse(text: String): ModuleProp? = when (val result = parseDetailed(text)) {
            is ModulePropParseResult.Valid -> result.prop
            is ModulePropParseResult.Invalid -> null
        }
    }
}
