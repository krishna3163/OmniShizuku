package moe.shizuku.manager.compat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCompatibilityHelperTest {

    @Test
    fun classifiesSupportedOemManufacturers() {
        assertEquals(OemFamily.SAMSUNG, DeviceCompatibilityHelper.classifyOem("samsung"))
        assertEquals(OemFamily.XIAOMI, DeviceCompatibilityHelper.classifyOem("Xiaomi", "Redmi"))
        assertEquals(OemFamily.XIAOMI, DeviceCompatibilityHelper.classifyOem("POCO"))
        assertEquals(OemFamily.BBK, DeviceCompatibilityHelper.classifyOem("OnePlus"))
        assertEquals(OemFamily.BBK, DeviceCompatibilityHelper.classifyOem("realme"))
        assertEquals(OemFamily.MOTOROLA, DeviceCompatibilityHelper.classifyOem("motorola"))
        assertEquals(OemFamily.GOOGLE_PIXEL, DeviceCompatibilityHelper.classifyOem("Google"))
        assertEquals(OemFamily.OTHER, DeviceCompatibilityHelper.classifyOem("Fairphone"))
    }

    @Test
    fun reportsWirelessAdbCapabilityBySdkLevel() {
        val api29 = DeviceCompatibilityHelper.inspectDevice("Google", "google", "Pixel 3a", 29)
        assertFalse(api29.wirelessAdbSupported)
        assertEquals(OemFamily.GOOGLE_PIXEL, api29.oemFamily)

        val api35 = DeviceCompatibilityHelper.inspectDevice("Xiaomi", "Redmi", "Redmi Note 13", 35)
        assertTrue(api35.wirelessAdbSupported)
        assertEquals("High", api35.backgroundRestrictionRisk)
        assertTrue(api35.recommendations.any { it.contains("Security settings", ignoreCase = true) })
    }
}
