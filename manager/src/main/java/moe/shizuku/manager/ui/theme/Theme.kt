package moe.shizuku.manager.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.utils.EnvironmentUtils
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** OmniShizuku amber-yellow signature brand accent (replaces legacy indigo/purple). */
private val BrandColor = Color(0xFFEAB308)

/**
 * True while the pure black (AMOLED) scheme is in use. Cards and the page are the
 * same colour in that scheme, so surfaces need something else to stay visible see
 * [moe.shizuku.manager.ui.component.SegmentedColumn].
 */
val LocalAmoledTheme = staticCompositionLocalOf { false }

/**
 * True on a television. A TV is driven by a remote's D-pad rather than a finger, so the few
 * places that lay themselves out for a thumb - the floating tab bar above all - read this and
 * do something a remote can reach instead. Everything else is the phone layout as it is.
 */
val LocalTelevision = staticCompositionLocalOf { false }

/**
 * The state layers on a TV. With a remote, focus is the only cursor there is, and the stock
 * focused layer - a tenth of the content colour - is close to invisible from a sofa: on a
 * black page the focused button was a shade of grey away from the rest. Pressed and dragged
 * stay as they are; only focus is raised to something that can be seen across a room.
 */
private val TelevisionRipple = RippleConfiguration(
    rippleAlpha = RippleAlpha(
        draggedAlpha = 0.16f,
        focusedAlpha = 0.32f,
        hoveredAlpha = 0.08f,
        pressedAlpha = 0.10f
    )
)

/** Bumped when a theme preference changes so the theme re-reads the prefs. */
object ThemeState {
    var version by mutableIntStateOf(0)
        private set

    fun refresh() {
        version++
    }
}

/**
 * Theme configuration stored in preferences.
 */
@kotlinx.serialization.Serializable
data class ThemeConfig(
    val useSystemColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val amoled: Boolean = true,
    val seedColor: Int = 0xFFEAB308.toInt(), // OmniShizuku amber-yellow accent
    val paletteStyle: String = "TonalSpot",
    val specVersion: String = "2021",
    val customPrimary: Int? = null,
    val customSecondary: Int? = null,
    val customTertiary: Int? = null,
    val fontScale: Float = 1.0f,
    val cornerRadius: String = "Medium", // Small, Medium, Large, ExtraLarge, Full
    val elevationLevel: String = "Standard", // Flat, Standard, Elevated
)

object ThemeStore {
    private const val PREFS_NAME = "theme_config"
    private const val KEY_CONFIG = "theme_config"
    private const val KEY_DYNAMIC_DEFAULT_MIGRATED = "theme_dynamic_default_v1"
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ThemeConfig.serializer()

    fun load(context: Context): ThemeConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CONFIG, null)
        val loaded = raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
            ?: ThemeConfig(
                useSystemColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ShizukuSettings.getPreferences().getBoolean(moe.shizuku.manager.app.ThemeHelper.KEY_USE_SYSTEM_COLOR, true),
                amoled = moe.shizuku.manager.app.ThemeHelper.isBlackNightTheme(context)
            )
        if (!prefs.getBoolean(KEY_DYNAMIC_DEFAULT_MIGRATED, false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            prefs.edit().putBoolean(KEY_DYNAMIC_DEFAULT_MIGRATED, true).apply()
            if (!loaded.useSystemColor && loaded.customPrimary == null && loaded.seedColor == 0xFFEAB308.toInt()) {
                val upgraded = loaded.copy(useSystemColor = true)
                save(context, upgraded)
                return upgraded
            }
        }
        return loaded
    }

    fun save(context: Context, config: ThemeConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_CONFIG, json.encodeToString(serializer, config))
            .apply()
        ShizukuSettings.getPreferences().edit()
            .putBoolean(moe.shizuku.manager.app.ThemeHelper.KEY_USE_SYSTEM_COLOR, config.useSystemColor)
            .putBoolean(moe.shizuku.manager.app.ThemeHelper.KEY_BLACK_NIGHT_THEME, config.amoled)
            .apply()
        ThemeState.refresh()
    }

    fun update(context: Context, block: (ThemeConfig) -> ThemeConfig) {
        save(context, block(load(context)))
    }
}

