package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.soundmaster.AudioCompatibilityManager
import moe.shizuku.manager.labs.soundmaster.BandOverlapMode
import moe.shizuku.manager.labs.soundmaster.SoundMasterCategory
import moe.shizuku.manager.labs.soundmaster.SoundMasterCompressorState
import moe.shizuku.manager.labs.soundmaster.SoundMasterEqType
import moe.shizuku.manager.labs.soundmaster.SoundMasterFilterType
import moe.shizuku.manager.labs.soundmaster.SoundMasterPreset
import moe.shizuku.manager.labs.soundmaster.SoundMasterPresetCodec
import moe.shizuku.manager.labs.soundmaster.SoundMasterPresetImporters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundMasterSuiteLogicTest {

    @Test
    fun defaultFlat10Band_matchesExpectedFrequencies() {
        val preset = SoundMasterPreset.defaultFlat10Band()
        assertEquals(10, preset.bands.size)
        assertEquals(0.0f, preset.preampDb, 0.001f)
        assertEquals(31f, preset.bands.first().frequencyHz, 0.001f)
        assertEquals(16000f, preset.bands.last().frequencyHz, 0.001f)
        assertTrue(SoundMasterPresetCodec.validate(preset).isValid)
    }

    @Test
    fun presetCodec_jsonRoundTripPreservesMetadataAndBands() {
        val original = SoundMasterPreset.defaultFlat10Band(id = "test_1", name = "My Rock").copy(
            manufacturer = "Acme",
            category = SoundMasterCategory.ROCK,
            source = "AutoEQ",
            license = "MIT",
            type = SoundMasterEqType.PARAMETRIC,
            overlapMode = BandOverlapMode.CASCADE,
            isFavorite = true
        )
        val json = SoundMasterPresetCodec.toJson(original)
        val restored = SoundMasterPresetCodec.fromJson(json)
        assertEquals(original.id, restored.id)
        assertEquals(original.name, restored.name)
        assertEquals(original.manufacturer, restored.manufacturer)
        assertEquals(original.category, restored.category)
        assertEquals(original.source, restored.source)
        assertEquals(original.type, restored.type)
        assertEquals(BandOverlapMode.CASCADE, restored.overlapMode)
        assertEquals(original.bands.size, restored.bands.size)
        assertTrue(restored.isFavorite)
    }

    @Test
    fun autoEqParametricParser_preservesPreampAndFilterTypes() {
        val sample = """
            Preamp: -4.5 dB
            Filter 1: ON LSC Fc 105 Hz Gain 3.2 dB Q 0.70
            Filter 2: ON PK Fc 3500 Hz Gain -2.1 dB Q 2.40
            Filter 3: OFF HSC Fc 10000 Hz Gain 1.5 dB Q 0.71
        """.trimIndent()
        val result = SoundMasterPresetImporters.parseAutoEqParametricText(
            rawText = sample,
            name = "Sample IEM",
            manufacturer = "Example"
        )
        assertTrue(result.errors.isEmpty())
        assertEquals(1, result.imported.size)
        val p = result.imported.first()
        assertEquals(-4.5f, p.preampDb, 0.01f)
        assertEquals(SoundMasterEqType.PARAMETRIC, p.type)
        assertEquals(BandOverlapMode.CASCADE, p.overlapMode)
        assertEquals(3, p.bands.size)
        assertEquals(SoundMasterFilterType.LOW_SHELF, p.bands[0].filterType)
        assertFalse(p.bands[2].enabled)
    }

    @Test
    fun autoEqGraphicParser_parsesSemicolonPairs() {
        val sample = "GraphicEQ: 25 -2.0; 100 1.5; 1000 0.0; 10000 3.0"
        val result = SoundMasterPresetImporters.parseAutoEqGraphicText(sample, "Sample GEQ")
        assertTrue(result.errors.isEmpty())
        assertEquals(4, result.imported.first().bands.size)
        assertEquals(SoundMasterEqType.GRAPHIC, result.imported.first().type)
    }

    @Test
    fun powerampJsonImporter_parsesValidAndReportsErrors() {
        val json = """
            [
              {
                "name": "Warm Bass",
                "parametric": false,
                "preamp": -1.5,
                "bands": [
                  { "frequency": 60, "gain": 3.0, "q": 1.4, "type": 3 },
                  { "frequency": 1000, "gain": 0.0, "q": 1.4, "type": 3 }
                ]
              },
              { "name": "Broken Empty" }
            ]
        """.trimIndent()
        val result = SoundMasterPresetImporters.importPowerampJson(json)
        assertEquals(1, result.imported.size)
        assertEquals("Warm Bass", result.imported.first().name)
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun compressorState_clampsAndHonorsBypass() {
        val s = SoundMasterCompressorState(enabled = false, attackMs = -5f, ratio = 99f, masterVolumePercent = 150).clamped()
        assertFalse(s.shouldProcessCompression())
        assertEquals(0.1f, s.attackMs, 0.001f)
        assertEquals(20f, s.ratio, 0.001f)
        assertEquals(100, s.masterVolumePercent)
    }

    @Test
    fun searchAndFilter_filtersByQuerySourceAndFavorite() {
        val a = SoundMasterPreset.defaultFlat10Band("1", "HD 650").copy(manufacturer = "Sennheiser", source = "AutoEQ", isFavorite = true)
        val b = SoundMasterPreset.defaultFlat10Band("2", "Bass Punch").copy(source = "PA-CEQ", isFavorite = false)
        val res = SoundMasterPresetCodec.searchAndFilter(listOf(a, b), query = "sennheiser", sourceFilter = "AutoEQ", onlyFavorites = true)
        assertEquals(listOf(a), res)
    }

    @Test
    fun adbCommand_formatsCorrectly() {
        val cmd = AudioCompatibilityManager.buildVolumeKeyAdbCommand("com.krishna.omnishizuku")
        assertTrue(cmd.contains("pm grant com.krishna.omnishizuku android.permission.SET_VOLUME_KEY_LONG_PRESS_LISTENER"))
    }
}
