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
}