@Composable
fun ShizukuTheme(content: @Composable () -> Unit) {
    // Read the counter so theme changes recompose the tree.
    ThemeState.version

    val context = LocalContext.current
    val config = ThemeStore.load(context)

    val darkTheme = when (ShizukuSettings.getNightMode()) {
        AppCompatDelegate.MODE_NIGHT_NO -> false
        AppCompatDelegate.MODE_NIGHT_YES -> true
        else -> isSystemInDarkTheme()
    }

    val useSystemColor = config.useSystemColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val amoled = darkTheme && config.amoled

    // The system's scheme taken whole, not re-derived from one of its colours.
    val baseScheme = if (useSystemColor) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val seedColor = if (config.customPrimary != null) Color(config.customPrimary) else Color(config.seedColor)
        val style = when (config.paletteStyle) {
            "FruitSalad" -> PaletteStyle.FruitSalad
            "Content" -> PaletteStyle.Content
            "Rainbow" -> PaletteStyle.Rainbow
            "Fidelity" -> PaletteStyle.Fidelity
            "Monochrome" -> PaletteStyle.Monochrome
            "Neutral" -> PaletteStyle.Neutral
            "Vibrant" -> PaletteStyle.Vibrant
            "Expressive" -> PaletteStyle.Expressive
            else -> PaletteStyle.TonalSpot
        }
        val specVersion = when (config.specVersion) {
            "2024" -> ColorSpec.SpecVersion.SPEC_2025
            else -> ColorSpec.SpecVersion.SPEC_2021
        }
        rememberDynamicColorScheme(
            seedColor = seedColor,
            isDark = darkTheme,
            isAmoled = amoled,
            style = style,
            specVersion = specVersion,
        )
    }

    // The AMOLED switch only repaints the base surface roles, while the container
    // roles that the cards and the navigation bar actually use kept the standard
    // dark greys a black page with grey cards. Spread the black across every
    // surface role; row dividers keep the list readable without the card shape.
    val customAdjustedScheme = if (config.customPrimary != null || config.customSecondary != null || config.customTertiary != null) {
        baseScheme.copy(
            primary = config.customPrimary?.let { Color(it) } ?: baseScheme.primary,
            secondary = config.customSecondary?.let { Color(it) } ?: baseScheme.secondary,
            tertiary = config.customTertiary?.let { Color(it) } ?: baseScheme.tertiary,
            onPrimary = contentOn(config.customPrimary?.let { Color(it) } ?: baseScheme.primary),
            onSecondary = contentOn(config.customSecondary?.let { Color(it) } ?: baseScheme.secondary),
            onTertiary = contentOn(config.customTertiary?.let { Color(it) } ?: baseScheme.tertiary),
        )
    } else baseScheme

    val colorScheme = if (amoled) customAdjustedScheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceBright = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
    ) else {
        customAdjustedScheme
    }

    // Match the status/navigation bar icons to the app's theme, not the system's;
    // otherwise a white in-app theme gets light icons on a white bar (invisible).
    val view = LocalView.current
    if (!view.isInEditMode) {
        LaunchedEffect(darkTheme) {
            val window = view.context.findActivity()?.window ?: return@LaunchedEffect
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    val television = remember { EnvironmentUtils.isTelevision() }
    val semanticColors = resolveOmniSemanticColors(isDark = darkTheme, isAmoled = amoled)

    CompositionLocalProvider(
        LocalAmoledTheme provides amoled,
        LocalTelevision provides television,
        LocalOmniSemanticColors provides semanticColors,
        LocalRippleConfiguration provides
            if (television) TelevisionRipple else LocalRippleConfiguration.current
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MaterialTheme.typography.copy(
                bodyLarge = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = (MaterialTheme.typography.bodyLarge.fontSize.value * config.fontScale).sp
                ),
                bodyMedium = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = (MaterialTheme.typography.bodyMedium.fontSize.value * config.fontScale).sp
                ),
                bodySmall = MaterialTheme.typography.bodySmall.copy(
                    fontSize = (MaterialTheme.typography.bodySmall.fontSize.value * config.fontScale).sp
                ),
            ),
            shapes = MaterialTheme.shapes.copy(
                small = when (config.cornerRadius) {
                    "Small" -> androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                    "Medium" -> androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                    "Large" -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                    "ExtraLarge" -> androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
                    "Full" -> androidx.compose.foundation.shape.RoundedCornerShape(50.dp)
                    else -> androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                },
                medium = when (config.cornerRadius) {
                    "Small" -> androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                    "Medium" -> androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    "Large" -> androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                    "ExtraLarge" -> androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
                    "Full" -> androidx.compose.foundation.shape.RoundedCornerShape(50.dp)
                    else -> androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                },
                large = when (config.cornerRadius) {
                    "Small" -> androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    "Medium" -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                    "Large" -> androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
                    "ExtraLarge" -> androidx.compose.foundation.shape.RoundedCornerShape(36.dp)
                    "Full" -> androidx.compose.foundation.shape.RoundedCornerShape(50.dp)
                    else -> androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                },
            ),
            content = content
        )
    }
}

private fun Context.findActivity(): Activity? {
    var context: Context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return context as? Activity
}

/** Black or white text on a filled color, chosen by how bright that color is. */
private fun contentOn(color: Color): Color =
    if (color.luminance() > 0.5f) Color.Black else Color.White
