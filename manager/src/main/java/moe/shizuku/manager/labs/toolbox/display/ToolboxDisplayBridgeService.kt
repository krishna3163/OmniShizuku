package moe.shizuku.manager.labs.toolbox.display

import android.annotation.SuppressLint
import android.content.Context
import android.os.Process
import android.view.SurfaceControl
import java.util.Locale
import java.util.concurrent.Executor
import kotlin.system.exitProcess

/**
 * Shizuku UserService that applies hardware color matrices to the entire display surface
 * (including status and navigation bars) via DisplayAreaOrganizer, mirrored SurfaceControl,
 * or root SurfaceFlinger 1015 fallback.
 */
@SuppressLint("PrivateApi", "BlockedPrivateApi", "SoonBlockedPrivateApi")
class ToolboxDisplayBridgeService() : IToolboxDisplayBridge.Stub() {
    @Suppress("unused")
    constructor(context: Context) : this()

    private val txClass = SurfaceControl.Transaction::class.java
    private val scClass = SurfaceControl::class.java

    private val identity12 = floatArrayOf(
        1f, 0f, 0f,
        0f, 1f, 0f,
        0f, 0f, 1f,
        0f, 0f, 0f,
    )

    private var organizer: Any? = null
    private var areaLeashes: List<SurfaceControl> = emptyList()
    private var mirrorContainer: SurfaceControl? = null
    private var mirrorContent: SurfaceControl? = null
    private var rootMatrixApplied = false
    private var activePath: String? = null

    init {
        Runtime.getRuntime().addShutdownHook(Thread {
            runCatching { clearInternal() }
        })
    }

    @Synchronized
    override fun applyColorTransform(matrix12: FloatArray?, skipScreenshots: Boolean): String {
        val m = if (matrix12 == null || matrix12.size < 12) identity12 else matrix12
        if (skipScreenshots) {
            releaseAreaOnlyIfNotMirror()
            val mirrorErr = tryApplyMirror(m, skipScreenshots = true)
            if (mirrorErr == null) {
                activePath = "mirror"
                return "mirror"
            }
        }

        val areaErr = tryApplyArea(m)
        if (areaErr == null) {
            releaseMirror()
            activePath = "area"
            return "area"
        }

        val mirrorErr = tryApplyMirror(m, skipScreenshots = skipScreenshots)
        if (mirrorErr == null) {
            activePath = "mirror"
            return "mirror"
        }

        if (Process.myUid() == 0) {
            val rootErr = tryApplyRootMatrix(m)
            if (rootErr == null) {
                activePath = "root"
                return "root"
            }
            return "err:$areaErr | $mirrorErr | $rootErr"
        }
        return "err:$areaErr | $mirrorErr"
    }

    @Synchronized
    override fun clearColorTransform() {
        clearInternal()
    }

    @Synchronized
    override fun probeCapabilities(): String {
        val lines = mutableListOf<String>()
        lines += "uid=${Process.myUid()}"
        lines += runCatching {
            val orgCls = Class.forName("android.window.DisplayAreaOrganizer")
            "DisplayAreaOrganizer=available (${orgCls.simpleName})"
        }.getOrElse { "DisplayAreaOrganizer=missing (${it.message})" }

        lines += runCatching {
            txClass.getMethod("setColorTransform", scClass, FloatArray::class.java, FloatArray::class.java)
            "setColorTransform=available"
        }.getOrElse { "setColorTransform=missing" }

        lines += runCatching {
            Class.forName("android.view.IWindowManager").methods.first { it.name == "mirrorDisplay" }
            "mirrorDisplay=available"
        }.getOrElse { "mirrorDisplay=missing" }

        lines += runCatching {
            txClass.getMethod("setSkipScreenshot", scClass, Boolean::class.java)
            "setSkipScreenshot=available"
        }.getOrElse { "setSkipScreenshot=missing" }

        lines += "surfaceFlingerRoot=${if (Process.myUid() == 0) "available" else "needs_root"}"
        return lines.joinToString("\n")
    }

    override fun destroy() {
        runCatching { clearInternal() }
        exitProcess(0)
    }

    private fun clearInternal() {
        releaseMirror()
        releaseArea()
        if (rootMatrixApplied && Process.myUid() == 0) {
            runCatching {
                ProcessBuilder("sh", "-c", "service call SurfaceFlinger 1015 i32 0")
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
            }
            rootMatrixApplied = false
        }
        activePath = null
    }

    private fun setTransformOnSurface(tx: SurfaceControl.Transaction, sc: SurfaceControl, m12: FloatArray) {
        val method = txClass.getMethod("setColorTransform", scClass, FloatArray::class.java, FloatArray::class.java)
        method.invoke(tx, sc, m12.copyOfRange(0, 9), m12.copyOfRange(9, 12))
    }

