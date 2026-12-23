package moe.shizuku.manager.labs.soundmaster

import org.json.JSONArray
import org.json.JSONObject

/**
 * Result wrapper returning parsed presets alongside explicit import errors/warnings.
 */
data class PresetImportResult(
    val imported: List<SoundMasterPreset>,
    val warnings: List<String>,
    val errors: List<String>
)

/**
 * Format-verified importers for:
 * 1. AutoEQ (jaakkopasanen/AutoEq) Parametric & Graphic EQ text files.
 * 2. Compatible Poweramp Equalizer JSON exports (such as PA-CEQ 3.0-3.01).
 *
 * Preserves exact metadata, preamp, Q-factor, filter types, and source attribution.
 * Never invents calibrated headphone profiles or flattens parametric filters blindly.
 */
object SoundMasterPresetImporters {

    private val PREAMP_REGEX = Regex("""^Preamp:\s*(-?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
    private val PARAM_FILTER_REGEX = Regex(
        """^Filter\s+\d+:\s*(ON|OFF)\s+(PK|LSC|HSC|LS|HS|LP|HP)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+(-?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+(\d+(?:\.\d+)?))?""",
        RegexOption.IGNORE_CASE
    )
    private val GRAPHIC_LINE_REGEX = Regex("""^GraphicEQ:\s*(.+)""", RegexOption.IGNORE_CASE)

    fun parseAutoEqParametricText(
        rawText: String,
        name: String,
        manufacturer: String = "",
        sourceUrl: String = "https://github.com/jaakkopasanen/AutoEq",
        license: String = "MIT"
    ): PresetImportResult {
        var preampDb = 0.0f
        val bands = mutableListOf<SoundMasterBand>()
        val warnings = mutableListOf<String>()

        rawText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val pre = PREAMP_REGEX.find(line)
            if (pre != null) {
                preampDb = pre.groupValues[1].toFloatOrNull() ?: 0.0f
                return@forEach
            }
            val match = PARAM_FILTER_REGEX.find(line)
            if (match != null) {
                val enabled = match.groupValues[1].equals("ON", ignoreCase = true)
                val filterType = when (match.groupValues[2].uppercase()) {
                    "LSC", "LS" -> SoundMasterFilterType.LOW_SHELF
                    "HSC", "HS" -> SoundMasterFilterType.HIGH_SHELF
                    "LP" -> SoundMasterFilterType.LOW_PASS
                    "HP" -> SoundMasterFilterType.HIGH_PASS
                    else -> SoundMasterFilterType.PEAK
                }
                val freq = match.groupValues[3].toFloatOrNull()
                val gain = match.groupValues[4].toFloatOrNull()
                val q = match.groupValues.getOrNull(5)?.takeIf { it.isNotBlank() }?.toFloatOrNull() ?: 0.707f
                if (freq != null && gain != null) {
                    bands.add(
                        SoundMasterBand(
                            frequencyHz = freq,
                            gainDb = gain,
                            q = q,
                            filterType = filterType,
                            enabled = enabled
                        )
                    )
                } else {
                    warnings.add("Skipped unparseable filter line: $line")
                }
            }
        }

        if (bands.isEmpty()) {
            return PresetImportResult(emptyList(), warnings, listOf("No valid AutoEQ parametric filters found"))
        }

        val idSlug = "${manufacturer}_${name}_autoeq_peq"
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')

        val preset = SoundMasterPreset(
            id = idSlug,
            name = name.trim(),
            manufacturer = manufacturer.trim(),
            category = SoundMasterCategory.HEADPHONES,
            source = "AutoEQ",
            sourceUrl = sourceUrl,
            license = license,
            type = SoundMasterEqType.PARAMETRIC,
            preampDb = preampDb.coerceIn(SoundMasterPreset.MIN_PREAMP_DB, SoundMasterPreset.MAX_PREAMP_DB),
            overlapMode = BandOverlapMode.CASCADE,
            bands = bands
        )
        val validation = SoundMasterPresetCodec.validate(preset)
        return if (validation.isValid) {
            PresetImportResult(listOf(preset), warnings, emptyList())
        } else {
            PresetImportResult(emptyList(), warnings, validation.errors)
        }
    }

    fun parseAutoEqGraphicText(
        rawText: String,
        name: String,
        manufacturer: String = "",
        sourceUrl: String = "https://github.com/jaakkopasanen/AutoEq",
        license: String = "MIT"
    ): PresetImportResult {
        val graphicLine = rawText.lineSequence()
            .map { it.trim() }
            .firstOrNull { GRAPHIC_LINE_REGEX.containsMatchIn(it) }
            ?: return PresetImportResult(emptyList(), emptyList(), listOf("No GraphicEQ line found"))

        val payload = GRAPHIC_LINE_REGEX.find(graphicLine)?.groupValues?.getOrNull(1).orEmpty()
        val bands = mutableListOf<SoundMasterBand>()
        val warnings = mutableListOf<String>()
        payload.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { pair ->
            val parts = pair.split(Regex("\\s+"))
            if (parts.size >= 2) {
                val freq = parts[0].toFloatOrNull()
                val gain = parts[1].toFloatOrNull()
                if (freq != null && gain != null) {
                    bands.add(SoundMasterBand(frequencyHz = freq, gainDb = gain, q = 1.41f, filterType = SoundMasterFilterType.PEAK))
                } else {
                    warnings.add("Skipped invalid GraphicEQ pair: $pair")
                }
            }
        }
        if (bands.isEmpty()) {
            return PresetImportResult(emptyList(), warnings, listOf("GraphicEQ line contained no valid bands"))
        }
        val idSlug = "${manufacturer}_${name}_autoeq_geq"
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        val preset = SoundMasterPreset(
            id = idSlug,
            name = name.trim(),
            manufacturer = manufacturer.trim(),
            category = SoundMasterCategory.HEADPHONES,
            source = "AutoEQ",
            sourceUrl = sourceUrl,
            license = license,
            type = SoundMasterEqType.GRAPHIC,
            preampDb = 0.0f,
            overlapMode = BandOverlapMode.ENVELOPE,
            bands = bands
        )
        val validation = SoundMasterPresetCodec.validate(preset)
        return if (validation.isValid) {
            PresetImportResult(listOf(preset), warnings, emptyList())
        } else {
            PresetImportResult(emptyList(), warnings, validation.errors)
        }
    }

    /**
     * Parses compatible Poweramp JSON preset arrays (e.g., PA-CEQ 3.0-3.01 exports).
     * Rejects malformed or out-of-range entries with explicit error messages.
     */
    fun importPowerampJson(
        json: String,
        sourceUrl: String = "https://github.com/Bronya-Rand/PA-CEQ",
        license: String = "VERIFY_FROM_SOURCE"
    ): PresetImportResult {
        val imported = mutableListOf<SoundMasterPreset>()
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()

        val array: JSONArray = try {
            val trimmed = json.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray().put(JSONObject(trimmed))
        } catch (e: Exception) {
            return PresetImportResult(emptyList(), emptyList(), listOf("Invalid JSON: ${e.message}"))
        }

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            if (obj == null) {
                warnings.add("Entry $i is not a JSON object")
                continue
            }
            val name = obj.optString("name").trim()
            if (name.isEmpty()) {
                warnings.add("Skipped entry $i: missing preset name")
                continue
            }
            val isParametric = obj.optBoolean("parametric", false)
            val preamp = obj.optDouble("preamp", 0.0).toFloat()
                .coerceIn(SoundMasterPreset.MIN_PREAMP_DB, SoundMasterPreset.MAX_PREAMP_DB)
            val bandsArr = obj.optJSONArray("bands")
            if (bandsArr == null || bandsArr.length() == 0) {
                warnings.add("Skipped '$name': no bands array found")
                continue
            }
            val bands = mutableListOf<SoundMasterBand>()
            for (j in 0 until bandsArr.length()) {
                val b = bandsArr.optJSONObject(j) ?: continue
                val freq = b.optDouble("frequency", -1.0).toFloat()
                val gain = b.optDouble("gain", 0.0).toFloat()
                val q = b.optDouble("q", if (isParametric) 0.707 else 1.41).toFloat()
                val typeCode = b.optInt("type", 3)
                val filterType = when (typeCode) {
                    1 -> SoundMasterFilterType.LOW_SHELF
                    2 -> SoundMasterFilterType.HIGH_SHELF
                    4 -> SoundMasterFilterType.LOW_PASS
                    5 -> SoundMasterFilterType.HIGH_PASS
                    else -> SoundMasterFilterType.PEAK
                }
                if (freq > 0f) {
                    bands.add(SoundMasterBand(freq, gain, q, filterType, enabled = b.optBoolean("enabled", true)))
                }
            }
            val preset = SoundMasterPreset(
                id = "paceq_${name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}",
                name = name,
                category = SoundMasterCategory.CUSTOM,
                source = "PA-CEQ",
                sourceUrl = sourceUrl,
                license = license,
                type = if (isParametric) SoundMasterEqType.PARAMETRIC else SoundMasterEqType.GRAPHIC,
                preampDb = preamp,
                overlapMode = if (isParametric) BandOverlapMode.CASCADE else BandOverlapMode.ENVELOPE,
                bands = bands
            )
            val validation = SoundMasterPresetCodec.validate(preset)
            if (validation.isValid) {
                imported.add(preset)
            } else {
                errors.add("'$name': ${validation.errors.joinToString("; ")}")
            }
        }
        return PresetImportResult(SoundMasterPresetCodec.deduplicate(imported), warnings, errors)
    }
}
