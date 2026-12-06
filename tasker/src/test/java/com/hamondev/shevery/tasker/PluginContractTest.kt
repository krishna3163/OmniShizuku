package com.hamondev.shevery.tasker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginContractTest {

    @Test
    fun commandFromResolvesAllValidCommandsAndRejectsUnknown() {
        assertEquals(Command.START, Command.from("start"))
        assertEquals(Command.STOP, Command.from("stop"))
        assertEquals(Command.RESTART, Command.from("restart"))
        assertEquals(Command.TOGGLE, Command.from("toggle"))
        assertNull(Command.from("unknown"))
        assertNull(Command.from(null))
    }

    @Test
    fun contractExposesOmniShizukuAndLegacyActionNames() {
        assertEquals("com.krishna.omnishizuku", PluginContract.MANAGER_PACKAGE)
        assertEquals("com.krishna.omnishizuku.action.START_SERVER", PluginContract.ACTION_DIRECT_START)
        assertEquals("com.hamondev.shevery.action.START_SERVER", PluginContract.ACTION_LEGACY_DIRECT_START)
        assertEquals(16, PluginContract.RESULT_CONDITION_SATISFIED)
        assertEquals(17, PluginContract.RESULT_CONDITION_UNSATISFIED)
    }
}
