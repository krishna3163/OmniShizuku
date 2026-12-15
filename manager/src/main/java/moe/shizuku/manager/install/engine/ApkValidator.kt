package moe.shizuku.manager.install.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.android.apksig.ApkVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

enum class VersionComparison(val label: String) {
    NEW_INSTALL("New install"),
    UPGRADE("Upgrade"),
    REINSTALL("Same version (reinstall)"),
    DOWNGRADE("Downgrade")
}

data class SpecialPermissionNotice(
    val permission: String,
    val title: String,
    val explanation: String
)

data class SplitApkEntry(
    val entryName: String,
    val displayName: String,
    val sizeBytes: Long,
    val isBase: Boolean,
    val abiHint: String?,
    val compatible: Boolean
)

data class ApkValidationReport(
    val fileSizeBytes: Long,
    val abis: List<String>,
    val abiCompatible: Boolean,
    val signingVerified: Boolean,
    val signerSha256: String?,
    val installedSignerSha256: String?,
    val signatureSchemes: List<String>,
    val signatureMismatch: Boolean,
    val unknownSignature: Boolean,
    val isDowngrade: Boolean,
    val versionComparison: VersionComparison,
    val minSdkUnsupported: Boolean,
    val lowTargetSdkNeedsBypass: Boolean,
    val specialPermissions: List<SpecialPermissionNotice>,
    val splitEntries: List<SplitApkEntry>,
    val warnings: List<String>
)

object ApkValidator {

    private val SPECIAL_PERMISSIONS: Map<String, Pair<String, String>> = mapOf(
        "android.permission.SYSTEM_ALERT_WINDOW" to (
            "Display over other apps" to "Special app-ops permission; cannot be silently granted with -g and requires manual approval in Settings."
            ),
        "android.permission.WRITE_SETTINGS" to (
            "Modify system settings" to "Special app-ops permission; requires manual approval in System Settings."
            ),
        "android.permission.MANAGE_EXTERNAL_STORAGE" to (
            "All files access" to "Special storage permission; requires manual user approval in Settings."
            ),
        "android.permission.REQUEST_INSTALL_PACKAGES" to (
            "Install unknown apps" to "Special install-packages permission; requires manual user approval."
            ),
        "android.permission.PACKAGE_USAGE_STATS" to (
            "Usage access" to "Special app-ops permission; requires manual approval in Usage Access settings."
            ),
        "android.permission.BIND_ACCESSIBILITY_SERVICE" to (
            "Accessibility service" to "Restricted service binding; requires explicit user activation in Accessibility Settings."
            ),
        "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" to (
            "Notification access" to "Restricted listener; requires explicit user activation in Notification Access."
            ),
        "android.permission.SCHEDULE_EXACT_ALARM" to (
            "Alarms & reminders" to "Special alarm permission on Android 12+; may require manual approval."
            ),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to (
            "Background location" to "Requires explicit 'Allow all the time' approval by the user."
            )
    )

    fun detectSpecialPermissions(requestedPermissions: List<String>): List<SpecialPermissionNotice> =
        requestedPermissions.distinct().mapNotNull { perm ->
            SPECIAL_PERMISSIONS[perm]?.let { (title, explanation) ->
                SpecialPermissionNotice(permission = perm, title = title, explanation = explanation)
            }
        }

    fun compareVersions(apkVersionCode: Long?, installedVersionCode: Long?): VersionComparison = when {
        installedVersionCode == null -> VersionComparison.NEW_INSTALL
        apkVersionCode == null -> VersionComparison.REINSTALL
        apkVersionCode > installedVersionCode -> VersionComparison.UPGRADE
        apkVersionCode < installedVersionCode -> VersionComparison.DOWNGRADE
        else -> VersionComparison.REINSTALL
    }

    fun inspectSplitArchive(
        archiveFile: File,
        supportedAbis: Set<String> = Build.SUPPORTED_ABIS.toSet()
    ): List<SplitApkEntry> {
        if (!archiveFile.isFile) return emptyList()
        val ext = archiveFile.extension.lowercase()
        if (ext !in setOf("apks", "xapk", "apkm")) return emptyList()
        return runCatching {
            ZipFile(archiveFile).use { zip ->
                zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                    .map { entry ->
                        val name = entry.name.substringAfterLast('/')
                        val isBase = name.equals("base.apk", ignoreCase = true) ||
                            !name.startsWith("split", ignoreCase = true) && !name.startsWith("config", ignoreCase = true)
                        val abiHint = detectAbiFromSplitName(name)
                        val compatible = abiHint == null || abiHint in supportedAbis
                        SplitApkEntry(
                            entryName = entry.name,
                            displayName = name,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            isBase = isBase,
                            abiHint = abiHint,
                            compatible = compatible
                        )
                    }
                    .sortedWith(compareByDescending<SplitApkEntry> { it.isBase }.thenBy { it.displayName })
                    .toList()
            }
        }.getOrDefault(emptyList())
    }

    internal fun detectAbiFromSplitName(fileName: String): String? {
        val lower = fileName.lowercase()
        return when {
            "arm64_v8a" in lower || "arm64-v8a" in lower -> "arm64-v8a"
            "armeabi_v7a" in lower || "armeabi-v7a" in lower -> "armeabi-v7a"
            "x86_64" in lower -> "x86_64"
            "x86" in lower -> "x86"
            else -> null
        }
    }

