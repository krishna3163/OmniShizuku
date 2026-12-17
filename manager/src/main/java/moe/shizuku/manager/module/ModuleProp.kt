package moe.shizuku.manager.module

/**
 * What a module says about itself, read from the `module.prop` at the root of its zip.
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

        val ID_PATTERN = AxBridgeProtocol.AXERON_ID_REGEX
        val BANNER_NAMES = listOf("banner.png", "banner.jpg", "banner.jpeg", "banner.webp")
        val WEB_UI_NAMES = listOf("webroot", "webui", "web")
        val WEB_UI_ENTRY = "index.html"

        fun parse(text: String): ModuleProp? {
            val values = linkedMapOf<String, String>()
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEach

                val separator = line.indexOf('=')
                if (separator <= 0) return@forEach

                val key = line.substring(0, separator).trim().lowercase()
                values[key] = line.substring(separator + 1).trim()
            }

            val id = values["id"].orEmpty()
            val name = values["name"].orEmpty()
            if (!ID_PATTERN.matches(id) || name.isEmpty()) return null

            val minSdk = values["minsdk"]?.toIntOrNull()
                ?: values["minandroid"]?.toIntOrNull()

            return ModuleProp(
                id = id,
                name = name,
                version = values["version"],
                versionCode = values["versioncode"]?.toLongOrNull(),
                author = values["author"],
                description = values["description"],
                banner = values["banner"],
                webUi = values["webui"],
                action = values["action"] ?: DEFAULT_ACTION,
                usesShellBridge = values["usesshellbridge"]?.lowercase() == "true" ||
                    values["shellbridge"]?.lowercase() == "true",
                axeronPlugin = values["axeronplugin"]?.toLongOrNull(),
                minSdk = minSdk
            )
        }
    }
}
