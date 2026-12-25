package moe.shizuku.manager.labs.audiomaster

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private data class AudioStreamSpec(
    val streamType: Int,
    val label: String,
    val key: String
)

private data class AudioProfile(
    val id: String,
    val name: String,
    val levelsPercent: Map<String, Int>,
    val builtIn: Boolean = false
)

private val AUDIO_STREAMS = listOf(
    AudioStreamSpec(AudioManager.STREAM_MUSIC, "Media", "music"),
    AudioStreamSpec(AudioManager.STREAM_RING, "Ring", "ring"),
    AudioStreamSpec(AudioManager.STREAM_NOTIFICATION, "Notification", "notification"),
    AudioStreamSpec(AudioManager.STREAM_ALARM, "Alarm", "alarm"),
    AudioStreamSpec(AudioManager.STREAM_VOICE_CALL, "Voice Call", "call")
)

private val BUILT_IN_PROFILES = listOf(
    AudioProfile(
        id = "stock",
        name = "Balanced",
        levelsPercent = mapOf("music" to 65, "ring" to 70, "notification" to 65, "alarm" to 80, "call" to 75),
        builtIn = true
    ),
    AudioProfile(
        id = "meeting",
        name = "Meeting / Quiet",
        levelsPercent = mapOf("music" to 25, "ring" to 0, "notification" to 0, "alarm" to 75, "call" to 65),
        builtIn = true
    ),
    AudioProfile(
        id = "night",
        name = "Night",
        levelsPercent = mapOf("music" to 20, "ring" to 25, "notification" to 15, "alarm" to 85, "call" to 55),
        builtIn = true
    ),
    AudioProfile(
        id = "media_max",
        name = "Media Boost",
        levelsPercent = mapOf("music" to 100, "ring" to 60, "notification" to 50, "alarm" to 80, "call" to 80),
        builtIn = true
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioStreamMasterScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var refreshTick by remember { mutableIntStateOf(0) }
    val volumes = remember(refreshTick) {
        mutableStateMapOf<Int, Int>().apply {
            AUDIO_STREAMS.forEach { spec ->
                this[spec.streamType] = runCatching { audioManager?.getStreamVolume(spec.streamType) ?: 0 }.getOrDefault(0)
            }
        }
    }
    var customProfiles by remember { mutableStateOf(loadCustomProfiles(context)) }
    var newProfileName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Audio Stream Master") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 16.dp + bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Text(
                                "Stream Volume Controls",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AUDIO_STREAMS.forEach { spec ->
                            val maxVol = remember(spec.streamType) {
                                runCatching { audioManager?.getStreamMaxVolume(spec.streamType) ?: 15 }.getOrDefault(15).coerceAtLeast(1)
                            }
                            val minVol = remember(spec.streamType) {
                                runCatching {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                        audioManager?.getStreamMinVolume(spec.streamType) ?: 0
                                    } else 0
                                }.getOrDefault(0)
                            }
                            val curVol = volumes[spec.streamType] ?: 0
                            val (streamIcon, accentColor) = streamVisual(spec.key)
                            val isMuted = curVol <= minVol
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(streamIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        Text(spec.label, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (isMuted) MaterialTheme.colorScheme.surfaceContainerHighest else accentColor.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                "$curVol / $maxVol",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Surface(
                                            onClick = {
                                                val target = if (curVol > minVol) minVol else (maxVol / 2).coerceAtLeast(minVol)
                                                setStreamVolumeSafe(context, audioManager, spec.streamType, target) {
                                                    volumes[spec.streamType] = target
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isMuted) MaterialTheme.colorScheme.surfaceContainerHighest else accentColor.copy(alpha = 0.2f),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                                    contentDescription = "Toggle mute ${spec.label}",
                                                    tint = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Slider(
                                    value = curVol.toFloat(),
                                    onValueChange = { raw ->
                                        val next = raw.roundToInt().coerceIn(minVol, maxVol)
                                        volumes[spec.streamType] = next
                                        setStreamVolumeSafe(context, audioManager, spec.streamType, next) {}
                                    },
                                    valueRange = minVol.toFloat()..maxVol.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = if (isMuted) MaterialTheme.colorScheme.onSurfaceVariant else accentColor,
                                        activeTrackColor = accentColor
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Text(
                                "Save Custom Sound Profile",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newProfileName,
                                onValueChange = { newProfileName = it },
                                label = { Text("Profile name") },
                                placeholder = { Text("Enter profile name...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = newProfileName.trim().isNotEmpty(),
                                shape = RoundedCornerShape(999.dp),
                                onClick = {
                                    val levels = AUDIO_STREAMS.associate { spec ->
                                        val maxVol = (audioManager?.getStreamMaxVolume(spec.streamType) ?: 15).coerceAtLeast(1)
                                        val cur = volumes[spec.streamType] ?: 0
                                        spec.key to ((cur * 100f) / maxVol).roundToInt().coerceIn(0, 100)
                                    }
                                    val profile = AudioProfile(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = newProfileName.trim(),
                                        levelsPercent = levels,
                                        builtIn = false
                                    )
                                    val updated = customProfiles + profile
                                    customProfiles = updated
                                    saveCustomProfiles(context, updated)
                                    newProfileName = ""
                                    Toast.makeText(context, "Saved profile '${profile.name}'", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text("Sound Profiles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            items(BUILT_IN_PROFILES + customProfiles, key = { it.id }) { profile ->
                val (profIcon, profColor) = profileVisual(profile.id)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    modifier = Modifier.size(40.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = profColor
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(profIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(profile.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AUDIO_STREAMS.forEach { spec ->
                                            val pct = profile.levelsPercent[spec.key] ?: 50
                                            val shortLabel = when (spec.key) {
                                                "notification" -> "Notif"
                                                "call" -> "Voice"
                                                else -> spec.label
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                                            ) {
                                                Text(
                                                    "$shortLabel $pct%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (!profile.builtIn) {
                                IconButton(
                                    onClick = {
                                        val updated = customProfiles.filterNot { it.id == profile.id }
                                        customProfiles = updated
                                        saveCustomProfiles(context, updated)
                                    }
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete profile")
                                }
                            }
                        }
                        FilledTonalButton(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(999.dp),
                            onClick = {
                                AUDIO_STREAMS.forEach { spec ->
                                    val maxVol = (audioManager?.getStreamMaxVolume(spec.streamType) ?: 15).coerceAtLeast(1)
                                    val minVol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                        runCatching { audioManager?.getStreamMinVolume(spec.streamType) ?: 0 }.getOrDefault(0)
                                    } else 0
                                    val pct = profile.levelsPercent[spec.key] ?: 50
                                    val target = ((pct / 100f) * maxVol).roundToInt().coerceIn(minVol, maxVol)
                                    setStreamVolumeSafe(context, audioManager, spec.streamType, target) {
                                        volumes[spec.streamType] = target
                                    }
                                }
                                Toast.makeText(context, "Applied '${profile.name}'", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Apply Profile")
                        }
                    }
                }
            }
        }
    }
}

private fun streamVisual(key: String): Pair<ImageVector, Color> = when (key) {
    "music" -> Icons.Outlined.MusicNote to Color(0xFF60A5FA)
    "ring" -> Icons.Outlined.NotificationsNone to Color(0xFFA78BFA)
    "notification" -> Icons.Outlined.Sms to Color(0xFF4ADE80)
    "alarm" -> Icons.Outlined.Alarm to Color(0xFFFBBF24)
    "call" -> Icons.Outlined.Call to Color(0xFF38BDF8)
    else -> Icons.Outlined.MusicNote to Color(0xFF60A5FA)
}

private fun profileVisual(id: String): Pair<ImageVector, Color> = when (id) {
    "stock" -> Icons.Outlined.GraphicEq to Color(0xFF6366F1)
    "meeting" -> Icons.Outlined.NotificationsOff to Color(0xFF3B82F6)
    "night" -> Icons.Outlined.Bedtime to Color(0xFF312E81)
    "media_max" -> Icons.Outlined.LocalFireDepartment to Color(0xFFEF4444)
    else -> Icons.Outlined.GraphicEq to Color(0xFF8B5CF6)
}

private fun setStreamVolumeSafe(
    context: Context,
    audioManager: AudioManager?,
    streamType: Int,
    volume: Int,
    onApplied: () -> Unit
) {
    runCatching {
        audioManager?.setStreamVolume(streamType, volume, 0)
        onApplied()
    }.onFailure { err ->
        Toast.makeText(
            context,
            err.message ?: "Unable to adjust stream (check Do Not Disturb permission)",
            Toast.LENGTH_SHORT
        ).show()
    }
}

private fun loadCustomProfiles(context: Context): List<AudioProfile> {
    val prefs = context.getSharedPreferences("audio_stream_master", Context.MODE_PRIVATE)
    val raw = prefs.getString("profiles_json", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val lvObj = obj.optJSONObject("levels") ?: JSONObject()
                val levels = mutableMapOf<String, Int>()
                AUDIO_STREAMS.forEach { spec ->
                    levels[spec.key] = lvObj.optInt(spec.key, 50)
                }
                add(
                    AudioProfile(
                        id = obj.optString("id", "custom_$i"),
                        name = obj.optString("name", "Profile $i"),
                        levelsPercent = levels,
                        builtIn = false
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

private fun saveCustomProfiles(context: Context, profiles: List<AudioProfile>) {
    val arr = JSONArray()
    profiles.forEach { p ->
        val obj = JSONObject()
        obj.put("id", p.id)
        obj.put("name", p.name)
        val lv = JSONObject()
        p.levelsPercent.forEach { (k, v) -> lv.put(k, v) }
        obj.put("levels", lv)
        arr.put(obj)
    }
    context.getSharedPreferences("audio_stream_master", Context.MODE_PRIVATE)
        .edit()
        .putString("profiles_json", arr.toString())
        .apply()
}
