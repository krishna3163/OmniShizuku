package moe.shizuku.manager.wallpaper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import moe.shizuku.manager.wallpaper.model.WallpaperFitMode
import moe.shizuku.manager.wallpaper.model.WallpaperLabConfig
import moe.shizuku.manager.wallpaper.model.WallpaperQuality
import moe.shizuku.manager.wallpaper.model.WallpaperSettings
import moe.shizuku.manager.wallpaper.model.WallpaperTargetScreen
import moe.shizuku.manager.wallpaper.model.WallpaperThemeMode

private val Context.wallpaperDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omnishizuku_wallpaper_prefs"
)

class WallpaperPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val GRID_COLUMNS = intPreferencesKey("grid_columns")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val AUTO_ROTATE_ENABLED = booleanPreferencesKey("auto_rotate_enabled")
        val AUTO_ROTATE_INTERVAL = intPreferencesKey("auto_rotate_interval_hours")
        val AUTO_ROTATE_TARGET = stringPreferencesKey("auto_rotate_target")
        val AUTO_ROTATE_FIT_MODE = stringPreferencesKey("auto_rotate_fit_mode")
        val AUTO_ROTATE_SOURCE = stringPreferencesKey("auto_rotate_source")
        val AUTO_ROTATE_CATEGORY = stringPreferencesKey("auto_rotate_category")
        val AUTO_ROTATE_WIFI_ONLY = booleanPreferencesKey("auto_rotate_wifi_only")
        val AUTO_ROTATE_BATTERY_SAFE = booleanPreferencesKey("auto_rotate_battery_safe")
        val TIME_OF_DAY_AWARE = booleanPreferencesKey("time_of_day_aware")
        val DAILY_NOTIFICATION = booleanPreferencesKey("daily_notification")
        val DOWNLOAD_NOTIFICATIONS = booleanPreferencesKey("download_notifications")
        val AUTO_CHANGE_NOTIFICATIONS = booleanPreferencesKey("auto_change_notifications")

        // Wallpaper Labs
        val LAB_DYNAMIC_PALETTE = booleanPreferencesKey("lab_dynamic_palette")
        val LAB_PARALLAX_MOTION = booleanPreferencesKey("lab_parallax_motion")
        val LAB_RENDER_EFFECT_BLUR = booleanPreferencesKey("lab_render_effect_blur")
        val LAB_HOME_LOCK_OVERLAY = booleanPreferencesKey("lab_home_lock_overlay")
        val LAB_LIVE_MEDIA_PREVIEW = booleanPreferencesKey("lab_live_media_preview")
        val LAB_PARALLAX_INTENSITY = floatPreferencesKey("lab_parallax_intensity")
        val LAB_BLUR_RADIUS = floatPreferencesKey("lab_blur_radius")
    }

    val settingsFlow: Flow<WallpaperSettings> = context.wallpaperDataStore.data.map { prefs ->
        WallpaperSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { WallpaperThemeMode.valueOf(it) }.getOrNull() }
                ?: WallpaperThemeMode.SYSTEM,
            dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: true,
            gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 2).coerceIn(1, 4),
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            dataSaver = prefs[Keys.DATA_SAVER] ?: false,
            defaultQuality = prefs[Keys.DEFAULT_QUALITY]?.let { runCatching { WallpaperQuality.valueOf(it) }.getOrNull() }
                ?: WallpaperQuality.ORIGINAL,
            autoRotateEnabled = prefs[Keys.AUTO_ROTATE_ENABLED] ?: false,
            autoRotateIntervalHours = prefs[Keys.AUTO_ROTATE_INTERVAL] ?: 24,
            autoRotateTarget = prefs[Keys.AUTO_ROTATE_TARGET]?.let { runCatching { WallpaperTargetScreen.valueOf(it) }.getOrNull() }
                ?: WallpaperTargetScreen.BOTH,
            autoRotateFitMode = prefs[Keys.AUTO_ROTATE_FIT_MODE]?.let { runCatching { WallpaperFitMode.valueOf(it) }.getOrNull() }
                ?: WallpaperFitMode.FILL,
            autoRotateSourceKey = prefs[Keys.AUTO_ROTATE_SOURCE] ?: "bing",
            autoRotateCategory = prefs[Keys.AUTO_ROTATE_CATEGORY] ?: "All",
            autoRotateWifiOnly = prefs[Keys.AUTO_ROTATE_WIFI_ONLY] ?: true,
            autoRotateBatterySafe = prefs[Keys.AUTO_ROTATE_BATTERY_SAFE] ?: true,
            timeOfDayAware = prefs[Keys.TIME_OF_DAY_AWARE] ?: false,
            dailyNotification = prefs[Keys.DAILY_NOTIFICATION] ?: false,
            downloadNotifications = prefs[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
            autoChangeNotifications = prefs[Keys.AUTO_CHANGE_NOTIFICATIONS] ?: true
        )
    }

    val labConfigFlow: Flow<WallpaperLabConfig> = context.wallpaperDataStore.data.map { prefs ->
        WallpaperLabConfig(
            dynamicPaletteEnabled = prefs[Keys.LAB_DYNAMIC_PALETTE] ?: true,
            parallaxMotionEnabled = prefs[Keys.LAB_PARALLAX_MOTION] ?: true,
            renderEffectBlurEnabled = prefs[Keys.LAB_RENDER_EFFECT_BLUR] ?: true,
            homeLockOverlayEnabled = prefs[Keys.LAB_HOME_LOCK_OVERLAY] ?: true,
            liveMediaPreviewEnabled = prefs[Keys.LAB_LIVE_MEDIA_PREVIEW] ?: true,
            parallaxIntensity = prefs[Keys.LAB_PARALLAX_INTENSITY] ?: 0.55f,
            blurPreviewRadius = prefs[Keys.LAB_BLUR_RADIUS] ?: 12f
        )
    }

    suspend fun updateSettings(transform: (WallpaperSettings) -> WallpaperSettings): WallpaperSettings {
        var updated = WallpaperSettings()
        context.wallpaperDataStore.edit { prefs ->
            val current = WallpaperSettings(
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { WallpaperThemeMode.valueOf(it) }.getOrNull() }
                    ?: WallpaperThemeMode.SYSTEM,
                dynamicColors = prefs[Keys.DYNAMIC_COLORS] ?: true,
                gridColumns = (prefs[Keys.GRID_COLUMNS] ?: 2).coerceIn(1, 4),
                animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
                dataSaver = prefs[Keys.DATA_SAVER] ?: false,
                defaultQuality = prefs[Keys.DEFAULT_QUALITY]?.let { runCatching { WallpaperQuality.valueOf(it) }.getOrNull() }
                    ?: WallpaperQuality.ORIGINAL,
                autoRotateEnabled = prefs[Keys.AUTO_ROTATE_ENABLED] ?: false,
                autoRotateIntervalHours = prefs[Keys.AUTO_ROTATE_INTERVAL] ?: 24,
                autoRotateTarget = prefs[Keys.AUTO_ROTATE_TARGET]?.let { runCatching { WallpaperTargetScreen.valueOf(it) }.getOrNull() }
                    ?: WallpaperTargetScreen.BOTH,
                autoRotateFitMode = prefs[Keys.AUTO_ROTATE_FIT_MODE]?.let { runCatching { WallpaperFitMode.valueOf(it) }.getOrNull() }
                    ?: WallpaperFitMode.FILL,
                autoRotateSourceKey = prefs[Keys.AUTO_ROTATE_SOURCE] ?: "bing",
                autoRotateCategory = prefs[Keys.AUTO_ROTATE_CATEGORY] ?: "All",
                autoRotateWifiOnly = prefs[Keys.AUTO_ROTATE_WIFI_ONLY] ?: true,
                autoRotateBatterySafe = prefs[Keys.AUTO_ROTATE_BATTERY_SAFE] ?: true,
                timeOfDayAware = prefs[Keys.TIME_OF_DAY_AWARE] ?: false,
                dailyNotification = prefs[Keys.DAILY_NOTIFICATION] ?: false,
                downloadNotifications = prefs[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
                autoChangeNotifications = prefs[Keys.AUTO_CHANGE_NOTIFICATIONS] ?: true
            )
            val next = transform(current)
            updated = next
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.DYNAMIC_COLORS] = next.dynamicColors
            prefs[Keys.GRID_COLUMNS] = next.gridColumns
            prefs[Keys.ANIMATIONS_ENABLED] = next.animationsEnabled
            prefs[Keys.DATA_SAVER] = next.dataSaver
            prefs[Keys.DEFAULT_QUALITY] = next.defaultQuality.name
            prefs[Keys.AUTO_ROTATE_ENABLED] = next.autoRotateEnabled
            prefs[Keys.AUTO_ROTATE_INTERVAL] = next.autoRotateIntervalHours
            prefs[Keys.AUTO_ROTATE_TARGET] = next.autoRotateTarget.name
            prefs[Keys.AUTO_ROTATE_FIT_MODE] = next.autoRotateFitMode.name
            prefs[Keys.AUTO_ROTATE_SOURCE] = next.autoRotateSourceKey
            prefs[Keys.AUTO_ROTATE_CATEGORY] = next.autoRotateCategory
            prefs[Keys.AUTO_ROTATE_WIFI_ONLY] = next.autoRotateWifiOnly
            prefs[Keys.AUTO_ROTATE_BATTERY_SAFE] = next.autoRotateBatterySafe
            prefs[Keys.TIME_OF_DAY_AWARE] = next.timeOfDayAware
            prefs[Keys.DAILY_NOTIFICATION] = next.dailyNotification
            prefs[Keys.DOWNLOAD_NOTIFICATIONS] = next.downloadNotifications
            prefs[Keys.AUTO_CHANGE_NOTIFICATIONS] = next.autoChangeNotifications
        }
        return updated
    }

    suspend fun updateLabConfig(transform: (WallpaperLabConfig) -> WallpaperLabConfig) {
        context.wallpaperDataStore.edit { prefs ->
            val current = WallpaperLabConfig(
                dynamicPaletteEnabled = prefs[Keys.LAB_DYNAMIC_PALETTE] ?: true,
                parallaxMotionEnabled = prefs[Keys.LAB_PARALLAX_MOTION] ?: true,
                renderEffectBlurEnabled = prefs[Keys.LAB_RENDER_EFFECT_BLUR] ?: true,
                homeLockOverlayEnabled = prefs[Keys.LAB_HOME_LOCK_OVERLAY] ?: true,
                liveMediaPreviewEnabled = prefs[Keys.LAB_LIVE_MEDIA_PREVIEW] ?: true,
                parallaxIntensity = prefs[Keys.LAB_PARALLAX_INTENSITY] ?: 0.55f,
                blurPreviewRadius = prefs[Keys.LAB_BLUR_RADIUS] ?: 12f
            )
            val next = transform(current)
            prefs[Keys.LAB_DYNAMIC_PALETTE] = next.dynamicPaletteEnabled
            prefs[Keys.LAB_PARALLAX_MOTION] = next.parallaxMotionEnabled
            prefs[Keys.LAB_RENDER_EFFECT_BLUR] = next.renderEffectBlurEnabled
            prefs[Keys.LAB_HOME_LOCK_OVERLAY] = next.homeLockOverlayEnabled
            prefs[Keys.LAB_LIVE_MEDIA_PREVIEW] = next.liveMediaPreviewEnabled
            prefs[Keys.LAB_PARALLAX_INTENSITY] = next.parallaxIntensity
            prefs[Keys.LAB_BLUR_RADIUS] = next.blurPreviewRadius
        }
    }

    suspend fun resetLabConfig() {
        updateLabConfig { WallpaperLabConfig() }
    }
}
