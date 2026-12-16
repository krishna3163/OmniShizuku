package moe.shizuku.manager.feature.dolphy

import java.security.MessageDigest

object DolphyPluginManifestParser {
    const val MAX_PLUGIN_BYTES: Long = 5L * 1024L * 1024L

    private val idRegex = Regex("^[a-zA-Z0-9._-]{2,64}$")
    private val pyAssignRegex = Regex("""^__(id|name|version|author|icon|description)__\s*=\s*["'](.+?)["']\s*$""", RegexOption.MULTILINE)
    private val pyPermsRegex = Regex("""^__permissions__\s*=\s*\[(.*?)\]\s*$""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
    private val pyDepsRegex = Regex("""^__dependencies__\s*=\s*\[(.*?)\]\s*$""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
    private val jsMetaRegex = Regex("""^\s*//\s*@(id|name|version|author|icon|description|permissions)\s+(.+?)\s*$""", RegexOption.MULTILINE)
    private val dexShaRegex = Regex("""^DEX_SHA256\s*=\s*["']([a-fA-F0-9]{64})["']""", RegexOption.MULTILINE)

    fun isValidPluginId(id: String): Boolean = idRegex.matches(id.trim()) && !id.contains("..")

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun parseAndValidate(sourceCode: String, fallbackId: String? = null): Result<DolphyPluginManifest> {
        if (sourceCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Plugin source is empty"))
        }
        if (sourceCode.length > MAX_PLUGIN_BYTES) {
            return Result.failure(IllegalArgumentException("Plugin exceeds 5 MB size limit"))
        }

        val pyMap = mutableMapOf<String, String>()
        pyAssignRegex.findAll(sourceCode).forEach { m ->
            pyMap[m.groupValues[1]] = m.groupValues[2].trim()
        }

        val jsMap = mutableMapOf<String, String>()
        jsMetaRegex.findAll(sourceCode).forEach { m ->
            jsMap[m.groupValues[1]] = m.groupValues[2].trim()
        }

        val isJs = pyMap.isEmpty() && (jsMap.isNotEmpty() || sourceCode.contains("function onLoad") || sourceCode.contains("function render"))
        val hasDex = sourceCode.contains("DEX_DATA")
        val dexSha = dexShaRegex.find(sourceCode)?.groupValues?.getOrNull(1)

        val rawId = (pyMap["id"] ?: jsMap["id"] ?: fallbackId ?: "").trim()
        if (!isValidPluginId(rawId)) {
            return Result.failure(IllegalArgumentException("Invalid or missing plugin ID '$rawId'"))
        }

        val name = (pyMap["name"] ?: jsMap["name"] ?: rawId).trim()
        val version = (pyMap["version"] ?: jsMap["version"] ?: "1.0.0").trim()
        val author = (pyMap["author"] ?: jsMap["author"] ?: "Unknown").trim()
        val icon = (pyMap["icon"] ?: jsMap["icon"] ?: "extension").trim()
        val description = (pyMap["description"] ?: jsMap["description"] ?: "").trim()

        val permissions = mutableListOf<String>()
        pyPermsRegex.find(sourceCode)?.groupValues?.getOrNull(1)?.let { inside ->
            Regex("""["']([^"']+)["']""").findAll(inside).forEach { m ->
                permissions += m.groupValues[1].trim()
            }
        }
        jsMap["permissions"]?.split(",")?.forEach { p ->
            val trimmed = p.trim()
            if (trimmed.isNotEmpty()) permissions += trimmed
        }

        val dependencies = mutableListOf<String>()
        pyDepsRegex.find(sourceCode)?.groupValues?.getOrNull(1)?.let { inside ->
            Regex("""["']([^"']+)["']""").findAll(inside).forEach { m ->
                dependencies += m.groupValues[1].trim()
            }
        }

        val runtime = when {
            isJs -> DolphyPluginRuntimeType.JAVASCRIPT
            hasDex -> DolphyPluginRuntimeType.PYTHON_WITH_DEX
            sourceCode.contains("class ") || sourceCode.contains("def ") -> DolphyPluginRuntimeType.PYTHON
            else -> DolphyPluginRuntimeType.UNKNOWN
        }

        return Result.success(
            DolphyPluginManifest(
                id = rawId,
                name = name,
                version = version,
                description = description,
                author = author,
                icon = icon,
                permissions = permissions.distinct(),
                dependencies = dependencies.distinct(),
                runtime = runtime,
                hasEmbeddedDex = hasDex,
                dexSha256 = dexSha
            )
        )
    }

    fun evaluateCompatibility(manifest: DolphyPluginManifest, sourceCode: String): DolphyCompatibilityStatus {
        if (DolphySafetyPolicy.evaluateSafetyBlockReason(manifest.id, manifest.name, manifest.permissions, sourceCode) != null) {
            return DolphyCompatibilityStatus.BLOCKED_SAFETY_POLICY
        }
        if (manifest.runtime == DolphyPluginRuntimeType.UNKNOWN) {
            return DolphyCompatibilityStatus.UNSUPPORTED_RUNTIME
        }
        val perms = manifest.permissions.map { it.lowercase() }
        if ("root" in perms) return DolphyCompatibilityStatus.REQUIRES_ROOT
        if ("shizuku" in perms) return DolphyCompatibilityStatus.REQUIRES_SHIZUKU
        if (manifest.hasEmbeddedDex) return DolphyCompatibilityStatus.PARTIAL_BRIDGE
        return DolphyCompatibilityStatus.COMPATIBLE
    }

    /**
     * Semantic-tolerant version comparison: returns > 0 if v1 > v2, < 0 if v1 < v2, 0 if equal.
     */
    fun compareVersions(v1: String, v2: String): Int {
        val p1 = v1.trim().trimStart('v', 'V').split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val p2 = v2.trim().trimStart('v', 'V').split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val len = maxOf(p1.size, p2.size)
        for (i in 0 until len) {
            val a = p1.getOrElse(i) { 0 }
            val b = p2.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}
