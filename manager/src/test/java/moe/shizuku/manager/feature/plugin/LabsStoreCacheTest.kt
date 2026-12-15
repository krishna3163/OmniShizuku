package moe.shizuku.manager.feature.plugin

import moe.shizuku.manager.feature.plugin.LabsStoreCacheRepository.toStorePluginEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class LabsStoreCacheTest {

    @Test
    fun `toStorePluginEntry maps columns directly without parsing rawJson`() {
        val cached = CachedStoreEntry(
            id = "plugin.sample",
            name = "Sample Plugin",
            description = "Sample description",
            author = "krishna3163",
            repoFullName = "krishna3163/sample-plugin",
            htmlUrl = "https://github.com/krishna3163/sample-plugin",
            category = "Utilities",
            kind = PluginKind.ADB_MODULE.name,
            packageName = "com.example.sample",
            moduleId = "sample-plugin",
            zipUrl = "https://example.com/sample.zip",
            apkUrl = null,
            sourceArchiveUrl = "https://github.com/krishna3163/sample-plugin/archive/refs/heads/main.zip",
            license = "Apache-2.0",
            requiresShizuku = true,
            verifiedByCurator = true,
            stars = 42,
            updatedAt = "2026-12-15T10:00:00Z",
            rawJson = "{invalid-json"
        )

        val entry = cached.toStorePluginEntry()

        assertEquals("plugin.sample", entry.id)
        assertEquals("Sample Plugin", entry.name)
        assertEquals(PluginKind.ADB_MODULE, entry.kind)
        assertEquals("2026-12-15T10:00:00Z", entry.updatedAt)
        assertEquals(42, entry.stars)
    }

    @Test
    fun `toStorePluginEntry falls back to ADB_MODULE for unknown kind`() {
        val cached = CachedStoreEntry(
            id = "plugin.unknown",
            name = "Unknown Kind",
            description = "",
            author = "dev",
            repoFullName = "dev/unknown",
            htmlUrl = "https://github.com/dev/unknown",
            category = "Plugins",
            kind = "UNKNOWN_KIND",
            packageName = null,
            moduleId = null,
            zipUrl = null,
            apkUrl = null,
            sourceArchiveUrl = "https://github.com/dev/unknown/archive/refs/heads/main.zip",
            license = "MIT",
            requiresShizuku = false,
            verifiedByCurator = false,
            stars = 1,
            updatedAt = ""
        )

        assertEquals(PluginKind.ADB_MODULE, cached.toStorePluginEntry().kind)
    }
}
