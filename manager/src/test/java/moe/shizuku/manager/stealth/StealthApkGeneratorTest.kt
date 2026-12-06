package moe.shizuku.manager.stealth

import moe.shizuku.manager.utils.PackageNameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StealthApkGeneratorTest {

    @Test
    fun randomPackageMatchesTemplateLengthAndValidPackageGrammar() {
        val samples = (1..200).map { StealthApkGenerator.randomPackage() }
        for (pkg in samples) {
            assertEquals(StealthApkGenerator.DEFAULT_PACKAGE.length, pkg.length)
            assertTrue("Expected 'com.' prefix for $pkg", pkg.startsWith("com."))
            assertTrue("Invalid package name generated: $pkg", PackageNameValidator.isValid(pkg))
        }
        assertTrue("Expected high entropy across generated package names", samples.toSet().size > 190)
    }
}