    private fun ensureAreaLeashes(): String? {
        if (areaLeashes.isNotEmpty()) return null
        return runCatching {
            val orgCls = Class.forName("android.window.DisplayAreaOrganizer")
            val features = listOf(
                runCatching { orgCls.getField("FEATURE_WINDOWED_MAGNIFICATION").getInt(null) }.getOrDefault(4),
                runCatching { orgCls.getField("FEATURE_FULLSCREEN_MAGNIFICATION").getInt(null) }.getOrDefault(5),
            ).distinct()
            val regMethod = orgCls.getMethod("registerOrganizer", Int::class.java)
            val ctor = orgCls.getConstructor(Executor::class.java)
            var lastDetail = "no_leashes"
            for (feat in features) {
                val org = ctor.newInstance(Executor { it.run() })
                val list = (regMethod.invoke(org, feat) as? List<*>)?.filterNotNull().orEmpty()
                val primary = list.filter { item ->
                    val info = item.javaClass.getMethod("getDisplayAreaInfo").invoke(item)
                    val displayId = info?.javaClass?.getField("displayId")?.getInt(info) ?: 0
                    displayId == 0
                }.mapNotNull { item ->
                    item.javaClass.getMethod("getLeash").invoke(item) as? SurfaceControl
                }
                if (primary.isNotEmpty()) {
                    organizer = org
                    areaLeashes = primary
                    return null
                }
                lastDetail = "feature_$feat=${list.size}"
                runCatching { orgCls.getMethod("unregisterOrganizer").invoke(org) }
            }
            "area:$lastDetail"
        }.getOrElse { e ->
            val rootCause = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
            "area:${rootCause.javaClass.simpleName}:${rootCause.message}"
        }
    }

    private fun tryApplyArea(m12: FloatArray): String? {
        val err = ensureAreaLeashes()
        if (err != null) return err
        return runCatching {
            val tx = SurfaceControl.Transaction()
            for (leash in areaLeashes) {
                setTransformOnSurface(tx, leash, m12)
            }
            tx.apply()
            null
        }.getOrElse { e ->
            releaseArea()
            "area_tx:${e.message}"
        }
    }

    private fun tryApplyMirror(m12: FloatArray, skipScreenshots: Boolean): String? {
        return runCatching {
            val tx = SurfaceControl.Transaction()
            if (mirrorContainer == null) {
                val wm = Class.forName("android.view.WindowManagerGlobal")
                    .getMethod("getWindowManagerService")
                    .invoke(null)!!
                val sc = SurfaceControl::class.java.getConstructor().newInstance()
                val mirrored = wm.javaClass
                    .getMethod("mirrorDisplay", Int::class.java, SurfaceControl::class.java)
                    .invoke(wm, 0, sc) == true && sc.isValid
                if (!mirrored) {
                    return "mirror:mirrorDisplay_refused"
                }
                val root = SurfaceControl.Builder().setName("OmniToolboxDisplayFilter").build()
                tx.reparent(sc, root)
                txClass.getMethod("setLayerStack", scClass, Int::class.java).invoke(tx, root, 0)
                tx.setLayer(root, Int.MAX_VALUE - 16)
                tx.setVisibility(root, true)
                tx.setVisibility(sc, true)
                runCatching {
                    txClass.getMethod("setTrustedOverlay", scClass, Boolean::class.java).invoke(tx, root, true)
                }.onFailure {
                    runCatching { txClass.getMethod("setTrustedOverlay", scClass, Int::class.java).invoke(tx, root, 2) }
                }
                mirrorContainer = root
                mirrorContent = sc
            }
            val container = mirrorContainer!!
            setTransformOnSurface(tx, container, m12)
            runCatching {
                txClass.getMethod("setSkipScreenshot", scClass, Boolean::class.java)
                    .invoke(tx, container, skipScreenshots)
            }
            tx.apply()
            null
        }.getOrElse { e ->
            releaseMirror()
            val cause = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
            "mirror:${cause.javaClass.simpleName}:${cause.message}"
        }
    }

    private fun tryApplyRootMatrix(m12: FloatArray): String? {
        val mat4x4 = floatArrayOf(
            m12[0], m12[1], m12[2], 0f,
            m12[3], m12[4], m12[5], 0f,
            m12[6], m12[7], m12[8], 0f,
            m12[9], m12[10], m12[11], 1f,
        )
        val args = "i32 1 " + mat4x4.joinToString(" ") { String.format(Locale.ROOT, "f %.5f", it) }
        val proc = ProcessBuilder("sh", "-c", "service call SurfaceFlinger 1015 $args")
            .redirectErrorStream(true)
            .start()
        val out = proc.inputStream.bufferedReader().readText()
        proc.waitFor()
        if (out.contains("Error", ignoreCase = true) || out.contains("not permitted", ignoreCase = true)) {
            return "root:$out"
        }
        rootMatrixApplied = true
        return null
    }

    private fun releaseAreaOnlyIfNotMirror() {
        if (mirrorContainer != null) return
        releaseArea()
    }

    private fun releaseArea() {
        if (areaLeashes.isNotEmpty()) {
            runCatching {
                val tx = SurfaceControl.Transaction()
                for (leash in areaLeashes) {
                    setTransformOnSurface(tx, leash, identity12)
                }
                tx.apply()
            }
            areaLeashes = emptyList()
        }
        organizer?.let { org ->
            runCatching {
                Class.forName("android.window.DisplayAreaOrganizer")
                    .getMethod("unregisterOrganizer")
                    .invoke(org)
            }
        }
        organizer = null
    }

    private fun releaseMirror() {
        val c = mirrorContent
        val r = mirrorContainer
        if (c != null || r != null) {
            runCatching {
                val tx = SurfaceControl.Transaction()
                c?.let { tx.reparent(it, null) }
                r?.let { tx.reparent(it, null) }
                tx.apply()
            }
            runCatching { c?.release() }
            runCatching { r?.release() }
        }
        mirrorContent = null
        mirrorContainer = null
    }
}
