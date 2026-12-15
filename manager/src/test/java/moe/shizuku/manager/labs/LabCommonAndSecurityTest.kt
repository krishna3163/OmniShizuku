package moe.shizuku.manager.labs

import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.freezer.FreezerProtectedPackages
import moe.shizuku.manager.utils.LogRedactor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabCommonAndSecurityTest {

    @Test
    fun validatePackageName_acceptsValidPackages() {
        assertTrue(LabOperationEngine.validatePackageName("com.example.app"))
        assertTrue(LabOperationEngine.validatePackageName("moe.shizuku.manager"))
        assertTrue(LabOperationEngine.validatePackageName("org.foo_bar.app2"))
    }

    @Test
    fun validatePackageName_rejectsInjectionAndInvalidNames() {
        assertFalse(LabOperationEngine.validatePackageName(""))
        assertFalse(LabOperationEngine.validatePackageName("com.example; rm -rf /"))
        assertFalse(LabOperationEngine.validatePackageName("com.example && id"))
        assertFalse(LabOperationEngine.validatePackageName("singleword"))
        assertFalse(LabOperationEngine.validatePackageName("../etc/passwd"))
    }

    @Test
    fun redactForLogs_masksSensitiveTokensAndPasswords() {
        val raw = "wifi password=SuperSecret123 psk=\"MyPsk999\" token=abc123xyz"
        val redacted = LogRedactor.redact(raw)
        assertFalse(redacted.contains("SuperSecret123"))
        assertFalse(redacted.contains("MyPsk999"))
        assertFalse(redacted.contains("abc123xyz"))
    }

    @Test
    fun freezerProtectedPackages_flagsCriticalSystemComponents() {
        assertTrue(FreezerProtectedPackages.isCritical("com.android.systemui"))
        assertTrue(FreezerProtectedPackages.isCritical("com.android.settings"))
        assertTrue(FreezerProtectedPackages.isCritical("com.google.android.gms"))
        assertTrue(FreezerProtectedPackages.isCritical("com.android.phone"))
        assertFalse(FreezerProtectedPackages.isCritical("com.example.usergame"))
    }
}
