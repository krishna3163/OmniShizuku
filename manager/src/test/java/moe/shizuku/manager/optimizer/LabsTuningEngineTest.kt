package moe.shizuku.manager.optimizer

import moe.shizuku.manager.debloater.DebloatRiskLevel
import moe.shizuku.manager.debloater.UadDatabase
import moe.shizuku.manager.labs.common.EnvironmentSnapshot
import moe.shizuku.manager.labs.common.ExecutionMode
import moe.shizuku.manager.labs.common.LabCapabilityDetector
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.OemCompatibilityGuidance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabsTuningEngineTest {

    @Test
    fun `hardware profiles use native OmniShizuku naming without third-party branding`() {
        val titles = HardwareAwareProfile.entries.map { it.title }
        assertTrue(titles.contains("Extreme Gaming"))
        assertTrue(titles.contains("Adaptive Endurance"))
        assertTrue(titles.contains("OmniShizuku Fluid"))
        assertTrue(titles.contains("Reset to Stock"))
        titles.forEach { title ->
            assertFalse(title.contains("RyTuneX", ignoreCase = true))
            assertFalse(title.contains("InstallerX", ignoreCase = true))
            assertFalse(title.contains("Axeron", ignoreCase = true))
        }
    }

    @Test
    fun `every optimization spec provides impact and drawback descriptions`() {
        val specs = DeviceOptimizations.specs()
        assertTrue(specs.isNotEmpty())
        specs.forEach { spec ->
            assertTrue("Missing expectedImpact on ${spec.id}", spec.expectedImpact.isNotBlank())
            assertTrue("Missing potentialDrawbacks on ${spec.id}", spec.potentialDrawbacks.isNotBlank())
        }
        assertTrue(specs.any { it.experimental })
    }

    @Test
    fun `computeScaledResolution preserves aspect ratio and scales cleanly`() {
        assertEquals(1080 to 2400, DeviceHardwareInfo.computeScaledResolution(1080, 2400, 100))
        assertEquals(972 to 2160, DeviceHardwareInfo.computeScaledResolution(1080, 2400, 90))
        assertEquals(918 to 2040, DeviceHardwareInfo.computeScaledResolution(1080, 2400, 85))
        assertEquals(810 to 1800, DeviceHardwareInfo.computeScaledResolution(1080, 2400, 75))
    }

    @Test
    fun `wakelock and alarm parsers extract real entries and ignore noise`() {
        val powerDump = """
            Wake Locks: size=2
              PARTIAL_WAKE_LOCK              'AudioMix' ACQ=-1s (uid=1041 pid=1200)
              FULL_WAKE_LOCK                 'WindowManager' ACQ=-500ms (uid=1000 pid=1500)
        """.trimIndent()
        val wakelocks = WakelockDrainAnalyzer.parsePowerWakelocks(powerDump)
        assertEquals(2, wakelocks.size)
        assertEquals("AudioMix", wakelocks[0].tag)
        assertEquals("PARTIAL_WAKE_LOCK", wakelocks[0].type)

        val alarmDump = """
            u0a123:com.example.chat
              +1m20s running, 42 wakeups:
                *walarm*:com.example.chat.SYNC
            u0a124:com.example.mail
              +10s running, 7 wakeups:
        """.trimIndent()
        val alarms = WakelockDrainAnalyzer.parseAlarmWakeups(alarmDump)
        assertEquals(2, alarms.size)
        assertEquals("com.example.chat", alarms[0].packageName)
        assertEquals(42, alarms[0].wakeups)

        val psDump = """
             RSS NAME
            128000 com.example.bg
              2048 init
        """.trimIndent()
        val procs = WakelockDrainAnalyzer.parseTopProcesses(psDump, emptySet())
        assertEquals(2, procs.size)
        assertEquals("com.example.bg", procs[0].processName)
        assertEquals(128000L, procs[0].detail.substringBefore(" MB").toLong() * 1024L)
    }

    @Test
    fun `dns presets cover cloudflare, adguard, quad9, google, and automatic`() {
        val presets = DnsPresetOption.entries
        assertEquals(5, presets.size)
        assertEquals("one.one.one.one", DnsPresetOption.CLOUDFLARE.hostname)
        assertEquals("dns.adguard-dns.com", DnsPresetOption.ADGUARD.hostname)
        assertEquals("dns.quad9.net", DnsPresetOption.QUAD9.hostname)
        assertEquals("dns.google", DnsPresetOption.GOOGLE.hostname)
        assertEquals(null, DnsPresetOption.STOCK.hostname)
    }

    @Test
    fun `debloat essential protection blocks critical system packages and supports json roundtrip`() {
        assertTrue(UadDatabase.isEssentialProtected("com.android.systemui"))
        assertTrue(UadDatabase.isEssentialProtected("com.android.phone"))
        assertTrue(UadDatabase.isEssentialProtected("com.android.settings"))
        assertFalse(UadDatabase.isEssentialProtected("com.example.bloatware"))

        val exported = UadDatabase.exportListJson(listOf("com.example.a", "com.example.b"))
        val imported = UadDatabase.importListJson(exported)
        assertEquals(listOf("com.example.a", "com.example.b"), imported)
        assertEquals(4, DebloatRiskLevel.entries.size)
    }

    @Test
    fun `capability detector handles shizuku states, root fallback, and api gates`() {
        val connected = EnvironmentSnapshot(
            sdkInt = 34,
            shizukuRunning = true,
            shizukuUid = 2000,
            shizukuPermissionGranted = true,
            rootAvailable = false,
            adbPort = -1,
            wirelessAdbEnabled = false,
            oemGuidance = OemCompatibilityGuidance(
                manufacturer = "Google",
                model = "Pixel",
                notes = emptyList()
            )
        )
        assertTrue(
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.FREEZER,
                env = connected,
                minSdk = 30,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            ).isAvailable
        )

        val disconnected = connected.copy(shizukuRunning = false, shizukuPermissionGranted = false)
        assertFalse(
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.FREEZER,
                env = disconnected,
                preferredModes = listOf(ExecutionMode.SHIZUKU)
            ).isAvailable
        )

        val denied = connected.copy(shizukuPermissionGranted = false)
        assertFalse(
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.FREEZER,
                env = denied,
                preferredModes = listOf(ExecutionMode.SHIZUKU)
            ).isAvailable
        )

        val rootFallback = disconnected.copy(rootAvailable = true)
        assertTrue(
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.FREEZER,
                env = rootFallback,
                preferredModes = listOf(ExecutionMode.SHIZUKU, ExecutionMode.ROOT)
            ).isAvailable
        )

        val lowApi = connected.copy(sdkInt = 28)
        assertFalse(
            LabCapabilityDetector.evaluate(
                toolId = LabToolId.FREEZER,
                env = lowApi,
                minSdk = 30,
                preferredModes = listOf(ExecutionMode.SHIZUKU)
            ).isAvailable
        )
    }
}
