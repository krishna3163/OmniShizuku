package moe.shizuku.manager.labs.soundmaster

import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned, validated preset schema for SoundMaster DSP.
 * Supports Built-in, User, AutoEQ, and compatible PA-CEQ presets with full provenance.
 */
enum class SoundMasterEqType(val wireName: String, val label: String) {
    GRAPHIC("graphic", "Graphic"),
    PARAMETRIC("parametric", "Parametric")
}

enum class SoundMasterFilterType(val wireName: String) {
    PEAK("PEAK"),
    LOW_SHELF("LOW_SHELF"),
    HIGH_SHELF("HIGH_SHELF"),
    LOW_PASS("LOW_PASS"),
    HIGH_PASS("HIGH_PASS")
}

enum class SoundMasterValueUnit(val label: String) {
    HIDDEN("Hidden"),
    DB("dB"),
    PERCENT("%")
}

enum class BandOverlapMode(val label: String) {
    ENVELOPE("Envelope"),
    CASCADE("Cascade")
}

enum class SoundMasterCategory(val wireName: String, val label: String) {
    BASS_BOOST("bass_boost", "Bass Boost"),
    DEEP_BASS("deep_bass", "Deep Bass"),
    BASS_TREBLE("bass_treble", "Bass & Treble"),
    ROCK("rock", "Rock"),
    POP("pop", "Pop"),
    CLASSICAL("classical", "Classical"),
    JAZZ("jazz", "Jazz"),
    HIP_HOP("hip_hop", "Hip-Hop"),
    EDM("edm", "EDM"),
    VOCAL("vocal", "Vocal"),
    ACOUSTIC("acoustic", "Acoustic"),
    ELECTRONIC("electronic", "Electronic"),
    GAMING("gaming", "Gaming"),
    MOVIE("movie", "Movie"),
    PODCAST("podcast", "Podcast"),
    FLAT("flat", "Flat"),
    HI_FI("hi_fi", "Hi-Fi"),
    HEADPHONES("headphones", "Headphones"),
    EARBUDS("earbuds", "Earbuds"),
    IEMS("iems", "IEMs"),
    SPEAKERS("speakers", "Speakers"),
    CAR_AUDIO("car_audio", "Car Audio"),
    CUSTOM("custom", "Custom")
}

data class SoundMasterBand(
    val frequencyHz: Float,
    val gainDb: Float,
    val q: Float = 1.41f,
    val filterType: SoundMasterFilterType = SoundMasterFilterType.PEAK,
    val enabled: Boolean = true
)

data class SoundMasterPreset(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val manufacturer: String = "",
    val category: SoundMasterCategory = SoundMasterCategory.CUSTOM,
    val source: String = "User",
    val sourceUrl: String = "",
    val license: String = "User-created",
    val type: SoundMasterEqType = SoundMasterEqType.GRAPHIC,
    val preampDb: Float = 0.0f,
    val overlapMode: BandOverlapMode = if (type == SoundMasterEqType.PARAMETRIC) BandOverlapMode.CASCADE else BandOverlapMode.ENVELOPE,
    val targetCurve: String = "",
    val assignedDevice: String = "",
    val isFavorite: Boolean = false,
    val bands: List<SoundMasterBand>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MIN_FREQ_HZ = 10f
        const val MAX_FREQ_HZ = 24_000f
        const val MIN_GAIN_DB = -24f
        const val MAX_GAIN_DB = 24f
        const val MIN_PREAMP_DB = -24f
        const val MAX_PREAMP_DB = 24f
        const val MIN_Q = 0.05f
        const val MAX_Q = 20f

        val DEFAULT_10_BAND_FREQUENCIES: List<Float> = listOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        fun defaultFlat10Band(
            id: String = "builtin_flat_10",
            name: String = "Default Preset"
        ): SoundMasterPreset = SoundMasterPreset(
            id = id,
            name = name,
            category = SoundMasterCategory.FLAT,
            source = "Built-in",
            license = "GPL-3.0",
            type = SoundMasterEqType.GRAPHIC,
            preampDb = 0.0f,
            overlapMode = BandOverlapMode.ENVELOPE,
            bands = DEFAULT_10_BAND_FREQUENCIES.map { hz ->
                SoundMasterBand(frequencyHz = hz, gainDb = 0.0f, q = 1.41f, filterType = SoundMasterFilterType.PEAK)
            }
        )
    }
}