    suspend fun inspect(
        context: Context,
        localFile: File,
        packageName: String?,
        apkVersionCode: Long?,
        minSdk: Int?,
        targetSdk: Int?,
        requestedPermissions: List<String> = emptyList()
    ): ApkValidationReport = withContext(Dispatchers.IO) {
        val sizeBytes = runCatching { localFile.length() }.getOrDefault(0L)
        val abis = extractAbis(localFile)
        val supported = Build.SUPPORTED_ABIS.toSet()
        val abiCompatible = abis.isEmpty() || abis.any { it in supported }
        val splitEntries = inspectSplitArchive(localFile, supported)

        var signingVerified = false
        var signerSha: String? = null
        val schemes = mutableListOf<String>()
        if (localFile.isFile && localFile.extension.equals("apk", ignoreCase = true)) {
            runCatching {
                val verification = ApkVerifier.Builder(localFile).build().verify()
                signingVerified = verification.isVerified
                if (verification.isVerifiedUsingV1Scheme) schemes += "v1"
                if (verification.isVerifiedUsingV2Scheme) schemes += "v2"
                if (verification.isVerifiedUsingV3Scheme) schemes += "v3"
                if (verification.isVerifiedUsingV31Scheme) schemes += "v3.1"
                val cert = verification.signerCertificates.firstOrNull()
                if (cert != null) {
                    signerSha = sha256Hex(cert.encoded)
                }
            }
        }

        val installedInfo = if (!packageName.isNullOrBlank()) {
            readInstalledMeta(context, packageName)
        } else null

        val installedSha = installedInfo?.first
        val installedVersionCode = installedInfo?.second

        val signatureMismatch = !signerSha.isNullOrBlank() &&
            !installedSha.isNullOrBlank() &&
            !signerSha.equals(installedSha, ignoreCase = true)

        val unknownSignature = localFile.extension.equals("apk", ignoreCase = true) &&
            (!signingVerified || signerSha.isNullOrBlank())

        val versionComparison = compareVersions(apkVersionCode, installedVersionCode)
        val isDowngrade = versionComparison == VersionComparison.DOWNGRADE

        val minSdkUnsupported = minSdk != null && minSdk > Build.VERSION.SDK_INT
        val lowTargetSdkNeedsBypass = Build.VERSION.SDK_INT >= 34 &&
            targetSdk != null &&
            targetSdk in 1 until 23

        val specialPerms = detectSpecialPermissions(requestedPermissions)

        val warnings = buildList {
            if (!abiCompatible) {
                add("ABI mismatch: APK carries ${abis.joinToString()} while device supports ${supported.joinToString()}.")
            }
            if (splitEntries.any { !it.compatible }) {
                add("Split archive contains ABI splits for other architectures; incompatible splits can be deselected.")
            }
            if (signatureMismatch) {
                add("Signature mismatch against currently installed version of $packageName.")
            }
            if (unknownSignature) {
                add("APK signature could not be cryptographically verified or is missing.")
            }
            if (isDowngrade) {
                add("Version downgrade detected (new $apkVersionCode < installed $installedVersionCode).")
            }
            if (minSdkUnsupported) {
                add("Requires Android API $minSdk (device is API ${Build.VERSION.SDK_INT}).")
            }
            if (lowTargetSdkNeedsBypass) {
                add("Targets API $targetSdk (<23); Android 14+ requires Bypass Low Target SDK Block.")
            }
            if (specialPerms.isNotEmpty()) {
                add("Requests ${specialPerms.size} special permission(s) that require manual user approval.")
            }
        }

        ApkValidationReport(
            fileSizeBytes = sizeBytes,
            abis = abis,
            abiCompatible = abiCompatible,
            signingVerified = signingVerified,
            signerSha256 = signerSha,
            installedSignerSha256 = installedSha,
            signatureSchemes = schemes,
            signatureMismatch = signatureMismatch,
            unknownSignature = unknownSignature,
            isDowngrade = isDowngrade,
            versionComparison = versionComparison,
            minSdkUnsupported = minSdkUnsupported,
            lowTargetSdkNeedsBypass = lowTargetSdkNeedsBypass,
            specialPermissions = specialPerms,
            splitEntries = splitEntries,
            warnings = warnings
        )
    }

    internal fun extractAbis(file: File): List<String> {
        if (!file.isFile) return emptyList()
        return runCatching {
            ZipFile(file).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("lib/") && it.count { ch -> ch == '/' } >= 2 }
                    .map { it.removePrefix("lib/").substringBefore('/') }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                    .toList()
            }
        }.getOrDefault(emptyList())
    }

    private fun readInstalledMeta(context: Context, packageName: String): Pair<String?, Long?>? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val pi = runCatching { pm.getPackageInfo(packageName, flags) }.getOrNull() ?: return null
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pi.versionCode.toLong()
        }
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                ?: pi.signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pi.signatures?.firstOrNull()?.toByteArray()
        }
        val sha = sigBytes?.let(::sha256Hex)
        return sha to versionCode
    }

    internal fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
