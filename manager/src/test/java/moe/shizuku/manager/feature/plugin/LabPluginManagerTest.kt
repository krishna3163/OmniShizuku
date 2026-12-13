package moe.shizuku.manager.feature.plugin

import moe.shizuku.manager.module.AdbModule
import moe.shizuku.manager.module.ModuleRepo
import moe.shizuku.manager.module.ReleaseAsset
import moe.shizuku.manager.security.safety.AntivirusVerdict
import moe.shizuku.manager.ui.Detail
import kotlinx.serialization.json.Json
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
        assertNull("WallYou must stay hidden from Labs/Hub curated catalog", byId["plugin.wallyou"])
        val dolphy = byId["plugin.dolphy"]
        val callRecorder = byId["plugin.shizucallrecorder"]

        assertEquals("com.krishna.omnishizuku.plugin.dolphy", dolphy?.packageName)
        assertNull(dolphy?.componentClassName)
        assertEquals("krishna3163/OmniShizuku-Labs", dolphy?.githubRepo)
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
    fun selectBestApkAssetSelectsMatchingPluginAndPrefersUniversalReleaseApk() {
        val assets = listOf(
            ReleaseAsset("source.zip", "https://example.com/source.zip", 100),
            ReleaseAsset("omnishizuku-manager-universal-release.apk", "https://example.com/manager.apk", 100),
            ReleaseAsset("omnishizuku-plugin-shizutools-armeabi-v7a-release.apk", "https://example.com/v7a.apk", 100),
            ReleaseAsset("omnishizuku-plugin-shizutools-universal-release.apk", "https://example.com/universal.apk", 100),
        )
        val selected = LabPluginManager.selectBestApkAsset(
            assets,
            "com.krishna.omnishizuku.plugin.shizutools",
        )
        assertEquals("omnishizuku-plugin-shizutools-universal-release.apk", selected?.name)
    }

    @Test
    fun selectBestApkAssetDoesNotUseUnrelatedReleaseApk() {
        val assets = listOf(
            ReleaseAsset("omnishizuku-manager-universal-release.apk", "https://example.com/manager.apk", 100),
        )
        assertNull(
            LabPluginManager.selectBestApkAsset(
                assets,
                "com.krishna.omnishizuku.plugin.shizutools",
            )
        )
    }

    @Test
    fun unavailableFirstPartyApkShowsLocalInstallGuidanceInsteadOfOpeningReleasePage() {
        val plugin = BuiltInPluginCatalog.curated.first { it.id == "plugin.shizutools" }

        val result = LabPluginManager.fallbackForUnavailableApk(plugin, "No matching APK was found.")

        assertTrue(result is PreparedPluginScan.Error)
        assertTrue((result as PreparedPluginScan.Error).message.contains("Scan ZIP / APK"))
    }

    @Test
    fun unavailableCommunityApkStillOpensItsReleasePage() {
        val plugin = BuiltInPluginCatalog.curated.first { it.id == "plugin.shizucallrecorder" }

        val result = LabPluginManager.fallbackForUnavailableApk(plugin, "No APK was found.")

        assertEquals(
            "https://github.com/kitsumed/ShizuCallRecorder/releases",
            (result as PreparedPluginScan.FallbackBrowser).url,
        )
    }

    @Test
    fun storeCatalogMergesByRepoPreservingHighestStarsAndSeedSchema() {
        val curated = listOf(
            LabsPluginStoreCatalog.fromRecord(
                StorePluginRecord(
                    id = "plugin.wallyou",
                    name = "WallYou",
                    repoFullName = "you-apps/WallYou",
                    kind = PluginKind.COMPANION_APK,
                    packageName = "com.bnyro.wallpaper",
                    verifiedByCurator = true,
                    stars = 100,
                )
            )
        )
        val community = listOf(
            LabsPluginStoreCatalog.fromModuleRepo(
                ModuleRepo(
                    fullName = "you-apps/WallYou",
                    stars = 1500,
                    release = ModuleRepo.RepoRelease(apkUrl = "https://example.com/wallyou.apk"),
                ),
                PluginKind.COMPANION_APK,
            ),
            LabsPluginStoreCatalog.fromModuleRepo(
                ModuleRepo(
                    fullName = "dev/dns-module",
                    description = "DNS tweak",
                    stars = 80,
                ),
                PluginKind.ADB_MODULE,
            ),
        )
        val merged = LabsPluginStoreCatalog.mergeStoreEntries(curated, community, emptyList())
        assertEquals(2, merged.size)
        val wallyou = merged.first { it.repoFullName == "you-apps/WallYou" }
        assertEquals(1500, wallyou.stars)
        assertTrue(wallyou.verifiedByCurator)
        assertEquals("https://example.com/wallyou.apk", wallyou.apkUrl)
    }

    @Test
    fun guideTemplatesAndSubmissionRecordAreWellFormed() {
        assertTrue(PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT.contains("SAFE"))
        assertTrue(PluginGuideTemplates.AI_PLUGIN_MAKER_PROMPT.contains("ACTION_LAB_PLUGIN"))
        assertTrue(PluginGuideTemplates.MCP_CONFIG_SNIPPET.contains("scaffold_plugin"))
        assertTrue(PluginGuideTemplates.PLUGIN_API_CONTRACT_SNIPPET.contains("window.Shizuku"))

        val record = PluginGuideTemplates.buildSubmissionRecord(
            name = "My DNS Tool",
            description = "Quick Private DNS switcher",
            author = "alice",
            repoFullName = "alice/dns-plugin",
            kind = PluginKind.ADB_MODULE,
            packageName = null,
            directUrl = null,
            license = "MIT",
            requiresShizuku = true,
        )
        val jsonText = PluginGuideTemplates.formatSubmissionJson(record)
        val decoded = Json.decodeFromString(StorePluginRecord.serializer(), jsonText)
        assertEquals(record.id, decoded.id)
        assertEquals("alice/dns-plugin", decoded.repoFullName)
    }

    @Test
    fun shouldBlockMaliciousInstallAllowsUserProceedOverride() {
        assertTrue(LabPluginManager.shouldBlockMaliciousInstall(AntivirusVerdict.MALICIOUS, allowUnsafeOverride = false))
        assertFalse(LabPluginManager.shouldBlockMaliciousInstall(AntivirusVerdict.MALICIOUS, allowUnsafeOverride = true))
        assertFalse(LabPluginManager.shouldBlockMaliciousInstall(AntivirusVerdict.SUSPICIOUS, allowUnsafeOverride = false))
        assertFalse(LabPluginManager.shouldBlockMaliciousInstall(AntivirusVerdict.CLEAN, allowUnsafeOverride = false))
    }

    @Test
    fun sortForDisplayPlacesInstalledPluginsFirst() {
        val alphaUninstalled = LabPlugin(
            definition = LabPluginDefinition(
                id = "a",
                name = "Alpha Plugin",
                description = "",
                kind = PluginKind.COMPANION_APK,
            ),
            installed = false,
        )
        val zetaInstalled = LabPlugin(
            definition = LabPluginDefinition(
                id = "z",
                name = "Zeta Plugin",
                description = "",
                kind = PluginKind.COMPANION_APK,
            ),
            installed = true,
        )
        val betaInstalled = LabPlugin(
            definition = LabPluginDefinition(
                id = "b",
                name = "Beta Plugin",
                description = "",
                kind = PluginKind.ADB_MODULE,
            ),
            installed = true,
        )

        val sorted = LabPluginManager.sortForDisplay(listOf(alphaUninstalled, zetaInstalled, betaInstalled))
        assertEquals(listOf("b", "z", "a"), sorted.map { it.id })
    }
}
