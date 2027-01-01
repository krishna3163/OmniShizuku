package moe.shizuku.manager.labs.toolbox

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.ui.Detail
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact Android Toolbox (newui.zip) Material 3 Expressive dark-charcoal design tokens
 * aligned with OmniShizuku's LabsTheme palette.
 */
object ToolboxPalette {
    val BgCanvas: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val CardSurface: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLow
    val CardSurfaceElevated: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val SocketStripBg: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest
    val SocketHoleDark: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerLowest
    val PlugActiveLight: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer
    val PlugActiveBlueGrey: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer
    val SwitchOrange: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val SwitchOff: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    val ActivePillBg: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val ActivePillText: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimary
    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    val BannerBg: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondaryContainer
    val BannerText: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSecondaryContainer
    val Divider: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val CordColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val CordDimColor: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outline
    val RedLampTint = Color(0xFF8C1414)
    val AmberTint: Color
        @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
}

enum class ToolboxCategory(
    val id: String,
    val label: String,
    val icon: ImageVector,
) {
    ALL("all", "All", Icons.Outlined.Apps),
    SCREEN("screen", "Screen", Icons.Outlined.DesktopWindows),
    LOOK_AND_FEEL("look_and_feel", "Look and feel", Icons.Outlined.Palette),
    APPS("apps", "Apps", Icons.Outlined.GridView),
    POWER("power", "Power", Icons.Outlined.Bolt),
    NETWORK("network", "Network", Icons.Outlined.Wifi),
    SOUND_AND_LIGHT("sound_and_light", "Sound and light", Icons.Outlined.GraphicEq),
    AUTOMATE("automate", "Automate", Icons.Outlined.AutoAwesome),
    EVERYDAY("everyday", "Everyday", Icons.Outlined.Build),
    SYSTEM("system", "System", Icons.Outlined.Tune),
}

enum class PermissionRequirement {
    NONE,
    SHIZUKU,
    SHIZUKU_OR_OVERLAY,
    WRITE_SETTINGS,
    USAGE_ACCESS,
    NOTIFICATION_LISTENER,
}

data class ToolboxTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: ToolboxCategory,
    val section: String,
    val icon: ImageVector,
    val permission: PermissionRequirement = PermissionRequirement.NONE,
    val existingDetail: Detail? = null,
    val howItWorks: String = "",
    val heroType: ToolboxHeroType = ToolboxHeroType.SOCKET,
)

enum class ToolboxHeroType {
    SOCKET,
    RED_LAMP,
    EXTRA_DIM,
    COLOR_LENS,
    PIXEL_DOTS,
    REFRESH_RATE,
    BRIGHTNESS,
    COLOR_BARS,
    SCREEN_LAMP,
}

data class ToolboxMode(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val iconName: String,
    val toolIds: List<String>,
    val isBuiltIn: Boolean = true,
)

val ToolboxModeIcons: List<Pair<String, ImageVector>> = listOf(
    "star" to Icons.Outlined.Star,
    "moon" to Icons.Outlined.Bedtime,
    "book" to Icons.Outlined.MenuBook,
    "movie" to Icons.Outlined.Movie,
    "zen" to Icons.Outlined.SelfImprovement,
    "battery" to Icons.Outlined.BatteryChargingFull,
    "game" to Icons.Outlined.SportsEsports,
    "rocket" to Icons.Outlined.RocketLaunch,
    "forest" to Icons.Outlined.Park,
    "fire" to Icons.Outlined.LocalFireDepartment,
    "smile" to Icons.Outlined.SentimentSatisfied,
)

fun modeIconByName(name: String): ImageVector =
    ToolboxModeIcons.firstOrNull { it.first == name }?.second ?: Icons.Outlined.Star

/**
 * Full Android Toolbox (newui.zip) tool catalog + mapping to OmniShizuku existing Detail screens.
 * Tools with `existingDetail != null` seamlessly open OmniShizuku's full native screen!
 */
object ToolboxCatalog {
    val defaultModes: List<ToolboxMode> = listOf(
        ToolboxMode("stargazing", "Stargazing", Icons.Outlined.Star, "star", listOf("red_lamp", "no_popups")),
        ToolboxMode("late_reading", "Late reading", Icons.Outlined.MenuBook, "book", listOf("color_lens", "extra_dim", "no_popups")),
        ToolboxMode("movie", "Movie", Icons.Outlined.Movie, "movie", listOf("keep_awake", "force_rotation", "no_popups")),
        ToolboxMode("e_reader", "E-reader", Icons.Outlined.MenuBook, "book", listOf("color_looks", "textures", "animation_speed", "no_popups")),
        ToolboxMode("old_tv", "Old TV", Icons.Outlined.SentimentSatisfied, "smile", listOf("textures", "color_mixer")),
        ToolboxMode("less_phone", "Less phone", Icons.Outlined.SelfImprovement, "zen", listOf("color_vision", "no_popups")),
        ToolboxMode("long_day", "Long day", Icons.Outlined.BatteryChargingFull, "battery", listOf("refresh_rate", "pixel_dots", "battery_saver", "no_blur")),
    )

