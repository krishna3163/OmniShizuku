package moe.shizuku.manager.labs.assistant

import java.io.File
import kotlinx.coroutines.test.runTest
import moe.shizuku.manager.feature.plugin.LabPlugin
import moe.shizuku.manager.feature.plugin.LabPluginDefinition
import moe.shizuku.manager.feature.plugin.PluginKind
import moe.shizuku.manager.module.AdbModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAssistantTest {

    private val keywordEngine = KeywordAssistantEngine()

    @Test
    fun catalog_coversAll15CategoriesWithUniqueIds() {
        val entries = SettingsCatalog.baseEntries
        val categoriesPresent = entries.map { it.category }.toSet()
        assertEquals(AssistantCategory.entries.toSet(), categoriesPresent)

        val uniqueIds = entries.map { it.id }.toSet()
        assertEquals(entries.size, uniqueIds.size)

        entries.forEach { entry ->
            assertTrue("Blank title for ${entry.id}", entry.title.isNotBlank())
            assertTrue("Blank description for ${entry.id}", entry.description.isNotBlank())
            assertTrue("Missing keywords for ${entry.id}", entry.keywords.isNotEmpty())
        }
    }

    @Test
    fun catalog_indexesDynamicModulesAndInstalledPluginsOnly() {
        val dummyDir = File("/tmp/mod_test")
        val modules = listOf(
            AdbModule(
                id = "mod_test",
                name = "Network Booster",
                version = "1.2",
                versionCode = 12L,
                author = "Test",
                description = "Optimizes TCP stack",
                directory = dummyDir,
                banner = null,
                webRoot = null,
                declaresShellBridge = false,
                actionScript = null,
                serviceScript = null,
                logsDir = File(dummyDir, "logs"),
                sizeBytes = 1024L,
                enabled = true
            )
        )
        val plugins = listOf(
            LabPlugin(
                definition = LabPluginDefinition(
                    id = "plugin_installed",
                    name = "Installed Helper",
                    description = "Active helper plugin",
                    kind = PluginKind.COMPANION_APK
                ),
                installed = true,
                enabled = true
            ),
            LabPlugin(
                definition = LabPluginDefinition(
                    id = "plugin_store_only",
                    name = "Not Installed Plugin",
                    description = "Should not appear in installed plugins",
                    kind = PluginKind.COMPANION_APK
                ),
                installed = false,
                enabled = false
            )
        )

        val entries = SettingsCatalog.buildEntries(modules, plugins)
        assertTrue(entries.any { it.id == "module:mod_test" && it.category == AssistantCategory.MODULES })
        assertTrue(entries.any { it.id == "plugin:plugin_installed" && it.category == AssistantCategory.INSTALLED_PLUGINS })
        assertFalse(entries.any { it.id == "plugin:plugin_store_only" })
    }

    @Test
    fun keywordEngine_handlesExactPartialAndTypoQueries() {
        val entries = SettingsCatalog.baseEntries

        // Exact
        val exact = keywordEngine.search("Private DNS", entries)
        assertTrue(exact.isNotEmpty())
        assertTrue(exact.first().score >= 0.5f)
        assertTrue(exact.any { it.entry.title.contains("DNS", ignoreCase = true) })

        // Partial prefix
        val partial = keywordEngine.search("notific", entries)
        assertTrue(partial.isNotEmpty())
        assertTrue(partial.any { it.entry.category == AssistantCategory.NOTIFICATIONS })

        // Typo-tolerant
        val typo = keywordEngine.search("shizku conection", entries)
        assertTrue(typo.isNotEmpty())
        assertTrue(typo.any { it.entry.category == AssistantCategory.SHIZUKU || it.entry.category == AssistantCategory.ADB })
    }

    @Test
    fun keywordEngine_answersAllPromptExampleNaturalLanguageQueries() {
        val entries = SettingsCatalog.baseEntries

        val expectations = listOf(
            "How do I enable dark mode?" to setOf(AssistantCategory.APPEARANCE, AssistantCategory.LABS),
            "Find Shizuku connection settings." to setOf(AssistantCategory.SHIZUKU, AssistantCategory.ADB),
            "Disable automatic updates." to setOf(AssistantCategory.GENERAL, AssistantCategory.ABOUT_DIAGNOSTICS),
            "Where can I manage installed plugins?" to setOf(AssistantCategory.INSTALLED_PLUGINS, AssistantCategory.PLUGIN_STORE),
            "Show battery optimization settings." to setOf(AssistantCategory.LABS, AssistantCategory.GENERAL),
            "How can I configure ADB?" to setOf(AssistantCategory.ADB, AssistantCategory.SHIZUKU),
            "Find notification settings." to setOf(AssistantCategory.NOTIFICATIONS),
            "How do I change the app theme?" to setOf(AssistantCategory.APPEARANCE)
        )

        expectations.forEach { (query, expectedCategories) ->
            val results = keywordEngine.search(query, entries)
            assertTrue("Expected non-empty results for '$query'", results.isNotEmpty())
            assertTrue(
                "Expected top 3 results for '$query' to include $expectedCategories, got ${results.take(3).map { it.entry.category }}",
                results.take(3).any { it.entry.category in expectedCategories }
            )
        }
    }

    @Test
    fun keywordEngine_ranksExactTitleMatchAboveDescriptionOnlyMatch() {
        val entries = SettingsCatalog.baseEntries
        val results = keywordEngine.search("Backup", entries)
        assertTrue(results.isNotEmpty())
        assertEquals(AssistantCategory.BACKUP_RESTORE, results.first().entry.category)
    }

    @Test
    fun keywordEngine_returnsEmptyForBlankOrUnmatchedGibberish() {
        val entries = SettingsCatalog.baseEntries
        assertTrue(keywordEngine.search("", entries).isEmpty())
        assertTrue(keywordEngine.search("   ", entries).isEmpty())
        assertTrue(keywordEngine.search("zxqvbnm12345nonexistent", entries).isEmpty())
    }

    @Test
    fun coordinator_prefersGeminiNanoThenEmbeddingThenKeyword() = runTest {
        val entries = SettingsCatalog.baseEntries
        val sampleResultNano = AssistantSearchResult(
            entry = entries.first(),
            score = 0.99f,
            engine = ActiveSearchEngine.GEMINI_NANO,
            matchedReason = "Gemini Nano"
        )
        val sampleResultEmb = AssistantSearchResult(
            entry = entries.first(),
            score = 0.91f,
            engine = ActiveSearchEngine.EMBEDDING_GEMMA,
            matchedReason = "Embedding"
        )

        val coordinator = AssistantSearchCoordinator(
            keywordEngine = keywordEngine,
            geminiSearcher = { _, _, _ -> listOf(sampleResultNano) },
            embeddingSearcher = { _, _, _ -> listOf(sampleResultEmb) }
        )

        // 1. Gemini Nano available -> uses Gemini Nano
        val r1 = coordinator.search("dark mode", entries, EnginePreference.AUTO, geminiAvailable = true, embeddingReady = true)
        assertEquals(ActiveSearchEngine.GEMINI_NANO, r1.activeEngine)
        assertNull(r1.fallbackNote)

        // 2. Gemini Nano unavailable -> uses EmbeddingGemma
        val r2 = coordinator.search("dark mode", entries, EnginePreference.AUTO, geminiAvailable = false, embeddingReady = true)
        assertEquals(ActiveSearchEngine.EMBEDDING_GEMMA, r2.activeEngine)
        assertNull(r2.fallbackNote)

        // 3. Both unavailable -> uses Keyword
        val r3 = coordinator.search("dark mode", entries, EnginePreference.AUTO, geminiAvailable = false, embeddingReady = false)
        assertEquals(ActiveSearchEngine.KEYWORD, r3.activeEngine)
        assertTrue(r3.results.isNotEmpty())
        assertNull(r3.fallbackNote)
    }

    @Test
    fun coordinator_reportsFallbackNoteWhenPreferredAiModelFailsOrIsMissing() = runTest {
        val entries = SettingsCatalog.baseEntries
        val failingCoordinator = AssistantSearchCoordinator(
            keywordEngine = keywordEngine,
            geminiSearcher = { _, _, _ -> throw IllegalStateException("AICore unavailable") },
            embeddingSearcher = { _, _, _ -> throw IllegalStateException("Model not loaded") }
        )

        val nanoUnsupported = failingCoordinator.search(
            query = "dark mode",
            entries = entries,
            preference = EnginePreference.GEMINI_NANO,
            geminiAvailable = false,
            embeddingReady = false
        )
        assertEquals(ActiveSearchEngine.KEYWORD, nanoUnsupported.activeEngine)
        assertNotNull(nanoUnsupported.fallbackNote)
        assertTrue(nanoUnsupported.results.isNotEmpty())

        val nanoRuntimeError = failingCoordinator.search(
            query = "dark mode",
            entries = entries,
            preference = EnginePreference.GEMINI_NANO,
            geminiAvailable = true,
            embeddingReady = false
        )
        assertEquals(ActiveSearchEngine.KEYWORD, nanoRuntimeError.activeEngine)
        assertNotNull(nanoRuntimeError.fallbackNote)
        assertTrue(nanoRuntimeError.results.isNotEmpty())

        val embeddingMissing = failingCoordinator.search(
            query = "dark mode",
            entries = entries,
            preference = EnginePreference.EMBEDDING_GEMMA,
            geminiAvailable = false,
            embeddingReady = false
        )
        assertEquals(ActiveSearchEngine.KEYWORD, embeddingMissing.activeEngine)
        assertNotNull(embeddingMissing.fallbackNote)
        assertTrue(embeddingMissing.results.isNotEmpty())
    }

    @Test
    fun coordinator_neverPretendsAiIsActiveWhenUnavailable() {
        val coordinator = AssistantSearchCoordinator(
            keywordEngine = keywordEngine,
            geminiSearcher = { _, _, _ -> emptyList() },
            embeddingSearcher = { _, _, _ -> emptyList() }
        )

        assertEquals(
            ActiveSearchEngine.KEYWORD,
            coordinator.resolveEffectiveEngine(EnginePreference.GEMINI_NANO, geminiAvailable = false, embeddingReady = false)
        )
        assertEquals(
            ActiveSearchEngine.KEYWORD,
            coordinator.resolveEffectiveEngine(EnginePreference.EMBEDDING_GEMMA, geminiAvailable = true, embeddingReady = false)
        )
        assertEquals(
            ActiveSearchEngine.KEYWORD,
            coordinator.resolveEffectiveEngine(EnginePreference.KEYWORD_ONLY, geminiAvailable = true, embeddingReady = true)
        )
    }

    @Test
    fun catalogDestinations_referenceValidEnumTargets() {
        SettingsCatalog.baseEntries.forEach { entry ->
            when (val dest = entry.destination) {
                is AssistantDestination.OpenTab -> assertTrue(dest.tabIndex in 0..4)
                is AssistantDestination.OpenDetail -> assertNotNull(dest.detail.name)
                is AssistantDestination.OpenSettingsSection -> assertNotNull(dest.section.name)
                AssistantDestination.OpenAbout,
                AssistantDestination.OpenAccessibilityManager,
                AssistantDestination.OpenAppManagement,
                AssistantDestination.OpenStarter -> Unit
            }
        }
    }
}
