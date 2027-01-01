package moe.shizuku.manager.labs.toolbox.display

import android.content.ComponentName
import android.content.ServiceConnection
import android.graphics.Color
import android.os.IBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.ShizukuApplication
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Client-side controller for hardware display color transforms via Shizuku UserService
 * plus linear color matrix math for all Screen color tools.
 */
object ToolboxDisplayController {

    private const val SERVICE_TAG = "omni_toolbox_display_bridge"
    private const val PROCESS_SUFFIX = "toolbox_display"

    data class ApplyOutcome(
        val success: Boolean,
        val path: String,
        val detail: String? = null,
    )

    private val args by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(
                ShizukuApplication.appContext.packageName,
                ToolboxDisplayBridgeService::class.java.name,
            )
        )
            .daemon(false)
            .processNameSuffix(PROCESS_SUFFIX)
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            .tag(SERVICE_TAG)
    }

    private val lock = Any()
    private var service: IToolboxDisplayBridge? = null
    private var binder: IBinder? = null
    private var bindingLatch: CountDownLatch? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, iBinder: IBinder?) {
            synchronized(lock) {
                binder = iBinder
                service = iBinder?.let { IToolboxDisplayBridge.Stub.asInterface(it) }
                runCatching {
                    iBinder?.linkToDeath({
                        synchronized(lock) {
                            binder = null
                            service = null
                        }
                    }, 0)
                }
                bindingLatch?.countDown()
                bindingLatch = null
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            synchronized(lock) {
                binder = null
                service = null
                bindingLatch?.countDown()
                bindingLatch = null
            }
        }
    }

    private fun obtainService(): IToolboxDisplayBridge? {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return null
        val latch: CountDownLatch
        synchronized(lock) {
            service?.takeIf { binder?.isBinderAlive == true }?.let { return it }
            latch = bindingLatch ?: CountDownLatch(1).also {
                bindingLatch = it
                runCatching { Shizuku.bindUserService(args, connection) }.onFailure {
                    bindingLatch = null
                    it.printStackTrace()
                }
            }
        }
        runCatching { latch.await(4, TimeUnit.SECONDS) }
        return synchronized(lock) { service }
    }

    suspend fun applyMatrix(matrix12: FloatArray, skipScreenshots: Boolean = false): ApplyOutcome =
        withContext(Dispatchers.IO) {
            val bridge = obtainService()
                ?: return@withContext ApplyOutcome(false, "no_shizuku", "Shizuku service unavailable")
            runCatching {
                val res = bridge.applyColorTransform(matrix12, skipScreenshots)
                if (res.startsWith("err:")) {
                    ApplyOutcome(false, "refused", res.removePrefix("err:"))
                } else {
                    ApplyOutcome(true, res)
                }
            }.getOrElse { e ->
                ApplyOutcome(false, "ipc_error", e.message)
            }
        }

    suspend fun clearMatrix() = withContext(Dispatchers.IO) {
        val bridge = synchronized(lock) { service } ?: return@withContext
        runCatching { bridge.clearColorTransform() }
    }

    suspend fun probeCapabilities(): String = withContext(Dispatchers.IO) {
        val bridge = obtainService() ?: return@withContext "Shizuku UserService not connected"
        runCatching { bridge.probeCapabilities() }.getOrElse { "probe_error=${it.message}" }
    }

    // ---- Color matrix builders (12-float format: 3x3 column-major + 3 translations) ----

    val identityMatrix = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f,
        0f, 0f, 0f,
    )

    fun buildSaturationMatrix(saturation: Float): FloatArray {
        val s = saturation.coerceIn(0f, 2.2f)
        val inv = 1f - s
        val rLum = 0.2126f * inv
        val gLum = 0.7152f * inv
        val bLum = 0.0722f * inv
        return floatArrayOf(
            rLum + s, rLum, rLum,
            gLum, gLum + s, gLum,
            bLum, bLum, bLum + s,
            0f, 0f, 0f,
        )
    }

    fun buildExtraDimMatrix(darkerPercent: Float): FloatArray {
        val scale = (1f - (darkerPercent / 100f)).coerceIn(0.05f, 0.95f)
        return floatArrayOf(
            scale, 0f, 0f,
            0f, scale, 0f,
            0f, 0f, scale,
            0f, 0f, 0f,
        )
    }

    fun buildRedLampMatrix(lightLeftPercent: Float): FloatArray {
        val gain = (lightLeftPercent / 100f).coerceIn(0.10f, 1.0f)
        return floatArrayOf(
            0.299f * gain, 0f, 0f,
            0.587f * gain, 0f, 0f,
            0.114f * gain, 0f, 0f,
            0f, 0f, 0f,
        )
    }

    fun buildColorLensMatrix(colorInt: Int, strengthPercent: Float): FloatArray {
        val t = (strengthPercent / 100f).coerceIn(0f, 1f)
        val cr = Color.red(colorInt) / 255f
        val cg = Color.green(colorInt) / 255f
        val cb = Color.blue(colorInt) / 255f
        val rGain = (1f - t) + t * cr
        val gGain = (1f - t) + t * cg
        val bGain = (1f - t) + t * cb
        return floatArrayOf(
            rGain, 0f, 0f,
            0f, gGain, 0f,
            0f, 0f, bGain,
            0f, 0f, 0f,
        )
    }

    fun buildPureMonoMatrix(blackThresholdPct: Float, invert: Boolean): FloatArray {
        val c = (blackThresholdPct / 100f).coerceIn(0f, 0.45f)
        val gain = if (invert) -(1f / (1f - c)) else (1f / (1f - c))
        val offset = if (invert) 1f else (-c * gain)
        val r = 0.2126f * gain
        val g = 0.7152f * gain
        val b = 0.0722f * gain
        return floatArrayOf(
            r, r, r,
            g, g, g,
            b, b, b,
            offset, offset, offset,
        )
    }

    fun buildColorLookMatrix(lookId: String, strengthPct: Float): FloatArray {
        val target = when (lookId) {
            "ink", "e_ink" -> floatArrayOf(0.21f, 0.21f, 0.21f, 0.72f, 0.72f, 0.72f, 0.07f, 0.07f, 0.07f, 0.04f, 0.03f, 0.01f)
            "warm_paper" -> floatArrayOf(1.0f, 0f, 0f, 0f, 0.94f, 0f, 0f, 0f, 0.80f, 0.03f, 0.02f, 0f)
            "blueprint" -> floatArrayOf(-0.2f, -0.1f, -0.5f, -0.6f, -0.4f, -0.2f, -0.1f, -0.2f, -0.1f, 0.92f, 0.94f, 0.99f)
            "amber_term" -> floatArrayOf(0.30f, 0.18f, 0f, 0.59f, 0.36f, 0f, 0.11f, 0.06f, 0f, 0f, 0f, 0f)
            "green_term" -> floatArrayOf(0.05f, 0.30f, 0.05f, 0.10f, 0.59f, 0.10f, 0.02f, 0.11f, 0.02f, 0f, 0f, 0f)
            "cinema" -> floatArrayOf(1.08f, 0.02f, -0.02f, -0.02f, 1.02f, 0.0f, -0.02f, 0f, 0.94f, -0.02f, -0.02f, 0f)
            "pastel" -> floatArrayOf(0.75f, 0.12f, 0.12f, 0.12f, 0.75f, 0.12f, 0.12f, 0.12f, 0.75f, 0.08f, 0.08f, 0.08f)
            else -> identityMatrix
        }
        val t = (strengthPct / 100f).coerceIn(0f, 1f)
        return FloatArray(12) { idx ->
            identityMatrix[idx] + (target[idx] - identityMatrix[idx]) * t
        }
    }

    fun buildColorMixerMatrix(
        warmthPct: Float,
        contrastPct: Float,
        shadowsPct: Float,
        hueDeg: Float,
        rGainPct: Float,
        gGainPct: Float,
        bGainPct: Float,
        swapOrder: String,
    ): FloatArray {
        val c = (contrastPct / 100f).coerceIn(0.5f, 1.8f)
        val cShift = (1f - c) * 0.5f
        val lift = (shadowsPct / 100f).coerceIn(-0.4f, 0.6f) * 0.35f
        val w = (warmthPct / 100f).coerceIn(-1f, 1f)
        val rScale = (rGainPct / 100f) * (1f + 0.18f * w)
        val gScale = (gGainPct / 100f) * (1f + 0.04f * w)
        val bScale = (bGainPct / 100f) * (1f - 0.22f * w)

        val rad = hueDeg * (PI / 180.0)
        val cosH = cos(rad).toFloat()
        val sinH = sin(rad).toFloat()
        val lumR = 0.213f
        val lumG = 0.715f
        val lumB = 0.072f
        val h00 = lumR + cosH * (1f - lumR) + sinH * (-lumR)
        val h01 = lumG + cosH * (-lumG) + sinH * (-lumG)
        val h02 = lumB + cosH * (-lumB) + sinH * (1f - lumB)
        val h10 = lumR + cosH * (-lumR) + sinH * 0.143f
        val h11 = lumG + cosH * (1f - lumG) + sinH * 0.140f
        val h12 = lumB + cosH * (-lumB) + sinH * (-0.283f)
        val h20 = lumR + cosH * (-lumR) + sinH * (-(1f - lumR))
        val h21 = lumG + cosH * (-lumG) + sinH * lumG
        val h22 = lumB + cosH * (1f - lumB) + sinH * lumB

        val rows = arrayOf(
            floatArrayOf(h00 * c * rScale, h01 * c * rScale, h02 * c * rScale),
            floatArrayOf(h10 * c * gScale, h11 * c * gScale, h12 * c * gScale),
            floatArrayOf(h20 * c * bScale, h21 * c * bScale, h22 * c * bScale),
        )
        val ordered = when (swapOrder) {
            "bgr" -> arrayOf(rows[2], rows[1], rows[0])
            "grb" -> arrayOf(rows[1], rows[0], rows[2])
            "rbg" -> arrayOf(rows[0], rows[2], rows[1])
            "gbr" -> arrayOf(rows[1], rows[2], rows[0])
            else -> rows
        }
        val t = cShift + lift
        return floatArrayOf(
            ordered[0][0], ordered[1][0], ordered[2][0],
            ordered[0][1], ordered[1][1], ordered[2][1],
            ordered[0][2], ordered[1][2], ordered[2][2],
            t, t, t,
        )
    }

    fun buildColorVisionMatrix(mode: String): FloatArray = when (mode) {
        "deuteranopia" -> floatArrayOf(0.625f, 0.70f, 0f, 0.375f, 0.30f, 0.30f, 0f, 0f, 0.70f, 0f, 0f, 0f)
        "protanopia" -> floatArrayOf(0.567f, 0.558f, 0f, 0.433f, 0.442f, 0.242f, 0f, 0f, 0.758f, 0f, 0f, 0f)
        "tritanopia" -> floatArrayOf(0.95f, 0f, 0f, 0.05f, 0.433f, 0.475f, 0f, 0.567f, 0.525f, 0f, 0f, 0f)
        "monochromacy" -> buildSaturationMatrix(0f)
        else -> identityMatrix
    }

    fun toComposeColorMatrix(m12: FloatArray): androidx.compose.ui.graphics.ColorMatrix {
        return androidx.compose.ui.graphics.ColorMatrix(
            floatArrayOf(
                m12[0], m12[3], m12[6], 0f, m12[9] * 255f,
                m12[1], m12[4], m12[7], 0f, m12[10] * 255f,
                m12[2], m12[5], m12[8], 0f, m12[11] * 255f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }
}
