package moe.shizuku.manager.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Coordinated Material 3 Expressive motion system for OmniShizuku.
 *
 * Uses spring-driven spatial physics for tactile feedback and smooth bezier easing
 * for effects (opacity/color). Automatically simplifies when system reduced motion
 * (`ANIMATOR_DURATION_SCALE == 0`) is enabled.
 */
object OmniMotion {
    const val DurationShortMs = 150
    const val DurationMediumMs = 280
    const val DurationLongMs = 420

    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    fun <T> fastSpatialSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> fastSpatialSpec(reducedMotion: Boolean): AnimationSpec<T> =
        if (reducedMotion) snap() else fastSpatialSpring()

    fun <T> defaultSpatialSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> defaultSpatialSpec(reducedMotion: Boolean): AnimationSpec<T> =
        if (reducedMotion) snap() else defaultSpatialSpring()

    fun <T> bouncySpatialSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.65f,
        stiffness = Spring.StiffnessLow
    )

    fun <T> fastEffectsTween(reducedMotion: Boolean = false): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else DurationShortMs,
        easing = StandardEasing
    )

    fun <T> defaultEffectsTween(reducedMotion: Boolean = false): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else DurationMediumMs,
        easing = EmphasizedDecelerate
    )

    fun <T> containerExpandTween(reducedMotion: Boolean = false): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 0 else DurationLongMs,
        easing = EmphasizedDecelerate
    )
}

private fun readReducedMotion(context: android.content.Context): Boolean =
    runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1.0f
        )
        scale == 0f
    }.getOrDefault(false)

/**
 * Live-reactive reduced-motion state backed by a [ContentObserver] on
 * [Settings.Global.ANIMATOR_DURATION_SCALE], so re-enabling animations
 * immediately restores smooth motion everywhere without recreating screens.
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(readReducedMotion(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = readReducedMotion(context)
            }
        }
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        if (uri != null) {
            runCatching { resolver.registerContentObserver(uri, false, observer) }
        }
        reduced = readReducedMotion(context)
        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
    return reduced
}
