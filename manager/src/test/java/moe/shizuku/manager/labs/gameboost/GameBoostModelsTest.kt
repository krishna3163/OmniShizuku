package moe.shizuku.manager.labs.gameboost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameBoostModelsTest {

    @Test
    fun competitivePreset_containsExactNineTweaks() {
        assertEquals(9, GameBoostPresets.competitiveTweaks.size)
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.MAX_REFRESH_RATE))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.FASTER_ANIMATIONS))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.DISABLE_WINDOW_BLURS))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.STOP_AUTO_DIMMING))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.FIXED_PERFORMANCE_MODE))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.GAMING_DND))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.BLOCK_POPUP_BANNERS))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.PAUSE_AUTO_SYNC))
        assertTrue(GameBoostPresets.competitiveTweaks.contains(TweakId.FASTER_TOUCH_HOLD))
    }

    @Test
    fun settings_clampOutOfRangeValues() {
        val clamped = GameBoostSettings(
            backgroundAppLimit = 999,
            touchHoldTimeoutMs = 10,
            smallestWidthDp = 500,
            recordingFps = 240,
            heatAlertThresholdC = 90,
        ).clamped()
        assertEquals(8, clamped.backgroundAppLimit)
        assertEquals(50, clamped.touchHoldTimeoutMs)
        assertEquals(350, clamped.smallestWidthDp)
        assertEquals(60, clamped.recordingFps)
        assertEquals(55, clamped.heatAlertThresholdC)
    }

    @Test
    fun commandBuilder_generatesRealSettingsCommands() {
        val cfg = GameBoostSettings(touchHoldTimeoutMs = 250, backgroundAppLimit = 8)
        assertEquals(
            listOf("settings put secure long_press_timeout 250"),
            GameBoostEngine.buildCommands(TweakId.FASTER_TOUCH_HOLD, true, cfg),
        )
        assertEquals(
            listOf("settings put secure long_press_timeout 400"),
            GameBoostEngine.buildCommands(TweakId.FASTER_TOUCH_HOLD, false, cfg),
        )
        assertEquals(
            listOf("device_config put activity_manager max_cached_processes 8"),
            GameBoostEngine.buildCommands(TweakId.BACKGROUND_APP_LIMIT, true, cfg),
        )
        assertEquals(
            listOf("cmd notification set_dnd priority"),
            GameBoostEngine.buildCommands(TweakId.GAMING_DND, true, cfg),
        )
        assertEquals(
            listOf("settings put global private_dns_mode hostname", "settings put global private_dns_specifier one.one.one.one"),
            GameBoostEngine.buildCommands(TweakId.FAST_PRIVATE_DNS, true, cfg),
        )
        assertEquals(
            listOf("wm size reset", "wm density reset"),
            GameBoostEngine.buildCommands(TweakId.PERFORMANCE_RESOLUTION, false, cfg),
        )
    }

    @Test
    fun dpiMapping_coversPresetWidths() {
        assertEquals(480, GameBoostEngine.dpiForSmallestWidth(330))
        assertEquals(440, GameBoostEngine.dpiForSmallestWidth(350))
        assertEquals(400, GameBoostEngine.dpiForSmallestWidth(380))
    }
}
