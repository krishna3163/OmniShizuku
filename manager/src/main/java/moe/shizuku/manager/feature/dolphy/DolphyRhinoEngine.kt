// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Initial Rhino 1.7.15.1 (CVE-2025-66453 patched) interpreted-mode
// engine foundation with permission-gated host callback hooks. Does NOT yet port
// the full 2,915-line upstream JsPluginSession.kt API surface.

package moe.shizuku.manager.feature.dolphy

import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context as RhinoContext
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject

data class DolphyRhinoEvalResult(
    val value: String?,
    val error: String? = null
)

/**
 * Interpreted-mode Mozilla Rhino 1.7.15.1 evaluator for Android ART/Dalvik.
 *
 * Security controls:
 * - Always runs with `optimizationLevel = -1` (no JVM bytecode generation on Android).
 * - Exposes host permissions via an explicit [permissionChecker] callback rather than
 *   granting unrestricted shell, Java reflection, or `BleSpamRuntime` access.
 * - Exits the Rhino [RhinoContext] in a `finally` block on every evaluation.
 *
 * NOTE: This is the verified Rhino 1.7.15.1 runtime foundation for PR #897. Full parity
 * with upstream `JsUiBuilder.kt` (952 lines) and `JsPluginSession.kt` (2,915 lines)
 * remains tracked in `docs/DOLPHY_V39_PORTING_PLAN.md`.
 */
class DolphyRhinoEngine(
    private val pluginId: String,
    private val permissionChecker: (String) -> Boolean = { false }
) {
    private var lastError: String? = null

    fun evaluate(source: String, scriptName: String = "$pluginId.js"): DolphyRhinoEvalResult {
        lastError = null
        if (source.isBlank()) {
            return DolphyRhinoEvalResult(value = null, error = "JavaScript source is empty")
        }
        val cx = RhinoContext.enter()
        return try {
            cx.optimizationLevel = -1
            cx.languageVersion = RhinoContext.VERSION_ES6
            val scope: Scriptable = cx.initSafeStandardObjects()

            val host = cx.newObject(scope)
            ScriptableObject.putProperty(
                host,
                "pluginId",
                pluginId
            )
            ScriptableObject.putProperty(
                host,
                "hasPermission",
                object : BaseFunction() {
                    override fun call(
                        cx: RhinoContext,
                        scope: Scriptable,
                        thisObj: Scriptable,
                        args: Array<out Any?>
                    ): Any {
                        val perm = args.firstOrNull()?.toString().orEmpty()
                        return permissionChecker(perm)
                    }
                }
            )
            ScriptableObject.putProperty(
                host,
                "requirePermission",
                object : BaseFunction() {
                    override fun call(
                        cx: RhinoContext,
                        scope: Scriptable,
                        thisObj: Scriptable,
                        args: Array<out Any?>
                    ): Any {
                        val perm = args.firstOrNull()?.toString().orEmpty()
                        if (!permissionChecker(perm)) {
                            throw SecurityException("Plugin '$pluginId' does not have '$perm' permission granted.")
                        }
                        return true
                    }
                }
            )
            ScriptableObject.putProperty(scope, "dolphyHost", host)

            val raw = cx.evaluateString(scope, source, scriptName, 1, null)
            DolphyRhinoEvalResult(value = RhinoContext.toString(raw))
        } catch (err: Throwable) {
            val msg = err.message ?: err.javaClass.simpleName
            lastError = msg
            DolphyRhinoEvalResult(value = null, error = msg)
        } finally {
            RhinoContext.exit()
        }
    }

    fun getLastError(): String? = lastError
}
