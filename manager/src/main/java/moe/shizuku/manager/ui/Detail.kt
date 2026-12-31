package moe.shizuku.manager.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import moe.shizuku.manager.ui.screen.AppToggleFeature

/**
 * Secondary screens opened from Labs, Home, or Settings.
 */
enum class Detail(
    /** The list this screen opens, for the six that are one list with one switch per app. */
    val feature: AppToggleFeature? = null
) {
    APP_OPS,
    SHELL,
    FIREWALL(AppToggleFeature.FIREWALL),
    AUTOSTART(AppToggleFeature.AUTOSTART),
    HIDING,
    HIDE_DEVELOPER_OPTIONS(AppToggleFeature.HIDE_DEVELOPER_OPTIONS),
    HIDE_USB_DEBUGGING(AppToggleFeature.HIDE_USB_DEBUGGING),
    HIDE_WIRELESS_DEBUGGING(AppToggleFeature.HIDE_WIRELESS_DEBUGGING),
    HIDE_ACCESSIBILITY(AppToggleFeature.HIDE_ACCESSIBILITY),
    HIDE_PRIVATE_DNS(AppToggleFeature.HIDE_PRIVATE_DNS),
    HIDE_VPN(AppToggleFeature.HIDE_VPN),
    LOG,
    DEVICE_INFO,
    FORCE_DARK,
    ACTIVITIES,
    POWER,
    DISPLAY,
    ROTATION,
    WIFI_PASSWORDS,
    FILES,
    INSTALL,
    DEBLOATER,
    DOLPHY,
    SYSTEMUI_TUNER,
    ENFORCE_DOZE,
    PRIVATE_DNS,
    FREEZER,
    AUDIO_MASTER,
    TETHER,
    SECURITY,
    AUTODND,
    OPTIMIZER,
    EDGE_LIGHTING,
    CAFFEINATE,
    MEDIA_KEYS,
    ESSENTIALS,
    ISLAND,
    BATTERY_CENTER,
    SMART_PIXELS,
    POCKET_MODE,
    SHUT_UP,
    STEALTH,
    TERMINAL,
    INTENTS,
    PERMISSIONS,
    THEME_PATCHER,
    MIXED_AUDIO,
    SOUND_MASTER,
    CALL_RECORDER,
    LOOKBACK,
    UNIVERSAL_PIP,
    LOCAL_SHELL,
    DFROOT,
    SHIZUWALL,
    QUICK_TILES,
    LABS_STORE,
    MORE_APPS,
    MULTI_DEVICE_SHIZUKU,
    THEME_SETTINGS,
    APK_ANALYZER,
    HIDDEN_API,
    WALLPAPER,
    WALLPAPER_LABS,
    SETTINGS_ASSISTANT,
    GHOST_NETWORK_CONTROLLER,
    LOCAL_VPN,
    LOCATION_SIMULATION,
    SIGNAL_LOCK,
    OMNI_PLUS_SUITE,
    GAME_BOOST,
    CUSTOM_HAPTIC,
    CUSTOM_SOUND,
    VOLUME_BOOSTER,
    BASS_BOOSTER,
    ADVANCED_GESTURES,
    ACTIVE_APP_MONITOR;

    companion object {
        fun of(feature: AppToggleFeature): Detail? = entries.firstOrNull { it.feature == feature }
    }
}

/**
 * Tracks the last detail screen opened on a TV so focus returns to its launcher tile.
 */
class TelevisionReturn {
    var detail: Detail? = null
}

private val LocalTelevisionReturn = staticCompositionLocalOf<TelevisionReturn?> { null }

@Composable
fun Modifier.televisionReturnFocus(detail: Detail): Modifier {
    val target = LocalTelevisionReturn.current ?: return this
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        if (target.detail == detail) {
            target.detail = null
            requester.requestFocus()
        }
    }
    return focusRequester(requester)
}
