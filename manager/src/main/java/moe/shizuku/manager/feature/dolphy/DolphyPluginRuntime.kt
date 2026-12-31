// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted for OmniShizuku from Dolphy Enhanced v3.9-enhanced
// (https://github.com/cameleonnbss/dolphy-enhanced, commit 0d1ebd6c),
// originally based on Dolphy-App (https://github.com/unvoiddd/Dolphy-App).
// See THIRD_PARTY_NOTICES.md and LICENSE for GPL-3.0 terms.
// Modifications: Modified in PR #897: explicit error reporting, refresh/unload lifecycle, and JS unsupported-runtime handling.

package moe.shizuku.manager.feature.dolphy

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DolphyExecutionResult(
    val uiRoot: DolphyUiNode,
    val statusNote: String? = null,
    val error: String? = null
)

/**
 * In-process `.dolphyplugin` runtime for OmniShizuku.
 *
 * TRUST BOUNDARY DISCLOSURE:
 * This runtime executes parsed plugin logic in-process using Kotlin bridges (with optional
 * SHA-256-verified DEX bytecode via [DolphyDexLoader]) rather than a separate OS process
 * sandbox. Plugins must only be executed after explicit user consent and permission review,
 * and are automatically quarantined after repeated runtime errors.
 */
class DolphyPluginSession(
    private val context: Context,
    val plugin: DolphyInstalledPlugin
) {
    private val bridge = DolphyDeviceBridge(context, plugin.manifest.id)
    private val prefs = context.getSharedPreferences("dolphy_runtime_${plugin.manifest.id}", Context.MODE_PRIVATE)
    private val state = mutableMapOf<String, String>()
    private var closed = false
    private var lastSourceCode: String = ""
    private var refreshListener: (() -> Unit)? = null
    private val jsSession by lazy {
        DolphyJsPluginSession(context, plugin, bridge, prefs)
    }
    private val pythonInterpreter by lazy {
        DolphyPythonInterpreter(context, plugin, bridge, prefs) {
            if (!closed) {
                refreshListener?.invoke()
            }
        }
    }

    val trustBoundaryNotice: String =
        "In-process runtime (not an OS sandbox). Granted permissions: " +
            (if (plugin.grantedPermissions.isEmpty()) "None" else plugin.grantedPermissions.joinToString())

    fun setOnRefreshListener(listener: (() -> Unit)?) {
        refreshListener = listener
    }

    suspend fun render(sourceCode: String): DolphyExecutionResult = withContext(Dispatchers.Default) {
        if (closed) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.TextNode("Session closed."),
                error = "Session closed"
            )
        }
        DolphySafeModeManager.init(context)
        if (DolphySafeModeManager.safeMode.value) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "Safe Mode Active",
                    children = listOf(DolphyUiNode.TextNode("Disable Safe Mode in Dolphy Settings to run third-party plugins."))
                ),
                error = "Safe Mode active"
            )
        }
        if (!plugin.enabled || plugin.quarantined) {
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = if (plugin.quarantined) "Plugin Quarantined" else "Plugin Disabled",
                    children = listOf(
                        DolphyUiNode.TextNode(
                            plugin.lastError ?: "Re-enable this plugin in Installed Plugins to run it."
                        )
                    )
                ),
                error = "Plugin disabled or quarantined"
            )
        }

        val timed = withTimeoutOrNull(8_000L) {
            runCatching { evaluatePluginUi(sourceCode) }
        }

        if (timed == null) {
            DolphyPluginManager.recordCrash(context, plugin.manifest.id, "Execution timed out (8000ms)")
            return@withContext DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "Execution Timeout",
                    children = listOf(DolphyUiNode.TextNode("Plugin execution timed out after 8 seconds."))
                ),
                error = "Execution timeout"
            )
        }

        timed.fold(
            onSuccess = { result ->
                if (result.error != null) {
                    DolphyPluginManager.recordCrash(context, plugin.manifest.id, result.error)
                }
                result
            },
            onFailure = { err ->
                val msg = err.message ?: err.javaClass.simpleName
                DolphyPluginManager.recordCrash(context, plugin.manifest.id, msg)
                DolphyExecutionResult(
                    uiRoot = DolphyUiNode.CardNode(
                        title = "Runtime Error",
                        children = listOf(
                            DolphyUiNode.TextNode(msg, isMonospace = true),
                            DolphyUiNode.ButtonNode("toggle_refresh", "Retry")
                        )
                    ),
                    error = msg
                )
            }
        )
    }

    fun onAction(actionId: String, value: String? = null) {
        if (closed) return
        if (value != null) {
            state[actionId] = value
            prefs.edit().putString("state_$actionId", value).apply()
        } else {
            state["last_action"] = actionId
        }
        if (actionId == "toggle_refresh") {
            state["refresh_count"] = ((state["refresh_count"]?.toIntOrNull() ?: 0) + 1).toString()
        }
        if (actionId != "toggle_refresh") {
            if (plugin.manifest.runtime == DolphyPluginRuntimeType.JAVASCRIPT) {
                val jsErr = jsSession.invokeAction(lastSourceCode, actionId, value)
                if (jsErr != null) {
                    DolphyAuditLogStore.log(
                        context,
                        plugin.manifest.id,
                        "ACTION_ERROR",
                        jsErr,
                        isError = true
                    )
                }
            } else {
                runCatching { pythonInterpreter.invokeAction(actionId, value) }
                    .onFailure { err ->
                        DolphyAuditLogStore.log(
                            context,
                            plugin.manifest.id,
                            "ACTION_ERROR",
                            err.message ?: err.javaClass.simpleName,
                            isError = true
                        )
                    }
            }
        }
        DolphyAuditLogStore.log(context, plugin.manifest.id, "ACTION", "Triggered '$actionId'")
    }

    fun close() {
        if (closed) return
        closed = true
        refreshListener = null
        runCatching { jsSession.unload() }
        runCatching { pythonInterpreter.unload() }
        bridge.stopAllBleScans()
        state.clear()
    }

    private fun evaluatePluginUi(sourceCode: String): DolphyExecutionResult {
        lastSourceCode = sourceCode
        if (plugin.manifest.runtime == DolphyPluginRuntimeType.JAVASCRIPT) {
            val jsResult = jsSession.render(sourceCode)
            if (jsResult.error != null) {
                return DolphyExecutionResult(
                    uiRoot = DolphyUiNode.CardNode(
                        title = "${plugin.manifest.name} — JS Runtime Error",
                        children = listOf(
                            DolphyUiNode.TextNode(jsResult.error, isMonospace = true),
                            DolphyUiNode.ButtonNode("toggle_refresh", "Retry")
                        )
                    ),
                    statusNote = jsResult.statusNote,
                    error = jsResult.error
                )
            }
            return DolphyExecutionResult(
                uiRoot = DolphyUiNode.ColumnNode(
                    listOf(
                        jsResult.uiRoot,
                        DolphyUiNode.DividerNode,
                        DolphyUiNode.TextNode(trustBoundaryNotice, isMonospace = true),
                        DolphyUiNode.ButtonNode("toggle_refresh", "Refresh Plugin State")
                    )
                ),
                statusNote = jsResult.statusNote
            )
        }

        // Execute the real Python plugin through DolphyPythonInterpreter and surface real errors.
        val result = pythonInterpreter.render(sourceCode)
        if (result.error != null) {
            return DolphyExecutionResult(
                uiRoot = DolphyUiNode.CardNode(
                    title = "${plugin.manifest.name} — Runtime Error",
                    children = listOf(
                        DolphyUiNode.TextNode(result.error, isMonospace = true),
                        DolphyUiNode.ButtonNode("toggle_refresh", "Retry")
                    )
                ),
                statusNote = result.statusNote,
                error = result.error
            )
        }

        return DolphyExecutionResult(
            uiRoot = DolphyUiNode.ColumnNode(
                listOf(
                    result.uiRoot,
                    DolphyUiNode.DividerNode,
                    DolphyUiNode.TextNode(trustBoundaryNotice, isMonospace = true),
                    DolphyUiNode.ButtonNode("toggle_refresh", "Refresh Plugin State")
                )
            ),
            statusNote = result.statusNote
        )
    }
}
