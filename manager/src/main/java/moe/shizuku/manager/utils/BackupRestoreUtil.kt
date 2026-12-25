package moe.shizuku.manager.utils

import android.content.Context
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.module.AdbModuleManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupRestoreUtil {

    const val BACKUP_FORMAT_VERSION = 2
    internal const val MAX_ENTRIES = 2048
    internal const val MAX_TOTAL_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L
    internal const val MAX_JSON_ENTRY_BYTES = 4 * 1024 * 1024

    data class BackupPreview(
        val formatVersion: Int,
        val hasSettings: Boolean,
        val settingsCount: Int,
        val hasAllowedApps: Boolean,
        val allowedAppsCount: Int,
        val moduleIds: List<String>,
        val totalEntries: Int,
        val totalBytes: Long
    )

    fun backup(context: Context, outputStream: OutputStream) {
        val zipOutputStream = ZipOutputStream(outputStream)
        try {
            // 1. Backup Settings
            val settingsJson = JSONObject()
            val allPrefs = ShizukuSettings.getPreferences().all
            for ((key, value) in allPrefs) {
                if (value == null) continue
                val entryObj = JSONObject()
                when (value) {
                    is Boolean -> {
                        entryObj.put("type", "Boolean")
                        entryObj.put("value", value)
                    }
                    is Int -> {
                        entryObj.put("type", "Int")
                        entryObj.put("value", value)
                    }
                    is Long -> {
                        entryObj.put("type", "Long")
                        entryObj.put("value", value)
                    }
                    is Float -> {
                        entryObj.put("type", "Float")
                        entryObj.put("value", value.toDouble())
                    }
                    is String -> {
                        entryObj.put("type", "String")
                        entryObj.put("value", value)
                    }
                    is Set<*> -> {
                        entryObj.put("type", "StringSet")
                        val array = JSONArray()
                        for (item in value) {
                            if (item is String) {
                                array.put(item)
                            }
                        }
                        entryObj.put("value", array)
                    }
                }
                settingsJson.put(key, entryObj)
            }
            zipOutputStream.putNextEntry(ZipEntry("settings.json"))
            zipOutputStream.write(settingsJson.toString(2).toByteArray(Charsets.UTF_8))
            zipOutputStream.closeEntry()

            // 2. Backup Allowed Apps
            val allowedAppsJson = JSONArray()
            for (pi in AuthorizationManager.getPackages()) {
                val uid = pi.applicationInfo?.uid ?: continue
                if (AuthorizationManager.granted(pi.packageName, uid)) {
                    allowedAppsJson.put(pi.packageName)
                }
            }
            zipOutputStream.putNextEntry(ZipEntry("allowed_apps.json"))
            zipOutputStream.write(allowedAppsJson.toString(2).toByteArray(Charsets.UTF_8))
            zipOutputStream.closeEntry()

            // 3. Backup Modules
            val modulesRoot = AdbModuleManager.modulesRoot(context)
            val moduleIds = mutableSetOf<String>()
            if (modulesRoot.exists() && modulesRoot.isDirectory) {
                modulesRoot.walkTopDown().forEach { file ->
                    if (file == modulesRoot) return@forEach
                    val relativePath = file.relativeTo(modulesRoot).path.replace('\\', '/')
                    if (relativePath.startsWith(".")) return@forEach
                    relativePath.substringBefore('/').takeIf { it.isNotBlank() }?.let { moduleIds.add(it) }
                    val entryName = "modules/$relativePath" + if (file.isDirectory) "/" else ""
                    zipOutputStream.putNextEntry(ZipEntry(entryName))
                    if (file.isFile) {
                        file.inputStream().use { input ->
                            input.copyTo(zipOutputStream)
                        }
                    }
                    zipOutputStream.closeEntry()
                }
            }

            // 4. Write backup manifest metadata
            val manifest = JSONObject().apply {
                put("formatVersion", BACKUP_FORMAT_VERSION)
                put("createdAtEpochMs", System.currentTimeMillis())
                put("settingsCount", settingsJson.length())
                put("allowedAppsCount", allowedAppsJson.length())
                put("moduleCount", moduleIds.size)
            }
            zipOutputStream.putNextEntry(ZipEntry("backup_manifest.json"))
            zipOutputStream.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zipOutputStream.closeEntry()
        } finally {
            zipOutputStream.finish()
        }
    }

    /**
     * Validates a backup archive and returns a [BackupPreview] without mutating device state.
     * Rejects path traversal, excessive entry counts, and Zip-bomb payloads.
     */
    fun inspectBackup(inputStream: InputStream): BackupPreview {
        val zipInputStream = ZipInputStream(inputStream)
        var entryCount = 0
        var totalBytes = 0L
        var formatVersion = 1
        var hasSettings = false
        var settingsCount = 0
        var hasAllowedApps = false
        var allowedAppsCount = 0
        val moduleIds = linkedSetOf<String>()

        var entry = try {
            zipInputStream.nextEntry
        } catch (t: Throwable) {
            runCatching { zipInputStream.close() }
            throw t
        }
        try {
            while (entry != null) {
            entryCount++
            require(entryCount <= MAX_ENTRIES) { "Backup archive exceeds maximum entry limit ($MAX_ENTRIES)" }
            val cleanName = sanitizeEntryName(entry.name)
                ?: throw IllegalArgumentException("Unsafe or invalid archive entry: ${entry.name}")

            if (!entry.isDirectory) {
                if (cleanName == "settings.json" || cleanName == "allowed_apps.json" || cleanName == "backup_manifest.json") {
                    val bytes = readEntryBounded(zipInputStream, MAX_JSON_ENTRY_BYTES.toLong())
                    totalBytes += bytes.size
                    require(totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "Backup archive exceeds size limit" }
                    val text = bytes.toString(Charsets.UTF_8)
                    when (cleanName) {
                        "settings.json" -> {
                            hasSettings = true
                            if (text.isNotBlank()) settingsCount = JSONObject(text).length()
                        }
                        "allowed_apps.json" -> {
                            hasAllowedApps = true
                            if (text.isNotBlank()) allowedAppsCount = JSONArray(text).length()
                        }
                        "backup_manifest.json" -> {
                            if (text.isNotBlank()) {
                                formatVersion = JSONObject(text).optInt("formatVersion", 1)
                            }
                        }
                    }
                } else {
                    val skipped = drainEntryBounded(zipInputStream, MAX_TOTAL_UNCOMPRESSED_BYTES - totalBytes)
                    totalBytes += skipped
                    require(totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "Backup archive exceeds size limit" }
                }
            }

            if (cleanName.startsWith("modules/")) {
                val rel = cleanName.removePrefix("modules/")
                val modId = rel.substringBefore('/').trim()
                if (modId.isNotEmpty() && !modId.startsWith(".")) {
                    moduleIds.add(modId)
                }
            }

            zipInputStream.closeEntry()
            entry = zipInputStream.nextEntry
        }
        } finally {
            runCatching { zipInputStream.close() }
        }

        require(hasSettings || hasAllowedApps || moduleIds.isNotEmpty()) {
            "Backup archive does not contain any valid OmniShizuku backup data"
        }

        return BackupPreview(
            formatVersion = formatVersion,
            hasSettings = hasSettings,
            settingsCount = settingsCount,
            hasAllowedApps = hasAllowedApps,
            allowedAppsCount = allowedAppsCount,
            moduleIds = moduleIds.toList(),
            totalEntries = entryCount,
            totalBytes = totalBytes
        )
    }

    fun restore(context: Context, inputStream: InputStream) {
        val zipInputStream = ZipInputStream(inputStream)
        val modulesRoot = AdbModuleManager.modulesRoot(context)
        val stagingDir = File(context.cacheDir, "restore_modules_${System.currentTimeMillis()}").apply {
            deleteRecursively()
            mkdirs()
        }

        var settingsJsonStr: String? = null
        var allowedAppsJsonStr: String? = null
        var hasRestoredModules = false
        var entryCount = 0
        var totalBytes = 0L

        try {
            val stagingCanonical = stagingDir.canonicalFile
            var entry = zipInputStream.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_ENTRIES) { "Backup archive exceeds maximum entry limit ($MAX_ENTRIES)" }
                val cleanName = sanitizeEntryName(entry.name)
                    ?: throw IllegalArgumentException("Unsafe or invalid archive entry: ${entry.name}")

                if (cleanName == "settings.json") {
                    val bytes = readEntryBounded(zipInputStream, MAX_JSON_ENTRY_BYTES.toLong())
                    totalBytes += bytes.size
                    require(totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "Backup archive exceeds size limit" }
                    settingsJsonStr = bytes.toString(Charsets.UTF_8)
                } else if (cleanName == "allowed_apps.json") {
                    val bytes = readEntryBounded(zipInputStream, MAX_JSON_ENTRY_BYTES.toLong())
                    totalBytes += bytes.size
                    require(totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "Backup archive exceeds size limit" }
                    allowedAppsJsonStr = bytes.toString(Charsets.UTF_8)
                } else if (cleanName.startsWith("modules/")) {
                    val relativePath = cleanName.substring("modules/".length)
                    if (relativePath.isNotEmpty()) {
                        val outFile = File(stagingDir, relativePath)
                        val rootPath = stagingCanonical.toPath()
                        val childPath = outFile.canonicalFile.toPath()
                        require(childPath.startsWith(rootPath)) { "Path traversal detected: $cleanName" }
                        hasRestoredModules = true
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { output ->
                                val buffer = ByteArray(4096)
                                var len: Int
                                while (zipInputStream.read(buffer).also { len = it } > 0) {
                                    totalBytes += len
                                    require(totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "Backup archive exceeds size limit" }
                                    output.write(buffer, 0, len)
                                }
                            }
                        }
                    }
                }

                zipInputStream.closeEntry()
                entry = zipInputStream.nextEntry
            }

            require(settingsJsonStr != null || allowedAppsJsonStr != null || hasRestoredModules) {
                "Backup archive does not contain valid OmniShizuku data"
            }

            // Apply settings only after the entire archive has been validated and staged.
            settingsJsonStr?.takeIf { it.isNotBlank() }?.let { jsonStr ->
                val json = JSONObject(jsonStr)
                val editor = ShizukuSettings.getPreferences().edit()
                editor.clear()
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entryObj = json.getJSONObject(key)
                    when (entryObj.getString("type")) {
                        "Boolean" -> editor.putBoolean(key, entryObj.getBoolean("value"))
                        "Int" -> editor.putInt(key, entryObj.getInt("value"))
                        "Long" -> editor.putLong(key, entryObj.getLong("value"))
                        "Float" -> editor.putFloat(key, entryObj.getDouble("value").toFloat())
                        "String" -> editor.putString(key, entryObj.getString("value"))
                        "StringSet" -> {
                            val array = entryObj.getJSONArray("value")
                            val set = mutableSetOf<String>()
                            for (i in 0 until array.length()) {
                                set.add(array.getString(i))
                            }
                            editor.putStringSet(key, set)
                        }
                    }
                }
                editor.commit()
            }

            allowedAppsJsonStr?.takeIf { it.isNotBlank() }?.let { jsonStr ->
                val array = JSONArray(jsonStr)
                val allowedSet = mutableSetOf<String>()
                for (i in 0 until array.length()) {
                    allowedSet.add(array.getString(i))
                }
                for (pi in AuthorizationManager.getPackages()) {
                    val uid = pi.applicationInfo?.uid ?: continue
                    if (allowedSet.contains(pi.packageName)) {
                        AuthorizationManager.grant(pi.packageName, uid)
                    } else {
                        AuthorizationManager.revoke(pi.packageName, uid)
                    }
                }
            }

            // Swap modules directory atomically with rollback backup.
            val rollbackDir = File(context.cacheDir, "restore_rollback_${System.currentTimeMillis()}")
            rollbackDir.deleteRecursively()
            val hadExistingModules = modulesRoot.exists()
            if (hadExistingModules) {
                check(modulesRoot.renameTo(rollbackDir)) { "Unable to stage existing modules for rollback" }
            }
            try {
                modulesRoot.mkdirs()
                stagingDir.listFiles()?.forEach { child ->
                    val dest = File(modulesRoot, child.name)
                    if (!child.renameTo(dest)) {
                        child.copyRecursively(dest, overwrite = true)
                    }
                }
                markScriptsExecutable(modulesRoot)
                rollbackDir.deleteRecursively()
            } catch (t: Throwable) {
                modulesRoot.deleteRecursively()
                if (rollbackDir.exists()) {
                    rollbackDir.renameTo(modulesRoot)
                }
                throw t
            }
        } finally {
            runCatching { zipInputStream.close() }
            stagingDir.deleteRecursively()
        }
    }

    internal fun sanitizeEntryName(rawName: String): String? {
        if ('\u0000' in rawName) return null
        val replaced = rawName.replace('\\', '/')
        if (replaced.startsWith("/")) return null
        val cleanName = replaced.trim('/')
        if (cleanName.isBlank()) return null
        val parts = cleanName.split('/')
        if (parts.any { it == ".." || it == "." || it.isBlank() }) return null
        return cleanName
    }

    private fun readEntryBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { "Archive entry exceeds maximum allowed size ($maxBytes bytes)" }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun drainEntryBounded(input: InputStream, maxRemainingBytes: Long): Long {
        val buf = ByteArray(4096)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxRemainingBytes) { "Backup archive exceeds size limit" }
        }
        return total
    }

    private fun markScriptsExecutable(directory: File) {
        directory.walkTopDown()
            .filter { it.isFile && it.extension == "sh" }
            .forEach { it.setExecutable(true, false) }
    }
}
