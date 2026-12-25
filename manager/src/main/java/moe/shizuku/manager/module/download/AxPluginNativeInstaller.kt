package moe.shizuku.manager.module.download

import android.content.pm.PackageManager
import android.os.Build
import moe.shizuku.manager.module.AxPluginInstallTransaction
import moe.shizuku.manager.module.InstallTransactionResult
import moe.shizuku.manager.module.ModuleProp
import moe.shizuku.manager.module.ModulePropParseResult
import rikka.shizuku.Shizuku
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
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
        Shizuku.pingBinder() &&
            (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED || Shizuku.getUid() >= 0)
    }.getOrDefault(false)
}

/**
 * Native in-app pre-flight validator and transactional installer for downloaded AxManager plugins.
 *
 * Enforces:
 * 1. SHA-256, expected size, and ZIP security validation via [PluginDownloadVerifier].
 * 2. Bounded `module.prop` reading and strict parsing via [ModuleProp.parseDetailed].
 * 3. `minSdk` compatibility check against the current Android SDK version.
 * 4. Shizuku binder availability (`pingBinder()`) and permission verification.
 * 5. Transactional install/update promotion with backup and rollback via [AxPluginInstallTransaction].
 */
object AxPluginNativeInstaller {

    private const val MAX_MODULE_PROP_BYTES = 64 * 1024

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
                "Missing or oversized ${ModuleProp.FILE_NAME} in plugin archive."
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
            var bestEntry: ZipEntry? = null
            var bestDepth = Int.MAX_VALUE
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val normalized = entry.name.replace('\\', '/').trimStart('/')
                if (normalized == ModuleProp.FILE_NAME || normalized.endsWith("/${ModuleProp.FILE_NAME}")) {
                    val depth = normalized.count { it == '/' }
                    if (depth < bestDepth) {
                        bestDepth = depth
                        bestEntry = entry
                        if (depth == 0) break
                    }
                }
            }
            bestEntry?.let { readBoundedUtf8(zip, it) }
        }
    }.getOrNull()

    private fun readBoundedUtf8(zip: ZipFile, entry: ZipEntry): String? {
        if (entry.size > MAX_MODULE_PROP_BYTES) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        zip.getInputStream(entry).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_MODULE_PROP_BYTES) return null
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
