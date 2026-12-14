package moe.shizuku.manager.dolphy

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class DolphyCatalogPlugin(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val category: String,
    val version: String,
    val author: String,
    val updatedAt: String,
    val sourceUrl: String,
    val packagePath: String
)

data class IrRemoteButton(
    val name: String,
    val frequencyHz: Int,
    val pattern: IntArray
)

data class IrRemotePack(
    val name: String,
    val category: String,
    val buttons: List<IrRemoteButton>,
    val sourceFile: File? = null
)

/**
 * Fetches on-demand Dolphy hardware packs (Flipper-IRDB & Dolphy-app-Plugins) into app-private
 * storage so the base OmniShizuku APK stays lightweight without sacrificing hardware functionality.
 */
object DolphyPluginsRepository {

    private const val DOLPHY_PLUGINS_CATALOG_URL =
        "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/index.json"
    private const val FLIPPER_IRDB_SAMPLE_BASE =
        "https://raw.githubusercontent.com/logickoder/Flipper-IRDB/main"

    fun packsRoot(context: Context): File =
        File(context.filesDir, "dolphy/plugins").apply { mkdirs() }

    fun irdbRoot(context: Context): File =
        File(context.filesDir, "dolphy/irdb").apply { mkdirs() }

    fun builtInQuickIrPack(): IrRemotePack = IrRemotePack(
        name = "Universal TV Quick Keys",
        category = "NEC Standard",
        buttons = listOf(
            IrRemoteButton("Power Toggle", 38000, necPattern(0x20DF, 0x10EF)),
            IrRemoteButton("Mute", 38000, necPattern(0x20DF, 0x906F)),
            IrRemoteButton("Volume +", 38000, necPattern(0x20DF, 0x40BF)),
            IrRemoteButton("Volume -", 38000, necPattern(0x20DF, 0xC03F)),
            IrRemoteButton("Input / Source", 38000, necPattern(0x20DF, 0xD02F))
        )
    )

    private fun necPattern(address: Int, command: Int): IntArray {
        val out = ArrayList<Int>(68)
        out.add(9000); out.add(4500)
        val frame = ((address and 0xFFFF) shl 16) or (command and 0xFFFF)
        for (bit in 31 downTo 0) {
            out.add(560)
            out.add(if (((frame ushr bit) and 1) == 1) 1690 else 560)
        }
        out.add(560)
        return out.toIntArray()
    }

    suspend fun fetchRemotePluginCatalog(): Result<List<DolphyCatalogPlugin>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(DOLPHY_PLUGINS_CATALOG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "OmniShizuku-Dolphy")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) error("Catalog request failed: HTTP $code")

            val root = JSONObject(body)
            require(root.optString("format") == "dolphy-plugins-v1") {
                "Unsupported Dolphy catalog format"
            }
            val array = root.optJSONArray("plugins") ?: error("Catalog is missing the plugins array")
            require(root.optInt("count", -1) == array.length()) {
                "Catalog count does not match its plugin entries"
            }

            val result = ArrayList<DolphyCatalogPlugin>(array.length())
            val seenIds = HashSet<String>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.opt("id")?.toString().orEmpty()
                val name = obj.optString("name").trim()
                val packagePath = obj.optString("file").trim()
                val downloadUrl = obj.optString("download_url").trim()
                val url = URL(downloadUrl)

                if (id.isBlank() || name.isBlank() || !seenIds.add(id)) {
                    error("Invalid or duplicate plugin identity at catalog index $i")
                }
                if (!packagePath.startsWith("plugins/") || !packagePath.endsWith(".dolphyplugin")) {
                    error("Invalid package path for $name")
                }
                if (url.protocol != "https" ||
                    url.host != "raw.githubusercontent.com" ||
                    !url.path.startsWith("/krishna3163/Dolphy-app-Plugins/") ||
                    !url.path.endsWith(".dolphyplugin")
                ) {
                    error("Rejected untrusted package URL for $name")
                }

                val descriptionValue = obj.opt("description")
                val description = if (descriptionValue is JSONObject) {
                    descriptionValue.optString("en").ifBlank { descriptionValue.optString("ru") }
                } else {
                    descriptionValue?.toString().orEmpty()
                }
                result.add(
                    DolphyCatalogPlugin(
                        id = id,
                        name = name,
                        description = description.ifBlank { "No description provided." },
                        downloadUrl = downloadUrl,
                        category = "Dolphy Plugins",
                        version = obj.optString("version", "Unknown"),
                        author = obj.optString("author", "Community"),
                        updatedAt = obj.optString("updated_at"),
                        sourceUrl = obj.optString("post_url"),
                        packagePath = packagePath
                    )
                )
            }
            result
        }
    }

    suspend fun downloadFileToDir(url: String, targetDir: File, fileName: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "OmniShizuku-Dolphy")
                }
                if (conn.responseCode !in 200..299) {
                    val code = conn.responseCode
                    conn.disconnect()
                    error("HTTP $code")
                }
                val dest = File(targetDir, safeName)
                conn.inputStream.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                conn.disconnect()
                dest
            }
        }

    fun listInstalledPacks(context: Context): List<File> =
        (packsRoot(context).listFiles().orEmpty().toList() +
            irdbRoot(context).listFiles().orEmpty().toList())
            .filter { it.isFile }
            .sortedBy { it.name.lowercase() }

    fun parseFlipperIrFile(file: File): IrRemotePack? {
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        val blocks = text.split("#")
        val buttons = mutableListOf<IrRemoteButton>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }
            val name = lines.firstOrNull { it.startsWith("name:") }?.substringAfter("name:")?.trim() ?: continue
            val freq = lines.firstOrNull { it.startsWith("frequency:") }?.substringAfter("frequency:")?.trim()?.toIntOrNull()
                ?: 38000
            val dataLine = lines.firstOrNull { it.startsWith("data:") }?.substringAfter("data:")?.trim()
            if (!dataLine.isNullOrBlank()) {
                val timings = dataLine.split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }.toIntArray()
                if (timings.isNotEmpty()) {
                    buttons.add(IrRemoteButton(name, freq, timings))
                }
            }
        }
        return if (buttons.isEmpty()) null else IrRemotePack(file.nameWithoutExtension, "Flipper .ir", buttons, file)
    }

    fun clearAllDownloads(context: Context): Int {
        var count = 0
        listInstalledPacks(context).forEach {
            if (it.delete()) count++
        }
        return count
    }

    fun defaultIrPackUrl(path: String): String = "$FLIPPER_IRDB_SAMPLE_BASE/$path"
}
