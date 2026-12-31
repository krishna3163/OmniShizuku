// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Rhino 1.7.15.1 interpreted-mode JS plugin session with DolphyUiNode builder,
// state persistence, and permission-gated DolphyDeviceBridge bindings.

package moe.shizuku.manager.feature.dolphy

import android.content.Context
import android.content.SharedPreferences
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context as RhinoContext
import org.mozilla.javascript.Function
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined

/**
 * Executes JavaScript `.dolphyplugin` packages in-process using Mozilla Rhino 1.7.15.1
 * in interpreted mode (`optimizationLevel = -1`).
 *
 * All privileged hardware/shell operations are gated through [DolphyPermissionManager]
 * and [DolphyDeviceBridge] rather than exposing unrestricted Java reflection or `Runtime.exec`.
 */
class DolphyJsPluginSession(
    private val context: Context?,
    private val plugin: DolphyInstalledPlugin,
    private val bridge: DolphyDeviceBridge?,
    private val prefs: SharedPreferences?,
    private val permissionChecker: (String) -> Boolean = { perm ->
        context != null && DolphyPermissionManager.isGranted(context, plugin.manifest.id, perm)
    }
) {
    private val stateMap = linkedMapOf<String, String>()
    private var loadedSourceHash: Int? = null
    private var unloaded = false

    fun render(sourceCode: String): DolphyExecutionResult {
        if (unloaded) {
            return DolphyExecutionResult(
                uiRoot = DolphyUiNode.TextNode("JavaScript session closed."),
                error = "Session closed"
            )
        }
        if (sourceCode.isBlank()) {
            return DolphyExecutionResult(
                uiRoot = DolphyUiNode.TextNode("Empty JavaScript plugin source."),
                error = "JavaScript source is empty"
            )
        }

        val cx = RhinoContext.enter()
        return try {
            cx.optimizationLevel = -1
            cx.languageVersion = RhinoContext.VERSION_ES6
            val scope = createPluginScope(cx)
            val evalResult = cx.evaluateString(scope, sourceCode, "${plugin.manifest.id}.js", 1, null)

            val srcHash = sourceCode.hashCode()
            if (loadedSourceHash != srcHash) {
                loadedSourceHash = srcHash
                callOptionalFunction(cx, scope, "onLoad", emptyArray())
                    ?: callOptionalFunction(cx, scope, "on_plugin_load", emptyArray())
            }

            val uiRaw = callOptionalFunction(cx, scope, "render", emptyArray())
                ?: callOptionalFunction(cx, scope, "buildUi", emptyArray())
                ?: callOptionalFunction(cx, scope, "onRender", emptyArray())
                ?: evalResult

            val uiNode = convertToUiNode(uiRaw)
            DolphyExecutionResult(
                uiRoot = uiNode,
                statusNote = "Executed via Rhino 1.7.15.1 (interpreted ES6)"
            )
        } catch (err: Throwable) {
            val msg = err.message ?: err.javaClass.simpleName
            DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "${plugin.manifest.name} — JS Error",
                    children = listOf(DolphyUiNode.TextNode(msg, isMonospace = true))
                ),
                error = msg
            )
        } finally {
            RhinoContext.exit()
        }
    }

    fun invokeAction(sourceCode: String, actionId: String, value: String? = null): String? {
        if (unloaded) return "Session closed"
        if (value != null) {
            stateMap[actionId] = value
            prefs?.edit()?.putString("state_$actionId", value)?.apply()
        } else {
            stateMap["last_action"] = actionId
        }
        if (sourceCode.isBlank()) return null

        val cx = RhinoContext.enter()
        return try {
            cx.optimizationLevel = -1
            cx.languageVersion = RhinoContext.VERSION_ES6
            val scope = createPluginScope(cx)
            cx.evaluateString(scope, sourceCode, "${plugin.manifest.id}.js", 1, null)
            val args = if (value != null) arrayOf<Any?>(actionId, value) else arrayOf<Any?>(actionId)
            callOptionalFunction(cx, scope, "onAction", args)
                ?: callOptionalFunction(cx, scope, "on_action", args)
            null
        } catch (err: Throwable) {
            err.message ?: err.javaClass.simpleName
        } finally {
            RhinoContext.exit()
        }
    }

    fun unload() {
        if (unloaded) return
        unloaded = true
        stateMap.clear()
    }

    private fun createPluginScope(cx: RhinoContext): Scriptable {
        val scope = cx.initSafeStandardObjects()

        // Host permissions & device bridge
        val host = cx.newObject(scope)
        ScriptableObject.putProperty(host, "pluginId", plugin.manifest.id)
        ScriptableObject.putProperty(host, "hasPermission", jsFn { args ->
            permissionChecker(args.firstOrNull()?.toString().orEmpty())
        })
        ScriptableObject.putProperty(host, "requirePermission", jsFn { args ->
            val perm = args.firstOrNull()?.toString().orEmpty()
            if (!permissionChecker(perm)) {
                throw SecurityException("Plugin '${plugin.manifest.id}' does not have '$perm' permission granted.")
            }
            true
        })
        ScriptableObject.putProperty(host, "deviceInfo", jsFn {
            bridge?.deviceInfoJson() ?: "{}"
        })
        ScriptableObject.putProperty(host, "wifiInfo", jsFn {
            if (!permissionChecker("wifi")) {
                throw SecurityException("Plugin '${plugin.manifest.id}' requires 'wifi' permission.")
            }
            bridge?.wifiConnectionInfoJson() ?: "{}"
        })
        ScriptableObject.putProperty(host, "nfcInfo", jsFn {
            bridge?.nfcCapabilitiesJson() ?: "{}"
        })
        ScriptableObject.putProperty(host, "runShell", jsFn { args ->
            val cmd = args.getOrNull(0)?.toString().orEmpty()
            val mode = args.getOrNull(1)?.toString() ?: "shizuku"
            if (!permissionChecker("shell") && !permissionChecker("shizuku") && !permissionChecker("root")) {
                throw SecurityException("Plugin '${plugin.manifest.id}' requires 'shell', 'shizuku', or 'root' permission.")
            }
            bridge?.executePrivilegedShell(mode, cmd) ?: ""
        })
        ScriptableObject.putProperty(host, "log", jsFn { args ->
            val msg = args.firstOrNull()?.toString().orEmpty()
            if (context != null) {
                DolphyAuditLogStore.log(context, plugin.manifest.id, "JS_LOG", msg)
            }
            true
        })
        ScriptableObject.putProperty(scope, "dolphyHost", host)

        // Persistent state helper
        val stateObj = cx.newObject(scope)
        ScriptableObject.putProperty(stateObj, "get", jsFn { args ->
            val key = args.getOrNull(0)?.toString().orEmpty()
            val fallback = args.getOrNull(1)?.toString() ?: ""
            stateMap[key] ?: prefs?.getString("state_$key", fallback) ?: fallback
        })
        ScriptableObject.putProperty(stateObj, "set", jsFn { args ->
            val key = args.getOrNull(0)?.toString().orEmpty()
            val value = args.getOrNull(1)?.toString() ?: ""
            if (key.isNotEmpty()) {
                stateMap[key] = value
                prefs?.edit()?.putString("state_$key", value)?.apply()
            }
            value
        })
        ScriptableObject.putProperty(scope, "state", stateObj)

        // Declarative UI node builders
        val ui = cx.newObject(scope)
        ScriptableObject.putProperty(ui, "column", jsFn { args ->
            mapOf("type" to "column", "children" to toList(args.getOrNull(0)))
        })
        ScriptableObject.putProperty(ui, "row", jsFn { args ->
            mapOf("type" to "row", "children" to toList(args.getOrNull(0)))
        })
        ScriptableObject.putProperty(ui, "card", jsFn { args ->
            mapOf(
                "type" to "card",
                "title" to args.getOrNull(0)?.toString(),
                "children" to toList(args.getOrNull(1))
            )
        })
        ScriptableObject.putProperty(ui, "text", jsFn { args ->
            mapOf(
                "type" to "text",
                "text" to (args.getOrNull(0)?.toString() ?: ""),
                "isTitle" to (args.getOrNull(1) as? Boolean ?: false),
                "isMonospace" to (args.getOrNull(2) as? Boolean ?: false)
            )
        })
        ScriptableObject.putProperty(ui, "heading", jsFn { args ->
            mapOf(
                "type" to "text",
                "text" to (args.getOrNull(0)?.toString() ?: ""),
                "isTitle" to true,
                "isMonospace" to false
            )
        })
        ScriptableObject.putProperty(ui, "button", jsFn { args ->
            mapOf(
                "type" to "button",
                "id" to (args.getOrNull(0)?.toString() ?: "btn"),
                "label" to (args.getOrNull(1)?.toString() ?: "Run"),
                "enabled" to (args.getOrNull(2) as? Boolean ?: true)
            )
        })
        ScriptableObject.putProperty(ui, "switch", jsFn { args ->
            mapOf(
                "type" to "switch",
                "id" to (args.getOrNull(0)?.toString() ?: "sw"),
                "label" to (args.getOrNull(1)?.toString() ?: ""),
                "checked" to (args.getOrNull(2) as? Boolean ?: false),
                "subtitle" to args.getOrNull(3)?.toString(),
                "enabled" to (args.getOrNull(4) as? Boolean ?: true)
            )
        })
        ScriptableObject.putProperty(ui, "slider", jsFn { args ->
            mapOf(
                "type" to "slider",
                "id" to (args.getOrNull(0)?.toString() ?: "slider"),
                "label" to (args.getOrNull(1)?.toString() ?: ""),
                "value" to ((args.getOrNull(2) as? Number)?.toFloat() ?: 0f),
                "min" to ((args.getOrNull(3) as? Number)?.toFloat() ?: 0f),
                "max" to ((args.getOrNull(4) as? Number)?.toFloat() ?: 100f),
                "steps" to ((args.getOrNull(5) as? Number)?.toInt() ?: 0)
            )
        })
        ScriptableObject.putProperty(ui, "textField", jsFn { args ->
            mapOf(
                "type" to "textField",
                "id" to (args.getOrNull(0)?.toString() ?: "field"),
                "label" to (args.getOrNull(1)?.toString() ?: ""),
                "value" to (args.getOrNull(2)?.toString() ?: "")
            )
        })
        ScriptableObject.putProperty(ui, "log", jsFn { args ->
            mapOf(
                "type" to "log",
                "text" to (args.getOrNull(0)?.toString() ?: ""),
                "maxHeightDp" to ((args.getOrNull(1) as? Number)?.toInt() ?: 220)
            )
        })
        ScriptableObject.putProperty(ui, "progress", jsFn { args ->
            mapOf(
                "type" to "progress",
                "label" to args.getOrNull(0)?.toString(),
                "progress" to (args.getOrNull(1) as? Number)?.toFloat()
            )
        })
        ScriptableObject.putProperty(ui, "divider", jsFn {
            mapOf("type" to "divider")
        })
        ScriptableObject.putProperty(scope, "ui", ui)

        return scope
    }

    private fun jsFn(block: (Array<out Any?>) -> Any?): BaseFunction = object : BaseFunction() {
        override fun call(
            cx: RhinoContext,
            scope: Scriptable,
            thisObj: Scriptable,
            args: Array<out Any?>
        ): Any? {
            val unwrapped = args.map { unwrapRhinoValue(it) }.toTypedArray()
            return block(unwrapped)
        }
    }

    private fun callOptionalFunction(
        cx: RhinoContext,
        scope: Scriptable,
        name: String,
        args: Array<Any?>
    ): Any? {
        val fn = ScriptableObject.getProperty(scope, name)
        return if (fn is Function) {
            fn.call(cx, scope, scope, args)
        } else {
            null
        }
    }

    private fun unwrapRhinoValue(value: Any?): Any? {
        if (value == null || value is Undefined || value == Scriptable.NOT_FOUND) return null
        val unwrapped = runCatching { RhinoContext.jsToJava(value, Any::class.java) }.getOrElse { value }
        return when (unwrapped) {
            is NativeArray -> (0 until unwrapped.length.toInt()).map { idx ->
                unwrapRhinoValue(unwrapped.get(idx, unwrapped))
            }
            is Scriptable -> {
                val map = linkedMapOf<String, Any?>()
                for (id in unwrapped.ids) {
                    val key = id.toString()
                    map[key] = unwrapRhinoValue(unwrapped.get(key, unwrapped))
                }
                map
            }
            else -> unwrapped
        }
    }

    private fun toList(value: Any?): List<Any?> = when (value) {
        is List<*> -> value
        is NativeArray -> (0 until value.length.toInt()).map { unwrapRhinoValue(value.get(it, value)) }
        null -> emptyList()
        else -> listOf(value)
    }

    private fun convertToUiNode(raw: Any?): DolphyUiNode {
        val unwrapped = unwrapRhinoValue(raw)
        if (unwrapped is DolphyUiNode) return unwrapped
        if (unwrapped is List<*>) {
            return DolphyUiNode.ColumnNode(unwrapped.map { convertToUiNode(it) })
        }
        if (unwrapped is Map<*, *>) {
            val type = unwrapped["type"]?.toString()?.lowercase()
            return when (type) {
                "column" -> DolphyUiNode.ColumnNode(toList(unwrapped["children"]).map { convertToUiNode(it) })
                "row" -> DolphyUiNode.RowNode(toList(unwrapped["children"]).map { convertToUiNode(it) })
                "card" -> DolphyUiNode.CardNode(
                    title = unwrapped["title"]?.toString(),
                    children = toList(unwrapped["children"]).map { convertToUiNode(it) }
                )
                "text" -> DolphyUiNode.TextNode(
                    text = unwrapped["text"]?.toString() ?: "",
                    isTitle = unwrapped["isTitle"] as? Boolean ?: false,
                    isMonospace = unwrapped["isMonospace"] as? Boolean ?: false
                )
                "button" -> DolphyUiNode.ButtonNode(
                    id = unwrapped["id"]?.toString() ?: "btn",
                    label = unwrapped["label"]?.toString() ?: "Run",
                    enabled = unwrapped["enabled"] as? Boolean ?: true
                )
                "switch" -> DolphyUiNode.SwitchNode(
                    id = unwrapped["id"]?.toString() ?: "sw",
                    label = unwrapped["label"]?.toString() ?: "",
                    checked = unwrapped["checked"] as? Boolean ?: false,
                    subtitle = unwrapped["subtitle"]?.toString(),
                    enabled = unwrapped["enabled"] as? Boolean ?: true
                )
                "slider" -> DolphyUiNode.SliderNode(
                    id = unwrapped["id"]?.toString() ?: "slider",
                    label = unwrapped["label"]?.toString() ?: "",
                    value = (unwrapped["value"] as? Number)?.toFloat() ?: 0f,
                    min = (unwrapped["min"] as? Number)?.toFloat() ?: 0f,
                    max = (unwrapped["max"] as? Number)?.toFloat() ?: 100f,
                    steps = (unwrapped["steps"] as? Number)?.toInt() ?: 0
                )
                "textfield" -> DolphyUiNode.TextFieldNode(
                    id = unwrapped["id"]?.toString() ?: "field",
                    label = unwrapped["label"]?.toString() ?: "",
                    value = unwrapped["value"]?.toString() ?: ""
                )
                "log" -> DolphyUiNode.LogPanelNode(
                    text = unwrapped["text"]?.toString() ?: "",
                    maxHeightDp = (unwrapped["maxHeightDp"] as? Number)?.toInt() ?: 220
                )
                "progress" -> DolphyUiNode.ProgressNode(
                    label = unwrapped["label"]?.toString(),
                    progress = (unwrapped["progress"] as? Number)?.toFloat()
                )
                "divider" -> DolphyUiNode.DividerNode
                else -> DolphyUiNode.TextNode(unwrapped.toString(), isMonospace = true)
            }
        }
        val text = unwrapped?.toString()?.takeIf { it.isNotBlank() && it != "undefined" }
            ?: "${plugin.manifest.name} ready (no UI nodes returned)."
        return DolphyUiNode.CardNode(
            title = plugin.manifest.name,
            children = listOf(DolphyUiNode.TextNode(text))
        )
    }
}