/**
 * Pure-logic compressor parameter state matching Poweramp's 6 rotary controls + bypass.
 */
data class SoundMasterCompressorState(
    val enabled: Boolean = false,
    val attackMs: Float = 2.5f,
    val releaseMs: Float = 17.0f,
    val ratio: Float = 8.7f,
    val frequencyHz: Float = 20_000f,
    val thresholdDb: Float = -50.0f,
    val makeupGainDb: Float = 35.0f,
    val balance: Float = 0.0f,
    val masterVolumePercent: Int = 100
) {
    fun clamped(): SoundMasterCompressorState = copy(
        attackMs = attackMs.coerceIn(0.1f, 200f),
        releaseMs = releaseMs.coerceIn(1f, 1000f),
        ratio = ratio.coerceIn(1f, 20f),
        frequencyHz = frequencyHz.coerceIn(20f, 20_000f),
        thresholdDb = thresholdDb.coerceIn(-60f, 0f),
        makeupGainDb = makeupGainDb.coerceIn(0f, 40f),
        balance = balance.coerceIn(-1f, 1f),
        masterVolumePercent = masterVolumePercent.coerceIn(0, 100)
    )

    /** True bypass check: DSP engine must skip compression when disabled. */
    fun shouldProcessCompression(): Boolean = enabled
}

data class PresetValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)

object SoundMasterPresetCodec {

    fun validate(preset: SoundMasterPreset): PresetValidationResult {
        val errors = mutableListOf<String>()
        if (preset.id.isBlank()) errors.add("Preset id is blank")
        if (preset.name.isBlank()) errors.add("Preset name is blank")
        if (preset.preampDb < SoundMasterPreset.MIN_PREAMP_DB || preset.preampDb > SoundMasterPreset.MAX_PREAMP_DB) {
            errors.add("Preamp ${preset.preampDb} dB out of range [${SoundMasterPreset.MIN_PREAMP_DB}, ${SoundMasterPreset.MAX_PREAMP_DB}]")
        }
        if (preset.bands.isEmpty()) {
            errors.add("Preset must contain at least one EQ band")
        }
        preset.bands.forEachIndexed { idx, band ->
            if (band.frequencyHz < SoundMasterPreset.MIN_FREQ_HZ || band.frequencyHz > SoundMasterPreset.MAX_FREQ_HZ) {
                errors.add("Band $idx frequency ${band.frequencyHz} Hz out of range")
            }
            if (band.gainDb < SoundMasterPreset.MIN_GAIN_DB || band.gainDb > SoundMasterPreset.MAX_GAIN_DB) {
                errors.add("Band $idx gain ${band.gainDb} dB out of range")
            }
            if (band.q < SoundMasterPreset.MIN_Q || band.q > SoundMasterPreset.MAX_Q) {
                errors.add("Band $idx Q ${band.q} out of range")
            }
        }
        return PresetValidationResult(errors.isEmpty(), errors)
    }

    fun deduplicate(presets: List<SoundMasterPreset>): List<SoundMasterPreset> {
        val seen = mutableSetOf<String>()
        return presets.filter { preset ->
            val key = "${preset.source.lowercase()}|${preset.manufacturer.lowercase()}|${preset.name.lowercase()}|${preset.type.wireName}"
            seen.add(key)
        }
    }

