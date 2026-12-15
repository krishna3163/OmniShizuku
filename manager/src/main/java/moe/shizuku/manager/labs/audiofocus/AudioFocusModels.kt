package moe.shizuku.manager.labs.audiofocus

import kotlinx.serialization.Serializable

@Serializable
enum class AudioFocusProfile(
    val label: String,
    val description: String,
    val duckOthers: Boolean,
    val pauseOnInterruption: Boolean,
    val resumeAfterInterruption: Boolean,
    val allowConcurrentFocus: Boolean
) {
    NORMAL("Normal", "Standard Android audio focus rules.", false, true, true, false),
    GAMING("Gaming", "Allows game + background music without focus theft.", false, false, true, true),
    MUSIC("Music", "Ducks brief alerts and resumes playback smoothly.", true, true, true, false),
    VIDEO("Video", "Exclusive media focus; pauses on interruptions.", false, true, false, false),
    CALLS("Calls", "Prioritizes voice communication routing.", false, true, false, false),
    NAVIGATION("Navigation", "Transient ducking for turn-by-turn prompts.", true, false, true, true),
    FOCUS("Focus", "Minimizes media interruptions during work.", false, true, false, false),
    SILENT("Silent", "Mutes OmniShizuku internal mixer sessions.", false, true, false, false)
}

enum class FocusGainType(val label: String) {
    GAIN("Gain (Permanent)"),
    GAIN_TRANSIENT("Transient"),
    GAIN_TRANSIENT_MAY_DUCK("Transient May Duck"),
    GAIN_TRANSIENT_EXCLUSIVE("Transient Exclusive")
}

data class AudioOutputDeviceInfo(
    val id: Int,
    val productName: String,
    val typeLabel: String,
    val category: OutputCategory,
    val sampleRates: List<Int>,
    val channelCounts: List<Int>
)

enum class OutputCategory(val label: String) {
    SPEAKER("Speaker"),
    WIRED("Wired Headphones"),
    BLUETOOTH("Bluetooth"),
    USB_DAC("USB Audio / DAC"),
    OTHER("Other Output")
}

data class ActivePlaybackSessionInfo(
    val clientUid: Int,
    val packageName: String?,
    val usageLabel: String,
    val contentTypeLabel: String,
    val playerState: String
)

@Serializable
data class InternalMixerChannel(
    val id: String,
    val name: String,
    val volume: Float = 0.8f,
    val priority: Int = 1,
    val muted: Boolean = false
)

@Serializable
data class AudioFocusStateStore(
    val activeProfile: AudioFocusProfile = AudioFocusProfile.NORMAL,
    val pauseOnInterruption: Boolean = true,
    val resumeOnInterruption: Boolean = true,
    val mixerChannels: List<InternalMixerChannel> = listOf(
        InternalMixerChannel("ambient", "OmniShizuku Ambient / Reference Tone", 0.75f, 1, false),
        InternalMixerChannel("voice_cue", "Navigation / Voice Cue Channel", 0.90f, 2, false)
    )
)
