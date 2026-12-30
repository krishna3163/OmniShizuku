package moe.shizuku.manager.launchercontext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastTouchTest {

    private fun panel(x: Int, y: Int) = """
        add device 1: /dev/input/event0
          name:     "gpio-keys"
          events:
            KEY (0001): 0072  0073  0074
        add device 2: /dev/input/event3
          name:     "touchscreen"
          events:
            KEY (0001): 014a
            ABS (0003): 0000  : value $x, min 0, max 1000, fuzz 0, flat 0, resolution 0
                        0001  : value $y, min 0, max 2000, fuzz 0, flat 0, resolution 0
                        002f  : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                        0035  : value 0, min 0, max 1000, fuzz 0, flat 0, resolution 0
                        0036  : value 0, min 0, max 2000, fuzz 0, flat 0, resolution 0
    """.trimIndent()

    @Test
    fun readsTheTouchscreenPosition() {
        assertEquals(0.25f to 0.75f, LastTouch.parse(panel(250, 1500)))
    }

    @Test
    fun ignoresAPanelWithoutAValue() {
        assertNull(LastTouch.parse(panel(0, 0)))
        assertNull(LastTouch.parse(""))
    }

    @Test
    fun followsTheDisplayRotation() {
        val point = 0.25f to 0.75f
        assertEquals(point, LastTouch.rotate(point, 0))
        assertEquals(0.75f to 0.75f, LastTouch.rotate(point, 1))
        assertEquals(0.75f to 0.25f, LastTouch.rotate(point, 2))
        assertEquals(0.25f to 0.25f, LastTouch.rotate(point, 3))
    }
}