    fun searchAndFilter(
        presets: List<SoundMasterPreset>,
        query: String = "",
        sourceFilter: String? = null,
        typeFilter: SoundMasterEqType? = null,
        categoryFilter: SoundMasterCategory? = null,
        onlyFavorites: Boolean = false,
        onlyAssigned: Boolean = false
    ): List<SoundMasterPreset> {
        val q = query.trim().lowercase()
        return presets.filter { p ->
            if (onlyFavorites && !p.isFavorite) return@filter false
            if (onlyAssigned && p.assignedDevice.isBlank()) return@filter false
            if (!sourceFilter.isNullOrBlank() && !p.source.equals(sourceFilter, ignoreCase = true)) return@filter false
            if (typeFilter != null && p.type != typeFilter) return@filter false
            if (categoryFilter != null && p.category != categoryFilter) return@filter false
            if (q.isNotEmpty()) {
                val hay = "${p.name} ${p.manufacturer} ${p.category.label} ${p.source}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }
    }

    fun toJson(preset: SoundMasterPreset): String {
        val root = JSONObject()
        root.put("schemaVersion", preset.schemaVersion)
        root.put("id", preset.id)
        root.put("name", preset.name)
        root.put("manufacturer", preset.manufacturer)
        root.put("category", preset.category.wireName)
        root.put("source", preset.source)
        root.put("sourceUrl", preset.sourceUrl)
        root.put("license", preset.license)
        root.put("type", preset.type.wireName)
        root.put("preampDb", preset.preampDb.toDouble())
        root.put("overlapMode", preset.overlapMode.name)
        root.put("targetCurve", preset.targetCurve)
        root.put("assignedDevice", preset.assignedDevice)
        root.put("isFavorite", preset.isFavorite)
        val arr = JSONArray()
        preset.bands.forEach { b ->
            arr.put(JSONObject().apply {
                put("frequency", b.frequencyHz.toDouble())
                put("gainDb", b.gainDb.toDouble())
                put("q", b.q.toDouble())
                put("filterType", b.filterType.wireName)
                put("enabled", b.enabled)
            })
        }
        root.put("bands", arr)
        return root.toString(2)
    }

    fun fromJson(json: String): SoundMasterPreset {
        val root = JSONObject(json)
        val type = SoundMasterEqType.entries.firstOrNull { it.wireName == root.optString("type") }
            ?: SoundMasterEqType.GRAPHIC
        val category = SoundMasterCategory.entries.firstOrNull { it.wireName == root.optString("category") }
            ?: SoundMasterCategory.CUSTOM
        val overlap = BandOverlapMode.entries.firstOrNull { it.name == root.optString("overlapMode") }
            ?: if (type == SoundMasterEqType.PARAMETRIC) BandOverlapMode.CASCADE else BandOverlapMode.ENVELOPE
        val bandsArr = root.optJSONArray("bands") ?: JSONArray()
        val bands = buildList {
            for (i in 0 until bandsArr.length()) {
                val b = bandsArr.optJSONObject(i) ?: continue
                val ft = SoundMasterFilterType.entries.firstOrNull { it.wireName == b.optString("filterType") }
                    ?: SoundMasterFilterType.PEAK
                add(
                    SoundMasterBand(
                        frequencyHz = b.optDouble("frequency", 1000.0).toFloat(),
                        gainDb = b.optDouble("gainDb", 0.0).toFloat(),
                        q = b.optDouble("q", 1.41).toFloat(),
                        filterType = ft,
                        enabled = b.optBoolean("enabled", true)
                    )
                )
            }
        }
        return SoundMasterPreset(
            schemaVersion = root.optInt("schemaVersion", SoundMasterPreset.CURRENT_SCHEMA_VERSION),
            id = root.optString("id"),
            name = root.optString("name"),
            manufacturer = root.optString("manufacturer"),
            category = category,
            source = root.optString("source", "User"),
            sourceUrl = root.optString("sourceUrl"),
            license = root.optString("license", "User-created"),
            type = type,
            preampDb = root.optDouble("preampDb", 0.0).toFloat(),
            overlapMode = overlap,
            targetCurve = root.optString("targetCurve"),
            assignedDevice = root.optString("assignedDevice"),
            isFavorite = root.optBoolean("isFavorite", false),
            bands = bands
        )
    }
}
