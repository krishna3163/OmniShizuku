// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.labs.customsound

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.LabsShellHelper
import java.util.UUID

enum class SoundCategory(
    val label: String,
    val ringtoneType: Int?,
    val supportedDirect: Boolean,
    val shizukuToggleSetting: Pair<String, String>? = null
) {
    RINGTONE("Ringtone", RingtoneManager.TYPE_RINGTONE, true),
    NOTIFICATION("Notification", RingtoneManager.TYPE_NOTIFICATION, true),
    ALARM("Alarm", RingtoneManager.TYPE_ALARM, true),
    TOUCH("Touch Feedback", null, false, "system" to "sound_effects_enabled"),
    CHARGING("Charging Sound", null, false, "global" to "charging_sounds_enabled"),
    LOCK("Lock Sound", null, false, "system" to "lockscreen_sounds_enabled"),
    UNLOCK("Unlock Sound", null, false, "system" to "lockscreen_sounds_enabled"),
    SCREENSHOT("Screenshot Sound", null, false),
    BOOT("Boot Sound", null, false)
}

@Serializable
data class ImportedSound(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val uriString: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class CustomSoundStore(
    val originalUris: Map<String, String> = emptyMap(),
    val importedSounds: List<ImportedSound> = emptyList()
)

object CustomSoundEngine {
    private const val PREFS_NAME = "lab_custom_sound_prefs"
    private const val KEY_STORE = "store_json"
    private const val MAX_FILE_SIZE_BYTES = 15L * 1024L * 1024L
    private val ALLOWED_EXTENSIONS = setOf("mp3", "wav", "ogg", "m4a", "flac", "aac")
    private val json = Json { ignoreUnknownKeys = true }
    private var previewPlayer: MediaPlayer? = null

    fun canWriteSystemSettings(context: Context): Boolean = Settings.System.canWrite(context)

    fun grantWriteSettingsViaShizuku(context: Context): Boolean =
        LabsShellHelper.runShizukuShell("appops set ${context.packageName} WRITE_SETTINGS allow")

    fun isShizukuToggleEnabled(context: Context, category: SoundCategory): Boolean? {
        val (ns, key) = category.shizukuToggleSetting ?: return null
        return runCatching {
            val v = if (ns == "global") {
                Settings.Global.getInt(context.contentResolver, key, 1)
            } else {
                Settings.System.getInt(context.contentResolver, key, 1)
            }
            v != 0
        }.getOrNull()
    }

    fun toggleViaShizuku(context: Context, category: SoundCategory, enable: Boolean): Result<String> = runCatching {
        val (ns, key) = category.shizukuToggleSetting ?: error("${category.label} requires Root.")
        val valInt = if (enable) 1 else 0
        val ok = LabsShellHelper.runShizukuShell("settings put $ns $key $valInt")
        if (!ok) error("Shizuku is not running or permission denied.")
        "${category.label} ${if (enable) "enabled" else "disabled"} via Shizuku"
    }

    fun openWriteSettingsScreen(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun loadStore(context: Context): CustomSoundStore {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STORE, null) ?: return CustomSoundStore()
        return runCatching { json.decodeFromString<CustomSoundStore>(raw) }.getOrDefault(CustomSoundStore())
    }

    fun saveStore(context: Context, store: CustomSoundStore) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORE, json.encodeToString(store))
            .apply()
    }

    fun getCurrentSoundLabel(context: Context, category: SoundCategory): String {
        val type = category.ringtoneType
        if (type == null) {
            val toggle = isShizukuToggleEnabled(context, category)
            return when {
                toggle != null -> "${if (toggle) "ON" else "OFF"} (toggle via Shizuku • custom file needs Root)"
                else -> "Requires Root (/system/media/audio)"
            }
        }
        return runCatching {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, type) ?: return "None / Silent"
            RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: uri.lastPathSegment ?: "Unknown"
        }.getOrDefault("Unavailable")
    }

    fun importAudioUri(context: Context, uri: Uri): Result<ImportedSound> = runCatching {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val mime = context.contentResolver.getType(uri) ?: "audio/*"
        var name = "Imported Audio"
        var size = 0L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
            }
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty() && ext !in ALLOWED_EXTENSIONS && !mime.startsWith("audio/")) {
            error("Unsupported audio format: .$ext")
        }
        if (size > MAX_FILE_SIZE_BYTES) {
            error("File too large (${size / (1024 * 1024)} MB). Max allowed is 15 MB.")
        }
        val imported = ImportedSound(
            displayName = name,
            uriString = uri.toString(),
            mimeType = mime,
            sizeBytes = size
        )
        val store = loadStore(context)
        saveStore(context, store.copy(importedSounds = (listOf(imported) + store.importedSounds).distinctBy { it.uriString }))
        imported
    }

    fun applySound(context: Context, category: SoundCategory, uri: Uri): Result<String> = runCatching {
        val type = category.ringtoneType ?: error("${category.label} is protected on non-root Android.")
        if (!canWriteSystemSettings(context)) error("Grant 'Modify system settings' permission first.")
        val store = loadStore(context)
        val updatedOriginals = store.originalUris.toMutableMap()
        if (!updatedOriginals.containsKey(category.name)) {
            RingtoneManager.getActualDefaultRingtoneUri(context, type)?.let { orig ->
                updatedOriginals[category.name] = orig.toString()
            }
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, type, uri)
        saveStore(context, store.copy(originalUris = updatedOriginals))
        "${category.label} updated"
    }

    fun restoreOriginal(context: Context, category: SoundCategory): Result<String> = runCatching {
        val type = category.ringtoneType ?: error("${category.label} cannot be modified on standard Android.")
        if (!canWriteSystemSettings(context)) error("Grant 'Modify system settings' permission first.")
        val store = loadStore(context)
        val orig = store.originalUris[category.name] ?: error("No saved original URI for ${category.label}.")
        RingtoneManager.setActualDefaultRingtoneUri(context, type, Uri.parse(orig))
        "${category.label} restored"
    }

    fun previewUri(context: Context, uri: Uri): Result<Unit> = runCatching {
        stopPreview()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            setDataSource(context, uri)
            setOnCompletionListener { stopPreview() }
            prepare()
            start()
        }
        previewPlayer = player
    }

    fun stopPreview() {
        runCatching {
            previewPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        previewPlayer = null
    }
}
