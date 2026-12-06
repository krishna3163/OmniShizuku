package moe.shizuku.plugin.core

import moe.shizuku.common.util.PackageNameValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginCoreTest {

    @Test
    fun packageNameValidatorAcceptsValidAndRejectsShellInjection() {
        assertTrue(PackageNameValidator.isValid("com.krishna.omnishizuku"))
        assertTrue(PackageNameValidator.isValid("moe.shizuku.privileged.api"))
        assertFalse(PackageNameValidator.isValid(""))
        assertFalse(PackageNameValidator.isValid("com.example; rm -rf /"))
        assertFalse(PackageNameValidator.isValid("../com.example"))
        assertFalse(PackageNameValidator.isValid("com.example.$(id)"))
    }

    @Test
    fun shizukuShellReturnsSafeDefaultsWithoutBinder() {
        assertFalse(ShizukuShell.isReady())
        assertNull(ShizukuShell.newProcess("echo hello"))
        assertNull(ShizukuShell.run("echo hello"))
    }
}
