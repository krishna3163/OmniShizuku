package moe.shizuku.manager.labs.audiofocus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.PermissionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MixedAudioFocusManager {

    private const val PREFS = "omnishizuku_labs_audiofocus"
    private const val KEY_STORE = "audiofocus_store_v1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _currentFocusState = MutableStateFlow("Abandoned / Idle")
    val currentFocusState: StateFlow<String> = _currentFocusState.asStateFlow()

    private val _focusEvents = MutableStateFlow<List<String>>(emptyList())
    val focusEvents: StateFlow<List<String>> = _focusEvents.asStateFlow()

    private var activeFocusRequest: AudioFocusRequest? = null
    private val timeFmt = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    fun loadStore(context: Context): AudioFocusStateStore {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_STORE, null)
            ?: return AudioFocusStateStore()
        return runCatching { json.decodeFromString(AudioFocusStateStore.serializer(), raw) }
            .getOrDefault(AudioFocusStateStore())
    }

    fun saveStore(context: Context, store: AudioFocusStateStore) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_STORE, json.encodeToString(AudioFocusStateStore.serializer(), store))
            .apply()
    }

    inline fun updateStore(context: Context, block: (AudioFocusStateStore) -> AudioFocusStateStore): AudioFocusStateStore {
        val next = block(loadStore(context))
        saveStore(context, next)
        return next
    }

    suspend fun checkCapability(context: Context): LabCapability =
        LabCapabilityDetector.checkTool(
            context = context,
            toolId = LabToolId.MIXED_AUDIO,
            preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT, ExecutionMode.STANDARD_API)
        )

    fun listOutputDevices(context: Context): List<AudioOutputDeviceInfo> {
        val am = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { dev ->
            val (typeLabel, cat) = when (dev.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in Speaker" to OutputCategory.SPEAKER
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones" to OutputCategory.WIRED
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth Audio" to OutputCategory.BLUETOOTH
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Audio / DAC" to OutputCategory.USB_DAC
                else -> "Output (${dev.type})" to OutputCategory.OTHER
            }
            AudioOutputDeviceInfo(
                id = dev.id,
                productName = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel,
                typeLabel = typeLabel,
                category = cat,
                sampleRates = dev.sampleRates.toList(),
                channelCounts = dev.channelCounts.toList()
            )
        }
    }

    fun listActivePlaybackSessions(context: Context): List<ActivePlaybackSessionInfo> {
        val am = context.getSystemService(AudioManager::class.java) ?: return emptyList()
        val pm = context.packageManager
        return runCatching {
            am.activePlaybackConfigurations.map { cfg ->
                val attrs = cfg.audioAttributes
                val uid = runCatching {
                    val m = AudioPlaybackConfiguration::class.java.getMethod("getClientUid")
                    m.invoke(cfg) as? Int ?: -1
                }.getOrDefault(-1)
                val pkg = if (uid > 0) runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull() else null
                ActivePlaybackSessionInfo(
                    clientUid = uid,
                    packageName = pkg,
                    usageLabel = usageName(attrs.usage),
                    contentTypeLabel = contentTypeName(attrs.contentType),
                    playerState = "Active"
                )
            }
        }.getOrDefault(emptyList())
    }

    fun requestOmniAudioFocus(context: Context, gainType: FocusGainType): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        val hint = when (gainType) {
            FocusGainType.GAIN -> AudioManager.AUDIOFOCUS_GAIN
            FocusGainType.GAIN_TRANSIENT -> AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            FocusGainType.GAIN_TRANSIENT_MAY_DUCK -> AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            FocusGainType.GAIN_TRANSIENT_EXCLUSIVE -> AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
        }
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            val label = when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> "AUDIOFOCUS_GAIN"
                AudioManager.AUDIOFOCUS_LOSS -> "AUDIOFOCUS_LOSS"
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> "AUDIOFOCUS_LOSS_TRANSIENT"
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> "AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK"
                else -> "FOCUS_CHANGE($change)"
            }
            _currentFocusState.value = label
            logEvent("Focus callback: $label")
        }
        val req = AudioFocusRequest.Builder(hint)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(listener)
            .build()
        activeFocusRequest = req
        val result = am.requestAudioFocus(req)
        val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        _currentFocusState.value = if (granted) "Granted (${gainType.label})" else "Denied / Delayed"
        logEvent("Requested ${gainType.label} -> ${if (granted) "GRANTED" else "DENIED"}")
        return granted
    }

    fun abandonOmniAudioFocus(context: Context) {
        val am = context.getSystemService(AudioManager::class.java) ?: return
        activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        activeFocusRequest = null
        _currentFocusState.value = "Abandoned / Idle"
        logEvent("Abandoned OmniShizuku audio focus")
    }

    suspend fun setAppTakeAudioFocusAllowed(
        context: Context,
        packageName: String,
        allowFocusSteal: Boolean
    ): LabOperationResult<Unit> {
        if (!LabOperationEngine.validatePackageName(packageName)) {
            return LabOperationResult.Failure(PermissionStatus.PERMISSION_REQUIRED, "Invalid package name.")
        }
        val mode = if (allowFocusSteal) "allow" else "ignore"
        val res = LabOperationEngine.runPrivilegedShell(
            context = context,
            toolId = LabToolId.MIXED_AUDIO,
            action = "AppOps TAKE_AUDIO_FOCUS=$mode",
            target = packageName,
            command = "cmd appops set $packageName TAKE_AUDIO_FOCUS $mode"
        )
        return when (res) {
            is LabOperationResult.Success -> {
                logEvent("Set TAKE_AUDIO_FOCUS=$mode for $packageName")
                LabOperationResult.Success(Unit, "Updated audio focus policy for $packageName", res.mode)
            }
            is LabOperationResult.Failure -> res
        }
    }

    fun applyProfile(context: Context, profile: AudioFocusProfile) {
        updateStore(context) {
            it.copy(
                activeProfile = profile,
                pauseOnInterruption = profile.pauseOnInterruption,
                resumeOnInterruption = profile.resumeAfterInterruption
            )
        }
        if (profile == AudioFocusProfile.SILENT) {
            abandonOmniAudioFocus(context)
        }
        logEvent("Applied Audio Focus profile: ${profile.label}")
    }

    private fun logEvent(message: String) {
        val stamp = requireNotNull(timeFmt.get()).format(Date())
        _focusEvents.value = (listOf("[$stamp] $message") + _focusEvents.value).take(50)
    }

    private fun usageName(usage: Int): String = when (usage) {
        AudioAttributes.USAGE_MEDIA -> "Media"
        AudioAttributes.USAGE_GAME -> "Game"
        AudioAttributes.USAGE_VOICE_COMMUNICATION -> "Voice Call"
        AudioAttributes.USAGE_ALARM -> "Alarm"
        AudioAttributes.USAGE_NOTIFICATION -> "Notification"
        AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE -> "Navigation"
        else -> "Other ($usage)"
    }

    private fun contentTypeName(type: Int): String = when (type) {
        AudioAttributes.CONTENT_TYPE_MUSIC -> "Music"
        AudioAttributes.CONTENT_TYPE_MOVIE -> "Video"
        AudioAttributes.CONTENT_TYPE_SPEECH -> "Speech"
        AudioAttributes.CONTENT_TYPE_SONIFICATION -> "UI/Alert"
        else -> "Unknown"
    }
}
