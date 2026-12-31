// SPDX-License-Identifier: GPL-3.0-or-later
// Unit tests for OmniShizuku's Rhino 1.7.15.1 runtime foundation.

package moe.shizuku.manager.feature.dolphy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DolphyRhinoEngineTest {

    @Test
    fun evaluatesJavaScriptInInterpretedMode() {
        val engine = DolphyRhinoEngine(pluginId = "test_js_math")
        val result = engine.evaluate("const items = [1, 2, 3, 4]; items.reduce((a, b) => a + b, 0);")
        assertNull(result.error)
        assertEquals("10", result.value)
    }

    @Test
    fun enforcesPermissionCheckerForHostCalls() {
        val engine = DolphyRhinoEngine(
            pluginId = "test_js_perms",
            permissionChecker = { it == "wifi" }
        )
        val allowed = engine.evaluate("dolphyHost.hasPermission('wifi') && dolphyHost.requirePermission('wifi');")
        assertNull(allowed.error)
        assertEquals("true", allowed.value)

        val denied = engine.evaluate("dolphyHost.requirePermission('root');")
        assertNotNull(denied.error)
        assertTrue(denied.error!!.contains("root"))
    }

    @Test
    fun surfacesSyntaxErrorsWithoutSwallowing() {
        val engine = DolphyRhinoEngine(pluginId = "test_js_syntax")
        val result = engine.evaluate("function broken( { return 1; }")
        assertNotNull(result.error)
        assertNull(result.value)
        assertEquals(result.error, engine.getLastError())
    }

    @Test
    fun rejectsEmptySource() {
        val engine = DolphyRhinoEngine(pluginId = "test_js_empty")
        val result = engine.evaluate("   ")
        assertNotNull(result.error)
        assertTrue(result.error!!.contains("empty"))
    }

    @Test
    fun jsPluginSession_rendersUiNodesAndHandlesActions() {
        val manifest = DolphyPluginManifest(
            id = "js_counter",
            name = "JS Counter",
            runtime = DolphyPluginRuntimeType.JAVASCRIPT,
            permissions = listOf("wifi")
        )
        val installed = DolphyInstalledPlugin(
            manifest = manifest,
            filePath = "/tmp/js_counter.dolphyplugin",
            sha256 = "0".repeat(64),
            sizeBytes = 128L,
            grantedPermissions = listOf("wifi"),
            userConsentAccepted = true
        )
        val session = DolphyJsPluginSession(
            context = null,
            plugin = installed,
            bridge = null,
            prefs = null,
            permissionChecker = { it == "wifi" }
        )
        val source = """
            function onLoad() {
                if (!state.get('count')) state.set('count', '0');
            }
            function onAction(id, val) {
                if (id === 'inc') {
                    var next = parseInt(state.get('count', '0'), 10) + 1;
                    state.set('count', String(next));
                }
            }
            function render() {
                return ui.card('Counter', [
                    ui.text('Count: ' + state.get('count', '0'), true, false),
                    ui.button('inc', 'Increment', true),
                    ui.divider()
                ]);
            }
        """.trimIndent()

        val initial = session.render(source)
        assertNull(initial.error)
        val card = initial.uiRoot as DolphyUiNode.CardNode
        assertEquals("Counter", card.title)
        assertEquals("Count: 0", (card.children[0] as DolphyUiNode.TextNode).text)

        val err = session.invokeAction(source, "inc", null)
        assertNull(err)

        val updated = session.render(source)
        assertNull(updated.error)
        val updatedCard = updated.uiRoot as DolphyUiNode.CardNode
        assertEquals("Count: 1", (updatedCard.children[0] as DolphyUiNode.TextNode).text)
    }

    @Test
    fun jsPluginSession_blocksUnauthorizedShellCalls() {
        val manifest = DolphyPluginManifest(
            id = "js_shell_blocked",
            name = "JS Shell Blocked",
            runtime = DolphyPluginRuntimeType.JAVASCRIPT
        )
        val installed = DolphyInstalledPlugin(
            manifest = manifest,
            filePath = "/tmp/js_shell_blocked.dolphyplugin",
            sha256 = "0".repeat(64),
            sizeBytes = 64L
        )
        val session = DolphyJsPluginSession(
            context = null,
            plugin = installed,
            bridge = null,
            prefs = null,
            permissionChecker = { false }
        )
        val res = session.render("function render() { return dolphyHost.runShell('id', 'shizuku'); }")
        assertNotNull(res.error)
        assertTrue(res.error!!.contains("permission"))
    }
}
