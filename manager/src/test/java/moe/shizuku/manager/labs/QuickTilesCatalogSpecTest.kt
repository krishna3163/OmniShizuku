package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.quicksettings.KeepScreenOnConnection
import moe.shizuku.manager.labs.quicksettings.QuickTileGroup
import moe.shizuku.manager.labs.quicksettings.QuickTilesCatalogSpec
import moe.shizuku.manager.labs.quicksettings.VolumeRingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickTilesCatalogSpecTest {

    @Test
    fun catalog_hasAll55ItemsAndExcludesCredits() {
        assertEquals(55, QuickTilesCatalogSpec.ALL_TILES.size)
        val titlesLower = QuickTilesCatalogSpec.ALL_TILES.map { it.title.lowercase() }
        assertTrue(titlesLower.none { it.contains("credits") })
        assertTrue(titlesLower.none { it.contains("open source libraries") })
    }

    @Test
    fun catalog_matchesExpectedGroupCounts() {
        val byGroup = QuickTilesCatalogSpec.ALL_TILES.groupBy { it.group }.mapValues { it.value.size }
        assertEquals(5, byGroup[QuickTileGroup.MEDIA_CONTROL])
        assertEquals(13, byGroup[QuickTileGroup.OPEN_APPS])
        assertEquals(12, byGroup[QuickTileGroup.OPEN_SETTINGS])
        assertEquals(16, byGroup[QuickTileGroup.SYSTEM_UTILITIES])
        assertEquals(2, byGroup[QuickTileGroup.MISCELLANEOUS])
        assertEquals(7, byGroup[QuickTileGroup.DEVELOPMENT])
    }

    @Test
    fun nextScreenTimeoutMs_cyclesThroughPresets() {
        assertEquals(30_000, QuickTilesCatalogSpec.nextScreenTimeoutMs(15_000))
        assertEquals(60_000, QuickTilesCatalogSpec.nextScreenTimeoutMs(30_000))
        assertEquals(15_000, QuickTilesCatalogSpec.nextScreenTimeoutMs(1_800_000))
        assertEquals("30s", QuickTilesCatalogSpec.formatTimeoutLabel(30_000))
        assertEquals("5m", QuickTilesCatalogSpec.formatTimeoutLabel(300_000))
    }

    @Test
    fun nextAnimationScale_cyclesThroughPresets() {
        assertEquals(0.5f, QuickTilesCatalogSpec.nextAnimationScale(0.0f), 0.001f)
        assertEquals(1.0f, QuickTilesCatalogSpec.nextAnimationScale(0.5f), 0.001f)
        assertEquals(0.0f, QuickTilesCatalogSpec.nextAnimationScale(5.0f), 0.001f)
        assertEquals("0x", QuickTilesCatalogSpec.formatScaleLabel(0.0f))
        assertEquals("1.5x", QuickTilesCatalogSpec.formatScaleLabel(1.5f))
    }

    @Test
    fun nextVolumeMode_cyclesCorrectly() {
        assertEquals(VolumeRingMode.VIBRATE, QuickTilesCatalogSpec.nextVolumeMode(VolumeRingMode.NORMAL))
        assertEquals(VolumeRingMode.SILENT, QuickTilesCatalogSpec.nextVolumeMode(VolumeRingMode.VIBRATE))
        assertEquals(VolumeRingMode.NORMAL, QuickTilesCatalogSpec.nextVolumeMode(VolumeRingMode.SILENT))
    }

    @Test
    fun nextConnection_cyclesCorrectly() {
        assertEquals(KeepScreenOnConnection.CHARGING, QuickTilesCatalogSpec.nextConnection(KeepScreenOnConnection.ANY))
        assertEquals(KeepScreenOnConnection.WIFI, QuickTilesCatalogSpec.nextConnection(KeepScreenOnConnection.CHARGING))
        assertEquals(KeepScreenOnConnection.MOBILE_DATA, QuickTilesCatalogSpec.nextConnection(KeepScreenOnConnection.WIFI))
        assertEquals(KeepScreenOnConnection.ANY, QuickTilesCatalogSpec.nextConnection(KeepScreenOnConnection.MOBILE_DATA))
    }
}
