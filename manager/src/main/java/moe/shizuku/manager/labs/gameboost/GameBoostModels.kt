package moe.shizuku.manager.labs.gameboost

import kotlinx.serialization.Serializable

enum class BoostPreset(val label: String, val subtitle: String) {
    COMPETITIVE("Competitive", "Max performance, lowest latency, no pop-ups"),
    BALANCED("Balanced", "Smooth display and no pop-ups, normal power use"),
    BATTERY("Battery", "Restores system defaults for everyday battery life"),
}

enum class TweakCategory(val label: String) {
    POWER("Power Tweaks"),
    PERFORMANCE("Performance"),
    BATTERY("Battery"),
    INPUT("Input"),
    NETWORK("Network"),
    SYSTEM_PROPS("System Props"),
    SYSTEM("System & Display"),
}

enum class QuickActionType(val label: String, val subtitle: String) {
    RAM_BOOST("RAM Boost", "Stops cached background apps and measures freed RAM"),
    CLEAR_CACHES("Clear App Caches", "Trims app caches using privileged shell"),
    COMPILE_ALL_APPS("Compile All Apps", "Runs speed-profile AOT compilation with live progress"),
    SYSTEM_DEXOPT("System Dexopt", "Runs Android background dexopt job immediately"),
    STORAGE_TRIM("Storage TRIM", "Tells flash storage which blocks are free (fstrim)"),
}

enum class GpuRenderer(val label: String, val propValue: String) {
    OPENGL("OpenGL (Default)", "opengl"),
    VULKAN("Vulkan (skiavk)", "skiavk"),
}

enum class RecordingQuality(val label: String, val width: Int, val height: Int) {
    P720("720p · smooth", 1280, 720),
    P1080("1080p · sharp", 1920, 1080),
    NATIVE("Screen size · sharpest", 0, 0),
}

enum class TweakId(
    val category: TweakCategory,
    val title: String,
    val description: String,
    val verifyKey: String = "",
) {
    // Power
    DATA_SHIELD(TweakCategory.POWER, "Data Shield", "Turns on Android Data Saver to block background mobile data."),
    DEEP_SLEEP(TweakCategory.POWER, "Deep Sleep", "Moves rarely used apps into the restricted standby bucket."),

    // Performance
    MAX_REFRESH_RATE(TweakCategory.PERFORMANCE, "Max Refresh Rate", "Lets the screen run at its highest refresh rate.", "min_refresh_rate"),
    FORCE_PEAK_REFRESH_RATE(TweakCategory.PERFORMANCE, "Force Peak Refresh Rate", "Keeps peak refresh rate even on static screens.", "peak_refresh_rate"),
    FASTER_ANIMATIONS(TweakCategory.PERFORMANCE, "Faster Animations", "Halves window, transition, and animator scales to 0.50x.", "window_animation_scale"),
    DISABLE_WINDOW_BLURS(TweakCategory.PERFORMANCE, "Disable Window Blurs", "Turns off compositor blur behind dialogs and shade.", "disable_window_blurs"),
    PERFORMANCE_RESOLUTION(TweakCategory.PERFORMANCE, "Performance Resolution", "Renders at 720p with scaled density to ease GPU load."),
    FIXED_PERFORMANCE_MODE(TweakCategory.PERFORMANCE, "Fixed Performance Mode", "Requests sustained clocks from the Power HAL."),
    KEEP_GAMES_ALIVE(TweakCategory.PERFORMANCE, "Keep Games Alive", "Relaxes phantom process killing when switching away briefly."),
    STAY_AWAKE_CHARGING(TweakCategory.PERFORMANCE, "Stay Awake While Charging", "Prevents screen sleep while plugged in.", "stay_on_while_plugged_in"),
    ANGLE_ON_VULKAN(TweakCategory.PERFORMANCE, "ANGLE on Vulkan", "Runs OpenGL ES through ANGLE on Vulkan when supported."),
    BACKGROUND_APP_LIMIT(TweakCategory.PERFORMANCE, "Background App Limit", "Caps cached background apps (4 / 8 / 16 / 32)."),

    // Battery
    STOP_AUTO_DIMMING(TweakCategory.BATTERY, "Stop Auto-Dimming", "Disables adaptive brightness so the screen won't dim mid-game.", "screen_brightness_mode"),
    KEEP_BATTERY_SAVER_OFF(TweakCategory.BATTERY, "Keep Battery Saver Off", "Turns Battery Saver off and disables automatic throttling.", "low_power"),
    PAUSE_AUTO_SYNC(TweakCategory.BATTERY, "Pause Account Auto-Sync", "Pauses background mail, contacts, and photo sync."),
    STOP_RADIO_SCANS(TweakCategory.BATTERY, "Stop Background Radio Scans", "Disables always-on Wi-Fi and Bluetooth location scans."),
    TURN_OFF_ADAPTIVE_BATTERY(TweakCategory.BATTERY, "Turn Off Adaptive Battery", "Prevents Android from throttling games you launch infrequently."),

    // Input
    FASTER_TOUCH_HOLD(TweakCategory.INPUT, "Faster Touch & Hold", "Sets long-press timeout (50–1000 ms; 250 ms recommended).", "long_press_timeout"),
    TURN_OFF_TOUCH_INDICATORS(TweakCategory.INPUT, "Turn Off Touch Indicators", "Switches off Show taps and Pointer location."),
    GAME_EDGE_GUARD(TweakCategory.INPUT, "Game Edge Guard", "Reduces back-gesture sensitivity along screen edges."),
    DISABLE_TOUCH_VIBRATION(TweakCategory.INPUT, "Disable Touch Vibration", "Turns off haptic feedback on taps and gestures.", "haptic_feedback_enabled"),

    // Network
    FAST_PRIVATE_DNS(TweakCategory.NETWORK, "Fast Private DNS", "Uses encrypted Cloudflare DNS (one.one.one.one)."),
    KEEP_MOBILE_DATA_READY(TweakCategory.NETWORK, "Keep Mobile Data Ready", "Keeps 4G/5G ready while on Wi-Fi for seamless dropover."),

    // System Props
    FORCE_4X_MSAA(TweakCategory.SYSTEM_PROPS, "Force 4x MSAA", "Smooths jagged edges in OpenGL ES 2.0 games."),
    UNLOCK_GAME_FPS(TweakCategory.SYSTEM_PROPS, "Unlock Game Frame Rate", "Lifts Android 15+ default 60 FPS game cap where supported."),
    TURN_OFF_LOGGING(TweakCategory.SYSTEM_PROPS, "Turn Off Logging", "Sets logger buffer size off to reduce debug log overhead."),
    FORCE_DARK_EVERY_APP(TweakCategory.SYSTEM_PROPS, "Force Dark in Every App", "Enables Developer option 'Override force-dark'."),
    READY_APP_PROCESSES(TweakCategory.SYSTEM_PROPS, "Ready App Processes (USAP)", "Keeps pre-forked app processes ready for faster launches."),

    // System & Display
    GAMING_DND(TweakCategory.SYSTEM, "Gaming Do Not Disturb", "Priority-only mode: silences notifications, keeps calls/alarms."),
    BLOCK_POPUP_BANNERS(TweakCategory.SYSTEM, "Block Pop-up Banners", "Blocks heads-up notification banners while keeping sound.", "heads_up_notifications_enabled"),
    SMALLEST_WIDTH(TweakCategory.SYSTEM, "Smallest Width (dp)", "Adjusts display width between 330, 350, and 380 dp."),
}

