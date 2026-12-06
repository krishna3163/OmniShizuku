package moe.shizuku.manager.tuner

import org.junit.Assert.assertEquals
import org.junit.Test

class ImmersivePerAppModeTest {

    @Test
    fun immersiveModesExposeExpectedAndroidPolicyControlPrefixes() {
        assertEquals("immersive.full", ImmersivePerApp.Mode.FULL.prefix)
        assertEquals("immersive.status", ImmersivePerApp.Mode.STATUS.prefix)
        assertEquals("immersive.navigation", ImmersivePerApp.Mode.NAVIGATION.prefix)
        assertEquals(3, ImmersivePerApp.Mode.entries.size)
    }
}
