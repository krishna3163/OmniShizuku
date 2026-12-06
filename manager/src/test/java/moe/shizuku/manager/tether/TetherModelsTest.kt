package moe.shizuku.manager.tether

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TetherModelsTest {

    @Test
    fun tetherStateAndOperationModelsPreserveFields() {
        val state = TetherSettingsState(
            tetherDunRequired = "0",
            entitlementCheckState = "0",
            tetherSupported = "true",
            readable = true
        )
        assertTrue(state.readable)
        assertEquals("0", state.tetherDunRequired)

        val opFail = TetherOpResult(success = false, message = "Shizuku not connected")
        assertFalse(opFail.success)
        assertEquals("Shizuku not connected", opFail.message)
    }
}
