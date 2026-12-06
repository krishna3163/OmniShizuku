package moe.shizuku.manager.feature.plugin

import android.net.Uri
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Copyable prompts, APIs, MCP setup guides, and submission formatters shown inside the
 * Labs `(i)` Developer & AI Guide and Upload flow.
 */
object PluginGuideTemplates {

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    const val AI_SECURITY_AUDIT_PROMPT = """Audit this OmniShizuku plugin ZIP before I install it on my Android device.
Inspect every file (`module.prop`, `action.sh`, `service.sh`, `webroot/**`, `AndroidManifest.xml`, scripts, and source code):
1. Check for destructive commands (`rm -rf`, flashing partitions, modifying `/data/system` or locking out ADB/package manager).
2. Check for hidden downloads, `curl | sh`, encoded/obfuscated payloads, reverse shells, or unexpected network endpoints.
3. Check for sensitive data access (contacts, call logs, SMS, clipboard, credentials, banking packages, accessibility keylogging).
4. Summarize exact permissions and shell commands used, and conclude clearly with SAFE, CAUTION, or UNSAFE."""

    const val AI_PLUGIN_MAKER_PROMPT = """Build an OmniShizuku Labs plugin for my use case. You can choose the simplest compatible format:

Option A — ADB Module ZIP (best for shell/settings/service/WebUI plugins, works inside OmniShizuku with zero separate app icon):
- `module.prop`: id=<lowercase_id>, name=<Title>, version=v1.0.0, versionCode=1, author=<You>, description=<Short summary>, usesShellBridge=true
- `webroot/index.html`: responsive Material-like UI calling `window.Shizuku.getModuleInfo()` and `window.Shizuku.exec(command)`
- Optional `action.sh` and `service.sh` (POSIX sh, avoid GNU-only flags, handle errors cleanly)
- Package everything cleanly at the ZIP root (no nested folder).

Option B — Standalone Plugin APK OR Open-Source Shizuku App Integration (best for native Android UI, Accessibility, Audio, Background Services):
- Export an Activity with `<intent-filter><action android:name="moe.shizuku.plugin.ACTION_LAB_PLUGIN" /></intent-filter>`
- Add `<meta-data>` keys: `moe.shizuku.plugin.id`, `moe.shizuku.plugin.name`, `moe.shizuku.plugin.description`, `moe.shizuku.plugin.category`, `moe.shizuku.plugin.requires_shizuku`
- Use Shizuku Android API (`rikka.shizuku:api`) cleanly with user-consent checks.
- Also provide safety notes, minimum Android SDK, and test instructions."""

    const val MCP_CONFIG_SNIPPET = """{
  "mcpServers": {
    "omnishizuku-fixer": {
      "command": "python",
      "args": ["tools/mcp/omnishizuku-fixer/server.py"]
    }
  }
}

Available MCP tools for AI agents (Claude, Cursor, Windsurf, Gemini CLI, Codex):
- `get_project_guide` & `list_labs`: Read live architecture & avoid duplicate features
- `analyze_lab_use_case`: Check Shizuku vs Root vs Android API feasibility
- `scaffold_plugin`: Generate complete ADB Module ZIP or OmniPlugin APK contract project
- `audit_plugin_zip`: Scan a plugin `.zip` for dangerous shell/network/exfiltration patterns
- `probe_adb`: Verify shell commands and logs on a connected device
- `run_checks` & `create_fix_pr`: Test and submit your contribution to GitHub"""

    const val PLUGIN_API_CONTRACT_SNIPPET = """// 1. Open Plugin APK Contract (AndroidManifest.xml)
<activity android:name=".PluginEntryActivity" android:exported="true">
    <intent-filter>
        <action android:name="moe.shizuku.plugin.ACTION_LAB_PLUGIN" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
    <meta-data android:name="moe.shizuku.plugin.id" android:value="com.example.myplugin" />
    <meta-data android:name="moe.shizuku.plugin.name" android:value="My Plugin" />
    <meta-data android:name="moe.shizuku.plugin.description" android:value="What it does" />
    <meta-data android:name="moe.shizuku.plugin.category" android:value="Utilities" />
    <meta-data android:name="moe.shizuku.plugin.requires_shizuku" android:value="true" />
</activity>

// 2. WebUI JS Bridge inside ADB Module (`webroot/index.html`)
const info = JSON.parse(window.Shizuku.getModuleInfo());
const res = JSON.parse(window.Shizuku.exec("settings get global private_dns_mode"));"""

    fun buildSubmissionRecord(
        name: String,
        description: String,
        author: String,
        repoFullName: String,
        kind: PluginKind,
        packageName: String?,
        directUrl: String?,
        license: String,
        requiresShizuku: Boolean,
        category: String = "Plugins",
    ): StorePluginRecord {
        val cleanRepo = repoFullName.trim()
        val idPrefix = if (kind == PluginKind.ADB_MODULE) "adbmodule" else "plugin"
        val slug = (packageName?.takeIf { it.isNotBlank() } ?: cleanRepo.substringAfter('/').ifBlank { name })
            .lowercase()
            .replace(Regex("[^a-z0-9._-]"), "_")
        return StorePluginRecord(
            id = "$idPrefix.$slug",
            name = name.trim(),
            description = description.trim(),
            author = author.trim().ifBlank { cleanRepo.substringBefore('/').ifBlank { "Community" } },
            repoFullName = cleanRepo,
            category = category,
            kind = kind,
            packageName = packageName?.trim()?.takeIf { it.isNotBlank() },
            moduleId = if (kind == PluginKind.ADB_MODULE) cleanRepo.substringAfter('/').ifBlank { slug } else null,
            zipUrl = directUrl?.trim()?.takeIf { kind == PluginKind.ADB_MODULE && it.isNotBlank() },
            apkUrl = directUrl?.trim()?.takeIf { kind == PluginKind.COMPANION_APK && it.isNotBlank() },
            license = license.trim().ifBlank { "GPL-3.0" },
            requiresShizuku = requiresShizuku,
            verifiedByCurator = false,
            stars = 0,
        )
    }

    fun formatSubmissionJson(record: StorePluginRecord): String =
        prettyJson.encodeToString(record)

    fun buildGitHubSubmissionUrl(record: StorePluginRecord, notes: String = ""): String {
        val title = "[Plugin Submission] ${record.name}"
        val body = buildString {
            appendLine("## Plugin Submission for OmniShizuku Labs Store")
            appendLine()
            appendLine("- **Name:** ${record.name}")
            appendLine("- **Type:** ${record.kind.name}")
            appendLine("- **Repository:** https://github.com/${record.repoFullName}")
            record.packageName?.let { appendLine("- **Package ID:** `$it`") }
            appendLine("- **License:** ${record.license}")
            appendLine("- **Requires Shizuku:** ${record.requiresShizuku}")
            appendLine("- **Description:** ${record.description}")
            if (notes.isNotBlank()) {
                appendLine()
                appendLine("### Security & Testing Notes")
                appendLine(notes.trim())
            }
            appendLine()
            appendLine("### `plugins/store.json` Entry")
            appendLine("```json")
            appendLine(formatSubmissionJson(record))
            appendLine("```")
        }
        return "https://github.com/krishna3163/OmniShizuku/issues/new" +
            "?title=${Uri.encode(title)}" +
            "&labels=${Uri.encode("plugin-submission")}" +
            "&body=${Uri.encode(body)}"
    }
}
