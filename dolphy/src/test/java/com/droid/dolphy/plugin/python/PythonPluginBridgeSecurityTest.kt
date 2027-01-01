package com.droid.dolphy.plugin.python

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PythonPluginBridgeSecurityTest {

    @Test
    fun validateAndTokenizeCommand_acceptsAllowlistedSafeCommands() {
        assertEquals(listOf("getprop", "ro.build.version.release"), PythonPluginBridge.validateAndTokenizeCommand("getprop ro.build.version.release"))
        assertEquals(listOf("id"), PythonPluginBridge.validateAndTokenizeCommand("  id  "))
        assertNotNull(PythonPluginBridge.validateAndTokenizeCommand("uname -a"))
    }

    @Test
    fun validateAndTokenizeCommand_rejectsShellChainingAndSubstitution() {
        val attacks = listOf(
            "",
            "   ",
            "id; reboot",
            "id && rm -rf /",
            "id || whoami",
            "echo $(whoami)",
            "echo `id`",
            "cat /etc/passwd > /sdcard/out",
            "getprop ro.build.version.sdk\nreboot",
            "id\u0000whoami",
        )
        for (cmd in attacks) {
            assertNull("Expected rejection for: $cmd", PythonPluginBridge.validateAndTokenizeCommand(cmd))
        }
    }

    @Test
    fun validateAndTokenizeCommand_rejectsDisallowedExecutables() {
        val disallowed = listOf(
            "sh -c id",
            "bash -c id",
            "su -c id",
            "rm -rf /data/local/tmp",
            "curl https://evil.example",
            "wget https://evil.example",
            "nc 127.0.0.1 4444",
        )
        for (cmd in disallowed) {
            assertNull("Expected rejection for: $cmd", PythonPluginBridge.validateAndTokenizeCommand(cmd))
        }
    }
}
