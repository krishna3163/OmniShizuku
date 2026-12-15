package moe.shizuku.manager.install.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallModelsAndValidatorTest {

    @Test
    fun `toast preferences cover never, always, and important events only`() {
        val values = ToastPreference.entries
        assertEquals(3, values.size)
        assertTrue(values.contains(ToastPreference.NEVER))
        assertTrue(values.contains(ToastPreference.ALWAYS))
        assertTrue(values.contains(ToastPreference.IMPORTANT_ONLY))
        assertTrue(values.all { it.label.isNotBlank() })
    }

    @Test
    fun `install reasons and package sources expose valid android codes`() {
        assertEquals(0, InstallReasonOption.UNKNOWN.code)
        assertEquals(1, InstallReasonOption.POLICY.code)
        assertEquals(2, InstallReasonOption.DEVICE_RESTORE.code)
        assertEquals(3, InstallReasonOption.DEVICE_SETUP.code)
        assertEquals(4, InstallReasonOption.USER.code)

        assertEquals(0, PackageSourceOption.UNSPECIFIED.code)
        assertEquals(1, PackageSourceOption.OTHER.code)
        assertEquals(2, PackageSourceOption.STORE.code)
        assertEquals(3, PackageSourceOption.LOCAL_FILE.code)
        assertEquals(4, PackageSourceOption.DOWNLOADED_FILE.code)
    }

    @Test
    fun `detectSpecialPermissions flags sensitive permissions and ignores normal ones`() {
        val requested = listOf(
            "android.permission.INTERNET",
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.BIND_ACCESSIBILITY_SERVICE",
            "android.permission.CAMERA"
        )
        val notices = ApkValidator.detectSpecialPermissions(requested)
        assertEquals(3, notices.size)
        assertTrue(notices.any { it.permission == "android.permission.SYSTEM_ALERT_WINDOW" })
        assertTrue(notices.any { it.permission == "android.permission.MANAGE_EXTERNAL_STORAGE" })
        assertTrue(notices.any { it.permission == "android.permission.BIND_ACCESSIBILITY_SERVICE" })
        assertFalse(notices.any { it.permission == "android.permission.INTERNET" })
        assertTrue(notices.all { it.explanation.isNotBlank() })
    }

    @Test
    fun `compareVersions distinguishes upgrade, same, downgrade, and fresh install`() {
        assertEquals(
            VersionComparison.Status.FRESH_INSTALL,
            ApkValidator.compareVersions(100L, "1.0.0", null, null).status
        )
        assertEquals(
            VersionComparison.Status.UPGRADE,
            ApkValidator.compareVersions(200L, "2.0.0", 100L, "1.0.0").status
        )
        assertEquals(
            VersionComparison.Status.SAME_VERSION,
            ApkValidator.compareVersions(100L, "1.0.0", 100L, "1.0.0").status
        )
        assertEquals(
            VersionComparison.Status.DOWNGRADE,
            ApkValidator.compareVersions(90L, "0.9.0", 100L, "1.0.0").status
        )
    }

    @Test
    fun `detectAbiFromSplitName extracts known ABIs and ignores non-ABI splits`() {
        assertEquals("arm64-v8a", ApkValidator.detectAbiFromSplitName("split_config.arm64_v8a.apk"))
        assertEquals("armeabi-v7a", ApkValidator.detectAbiFromSplitName("config.armeabi_v7a.apk"))
        assertEquals("x86_64", ApkValidator.detectAbiFromSplitName("split_config.x86_64.apk"))
        assertEquals("x86", ApkValidator.detectAbiFromSplitName("split_config.x86.apk"))
        assertNull(ApkValidator.detectAbiFromSplitName("split_config.xxhdpi.apk"))
        assertNull(ApkValidator.detectAbiFromSplitName("base.apk"))
    }

    @Test
    fun `installer profile defaults include expected presets`() {
        val defaults = InstallerProfileStore.defaultProfiles()
        assertTrue(defaults.isNotEmpty())
        assertNotNull(defaults.firstOrNull { it.id == "default_global" })
        assertTrue(defaults.all { it.name.isNotBlank() })
    }
}
