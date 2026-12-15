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
    val minSdkUnsupported: Boolean,
    val lowTargetSdkNeedsBypass: Boolean,
    val warnings: List<String>
)

object ApkValidator {

    suspend fun inspect(
        context: Context,
        localFile: File,
        packageName: String?,
        apkVersionCode: Long?,
        minSdk: Int?,
        targetSdk: Int?
    ): ApkValidationReport = withContext(Dispatchers.IO) {
        val sizeBytes = runCatching { localFile.length() }.getOrDefault(0L)
        val abis = extractAbis(localFile)
        val supported = Build.SUPPORTED_ABIS.toSet()
        val abiCompatible = abis.isEmpty() || abis.any { it in supported }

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

        val isDowngrade = apkVersionCode != null &&
            installedVersionCode != null &&
            apkVersionCode < installedVersionCode

        val minSdkUnsupported = minSdk != null && minSdk > Build.VERSION.SDK_INT
        val lowTargetSdkNeedsBypass = Build.VERSION.SDK_INT >= 34 &&
            targetSdk != null &&
            targetSdk in 1 until 23

        val warnings = buildList {
            if (!abiCompatible) {
                add("ABI mismatch: APK carries ${abis.joinToString()} while device supports ${supported.joinToString()}.")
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
            minSdkUnsupported = minSdkUnsupported,
            lowTargetSdkNeedsBypass = lowTargetSdkNeedsBypass,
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