    val allTools: List<ToolboxTool> = listOf(
        // ── SCREEN ───────────────────────────────────────────────────────────────
        ToolboxTool("red_lamp", "Red lamp", "Only red light, for eyes used to the dark", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.Bedtime, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Draws a pure red hardware-accelerated overlay above apps so blue and green subpixels stay dark. Takes ~30 minutes for night vision to adapt.", heroType = ToolboxHeroType.RED_LAMP),
        ToolboxTool("extra_dim", "Extra dim", "Darker than the lowest brightness", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.BrightnessLow, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Adds a translucent dark veil on top of your normal brightness level so you can read comfortably in pitch darkness.", heroType = ToolboxHeroType.EXTRA_DIM),
        ToolboxTool("color_lens", "Color lens", "Candle, amber or any color", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.ColorLens, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Tints the display with a soft color wash (Candle, Rose, Ice, Amber, Green, Old photo, or custom Hue/Purity).", heroType = ToolboxHeroType.COLOR_LENS),
        ToolboxTool("color_strength", "Color strength", "From gray to loud", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.Contrast, PermissionRequirement.SHIZUKU, howItWorks = "Adjusts system color saturation matrix via SurfaceFlinger/Shizuku from Gray (0%) to Vivid (150%+).", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("pure_bw", "Pure black and white", "No color, and dark gray turns real black", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.FilterBAndW, PermissionRequirement.SHIZUKU, howItWorks = "Desaturates colors and crushes dark gray tones to true #000000 black so OLED pixels turn completely off.", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("smart_invert", "Smart invert", "Light turns dark, colors stay", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.InvertColors, PermissionRequirement.SHIZUKU, howItWorks = "Applies a hue-preserving luminance inversion so white pages go dark while photos keep natural hues.", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("color_looks", "Color looks", "E-ink, blueprints, terminals and 12 more", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.Style, PermissionRequirement.SHIZUKU, howItWorks = "Pre-tuned color grading matrices including E-ink, Old photo, Blueprint, Amber terminal, and Candy.", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("color_mixer", "Color mixer", "Warmth, contrast, hue, red, green and blue", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.Tune, PermissionRequirement.SHIZUKU, howItWorks = "Fine-tune individual color matrix parameters: warmth, contrast, saturation, hue wheel, and RGB balance.", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("color_vision", "Color vision", "Black and white, or colorblind help", ToolboxCategory.SCREEN, "Filters and color", Icons.Outlined.Visibility, PermissionRequirement.SHIZUKU, howItWorks = "Controls Android's native daltonizer (accessibility_display_daltonizer) directly in hardware with zero battery drain.", heroType = ToolboxHeroType.COLOR_BARS),
        ToolboxTool("textures", "Textures", "Paper, scan lines, old TV", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.Grain, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Adds subtle Paper grain, CRT Scan lines, Old TV vignette, Fabric, or Film dust overlay above the screen."),
        ToolboxTool("no_hdr", "No HDR", "Videos stop shining in your face", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.HdrOff, PermissionRequirement.SHIZUKU, howItWorks = "Temporarily disables peak HDR tone boosting so night-time video feeds stay at your set brightness."),
        ToolboxTool("pixel_dots", "Pixel dots", "Rests part of an OLED screen", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.GridOn, PermissionRequirement.SHIZUKU_OR_OVERLAY, existingDetail = Detail.SMART_PIXELS, howItWorks = "Opens OmniShizuku Smart Pixels to turn off a checkerboard pattern of OLED subpixels and save power.", heroType = ToolboxHeroType.PIXEL_DOTS),
        ToolboxTool("cover_up", "Cover up", "Black out an edge, or the camera hole", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.Crop, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Draws pure #000000 OLED bars along any chosen edge (top, bottom, left, right) for Cinema, Camera hole, or Comments."),
        ToolboxTool("grid_lines", "Grid lines", "For lining things up", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.Grid4x4, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Displays photography/UI alignment grids (Thirds, Golden, Center, Squares, Columns) with configurable size and color."),
        ToolboxTool("crosshair", "Crosshair", "A dot or cross in the middle", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.CenterFocusStrong, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Draws a customizable center dot, cross, ring, or T-shape reticle overlay with exact X/Y offset."),
        ToolboxTool("reading_line", "Reading line", "Only the line you read stays bright", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.HorizontalRule, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "A draggable bright window that leaves surrounding lines dimmed. Touches pass straight through to the app below."),
        ToolboxTool("palm_guard", "Palm guard", "Ignores touches on the edges", ToolboxCategory.SCREEN, "Overlays", Icons.Outlined.BackHand, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Captures accidental palm/edge taps on curved displays and includes a 30-second Wipe mode for cleaning your screen."),
        ToolboxTool("refresh_rate", "Refresh rate", "Cap it, lock it, or watch it move", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.Speed, PermissionRequirement.SHIZUKU, howItWorks = "Writes peak_refresh_rate and min_refresh_rate via Shizuku to cap at 30/60/90/120 Hz or lock a fixed smooth rate.", heroType = ToolboxHeroType.REFRESH_RATE),
        ToolboxTool("exact_brightness", "Exact brightness", "One number that stays", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.Brightness6, PermissionRequirement.WRITE_SETTINGS, howItWorks = "Holds an exact manual brightness percentage (Lowest, Bed, Room, Window, Sun) by switching off auto-brightness.", heroType = ToolboxHeroType.BRIGHTNESS),
        ToolboxTool("screen_timeout", "Screen timeout", "Any time you like, even never", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.Timer, PermissionRequirement.WRITE_SETTINGS, howItWorks = "Sets screen_off_timeout directly from 15 seconds up to 2 hours or Never."),
        ToolboxTool("keep_awake", "Keep awake", "On until the coffee wears off", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.Coffee, PermissionRequirement.NONE, existingDetail = Detail.CAFFEINATE, howItWorks = "Opens OmniShizuku Caffeinate to keep the screen awake on a timer or while charging."),
        ToolboxTool("force_rotation", "Force rotation", "Turns even the apps that refuse", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.ScreenRotation, PermissionRequirement.SHIZUKU, existingDetail = Detail.ROTATION, howItWorks = "Opens OmniShizuku Per-App Rotation to force portrait, landscape, or reverse orientation."),
        ToolboxTool("resolution", "Resolution", "Fewer pixels, less work for the phone", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.AspectRatio, PermissionRequirement.SHIZUKU, existingDetail = Detail.DISPLAY, howItWorks = "Opens OmniShizuku Display & Density tweaks (wm size / wm density) with safe revert."),
        ToolboxTool("display_size", "Display size", "Fit more on the screen", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.ZoomOutMap, PermissionRequirement.SHIZUKU, existingDetail = Detail.DISPLAY, howItWorks = "Opens OmniShizuku Display & Density tweaks to adjust screen DPI (wm density) so more content fits on screen."),
        ToolboxTool("text_size", "Text size", "Any size and any weight", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.FormatSize, PermissionRequirement.SHIZUKU, howItWorks = "Adjusts system font_scale and font_weight_adjustment via Shizuku for any text size or boldness."),
        ToolboxTool("shrink_mirror", "Shrink and mirror", "Dodge a broken corner, or flip it", ToolboxCategory.SCREEN, "Display and time", Icons.Outlined.Flip, PermissionRequirement.SHIZUKU, howItWorks = "Scales or mirrors the visible screen region for one-handed use or dodging a damaged screen corner."),
        ToolboxTool("eye_breaks", "Eye breaks", "Every 20 minutes, look far for 20 seconds", ToolboxCategory.SCREEN, "Wellness", Icons.Outlined.RemoveRedEye, PermissionRequirement.NONE, howItWorks = "Schedules a 20-20-20 break reminder card with optional gentle vibration."),
        ToolboxTool("neck_check", "Neck check", "Reminds you when you look down for long", ToolboxCategory.SCREEN, "Wellness", Icons.Outlined.AccessibilityNew, PermissionRequirement.NONE, howItWorks = "Monitors phone pitch via the accelerometer and reminds you to lift the screen when tilted downward too long."),
        ToolboxTool("easy_reading", "Easy reading", "Bold, sharp and calm, in one switch", ToolboxCategory.SCREEN, "Wellness", Icons.Outlined.TextFields, PermissionRequirement.SHIZUKU, howItWorks = "Bundles high-contrast text, bold font weight, reduced animations, and longer toast timeout in one toggle."),
        ToolboxTool("night_clock", "Night clock", "For the bedside table", ToolboxCategory.SCREEN, "Wellness", Icons.Outlined.Nightlight, PermissionRequirement.NONE, howItWorks = "Full-screen low-brightness bedside clock (Digits, Hands, or Words) that gently drifts to prevent OLED burn-in."),
        ToolboxTool("clean_screenshot", "Clean screenshot", "Without dots and filters", ToolboxCategory.SCREEN, "Utilities", Icons.Outlined.Screenshot, PermissionRequirement.SHIZUKU, howItWorks = "Delays capture by 1–10s, briefly lifts screen filters/dots, takes a clean screenshot, and restores them."),
        ToolboxTool("fingerprint_spot", "Fingerprint spot", "Your finger still reads under a filter", ToolboxCategory.SCREEN, "Utilities", Icons.Outlined.Fingerprint, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Punches a clear or bright cutout directly over your under-display optical fingerprint scanner."),
        ToolboxTool("filter_check", "Filter check", "How filters work on this phone", ToolboxCategory.SCREEN, "Utilities", Icons.Outlined.FactCheck, PermissionRequirement.SHIZUKU, howItWorks = "Probes which rendering paths work on your ROM (SurfaceFlinger, overlay window, screenshot exclusion, root)."),

        // ── LOOK AND FEEL ────────────────────────────────────────────────────────
        ToolboxTool("color_palette", "Color palette", "Pick your own Material You colors", ToolboxCategory.LOOK_AND_FEEL, "Colors and theme", Icons.Outlined.Palette, PermissionRequirement.SHIZUKU, existingDetail = Detail.THEME_PATCHER, howItWorks = "Opens OmniShizuku Theme Patcher to customize Material You palettes and dynamic tokens."),
        ToolboxTool("color_check", "Color check", "See which colors your phone forgot", ToolboxCategory.LOOK_AND_FEEL, "Colors and theme", Icons.Outlined.Checklist, PermissionRequirement.NONE, howItWorks = "Displays Android 12+ and Android 14+ dynamic color swatches side-by-side to diagnose mismatched theme tokens."),
        ToolboxTool("dark_theme", "Dark theme", "One switch, also as a tile", ToolboxCategory.LOOK_AND_FEEL, "Colors and theme", Icons.Outlined.DarkMode, PermissionRequirement.SHIZUKU, howItWorks = "Toggles system ui_night_mode instantly via Shizuku (cmd uimode night yes/no)."),
        ToolboxTool("dark_every_app", "Dark for every app", "For apps without a dark theme", ToolboxCategory.LOOK_AND_FEEL, "Colors and theme", Icons.Outlined.Contrast, PermissionRequirement.SHIZUKU, existingDetail = Detail.FORCE_DARK, howItWorks = "Opens OmniShizuku Force Dark for per-app dark theme overrides."),
        ToolboxTool("animation_speed", "Animation speed", "Quicker, slower or gone", ToolboxCategory.LOOK_AND_FEEL, "Motion and touch", Icons.Outlined.SlowMotionVideo, PermissionRequirement.SHIZUKU, howItWorks = "Sets window_animation_scale, transition_animation_scale, and animator_duration_scale (0x to 1.5x)."),
        ToolboxTool("no_blur", "No blur", "Less work for the graphics chip", ToolboxCategory.LOOK_AND_FEEL, "Motion and touch", Icons.Outlined.BlurOff, PermissionRequirement.SHIZUKU, howItWorks = "Turns off global window blur effects (disable_window_blurs=1) for smoother frame pacing on mid-range GPUs."),
        ToolboxTool("long_press", "Long press", "How long you have to hold", ToolboxCategory.LOOK_AND_FEEL, "Motion and touch", Icons.Outlined.TouchApp, PermissionRequirement.SHIZUKU, howItWorks = "Adjusts long_press_timeout between 150ms and 1000ms with an interactive Hold Here test pad."),
        ToolboxTool("back_gesture", "Back gesture", "Where it starts, for each side", ToolboxCategory.LOOK_AND_FEEL, "Motion and touch", Icons.Outlined.SwipeLeft, PermissionRequirement.SHIZUKU, howItWorks = "Sets independent left and right back gesture inset scale percentages."),
        ToolboxTool("status_bar_icons", "Status bar icons", "Hide the ones you never look at", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.SignalCellularAlt, PermissionRequirement.SHIZUKU, existingDetail = Detail.SYSTEMUI_TUNER, howItWorks = "Opens OmniShizuku SystemUI Tuner to blacklist unwanted status bar icons."),
        ToolboxTool("hide_bar_parts", "Hide bar parts", "The clock, the shade, even Home", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.ViewCompact, PermissionRequirement.SHIZUKU, howItWorks = "Toggles policy_control / immersive hints for clock, notification icons, and gesture bar."),
        ToolboxTool("clean_status_bar", "Clean status bar", "Full battery, no icons, for screenshots", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.CameraAlt, PermissionRequirement.SHIZUKU, howItWorks = "Activates Android System UI Demo Mode (12:00, 100% battery, clean signal bars) for crisp screenshots."),
        ToolboxTool("no_popups", "No popups", "Notifications stay out of the way", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.DoNotDisturbOn, PermissionRequirement.SHIZUKU, howItWorks = "Sets heads_up_notifications_enabled=0 so banners stay quietly in the shade instead of dropping over apps."),
        ToolboxTool("silent_phone", "Silent phone", "No clicks, no lock sound, no charging beep", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.VolumeOff, PermissionRequirement.SHIZUKU, howItWorks = "Silences touch sounds, dial pad tones, lock/unlock sounds, charging chime, and touch vibration individually."),
        ToolboxTool("screensaver", "Screensaver", "Start it now, or while charging", ToolboxCategory.LOOK_AND_FEEL, "Status bar and quiet", Icons.Outlined.Wallpaper, PermissionRequirement.NONE, howItWorks = "Launches Android's Daydream/Screensaver selector or starts the configured screensaver immediately."),

        // ── APPS ─────────────────────────────────────────────────────────────────
        ToolboxTool("freezer", "Freezer", "Freeze apps until you need them", ToolboxCategory.APPS, "Control", Icons.Outlined.AcUnit, PermissionRequirement.SHIZUKU, existingDetail = Detail.FREEZER, howItWorks = "Opens OmniShizuku App Freezer to suspend or disable background apps."),
        ToolboxTool("background_limits", "Background limits", "Choose which apps may run when closed", ToolboxCategory.APPS, "Control", Icons.Outlined.HourglassBottom, PermissionRequirement.SHIZUKU, existingDetail = Detail.AUTOSTART, howItWorks = "Opens OmniShizuku Background Execution Control (RUN_ANY_IN_BACKGROUND)."),
        ToolboxTool("sweep", "Sweep", "Close background apps and clear caches at once", ToolboxCategory.APPS, "Control", Icons.Outlined.CleaningServices, PermissionRequirement.SHIZUKU, howItWorks = "Trims cached processes (am kill-all) and clears app caches safely with one tap."),
        ToolboxTool("close_this_app", "Close this app", "Force stops what is on screen", ToolboxCategory.APPS, "Control", Icons.Outlined.Cancel, PermissionRequirement.SHIZUKU, howItWorks = "Reads the focused activity via dumpsys window and runs am force-stop on that package."),
        ToolboxTool("eating_phone", "What's eating my phone", "Who uses the processor and memory", ToolboxCategory.APPS, "Control", Icons.Outlined.Memory, PermissionRequirement.SHIZUKU, existingDetail = Detail.ACTIVE_APP_MONITOR, howItWorks = "Opens OmniShizuku Active App Monitor for live PID/CPU/PSS memory rankings."),
        ToolboxTool("who_starts", "Who starts with the phone", "Apps that wake up on their own", ToolboxCategory.APPS, "Control", Icons.Outlined.RocketLaunch, PermissionRequirement.SHIZUKU, howItWorks = "Audits packages holding RECEIVE_BOOT_COMPLETED so you can restrict unnecessary startup apps."),
        ToolboxTool("app_lock", "App lock", "Asks for your finger or PIN first", ToolboxCategory.APPS, "Privacy & windows", Icons.Outlined.Lock, PermissionRequirement.SHIZUKU, howItWorks = "Configure protected apps and grace timeout before biometric/PIN re-verification."),
        ToolboxTool("stay_in_app", "Stay in this app", "Hand over your phone, only for one app", ToolboxCategory.APPS, "Privacy & windows", Icons.Outlined.LockPerson, PermissionRequirement.SHIZUKU, howItWorks = "Triggers Android screen pinning (lock task) so someone borrowing your phone can't leave the current app."),
        ToolboxTool("floating_windows", "Floating windows", "Open any app in a window", ToolboxCategory.APPS, "Privacy & windows", Icons.Outlined.PictureInPictureAlt, PermissionRequirement.SHIZUKU, howItWorks = "Enables enable_freeform_support & force_resizable_activities so any app can launch in a floating window."),
        ToolboxTool("app_language", "App language", "Any language for any app", ToolboxCategory.APPS, "Tools", Icons.Outlined.Translate, PermissionRequirement.SHIZUKU, howItWorks = "Uses Android 13+ cmd locale set-app-locales to switch any app's language independently."),
        ToolboxTool("game_tuning", "Game tuning", "Lower resolution or fewer frames", ToolboxCategory.APPS, "Tools", Icons.Outlined.SportsEsports, PermissionRequirement.SHIZUKU, existingDetail = Detail.GAME_BOOST, howItWorks = "Opens OmniShizuku Game Boost & Optimize for per-game resolution/FPS tuning."),
        ToolboxTool("app_tune_up", "App tune-up", "Makes an app open faster", ToolboxCategory.APPS, "Tools", Icons.Outlined.Rocket, PermissionRequirement.SHIZUKU, howItWorks = "Runs ART dex2oat compilation (cmd package compile -m speed-profile -f) on selected apps or all apps."),
        ToolboxTool("apk_installer", "APK installer", "Old apps and split files too", ToolboxCategory.APPS, "Tools", Icons.Outlined.InstallMobile, PermissionRequirement.SHIZUKU, existingDetail = Detail.INSTALL, howItWorks = "Opens OmniShizuku APK/APKS/XAPK/APKM split bundle installer."),
        ToolboxTool("app_remover", "App remover", "Takes off what came with the phone", ToolboxCategory.APPS, "Tools", Icons.Outlined.DeleteOutline, PermissionRequirement.SHIZUKU, existingDetail = Detail.DEBLOATER, howItWorks = "Opens OmniShizuku Debloater to safely uninstall or restore system bloatware."),
        ToolboxTool("apk_grabber", "APK grabber", "Save the installer of any app you have", ToolboxCategory.APPS, "Tools", Icons.Outlined.SaveAlt, PermissionRequirement.NONE, howItWorks = "Exports installed base + split APK files to Downloads/OmniShizuku."),
        ToolboxTool("app_time", "App time", "Where your day went", ToolboxCategory.APPS, "Insights", Icons.Outlined.BarChart, PermissionRequirement.USAGE_ACCESS, howItWorks = "Shows Today and 7-day app screen time directly from Android's UsageStatsManager."),
        ToolboxTool("app_sizes", "App sizes", "Storage used by each app", ToolboxCategory.APPS, "Insights", Icons.Outlined.Storage, PermissionRequirement.USAGE_ACCESS, howItWorks = "Ranks installed apps by app, data, and cache storage size."),
        ToolboxTool("notification_history", "Notification history", "Read the ones you swiped away", ToolboxCategory.APPS, "Insights", Icons.Outlined.History, PermissionRequirement.NONE, howItWorks = "Enables or opens Android's built-in Notification History screen."),
        ToolboxTool("app_xray", "App X-ray", "What it is made of, and who else is inside", ToolboxCategory.APPS, "Insights", Icons.Outlined.Search, PermissionRequirement.NONE, howItWorks = "Inspects version, SDK target, installer source, components count, and known tracker SDK signatures."),
        ToolboxTool("secret_screens", "Secret screens", "App screens that have no button", ToolboxCategory.APPS, "Insights", Icons.Outlined.Key, PermissionRequirement.NONE, existingDetail = Detail.ACTIVITIES, howItWorks = "Opens OmniShizuku Activity Launcher for hidden Android system & app screens."),
        ToolboxTool("link_openers", "Link openers", "Links stay in your browser", ToolboxCategory.APPS, "Insights", Icons.Outlined.LinkOff, PermissionRequirement.NONE, howItWorks = "Opens system default link handling so you can send web links straight to your browser."),
        ToolboxTool("keyboard_switch", "Keyboard switch", "Jump between keyboards with one tap", ToolboxCategory.APPS, "Insights", Icons.Outlined.Keyboard, PermissionRequirement.NONE, howItWorks = "Lists enabled input methods and triggers Android's instant keyboard picker."),

        // ── POWER ────────────────────────────────────────────────────────────────
        ToolboxTool("battery_facts", "Battery facts", "Health, heat, cycles and real current", ToolboxCategory.POWER, "Battery", Icons.Outlined.BatteryFull, PermissionRequirement.SHIZUKU, existingDetail = Detail.BATTERY_CENTER, howItWorks = "Opens OmniShizuku Battery Center with live current, voltage, temperature, and cycle count."),
        ToolboxTool("charge_bell", "Charge bell", "Tells you at 80%, or any number", ToolboxCategory.POWER, "Battery", Icons.Outlined.NotificationsActive, PermissionRequirement.NONE, howItWorks = "Sends an alert when charging reaches your target %, drops below your floor, or gets too warm."),
        ToolboxTool("battery_eaters", "Battery eaters", "Who used it since the last charge", ToolboxCategory.POWER, "Battery", Icons.Outlined.BatteryAlert, PermissionRequirement.SHIZUKU, howItWorks = "Reads dumpsys batterystats summary to highlight the biggest drains since last unplug."),
        ToolboxTool("who_is_awake", "Who is awake", "Apps that keep the phone from sleeping", ToolboxCategory.POWER, "Battery", Icons.Outlined.AlarmOn, PermissionRequirement.SHIZUKU, howItWorks = "Inspects active kernel/partial wakelocks via dumpsys power."),
        ToolboxTool("battery_saver", "Battery saver", "At any level, even while full", ToolboxCategory.POWER, "Battery", Icons.Outlined.BatterySaver, PermissionRequirement.SHIZUKU, howItWorks = "Toggles Android Power Saver immediately via cmd power set-mode 1/0 regardless of battery percentage."),
        ToolboxTool("deep_sleep_now", "Deep sleep now", "Straight into the deepest sleep", ToolboxCategory.POWER, "Battery", Icons.Outlined.Bedtime, PermissionRequirement.SHIZUKU, existingDetail = Detail.ENFORCE_DOZE, howItWorks = "Opens OmniShizuku EnforceDoze to force immediate Doze idle mode."),
        ToolboxTool("fake_battery", "Fake battery", "Show any battery level you want", ToolboxCategory.POWER, "Battery", Icons.Outlined.BatteryUnknown, PermissionRequirement.SHIZUKU, howItWorks = "Runs dumpsys battery set level/ac/temp for testing or screenshots, with one-tap Reset."),
        ToolboxTool("processor", "Processor", "Every core and its heat, live", ToolboxCategory.POWER, "Speed", Icons.Outlined.Memory, PermissionRequirement.NONE, howItWorks = "Displays live per-core CPU clock bars and thermal zone temperatures read from /sys."),
        ToolboxTool("little_meter", "Little meter", "A pill with live numbers over any app", ToolboxCategory.POWER, "Speed", Icons.Outlined.MonitorHeart, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Configures a compact floating pill showing FPS/Hz, clock, battery %, current, net speed, and free RAM."),
        ToolboxTool("little_benchmark", "Little benchmark", "Measure before and after", ToolboxCategory.POWER, "Speed", Icons.Outlined.Timer, PermissionRequirement.NONE, howItWorks = "Runs a fast ~10s local single-core, multi-core, memory bandwidth, and storage I/O micro-benchmark."),
        ToolboxTool("steady_speed", "Steady speed", "No bursts and no slowdowns", ToolboxCategory.POWER, "Speed", Icons.Outlined.LinearScale, PermissionRequirement.SHIZUKU, howItWorks = "Toggles sustained performance mode for repeatable testing and thermal consistency."),

        // ── NETWORK ──────────────────────────────────────────────────────────────
        ToolboxTool("private_dns", "Private DNS", "Blocks ads on the whole phone", ToolboxCategory.NETWORK, "Privacy", Icons.Outlined.Dns, PermissionRequirement.SHIZUKU, existingDetail = Detail.PRIVATE_DNS, howItWorks = "Opens OmniShizuku Private DNS manager (AdGuard, Mullvad, Quad9, Cloudflare, custom)."),
        ToolboxTool("app_firewall", "App firewall", "Takes single apps offline", ToolboxCategory.NETWORK, "Privacy", Icons.Outlined.Shield, PermissionRequirement.SHIZUKU, existingDetail = Detail.FIREWALL, howItWorks = "Opens OmniShizuku App Firewall to block Wi-Fi and mobile data per app."),
        ToolboxTool("live_connections", "Live connections", "Which app talks to whom, right now", ToolboxCategory.NETWORK, "Privacy", Icons.Outlined.Hub, PermissionRequirement.SHIZUKU, howItWorks = "Inspects /proc/net/tcp & /proc/net/tcp6 sockets mapped to owning app UIDs."),
        ToolboxTool("internet_check", "Internet check", "Who your phone asks if it's online", ToolboxCategory.NETWORK, "Privacy", Icons.Outlined.Public, PermissionRequirement.SHIZUKU, howItWorks = "Switches captive_portal_http_url between GrapheneOS, Google, or disabled (No check)."),
        ToolboxTool("no_hidden_scanning", "No hidden scanning", "Wi-Fi and Bluetooth really turn off", ToolboxCategory.NETWORK, "Privacy", Icons.Outlined.WifiOff, PermissionRequirement.SHIZUKU, howItWorks = "Disables wifi_scan_always_enabled, ble_scan_always_enabled, and wifi_wakeup_enabled."),
        ToolboxTool("connection", "Connection", "Address, router, DNS and signal", ToolboxCategory.NETWORK, "Wi-Fi and data", Icons.Outlined.Router, PermissionRequirement.NONE, howItWorks = "Live network diagnostics: IPv4/IPv6, gateway, DNS, Private DNS, link speed, frequency, and RSSI sparkline."),
        ToolboxTool("saved_wifi", "Saved Wi-Fi", "Show saved Wi-Fi passwords", ToolboxCategory.NETWORK, "Wi-Fi and data", Icons.Outlined.Password, PermissionRequirement.SHIZUKU, existingDetail = Detail.WIFI_PASSWORDS, howItWorks = "Opens OmniShizuku Saved Wi-Fi Passwords viewer."),
        ToolboxTool("data_eaters", "Data eaters", "Who used your mobile data", ToolboxCategory.NETWORK, "Wi-Fi and data", Icons.Outlined.DataUsage, PermissionRequirement.USAGE_ACCESS, howItWorks = "Breaks down Mobile Data and Wi-Fi consumption per app over Today, 7 days, or 30 days."),
        ToolboxTool("data_saver", "Data saver", "Stops background use of mobile data", ToolboxCategory.NETWORK, "Wi-Fi and data", Icons.Outlined.Savings, PermissionRequirement.SHIZUKU, howItWorks = "Toggles cmd netpolicy set restrict-background true/false to curb background mobile data."),
        ToolboxTool("server_race", "Server race", "The fastest DNS for you", ToolboxCategory.NETWORK, "Wi-Fi and data", Icons.Outlined.Flag, PermissionRequirement.NONE, howItWorks = "Measures DNS resolution latency against AdGuard, Cloudflare, Quad9, Google, and Mullvad."),
        ToolboxTool("radio_desk", "Radio desk", "Wi-Fi, data, Bluetooth and NFC", ToolboxCategory.NETWORK, "Switches", Icons.Outlined.SettingsInputAntenna, PermissionRequirement.SHIZUKU, howItWorks = "Direct hardware radio toggles for Wi-Fi, Mobile Data, Bluetooth, Airplane Mode, and Location."),
        ToolboxTool("gentle_airplane", "Gentle airplane", "Keeps Wi-Fi and Bluetooth on", ToolboxCategory.NETWORK, "Switches", Icons.Outlined.AirplanemodeActive, PermissionRequirement.SHIZUKU, howItWorks = "Configures airplane_mode_radios so flipping Airplane Mode leaves your chosen radios connected."),
        ToolboxTool("wireless_debugging", "Wireless debugging", "The switch Shizuku starts from", ToolboxCategory.NETWORK, "Switches", Icons.Outlined.DeveloperMode, PermissionRequirement.SHIZUKU, howItWorks = "Quick toggle for adb_wifi_enabled (Wireless Debugging) right inside OmniShizuku."),

        // ── SOUND AND LIGHT ──────────────────────────────────────────────────────
        ToolboxTool("volume_desk", "Volume desk", "Every volume on one page", ToolboxCategory.SOUND_AND_LIGHT, "Sound", Icons.Outlined.VolumeUp, PermissionRequirement.NONE, howItWorks = "Controls Media, Ringtone, Notifications, Alarms, Calls, and System streams silently without showing the popup."),
        ToolboxTool("equalizer", "Equalizer", "For everything that plays", ToolboxCategory.SOUND_AND_LIGHT, "Sound", Icons.Outlined.Equalizer, PermissionRequirement.NONE, existingDetail = Detail.SOUND_MASTER, howItWorks = "Opens OmniShizuku SoundMaster DSP equalizer and per-app audio suite."),
        ToolboxTool("mono_balance", "Mono and balance", "For one earbud, or one tired ear", ToolboxCategory.SOUND_AND_LIGHT, "Sound", Icons.Outlined.Hearing, PermissionRequirement.SHIZUKU, howItWorks = "Controls master_mono and master_balance in Settings.System for single-earbud listening."),
        ToolboxTool("quiet_levels", "Quiet levels", "Do not disturb, as strict as you like", ToolboxCategory.SOUND_AND_LIGHT, "Sound", Icons.Outlined.DoNotDisturb, PermissionRequirement.NONE, existingDetail = Detail.AUTODND, howItWorks = "Opens OmniShizuku Auto DND controls."),
        ToolboxTool("sleep_timer", "Sleep timer", "Fades the sound and turns the screen off", ToolboxCategory.SOUND_AND_LIGHT, "Sound", Icons.Outlined.BedtimeOff, PermissionRequirement.NONE, howItWorks = "Countdown timer that gently fades media volume, pauses playback, and optionally locks the screen."),
        ToolboxTool("noise", "Noise", "Rain, sea, wind or plain noise", ToolboxCategory.SOUND_AND_LIGHT, "Generators", Icons.Outlined.Waves, PermissionRequirement.NONE, howItWorks = "Real-time synthesized ambient audio: White, Pink, Brown, Rain, Sea, Wind, Fan, or Fireplace."),
        ToolboxTool("tone_maker", "Tone maker", "Any pitch, and it pushes water out", ToolboxCategory.SOUND_AND_LIGHT, "Generators", Icons.Outlined.MusicNote, PermissionRequirement.NONE, howItWorks = "Synthesizes exact frequencies (e.g. 440 Hz or 165 Hz water-eject pulse) with adjustable loudness."),
        ToolboxTool("metronome", "Metronome", "Never drifts, even with the screen off", ToolboxCategory.SOUND_AND_LIGHT, "Generators", Icons.Outlined.Timer, PermissionRequirement.NONE, howItWorks = "Steady BPM click generator with Tap Tempo, beats-per-bar accents, and Wood/Beep/Deep sounds."),
        ToolboxTool("flashlight", "Flashlight", "Brightness, blink and SOS", ToolboxCategory.SOUND_AND_LIGHT, "Light & feedback", Icons.Outlined.FlashlightOn, PermissionRequirement.NONE, howItWorks = "Controls rear camera torch with Steady, Blink (adjustable ms), and SOS patterns plus auto-off timer."),
        ToolboxTool("screen_lamp", "Screen lamp", "The whole screen as a soft light", ToolboxCategory.SOUND_AND_LIGHT, "Light & feedback", Icons.Outlined.LightMode, PermissionRequirement.NONE, howItWorks = "Turns the entire display into a soft night lamp with color swatches, Hue, Purity, and swipe brightness.", heroType = ToolboxHeroType.SCREEN_LAMP),
        ToolboxTool("morse", "Morse", "Say it with light, sound or buzz", ToolboxCategory.SOUND_AND_LIGHT, "Light & feedback", Icons.Outlined.Sms, PermissionRequirement.NONE, howItWorks = "Translates text to live Morse code dots/dashes and emits via flashlight, tone, or vibration."),
        ToolboxTool("buzz", "Buzz", "Tap a rhythm and feel it back", ToolboxCategory.SOUND_AND_LIGHT, "Light & feedback", Icons.Outlined.Vibration, PermissionRequirement.NONE, existingDetail = Detail.CUSTOM_HAPTIC, howItWorks = "Opens OmniShizuku Custom Haptic pattern editor and waveform player."),

        // ── AUTOMATE ─────────────────────────────────────────────────────────────
        ToolboxTool("rules", "Rules", "Tools that turn on by themselves", ToolboxCategory.AUTOMATE, "Automation", Icons.Outlined.Rule, PermissionRequirement.SHIZUKU, howItWorks = "Trigger-action automation: When (In an app, Time, Charging, Low battery, Wi-Fi, Headphones, Screen off) → Turn on selected modes/tools."),
        ToolboxTool("volume_tricks", "Volume tricks", "Press a pattern, get an action", ToolboxCategory.AUTOMATE, "Automation", Icons.Outlined.VolumeDown, PermissionRequirement.SHIZUKU, howItWorks = "Maps quick volume button sequences (e.g. ↑↓, ↑↑, ↓↑) to Flashlight, Play/Pause, Clean screenshot, or Turn everything off."),
        ToolboxTool("floating_button", "Floating button", "One button over every app", ToolboxCategory.AUTOMATE, "Shortcuts", Icons.Outlined.RadioButtonChecked, PermissionRequirement.SHIZUKU_OR_OVERLAY, howItWorks = "Compact movable assistive button with Tap, Double-tap, and Long-press actions."),
        ToolboxTool("buttons", "Buttons", "Lock, screenshot, power menu and more", ToolboxCategory.AUTOMATE, "Shortcuts", Icons.Outlined.Gamepad, PermissionRequirement.SHIZUKU, howItWorks = "Instant software buttons for Lock, Screenshot, Power menu, Recents, Home, Media, Volume, and Brightness."),
        ToolboxTool("auto_tapper", "Auto tapper", "Taps the same spot for you", ToolboxCategory.AUTOMATE, "Shortcuts", Icons.Outlined.TouchApp, PermissionRequirement.SHIZUKU, howItWorks = "Repeats touch taps at configurable interval, hold length, and stop count via Shizuku input tap."),
        ToolboxTool("type_for_me", "Type for me", "Writes into boxes that block pasting", ToolboxCategory.AUTOMATE, "Shortcuts", Icons.Outlined.TextIncrease, PermissionRequirement.SHIZUKU, howItWorks = "Injects text key-by-key after a 3/5/10s delay using Shizuku input text (works in TV/console/paste-blocked apps)."),

        // ── EVERYDAY ─────────────────────────────────────────────────────────────
        ToolboxTool("screen_recorder", "Screen recorder", "Clean clips, nothing on top", ToolboxCategory.EVERYDAY, "Capture & notes", Icons.Outlined.Videocam, PermissionRequirement.SHIZUKU, howItWorks = "Records MP4 clips via Shizuku screenrecord with optional Demo status bar, touch dots, bitrate, and duration cap."),
        ToolboxTool("pinned_note", "Pinned note", "Stays in your notifications", ToolboxCategory.EVERYDAY, "Capture & notes", Icons.Outlined.PushPin, PermissionRequirement.NONE, howItWorks = "Pins any quick note or checklist directly in your notification shade until you unpin it."),
        ToolboxTool("qr_maker", "QR maker", "No website, no tracker", ToolboxCategory.EVERYDAY, "Capture & notes", Icons.Outlined.QrCode2, PermissionRequirement.NONE, howItWorks = "Generates clean offline QR codes on-device with zero network requests."),
        ToolboxTool("fake_place", "Fake place", "Be in Tokyo without leaving the couch", ToolboxCategory.EVERYDAY, "Location & time", Icons.Outlined.LocationOn, PermissionRequirement.SHIZUKU, existingDetail = Detail.LOCATION_SIMULATION, howItWorks = "Opens OmniShizuku Location Simulation map picker."),
        ToolboxTool("time_zone", "Time zone", "Live in another hour", ToolboxCategory.EVERYDAY, "Location & time", Icons.Outlined.Schedule, PermissionRequirement.SHIZUKU, howItWorks = "Changes system timezone via cmd alarm set-timezone (e.g. Asia/Kolkata, Asia/Tokyo, Europe/London)."),
        ToolboxTool("save_my_setup", "Save my setup", "Options, modes and rules in one file", ToolboxCategory.EVERYDAY, "Backup", Icons.Outlined.Save, PermissionRequirement.NONE, howItWorks = "Exports or imports all Toolbox preferences, favorites, and custom Modes as a single local JSON backup."),
        ToolboxTool("ruler", "Ruler", "Real centimeters on the screen", ToolboxCategory.EVERYDAY, "Pocket sensors", Icons.Outlined.Straighten, PermissionRequirement.NONE, howItWorks = "Full-height calibrated cm/inch edge ruler with a credit-card reference block (54mm) for exact scaling."),
        ToolboxTool("level", "Level", "Is that shelf straight?", ToolboxCategory.EVERYDAY, "Pocket sensors", Icons.Outlined.SquareFoot, PermissionRequirement.NONE, howItWorks = "Live bubble spirit level powered by your phone's accelerometer with tap-to-zero calibration."),
        ToolboxTool("metal_finder", "Metal finder", "Screws and pipes in the wall", ToolboxCategory.EVERYDAY, "Pocket sensors", Icons.Outlined.Radar, PermissionRequirement.NONE, howItWorks = "Live magnetometer readout in microtesla (µT) with rolling chart and optional alert tone near ferrous metal."),
        ToolboxTool("sensors", "Sensors", "Every hardware sensor live", ToolboxCategory.EVERYDAY, "Pocket sensors", Icons.Outlined.Sensors, PermissionRequirement.NONE, howItWorks = "Lists every physical sensor reported by SensorManager with live readings and vendor specs."),
        ToolboxTool("color_picker", "Color picker", "The exact color of any pixel", ToolboxCategory.EVERYDAY, "Screen checks", Icons.Outlined.Colorize, PermissionRequirement.SHIZUKU, howItWorks = "Samples screen pixels with a magnifier loupe and copies the exact #HEX color code."),
        ToolboxTool("screen_lab", "Screen lab", "Dead pixels, burn-in and touch tests", ToolboxCategory.EVERYDAY, "Screen checks", Icons.Outlined.Science, PermissionRequirement.NONE, howItWorks = "6-in-1 interactive display suite: Dead pixels, Burn-in grays, Color steps, Multi-touch grid, Wake stuck pixel, and Wipe."),

        // ── SYSTEM ───────────────────────────────────────────────────────────────
        ToolboxTool("hidden_switches", "Hidden switches", "The ones your phone has but tucks away", ToolboxCategory.SYSTEM, "Tweaks", Icons.Outlined.ToggleOn, PermissionRequirement.SHIZUKU, howItWorks = "Direct toggles for mobile_data_always_on, app_standby_enabled, and lock_screen_show_notifications."),
        ToolboxTool("developer_switches", "Developer switches", "The useful ones, without the long list", ToolboxCategory.SYSTEM, "Tweaks", Icons.Outlined.Code, PermissionRequirement.SHIZUKU, howItWorks = "Quick panel for Show touches, Touch trails, Stay awake on charger, Layout bounds, GPU bars, and Don't keep activities."),
        ToolboxTool("what_changed", "What changed?", "See what a switch really does", ToolboxCategory.SYSTEM, "Diagnostics", Icons.Outlined.CompareArrows, PermissionRequirement.SHIZUKU, howItWorks = "Takes a snapshot of global/system/secure settings, then diffs after you flip any switch in Android Settings."),
        ToolboxTool("command_line", "Command line", "Run adb commands without a computer", ToolboxCategory.SYSTEM, "Diagnostics", Icons.Outlined.Terminal, PermissionRequirement.SHIZUKU, existingDetail = Detail.SHELL, howItWorks = "Opens OmniShizuku Shell / Unified Terminal."),
        ToolboxTool("screen_names", "Screen names", "The real name of each screen", ToolboxCategory.SYSTEM, "Diagnostics", Icons.Outlined.FindInPage, PermissionRequirement.SHIZUKU, howItWorks = "Watches foreground Activity components for 10 seconds so you can copy exact class names for automation."),
        ToolboxTool("restart_menu", "Restart menu", "Recovery, download mode and more", ToolboxCategory.SYSTEM, "Diagnostics", Icons.Outlined.PowerSettingsNew, PermissionRequirement.SHIZUKU, existingDetail = Detail.POWER, howItWorks = "Opens OmniShizuku Power Menu for Restart, Recovery, Bootloader, Shutdown, and Soft Restart."),
        ToolboxTool("phone_facts", "Phone facts", "Everything about it, ready to copy", ToolboxCategory.SYSTEM, "Info", Icons.Outlined.PhoneAndroid, PermissionRequirement.NONE, existingDetail = Detail.DEVICE_INFO, howItWorks = "Opens OmniShizuku Device Info & Hardware Specifications."),
        ToolboxTool("video_formats", "Video formats", "What the chip can play, like AV1", ToolboxCategory.SYSTEM, "Info", Icons.Outlined.VideoSettings, PermissionRequirement.NONE, howItWorks = "Lists hardware vs software video/audio codecs (AV1, VP9, H.265, Dolby Vision, Opus, FLAC) via MediaCodecList."),

        // ── OMNISHIZUKU NATIVE LABS (ALL REMAINING DETAIL SCREENS) ───────────────
        ToolboxTool("app_ops", "App Ops", "Per-app & per-permission ops manager", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.AdminPanelSettings, PermissionRequirement.SHIZUKU, existingDetail = Detail.APP_OPS),
        ToolboxTool("hiding_hub", "Hiding Modes", "Hide developer options, ADB, DNS, VPN & accessibility", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.VisibilityOff, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDING),
        ToolboxTool("hide_dev_opts", "Hide Developer Options", "Per-app developer options hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.DeveloperMode, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_DEVELOPER_OPTIONS),
        ToolboxTool("hide_usb_adb", "Hide USB Debugging", "Per-app USB debugging hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.Usb, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_USB_DEBUGGING),
        ToolboxTool("hide_wireless_adb", "Hide Wireless Debugging", "Per-app wireless ADB hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.WifiOff, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_WIRELESS_DEBUGGING),
        ToolboxTool("hide_a11y", "Hide Accessibility", "Per-app accessibility hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.AccessibilityNew, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_ACCESSIBILITY),
        ToolboxTool("hide_private_dns", "Hide Private DNS", "Per-app Private DNS hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.Dns, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_PRIVATE_DNS),
        ToolboxTool("hide_vpn", "Hide VPN", "Per-app VPN hiding", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.VpnKey, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDE_VPN),
        ToolboxTool("dolphy_lab", "Dolphy Hardware Lab", "IR remotes, BLE, NFC & hardware plugins", ToolboxCategory.EVERYDAY, "OmniShizuku Labs", Icons.Outlined.Memory, PermissionRequirement.NONE, existingDetail = Detail.DOLPHY),
        ToolboxTool("call_recorder", "Call Recorder", "On-device call recording & diagnostics", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.Mic, PermissionRequirement.NONE, existingDetail = Detail.CALL_RECORDER),
        ToolboxTool("local_vpn", "Local VPN", "On-device DNS & domain firewall VPN", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.VpnLock, PermissionRequirement.NONE, existingDetail = Detail.LOCAL_VPN),
        ToolboxTool("shizuwall", "ShizuWall", "Shizuku-powered firewall chains", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.Security, PermissionRequirement.SHIZUKU, existingDetail = Detail.SHIZUWALL),
        ToolboxTool("ghost_network", "Ghost Network Controller", "DNS, stealth & network automation", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.WifiTethering, PermissionRequirement.SHIZUKU, existingDetail = Detail.GHOST_NETWORK_CONTROLLER),
        ToolboxTool("signal_lock", "Signal Lock", "5G/LTE band & radio diagnostics", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.SignalCellularAlt, PermissionRequirement.SHIZUKU, existingDetail = Detail.SIGNAL_LOCK),
        ToolboxTool("carrier_tether", "Carrier Tethering", "DUN & hotspot provisioning bypass", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.Router, PermissionRequirement.SHIZUKU, existingDetail = Detail.TETHER),
        ToolboxTool("quick_tiles", "Quick Settings Tiles", "Custom Shizuku Quick Settings tiles", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.GridView, PermissionRequirement.SHIZUKU, existingDetail = Detail.QUICK_TILES),
        ToolboxTool("wallpaper_hub", "Wallpaper Hub", "Multi-source wallpapers & auto-changer", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.Wallpaper, PermissionRequirement.NONE, existingDetail = Detail.WALLPAPER),
        ToolboxTool("wallpaper_labs", "Wallpaper Labs", "Dynamic palette, parallax, blur & live media", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.Science, PermissionRequirement.NONE, existingDetail = Detail.WALLPAPER_LABS),
        ToolboxTool("theme_settings", "Theme Settings", "Light, Dark, AMOLED & Material You yellow theme", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.Palette, PermissionRequirement.NONE, existingDetail = Detail.THEME_SETTINGS),
        ToolboxTool("edge_lighting", "Edge Lighting", "Notification edge glow & effects", ToolboxCategory.SCREEN, "OmniShizuku Labs", Icons.Outlined.AutoAwesome, PermissionRequirement.NONE, existingDetail = Detail.EDGE_LIGHTING),
        ToolboxTool("island_overlay", "Dynamic Island", "Floating pill notifications & media", ToolboxCategory.SCREEN, "OmniShizuku Labs", Icons.Outlined.CropLandscape, PermissionRequirement.NONE, existingDetail = Detail.ISLAND),
        ToolboxTool("universal_pip", "Universal PiP", "Picture-in-Picture for any app", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.PictureInPictureAlt, PermissionRequirement.SHIZUKU, existingDetail = Detail.UNIVERSAL_PIP),
        ToolboxTool("mixed_audio", "Mixed Audio Focus", "Multi-app simultaneous audio playback", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.GraphicEq, PermissionRequirement.SHIZUKU, existingDetail = Detail.MIXED_AUDIO),
        ToolboxTool("audio_master", "Audio Master", "System-wide audio routing & controls", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.Tune, PermissionRequirement.SHIZUKU, existingDetail = Detail.AUDIO_MASTER),
        ToolboxTool("volume_booster", "Volume Booster", "Safe loudness enhancer boost", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.VolumeUp, PermissionRequirement.NONE, existingDetail = Detail.VOLUME_BOOSTER),
        ToolboxTool("bass_booster", "Bass Booster", "Low-frequency bass boost DSP", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.Speaker, PermissionRequirement.NONE, existingDetail = Detail.BASS_BOOSTER),
        ToolboxTool("custom_sound", "Custom Sound", "Custom system & notification sounds", ToolboxCategory.SOUND_AND_LIGHT, "OmniShizuku Labs", Icons.Outlined.MusicNote, PermissionRequirement.SHIZUKU, existingDetail = Detail.CUSTOM_SOUND),
        ToolboxTool("media_keys", "Media Keys", "Hardware volume-key media controls", ToolboxCategory.AUTOMATE, "OmniShizuku Labs", Icons.Outlined.SkipNext, PermissionRequirement.SHIZUKU, existingDetail = Detail.MEDIA_KEYS),
        ToolboxTool("advanced_gestures", "Advanced Gestures", "Back-tap, edge & custom gestures", ToolboxCategory.AUTOMATE, "OmniShizuku Labs", Icons.Outlined.Gesture, PermissionRequirement.NONE, existingDetail = Detail.ADVANCED_GESTURES),
        ToolboxTool("pocket_mode", "Pocket Mode", "Prevent accidental touches in pocket", ToolboxCategory.POWER, "OmniShizuku Labs", Icons.Outlined.PhonelinkLock, PermissionRequirement.NONE, existingDetail = Detail.POCKET_MODE),
        ToolboxTool("shut_up", "Shut Up", "Quiet noisy apps & background alerts", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.NotificationsOff, PermissionRequirement.SHIZUKU, existingDetail = Detail.SHUT_UP),
        ToolboxTool("essentials_hub", "Essentials", "Core daily Shizuku utilities", ToolboxCategory.EVERYDAY, "OmniShizuku Labs", Icons.Outlined.Star, PermissionRequirement.NONE, existingDetail = Detail.ESSENTIALS),
        ToolboxTool("system_optimizer", "System Optimizer", "Wakelock spotter & ART/cache tuning", ToolboxCategory.POWER, "OmniShizuku Labs", Icons.Outlined.Speed, PermissionRequirement.SHIZUKU, existingDetail = Detail.OPTIMIZER),
        ToolboxTool("unified_terminal", "Terminal", "Interactive Shizuku shell terminal", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Terminal, PermissionRequirement.SHIZUKU, existingDetail = Detail.TERMINAL),
        ToolboxTool("local_shell", "Local Shell", "Local device shell session", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Terminal, PermissionRequirement.NONE, existingDetail = Detail.LOCAL_SHELL),
        ToolboxTool("intents_runner", "Intents Runner", "Send custom Android Intents", ToolboxCategory.AUTOMATE, "OmniShizuku Labs", Icons.Outlined.Send, PermissionRequirement.SHIZUKU, existingDetail = Detail.INTENTS),
        ToolboxTool("apk_analyzer", "APK Analyzer", "Inspect APK manifests, signatures & perms", ToolboxCategory.APPS, "OmniShizuku Labs", Icons.Outlined.Android, PermissionRequirement.NONE, existingDetail = Detail.APK_ANALYZER),
        ToolboxTool("hidden_api", "Hidden API Explorer", "Browse Android hidden APIs & flags", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Code, PermissionRequirement.SHIZUKU, existingDetail = Detail.HIDDEN_API),
        ToolboxTool("labs_store", "Labs & Module Store", "Browse and install Shizuku modules", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Storefront, PermissionRequirement.SHIZUKU, existingDetail = Detail.LABS_STORE),
        ToolboxTool("multi_device", "Multi-Device Shizuku", "Manage Shizuku across wireless devices", ToolboxCategory.NETWORK, "OmniShizuku Labs", Icons.Outlined.Devices, PermissionRequirement.SHIZUKU, existingDetail = Detail.MULTI_DEVICE_SHIZUKU),
        ToolboxTool("omni_plus_suite", "Omni Plus Suite", "Extended power-user suite", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Extension, PermissionRequirement.NONE, existingDetail = Detail.OMNI_PLUS_SUITE),
        ToolboxTool("settings_assistant", "Settings Assistant", "AI-assisted settings & diagnostics", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.AutoAwesome, PermissionRequirement.NONE, existingDetail = Detail.SETTINGS_ASSISTANT),
        ToolboxTool("stealth_mode", "Stealth Mode", "Disguise app icon & label", ToolboxCategory.LOOK_AND_FEEL, "OmniShizuku Labs", Icons.Outlined.VisibilityOff, PermissionRequirement.NONE, existingDetail = Detail.STEALTH),
        ToolboxTool("security_hub", "Security & Hardening", "App security & audit controls", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Shield, PermissionRequirement.NONE, existingDetail = Detail.SECURITY),
        ToolboxTool("permissions_hub", "Permissions", "Manage Shizuku & hiding grants", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Key, PermissionRequirement.NONE, existingDetail = Detail.PERMISSIONS),
        ToolboxTool("logcat_viewer", "Logcat Viewer", "Live system & Shizuku logs", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Article, PermissionRequirement.SHIZUKU, existingDetail = Detail.LOG),
        ToolboxTool("files_manager", "Root/Shizuku Files", "Privileged file browser", ToolboxCategory.EVERYDAY, "OmniShizuku Labs", Icons.Outlined.Folder, PermissionRequirement.SHIZUKU, existingDetail = Detail.FILES),
        ToolboxTool("dfroot_hub", "DFRoot", "Rootless & root compatibility tools", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Build, PermissionRequirement.NONE, existingDetail = Detail.DFROOT),
        ToolboxTool("lookback_hub", "Lookback", "Screen & interaction history", ToolboxCategory.EVERYDAY, "OmniShizuku Labs", Icons.Outlined.History, PermissionRequirement.NONE, existingDetail = Detail.LOOKBACK),
        ToolboxTool("more_apps", "More Apps", "Companion & ecosystem apps", ToolboxCategory.SYSTEM, "OmniShizuku Labs", Icons.Outlined.Apps, PermissionRequirement.NONE, existingDetail = Detail.MORE_APPS),
    )
}

/**
 * Hexagonal icon badge matching newui.zip (Android Toolbox) cards and socket board.
 */
@Composable
fun HexSocketBadge(
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    containerColor: Color = ToolboxPalette.SocketHoleDark,
    contentColor: Color = ToolboxPalette.TextPrimary,
    showSocketPins: Boolean = false,
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        val pinColor = ToolboxPalette.TextPrimary
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.48f
            val path = Path().apply {
                for (i in 0 until 6) {
                    val angle = (i * 60.0) * PI / 180.0
                    val x = cx + r * cos(angle).toFloat()
                    val y = cy + r * sin(angle).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(
                path = path,
                color = containerColor,
                style = Fill,
            )
            if (showSocketPins) {
                val pinR = r * 0.14f
                drawCircle(color = pinColor, radius = pinR, center = Offset(cx - r * 0.30f, cy - r * 0.08f))
                drawCircle(color = pinColor, radius = pinR, center = Offset(cx + r * 0.30f, cy - r * 0.08f))
                drawCircle(color = pinColor, radius = pinR * 1.1f, center = Offset(cx, cy + r * 0.22f))
            }
        }
        if (!showSocketPins && icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}

/**
 * Rounded permission banner pill from newui.zip tool detail screens.
 */
@Composable
fun ToolboxPermissionBanner(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = ToolboxPalette.BannerBg,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = ToolboxPalette.BannerText,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                color = ToolboxPalette.BannerText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = ToolboxPalette.BannerText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Pill segmented control matching newui.zip ("Stars | Bed | Room", "Tiny | Small | Normal | Big").
 */
@Composable
fun ToolboxSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ToolboxPalette.BgCanvas)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (selected) ToolboxPalette.ActivePillBg else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun toolboxHueBrush(): Brush = Brush.horizontalGradient(
    listOf(
        Color(0xFFFF3B30),
        Color(0xFFFF9500),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF00C7BE),
        Color(0xFF007AFF),
        Color(0xFFAF52DE),
        Color(0xFFFF2D55),
    )
)

/**
 * Signature thick rounded slab slider matching NewUI screenshots:
 * 40dp tall rounded track + crisp vertical thumb divider + optional custom gradient brush.
 */
@Composable
fun ToolboxSliderCard(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    trackBrush: Brush? = null,
    modifier: Modifier = Modifier,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val frac = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableIntStateOf(1) }
    val fillCol = ToolboxPalette.ActivePillBg
    val bgCol = ToolboxPalette.CardSurfaceElevated
    val thumbCol = ToolboxPalette.TextPrimary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ToolboxPalette.CardSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = ToolboxPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = ToolboxPalette.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val nextFrac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + nextFrac * span)
                        onValueChangeFinished?.invoke()
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragEnd = { onValueChangeFinished?.invoke() },
                        onDragCancel = { onValueChangeFinished?.invoke() },
                    ) { change, _ ->
                        change.consume()
                        val nextFrac = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + nextFrac * span)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackTop = 3f
                val trackH = size.height - 6f
                val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                if (trackBrush != null) {
                    drawRoundRect(
                        brush = trackBrush,
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                    )
                } else {
                    drawRoundRect(
                        color = bgCol,
                        topLeft = Offset(0f, trackTop),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                    )
                    val fillW = (size.width * frac).coerceAtLeast(0f)
                    if (fillW > 2f) {
                        drawRoundRect(
                            color = fillCol,
                            topLeft = Offset(0f, trackTop),
                            size = Size(fillW, trackH),
                            cornerRadius = corner,
                        )
                    }
                }
                val thumbX = (size.width * frac).coerceIn(3f, size.width - 3f)
                drawRoundRect(
                    color = thumbCol,
                    topLeft = Offset(thumbX - 2.dp.toPx(), 0f),
                    size = Size(4.dp.toPx(), size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }
    }
}

/**
 * Expandable "How it works" accordion card matching the bottom of every newui.zip detail screen.
 */
@Composable
fun HowItWorksCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ToolboxPalette.CardSurface)
            .animateContentSize(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
            .clickable { expanded = !expanded }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "How it works",
                color = ToolboxPalette.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = ToolboxPalette.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded && text.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = text,
                color = ToolboxPalette.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

/**
 * Helper tip row with info icon matching newui.zip.
 */
@Composable
fun ToolboxTipRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = ToolboxPalette.TextMuted,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = ToolboxPalette.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}
