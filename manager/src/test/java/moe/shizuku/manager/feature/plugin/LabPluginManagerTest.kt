package moe.shizuku.manager.feature.plugin

import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.module.ReleaseAsset
import moe.shizuku.manager.ui.Detail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LabPluginManagerTest {

    @Test
    fun curatedCatalogExposesExternalWallYouAndShizuCallRecorder() {
        val byId = BuiltInPluginCatalog.curated.associateBy { it.id }
        val wallyou = byId["plugin.wallyou"]
        val callRecorder = byId["plugin.shizucallrecorder"]

        assertEquals("com.bnyro.wallpaper", wallyou?.packageName)
        assertEquals("you-apps/WallYou", wallyou?.githubRepo)
        assertEquals("com.kitsumed.shizucallrecorder", callRecorder?.packageName)
        assertEquals("kitsumed/ShizuCallRecorder", callRecorder?.githubRepo)
    }

    @Test
    fun storeRoundTripsJsonAndRejectsCorruptInput() {
        val items = listOf(
            LabPluginDefinition(
                id = "user.1",
                name = "Custom Plugin",
                description = "Test APK plugin",
                kind = PluginKind.COMPANION_APK,
                packageName = "com.example.plugin",
                githubRepo = "example/plugin",
                requiresShizuku = true,
            )
        )
        val encoded = LabPluginStore.encodeList(items)
        assertEquals(items, LabPluginStore.decodeList(encoded))
        assertEquals(emptyList<LabPluginDefinition>(), LabPluginStore.decodeList("{broken json"))
    }

    @Test
    fun mergeCustomDeduplicatesByCanonicalKeyAndId() {
        val original = LabPluginDefinition(
            id = "user.1",
            name = "WallYou Old",
            description = "Old",
            kind = PluginKind.COMPANION_APK,
            packageName = "com.bnyro.wallpaper",
        )
        val replacement = original.copy(id = "user.2", name = "WallYou New")

        val merged = LabPluginStore.mergeCustom(listOf(original), replacement)
        assertEquals(1, merged.size)
        assertEquals("WallYou New", merged.single().name)
    }

    @Test
    fun normalizeGitHubRepoAndPackageValidationWork() {
        assertEquals("you-apps/WallYou", LabPluginStore.normalizeGitHubRepo("you-apps/WallYou"))
        assertEquals("you-apps/WallYou", LabPluginStore.normalizeGitHubRepo("https://github.com/you-apps/WallYou"))
        assertEquals("you-apps/WallYou", LabPluginStore.normalizeGitHubRepo("https://github.com/you-apps/WallYou.git"))
        assertEquals("kitsumed/ShizuCallRecorder", LabPluginStore.normalizeGitHubRepo("https://github.com/kitsumed/ShizuCallRecorder/releases"))
        assertNull(LabPluginStore.normalizeGitHubRepo("not a repo"))
        assertNull(LabPluginStore.normalizeGitHubRepo(""))

        assertTrue(LabPluginStore.isValidPackageName("com.bnyro.wallpaper"))
        assertTrue(LabPluginStore.isValidPackageName("com.kitsumed.shizucallrecorder"))
        assertFalse(LabPluginStore.isValidPackageName("invalid package"))
        assertFalse(LabPluginStore.isValidPackageName(""))
    }

    @Test
    fun visibilityStoreIgnoresRemovedOrUnknownDetails() {
        val parsed = BuiltInLabVisibilityStore.parseDisabled(
            setOf("FIREWALL", "WALLYOU", "NON_EXISTENT", "DEBLOATER")
        )
        assertEquals(setOf(Detail.FIREWALL, Detail.DEBLOATER), parsed)
    }

    @Test
    fun mergeDefinitionsEnrichesManifestFlagAndIncludesAdbModules() {
        val curated = listOf(
            LabPluginDefinition(
                id = "plugin.wallyou",
                name = "WallYou",
                description = "Wallpaper",
                kind = PluginKind.COMPANION_APK,
                packageName = "com.bnyro.wallpaper",
                curated = true,
            )
        )
        val manifest = listOf(
            LabPluginDefinition(
                id = "manifest.com.bnyro.wallpaper",
                name = "WallYou",
                description = "Manifest",
                kind = PluginKind.COMPANION_APK,
                packageName = "com.bnyro.wallpaper",
                discoveredViaManifest = true,
            ),
            LabPluginDefinition(
                id = "manifest.com.example.lab",
                name = "Example Lab Plugin",
                description = "Standalone plugin APK",
                kind = PluginKind.COMPANION_APK,
                packageName = "com.example.lab",
                discoveredViaManifest = true,
            ),
        )
        val dummyDir = File("/tmp/mod1")
        val adbModule = AdbModule(
            id = "mod1",
            name = "My Module",
            version = "1.0",
            versionCode = 1L,
            author = "Tester",
            description = "ADB module",
            directory = dummyDir,
            banner = null,
            webRoot = dummyDir,
            declaresShellBridge = true,
            actionScript = null,
            serviceScript = null,
            logsDir = dummyDir,
            sizeBytes = 100L,
            enabled = true,
            url = "https://github.com/example/my-module",
        )

        val merged = LabPluginManager.mergeDefinitions(
            curated = curated,
            custom = emptyList(),
            manifest = manifest,
            adbModules = listOf(adbModule),
        )

        assertEquals(3, merged.size)
        val wallyou = merged.first { it.packageName == "com.bnyro.wallpaper" }
        assertTrue(wallyou.discoveredViaManifest)
        assertTrue(wallyou.curated)

        val mod = merged.first { it.kind == PluginKind.ADB_MODULE }
        assertEquals("mod1", mod.moduleId)
        assertEquals("example/my-module", mod.githubRepo)
    }

    @Test
    fun selectBestApkAssetPrefersUniversalReleaseApk() {
        val assets = listOf(
            ReleaseAsset("source.zip", "https://example.com/source.zip", 100),
            ReleaseAsset("app-debug.apk", "https://example.com/debug.apk", 100),
            ReleaseAsset("app-armeabi-v7a-release.apk", "https://example.com/v7a.apk", 100),
            ReleaseAsset("app-universal-release.apk", "https://example.com/universal.apk", 100),
        )
        val selected = LabPluginManager.selectBestApkAsset(assets)
        assertEquals("app-universal-release.apk", selected?.name)
    }
}
