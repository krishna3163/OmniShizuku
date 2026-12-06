package moe.shizuku.manager.security.safety

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ShizukuSettings
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object AppSafetyChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val apkHashCache = ConcurrentHashMap<String, String>()

    suspend fun evaluate(context: Context, ai: ApplicationInfo): AppSafetyInfo =
        withContext(Dispatchers.IO) {
            val offlineEnabled = ShizukuSettings.isSafetyOfflineEnabled()
            val installerSource = if (offlineEnabled) resolveInstallerSource(context, ai.packageName) else null
            val certSha256 = if (offlineEnabled) resolveCertSha256(context, ai.packageName) else null
            val apkSha256 = resolveApkSha256(ai)

            val vtKey = ShizukuSettings.getVirusTotalApiKey().trim()
            val pithusKey = ShizukuSettings.getPithusApiKey().trim()

            coroutineScope {
                val vtDeferred = async {
                    when {
                        !ShizukuSettings.isSafetyVirusTotalEnabled() -> SafetyCheckStatus.KeyRequired
                        vtKey.isEmpty() -> SafetyCheckStatus.KeyRequired
                        apkSha256.isNullOrBlank() -> SafetyCheckStatus.Failed("APK hash unavailable")
                        else -> lookupVirusTotal(apkSha256, vtKey)
                    }
                }
                val pithusDeferred = async {
                    when {
                        !ShizukuSettings.isSafetyPithusEnabled() -> SafetyCheckStatus.KeyRequired
                        pithusKey.isEmpty() -> SafetyCheckStatus.KeyRequired
                        apkSha256.isNullOrBlank() -> SafetyCheckStatus.Failed("APK hash unavailable")
                        else -> lookupPithus(apkSha256, pithusKey)
                    }
                }
                AppSafetyInfo(
                    installerSource = installerSource,
                    certSha256 = certSha256,
                    apkSha256 = apkSha256,
                    virusTotal = vtDeferred.await(),
                    pithus = pithusDeferred.await(),
                )
            }
        }

    internal fun resolveInstallerSource(context: Context, packageName: String): String? = runCatching {
        val pm = context.packageManager
        val installerPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(packageName)
        } ?: return@runCatching null

        val label = when (installerPkg) {
            "com.android.vending" -> "Google Play Store"
            "com.google.android.packageinstaller",
            "com.android.packageinstaller" -> "Package Installer (sideloaded)"
            "org.fdroid.fdroid",
            "org.fdroid.basic" -> "F-Droid"
            "com.amazon.venezia" -> "Amazon Appstore"
            "com.sec.android.app.samsungapps" -> "Galaxy Store"
            else -> runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(installerPkg, 0)).toString()
            }.getOrNull()
        }
        if (label.isNullOrBlank() || label == installerPkg) installerPkg else "$label ($installerPkg)"
    }.getOrNull()

    @Suppress("DEPRECATION")
    internal fun resolveCertSha256(context: Context, packageName: String): String? = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pi.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
                ?: pi.signingInfo?.signingCertificateHistory?.firstOrNull()?.toByteArray()
        } else {
            pi.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching null

        MessageDigest.getInstance("SHA-256")
            .digest(certBytes)
            .joinToString(":") { "%02X".format(it) }
    }.getOrNull()

    suspend fun evaluateFileSha256(sha256: String): Pair<SafetyCheckStatus, SafetyCheckStatus> =
        withContext(Dispatchers.IO) {
            if (sha256.isBlank()) {
                val err = SafetyCheckStatus.Failed("File hash unavailable")
                return@withContext err to err
            }
            val vtKey = ShizukuSettings.getVirusTotalApiKey().trim()
            val pithusKey = ShizukuSettings.getPithusApiKey().trim()
            coroutineScope {
                val vtDeferred = async {
                    when {
                        !ShizukuSettings.isSafetyVirusTotalEnabled() -> SafetyCheckStatus.KeyRequired
                        vtKey.isEmpty() -> SafetyCheckStatus.KeyRequired
                        else -> lookupVirusTotal(sha256, vtKey)
                    }
                }
                val pithusDeferred = async {
                    when {
                        !ShizukuSettings.isSafetyPithusEnabled() -> SafetyCheckStatus.KeyRequired
                        pithusKey.isEmpty() -> SafetyCheckStatus.KeyRequired
                        else -> lookupPithus(sha256, pithusKey)
                    }
                }
                vtDeferred.await() to pithusDeferred.await()
            }
        }

    internal fun computeFileSha256(file: File): String? {
        if (!file.isFile || !file.canRead()) return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    internal fun resolveApkSha256(ai: ApplicationInfo): String? {
        val path = ai.sourceDir ?: return null
        val file = File(path)
        if (!file.isFile || !file.canRead()) return null
        val cacheKey = "$path:${file.length()}:${file.lastModified()}"
        apkHashCache[cacheKey]?.let { return it }
        return computeFileSha256(file)?.also { apkHashCache[cacheKey] = it }
    }

    private fun lookupVirusTotal(sha256: String, apiKey: String): SafetyCheckStatus = runCatching {
        val req = Request.Builder()
            .url("https://www.virustotal.com/api/v3/files/$sha256")
            .header("x-apikey", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            parseVirusTotalResponse(resp.code, resp.body?.string().orEmpty())
        }
    }.getOrElse { SafetyCheckStatus.Failed(it.message ?: "Lookup failed") }

    internal fun parseVirusTotalResponse(code: Int, body: String): SafetyCheckStatus = when (code) {
        200 -> {
            val stats = runCatching {
                JsonParser.parseString(body).asJsonObject
                    ?.getAsJsonObject("data")
                    ?.getAsJsonObject("attributes")
                    ?.getAsJsonObject("last_analysis_stats")
            }.getOrNull()
            if (stats == null) {
                SafetyCheckStatus.Done("Report found", positive = true)
            } else {
                val malicious = stats.get("malicious")?.asInt ?: 0
                val suspicious = stats.get("suspicious")?.asInt ?: 0
                val harmless = stats.get("harmless")?.asInt ?: 0
                val undetected = stats.get("undetected")?.asInt ?: 0
                val total = (malicious + suspicious + harmless + undetected).coerceAtLeast(1)
                val flagged = malicious + suspicious
                SafetyCheckStatus.Done(
                    headline = if (flagged == 0) "Clean (0/$total detections)" else "$flagged/$total detections",
                    supporting = "Malicious: $malicious · Suspicious: $suspicious",
                    positive = flagged == 0,
                )
            }
        }
        401, 403 -> SafetyCheckStatus.Failed("Invalid VirusTotal API key (HTTP $code)")
        404 -> SafetyCheckStatus.Done("Hash not yet indexed on VirusTotal", positive = true)
        429 -> SafetyCheckStatus.Failed("VirusTotal rate limit reached")
        else -> SafetyCheckStatus.Failed("HTTP $code")
    }

    private fun lookupPithus(sha256: String, apiKey: String): SafetyCheckStatus = runCatching {
        val req = Request.Builder()
            .url("https://beta.pithus.org/api/report/$sha256")
            .header("Authorization", "Token $apiKey")
            .header("x-api-key", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            parsePithusResponse(resp.code, resp.body?.string().orEmpty(), sha256)
        }
    }.getOrElse { SafetyCheckStatus.Failed(it.message ?: "Lookup failed") }

    internal fun parsePithusResponse(code: Int, body: String, sha256: String): SafetyCheckStatus = when (code) {
        200 -> {
            val json = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
            val threat = json?.get("threat_level")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val malwareScore = json?.get("malware_score")?.takeIf { !it.isJsonNull }?.asInt ?: -1
            val flagged = threat.equals("malicious", ignoreCase = true) ||
                threat.equals("suspicious", ignoreCase = true) ||
                malwareScore > 0
            val headline = when {
                threat.isNotBlank() -> "Pithus: $threat"
                malwareScore >= 0 -> "Pithus score: $malwareScore"
                else -> "Pithus report available"
            }
            SafetyCheckStatus.Done(
                headline = headline,
                supporting = "SHA-256: ${sha256.take(16)}…",
                positive = !flagged,
            )
        }
        401, 403 -> SafetyCheckStatus.Failed("Invalid Pithus API key (HTTP $code)")
        404 -> SafetyCheckStatus.Done("Hash not indexed in Pithus", positive = true)
        429 -> SafetyCheckStatus.Failed("Pithus rate limit reached")
        else -> SafetyCheckStatus.Failed("HTTP $code")
    }
}
