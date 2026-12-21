package moe.shizuku.manager.module.download

import moe.shizuku.manager.module.ModuleProp
import moe.shizuku.manager.module.StoreCategoryItem
import java.util.Locale

/**
 * Presentation model for the Material 3 AxManager Plugin Details screen.
 * Uses only real metadata from the catalog, `module.prop`, or download records.
 * Any unavailable field is explicitly surfaced as [NOT_SPECIFIED].
 */
data class AxPluginDetailsModel(
    val pluginId: String,
    val name: String,
    val overview: String,
    val features: String,
    val permissions: String,
    val compatibility: String,
    val version: String,
    val installedVersion: String,
    val packageSize: String,
    val changelog: String,
    val developer: String,
    val sourceUrl: String,
    val downloadUrl: String,
    val updateAvailable: Boolean
) {
    companion object {
        const val NOT_SPECIFIED = "Not specified"

        fun fromCatalogAndProp(
            item: StoreCategoryItem,
            moduleProp: ModuleProp? = null,
            installedVersionRaw: String? = null,
            remoteVersionRaw: String? = null,
            packageSizeBytes: Long = -1L,
            changelogRaw: String? = null,
            sourceUrlRaw: String? = null
        ): AxPluginDetailsModel {
            val resolvedVersion = remoteVersionRaw?.trim()?.takeIf { it.isNotEmpty() }
                ?: moduleProp?.version?.trim()?.takeIf { it.isNotEmpty() }
                ?: NOT_SPECIFIED
            val resolvedInstalled = installedVersionRaw?.trim()?.takeIf { it.isNotEmpty() }
                ?: NOT_SPECIFIED

            val compatibilityParts = buildList {
                moduleProp?.minSdk?.let { add("Android API $it+") }
                moduleProp?.axeronPlugin?.let { add("AxManager plugin level $it") }
            }
            val permissionText = when {
                moduleProp == null -> NOT_SPECIFIED
                moduleProp.usesShellBridge -> "Shizuku shell access (shell bridge enabled)"
                else -> "Shizuku access (standard plugin)"
            }
            val sizeText = if (packageSizeBytes > 0L) formatBytes(packageSizeBytes) else NOT_SPECIFIED

            return AxPluginDetailsModel(
                pluginId = moduleProp?.id ?: item.id.toString(),
                name = item.title.trim().ifEmpty { NOT_SPECIFIED },
                overview = item.summary.trim().ifEmpty { moduleProp?.description?.trim().orEmpty() }.ifEmpty { NOT_SPECIFIED },
                features = moduleProp?.description?.trim()?.takeIf { it.isNotEmpty() } ?: NOT_SPECIFIED,
                permissions = permissionText,
                compatibility = if (compatibilityParts.isNotEmpty()) compatibilityParts.joinToString(" · ") else NOT_SPECIFIED,
                version = resolvedVersion,
                installedVersion = resolvedInstalled,
                packageSize = sizeText,
                changelog = changelogRaw?.trim()?.takeIf { it.isNotEmpty() } ?: NOT_SPECIFIED,
                developer = moduleProp?.author?.trim()?.takeIf { it.isNotEmpty() } ?: NOT_SPECIFIED,
                sourceUrl = sourceUrlRaw?.trim()?.takeIf { it.isNotEmpty() } ?: item.link.trim().ifEmpty { NOT_SPECIFIED },
                downloadUrl = item.link.trim(),
                updateAvailable = isUpdateAvailable(installedVersionRaw, if (resolvedVersion == NOT_SPECIFIED) null else resolvedVersion)
            )
        }

        /**
         * Compares two version strings (stripping leading `v`/`V`).
         * Returns positive if [remote] > [installed], negative if less, 0 if equal.
         * Returns null if either version is blank.
         */
        fun compareVersions(installed: String?, remote: String?): Int? {
            val cleanA = normalizeVersion(installed) ?: return null
            val cleanB = normalizeVersion(remote) ?: return null
            if (cleanA == cleanB) return 0

            val partsA = cleanA.split('.', '-', '_').map { it.toIntOrNull() }
            val partsB = cleanB.split('.', '-', '_').map { it.toIntOrNull() }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val a = partsA.getOrNull(i)
                val b = partsB.getOrNull(i)
                if (a != null && b != null) {
                    if (a != b) return b.compareTo(a) // >0 means remote (b) > installed (a)
                } else {
                    val strA = cleanA.split('.', '-', '_').getOrElse(i) { "" }
                    val strB = cleanB.split('.', '-', '_').getOrElse(i) { "" }
                    val cmp = strB.compareTo(strA, ignoreCase = true)
                    if (cmp != 0) return cmp
                }
            }
            return 0
        }

        fun isUpdateAvailable(installed: String?, remote: String?): Boolean {
            val cmp = compareVersions(installed, remote) ?: return false
            return cmp > 0
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown"
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.2f MB", mb)
        }

        private fun normalizeVersion(raw: String?): String? {
            val trimmed = raw?.trim()?.removePrefix("v")?.removePrefix("V")?.trim()
            return trimmed?.takeIf { it.isNotEmpty() && !it.equals(NOT_SPECIFIED, ignoreCase = true) }
        }
    }
}
