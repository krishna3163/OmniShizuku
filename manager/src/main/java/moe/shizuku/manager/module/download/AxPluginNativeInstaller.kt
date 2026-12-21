package moe.shizuku.manager.module.download

import android.content.pm.PackageManager
import android.os.Build
import moe.shizuku.manager.module.AxPluginInstallTransaction
import moe.shizuku.manager.module.InstallTransactionResult
import moe.shizuku.manager.module.ModuleProp
import moe.shizuku.manager.module.ModulePropParseResult
import rikka.shizuku.Shizuku
import java.io.File
import java.util.zip.ZipFile

/**
 * Result of pre-flight verification before asking the user to confirm plugin installation.
 */
sealed class PluginInstallPreflightResult {
    data class ReadyToConfirm(
        val packageFile: File,
        val moduleProp: ModuleProp,
        val sha256: String,
        val sizeBytes: Long,
        val requiresShizuku: Boolean,
        val warnings: List<String> = emptyList()
    ) : PluginInstallPreflightResult()

    data class ShizukuUnavailable(val message: String) : PluginInstallPreflightResult()
    data class PermissionDenied(val message: String) : PluginInstallPreflightResult()
    data class IncompatibleAndroidVersion(val requiredSdk: Int, val currentSdk: Int) : PluginInstallPreflightResult()
    data class InvalidPackage(val reason: String) : PluginInstallPreflightResult()
}

/**
 * Abstraction for Shizuku runtime availability and permission state so pre-flight logic is
 * testable on pure JVM without mocking static binder calls.
 */
interface ShizukuAccessChecker {
    fun isShizukuAvailable(): Boolean
    fun hasPermission(): Boolean
}

object DefaultShizukuAccessChecker : ShizukuAccessChecker {
    override fun isShizukuAvailable(): Boolean = runCatching {
        Shizuku.getBinder() != null && Shizuku.pingBinder()
    }.getOrDefault(false)

    override fun hasPermission(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
}

/**
 * Native in-app pre-flight validator and transactional installer for downloaded AxManager plugins.
 *
 * Enforces:
 * 1. SHA-256, expected size, and ZIP security validation via [PluginDownloadVerifier].
 * 2. Strict `module.prop` parsing via [ModuleProp.parseDetailed].
 * 3. `minSdk` compatibility check against the current Android SDK version.
 * 4. Shizuku binder availability (`pingBinder()`) and permission verification.
 * 5. Transactional install/update promotion with backup and rollback via [AxPluginInstallTransaction].
 */
object AxPluginNativeInstaller {

    fun preflight(
        packageFile: File,
        expectedSha256: String? = null,
        expectedSize: Long = -1L,
        currentSdk: Int = Build.VERSION.SDK_INT,
        shizukuChecker: ShizukuAccessChecker = DefaultShizukuAccessChecker
    ): PluginInstallPreflightResult {
        val verification = PluginDownloadVerifier.verifyPackage(
            tempFile = packageFile,
            expectedSize = expectedSize,
            expectedSha256 = expectedSha256
        )
        val verified = when (verification) {
            is PackageVerificationResult.Verified -> verification
            is PackageVerificationResult.Invalid ->
                return PluginInstallPreflightResult.InvalidPackage(verification.reason)
        }

        val modulePropRaw = readModulePropFromZip(packageFile)
            ?: return PluginInstallPreflightResult.InvalidPackage(
                "Missing ${ModuleProp.FILE_NAME} at the root of the plugin archive."
            )

        val prop = when (val parsed = ModuleProp.parseDetailed(modulePropRaw)) {
            is ModulePropParseResult.Valid -> parsed.prop
            is ModulePropParseResult.Invalid ->
                return PluginInstallPreflightResult.InvalidPackage(parsed.reason)
        }

        val requiredSdk = prop.minSdk
        if (requiredSdk != null && currentSdk < requiredSdk) {
            return PluginInstallPreflightResult.IncompatibleAndroidVersion(
                requiredSdk = requiredSdk,
                currentSdk = currentSdk
            )
        }

        if (!shizukuChecker.isShizukuAvailable()) {
            return PluginInstallPreflightResult.ShizukuUnavailable(
                "Shizuku service is not running. Start Shizuku and retry installation."
            )
        }
        if (!shizukuChecker.hasPermission()) {
            return PluginInstallPreflightResult.PermissionDenied(
                "Shizuku permission has not been granted to OmniShizuku. Grant permission and retry."
            )
        }

        val warnings = buildList {
            if (prop.usesShellBridge) {
                add("This plugin requests the shell bridge API to execute shell commands.")
            }
            if (expectedSha256.isNullOrBlank()) {
                add("No upstream SHA-256 checksum was provided; archive integrity and ZIP security were verified locally.")
            }
        }

        return PluginInstallPreflightResult.ReadyToConfirm(
            packageFile = packageFile,
            moduleProp = prop,
            sha256 = verified.sha256,
            sizeBytes = verified.sizeBytes,
            requiresShizuku = true,
            warnings = warnings
        )
    }

    /**
     * Promotes a verified [stagingDir] into [targetDir] using [AxPluginInstallTransaction]
     * so failed updates never destroy the previous working plugin installation.
     */
    fun commitStagingWithRollback(
        modulesRoot: File,
        moduleId: String,
        stagingDir: File
    ): InstallTransactionResult {
        val targetDir = File(modulesRoot, moduleId)
        val backupDir = File(modulesRoot, ".$moduleId${AxPluginInstallTransaction.BACKUP_SUFFIX}")
        return AxPluginInstallTransaction.promoteWithRollback(
            targetDir = targetDir,
            stagingDir = stagingDir,
            backupDir = backupDir
        )
    }

    internal fun readModulePropFromZip(zipFile: File): String? = runCatching {
        ZipFile(zipFile).use { zip ->
            val direct = zip.getEntry(ModuleProp.FILE_NAME)
            if (direct != null && !direct.isDirectory) {
                return@use zip.getInputStream(direct).bufferedReader(Charsets.UTF_8).readText()
            }
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val normalized = entry.name.replace('\\', '/').trimStart('/')
                if (normalized.endsWith("/${ModuleProp.FILE_NAME}") && normalized.count { it == '/' } == 1) {
                    return@use zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
                }
            }
            null
        }
    }.getOrNull()
}
