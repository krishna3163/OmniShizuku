package moe.shizuku.manager.plusfeatures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OmniPlusFeaturesTest {

    @Test
    fun crashFallback_triggersOnlyAtThresholdWhenEnabled() {
        var count = 0
        count = CrashFallbackLogic.recordCrash(count)
        assertFalse(CrashFallbackLogic.shouldOfferFallback(true, count))
        count = CrashFallbackLogic.recordCrash(count)
        assertFalse(CrashFallbackLogic.shouldOfferFallback(true, count))
        count = CrashFallbackLogic.recordCrash(count)
        assertTrue(CrashFallbackLogic.shouldOfferFallback(true, count))
        assertFalse(CrashFallbackLogic.shouldOfferFallback(false, count))
        assertEquals(Int.MAX_VALUE, CrashFallbackLogic.recordCrash(Int.MAX_VALUE))
        assertEquals(0, CrashFallbackLogic.reset())
    }

    @Test
    fun proxyPortValidator_enforcesSafeRange() {
        assertTrue(OmniPlusValidators.isValidProxyPort(15555))
        assertTrue(OmniPlusValidators.isValidProxyPort(5555))
        assertFalse(OmniPlusValidators.isValidProxyPort(80))
        assertFalse(OmniPlusValidators.isValidProxyPort(70000))
    }

    @Test
    fun customSuPathValidator_blocksInjectionAndTraversal() {
        assertTrue(OmniPlusValidators.isValidCustomSuPath(""))
        assertTrue(OmniPlusValidators.isValidCustomSuPath("/system/bin/su"))
        assertFalse(OmniPlusValidators.isValidCustomSuPath("relative/su"))
        assertFalse(OmniPlusValidators.isValidCustomSuPath("/system/../data/su"))
        assertFalse(OmniPlusValidators.isValidCustomSuPath("/bin/su; rm -rf /"))
        assertFalse(OmniPlusValidators.isValidCustomSuPath("/bin/su$(id)"))
        assertFalse(OmniPlusValidators.isValidCustomSuPath("/bin/su|sh"))
    }

    @Test
    fun displayTunerCommands_validateBounds() {
        assertEquals("wm size 1080x2400", OmniPlusValidators.buildWmSizeCommand(1080, 2400))
        assertNull(OmniPlusValidators.buildWmSizeCommand(100, 200))
        assertEquals("wm density 420", OmniPlusValidators.buildWmDensityCommand(420))
        assertNull(OmniPlusValidators.buildWmDensityCommand(50))
    }

    @Test
    fun hiddenPackagesParser_deduplicatesAndSanitizes() {
        val parsed = OmniPlusValidators.parseHiddenPackages("com.a.b, com.c.d, bad pkg;rm, ..., com..foo, 123, com.a.b, ,")
        assertEquals(listOf("com.a.b", "com.c.d"), parsed)
    }

    @Test
    fun changelogFilterAndSort_worksForAllCategories() {
        val sample = listOf(
            ChangelogRelease(
                version = "13.7.0",
                title = "Latest",
                installed = true,
                timestampOrder = 2,
                items = listOf(
                    ChangelogItem(ChangelogCategory.FEATURES, "Edit settings layout"),
                    ChangelogItem(ChangelogCategory.FIXES, "Watchdog reconnect fix")
                )
            ),
            ChangelogRelease(
                version = "13.6.0",
                title = "Previous",
                timestampOrder = 1,
                items = listOf(
                    ChangelogItem(ChangelogCategory.UI, "Timeline changelog style")
                )
            )
        )

        val newestFeatures = OmniPlusValidators.filterAndSortReleases(
            sample,
            ChangelogCategory.FEATURES,
            ChangelogSort.NEWEST_FIRST
        )
        assertEquals(1, newestFeatures.size)
        assertEquals("13.7.0", newestFeatures.first().version)

        val oldestAll = OmniPlusValidators.filterAndSortReleases(
            sample,
            ChangelogCategory.ALL,
            ChangelogSort.OLDEST_FIRST
        )
        assertEquals(listOf("13.6.0", "13.7.0"), oldestAll.map { it.version })
    }

    @Test
    fun enumSerializers_roundTripSafely() {
        assertEquals(ChangelogStyle.TIMELINE, ChangelogStyle.fromKey("unknown"))
        assertEquals(ChangelogStyle.CLASSIC, ChangelogStyle.fromKey("classic"))
        assertEquals(DockStyle.FLOATING, DockStyle.fromKey(null))
        assertEquals(DockStyle.DOCKED, DockStyle.fromKey("docked"))
        assertEquals(SwitchRowDesign.COMPACT, SwitchRowDesign.fromKey("compact"))
        assertEquals(NavBarCorners.PILL, NavBarCorners.fromKey("pill"))
    }
}