@Serializable
data class TweakState(
    val enabled: Boolean = false,
    val verifiedText: String = "",
    val lastError: String? = null,
)

@Serializable
data class GameBoostSettings(
    val backgroundAppLimit: Int = 8,
    val touchHoldTimeoutMs: Int = 250,
    val smallestWidthDp: Int = 350,
    val gpuRenderer: GpuRenderer = GpuRenderer.OPENGL,
    val smallWindowsEnabled: Boolean = false,
    val recordingQuality: RecordingQuality = RecordingQuality.P720,
    val recordingFps: Int = 60,
    val recordGameSound: Boolean = true,
    val superSmoothRecording: Boolean = false,
    val recordingTimerOnScreen: Boolean = true,
    val autoGameModeEnabled: Boolean = false,
    val heatAlertEnabled: Boolean = true,
    val heatAlertThresholdC: Int = 42,
) {
    fun clamped(): GameBoostSettings = copy(
        backgroundAppLimit = backgroundAppLimit.takeIf { it in listOf(4, 8, 16, 32) } ?: 8,
        touchHoldTimeoutMs = touchHoldTimeoutMs.coerceIn(50, 1000),
        smallestWidthDp = smallestWidthDp.takeIf { it in listOf(330, 350, 380) } ?: 350,
        recordingFps = recordingFps.takeIf { it in listOf(30, 60, 90) } ?: 60,
        heatAlertThresholdC = heatAlertThresholdC.coerceIn(35, 55),
    )
}

object GameBoostPresets {
    val competitiveTweaks: List<TweakId> = listOf(
        TweakId.MAX_REFRESH_RATE,
        TweakId.FASTER_ANIMATIONS,
        TweakId.DISABLE_WINDOW_BLURS,
        TweakId.STOP_AUTO_DIMMING,
        TweakId.FIXED_PERFORMANCE_MODE,
        TweakId.GAMING_DND,
        TweakId.BLOCK_POPUP_BANNERS,
        TweakId.PAUSE_AUTO_SYNC,
        TweakId.FASTER_TOUCH_HOLD,
    )

    val balancedTweaks: List<TweakId> = listOf(
        TweakId.MAX_REFRESH_RATE,
        TweakId.FASTER_ANIMATIONS,
        TweakId.BLOCK_POPUP_BANNERS,
    )

    fun tweaksFor(preset: BoostPreset): List<TweakId> = when (preset) {
        BoostPreset.COMPETITIVE -> competitiveTweaks
        BoostPreset.BALANCED -> balancedTweaks
        BoostPreset.BATTERY -> emptyList()
    }
}
