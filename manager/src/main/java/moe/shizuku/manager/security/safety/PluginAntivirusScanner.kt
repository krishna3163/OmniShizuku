package moe.shizuku.manager.security.safety

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

enum class ThreatSeverity(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical"),
}

enum class AntivirusVerdict {
    CLEAN,
    SUSPICIOUS,
    MALICIOUS,
}

data class AntivirusFinding(
    val severity: ThreatSeverity,
    val category: String,
    val location: String,
    val detail: String,
)

data class PluginScanReport(
    val targetName: String,
    val filePath: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val entriesScanned: Int,
    val verdict: AntivirusVerdict,
    val findings: List<AntivirusFinding>,
    val virusTotal: SafetyCheckStatus = SafetyCheckStatus.KeyRequired,
    val pithus: SafetyCheckStatus = SafetyCheckStatus.KeyRequired,
    val signerSha256: String? = null,
    val isApk: Boolean = false,
)

/**
 * Built-in hybrid Antivirus scanner for Labs plugins (`.zip` modules and `.apk` apps)
 * downloaded from any source (Labs Store, GitHub, direct URL, or local storage).
 *
 * Combines:
 * 1. Offline archive integrity & Zip-Slip / zip-bomb guard.
 * 2. Deep script, WebUI JS, ELF binary, APK manifest permission, and DEX payload heuristics.
 * 3. SHA-256 cloud antivirus checks via [AppSafetyChecker] (VirusTotal & Pithus when configured).
 */
object PluginAntivirusScanner {

    private const val MAX_ARCHIVE_ENTRIES = 4096
    private const val MAX_TEXT_SCAN_BYTES = 1024 * 1024L
    private const val MAX_DEX_SCAN_BYTES = 12 * 1024 * 1024L
    private const val MAX_TOTAL_SCAN_BYTES = 64 * 1024 * 1024L

    private class BoundedReadResult(
        val bytes: ByteArray,
        val truncated: Boolean,
    )

    private data class ScriptRule(
        val severity: ThreatSeverity,
        val category: String,
        val regex: Regex,
        val detail: String,
    )

    private val scriptRules = listOf(
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "Destructive Command",
            Regex("(?i)\\brm\\s+-[rf]*r[rf]*\\s+/(?:$|\\s|[;|&]|(?:system|data|sdcard|vendor|product|storage)(?:/\\*?)?(?:$|\\s|[;|&]))"),
            "Attempts recursive filesystem wipe from root or critical partition",
        ),
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "Partition Tampering",
            Regex("(?i)\\b(mkfs\\.|flash_image|dd\\s+[^\\n]*\\bof=/dev/|reboot\\s+(bootloader|recovery|fastboot|edl))\\b"),
            "Formats/writes raw block devices or triggers low-level flash/recovery reboot",
        ),
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "Remote Code Execution",
            Regex("(?i)(curl|wget|fetch|busybox\\s+wget)\\b[^\\n|]*\\|\\s*(sh|ash|bash)\\b"),
            "Downloads and executes an unverified remote shell payload",
        ),
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "Obfuscated Shell Payload",
            Regex("(?i)base64\\s+(-d|--decode)\\b[^\\n|]*\\|\\s*(sh|ash|bash|eval)\\b"),
            "Decodes hidden base64 shell instructions at runtime",
        ),
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "Reverse Shell",
            Regex("(?i)(/dev/tcp/|nc\\s+[^\\n]*-e\\b|ncat\\s+[^\\n]*-e\\b|mkfifo\\s+/tmp/)"),
            "Contains reverse-shell socket command",
        ),
        ScriptRule(
            ThreatSeverity.CRITICAL,
            "System / ADB Lockout",
            Regex("(?i)(/data/system/locksettings\\.db|/data/misc/adb/adb_keys|pm\\s+uninstall[^\\n]*com\\.android\\.(settings|packageinstaller))"),
            "Modifies lockscreen/ADB trust keys or removes core Android components",
        ),
        ScriptRule(
            ThreatSeverity.HIGH,
            "Sensitive Data Access",
            Regex("(?i)(content://sms|content://call_log|content://contacts|/sdcard/DCIM|/storage/emulated/0/DCIM)"),
            "Accesses personal SMS, call logs, contacts, or camera photos",
        ),
        ScriptRule(
            ThreatSeverity.HIGH,
            "Crypto Miner / C2 Signature",
            Regex("(?i)(stratum\\+tcp://|xmrig|coinhive)"),
            "Matches cryptocurrency mining pool or payload signature",
        ),
        ScriptRule(
            ThreatSeverity.LOW,
            "Root / Magisk Compatibility Check",
            Regex("(?i)(^|\\s)(su\\s+-c|/data/adb)\\b"),
            "References root (`su`) or `/data/adb` compatibility path",
        ),
        ScriptRule(
            ThreatSeverity.MEDIUM,
            "Package Removal",
            Regex("(?i)\\bpm\\s+uninstall\\b"),
            "Runs `pm uninstall` on Android packages",
        ),
        ScriptRule(
            ThreatSeverity.MEDIUM,
            "Cleartext Network",
            Regex("(?i)http://(?!127\\.0\\.0\\.1|localhost|module\\.local)"),
            "Connects over unencrypted HTTP",
        ),
        ScriptRule(
            ThreatSeverity.MEDIUM,
            "Dynamic JS Evaluation",
            Regex("(?i)\\b(eval\\s*\\(|new\\s+Function\\s*\\()"),
            "Uses dynamic JavaScript evaluation (`eval` / `Function`)",
        ),
    )

    private val suspiciousApkStrings = listOf(
        Triple(ThreatSeverity.HIGH, "Dynamic Code Loading", "dalvik/system/InMemoryDexClassLoader"),
        Triple(ThreatSeverity.MEDIUM, "Dynamic DEX Loader", "dalvik/system/DexClassLoader"),
        Triple(ThreatSeverity.HIGH, "Crypto Miner", "stratum+tcp://"),
        Triple(ThreatSeverity.CRITICAL, "Reverse Shell", "/dev/tcp/"),
        Triple(ThreatSeverity.CRITICAL, "Shell RCE", "curl ") // matched only alongside pipe in text scan if needed
    )

    private val spywarePermissions = listOf(
        "android.permission.BIND_ACCESSIBILITY_SERVICE",
        "android.permission.BIND_DEVICE_ADMIN",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.SEND_SMS",
        "android.permission.READ_CALL_LOG",
        "android.permission.PROCESS_OUTGOING_CALLS",
    )

    private val textExtensions = setOf(
        ".sh", ".prop", ".html", ".htm", ".js", ".mjs", ".css",
        ".json", ".xml", ".txt", ".md", ".py", ".yml", ".yaml",
    )

    /**
     * Copies [uri] into a temporary file under `cacheDir/av_scan/` for inspection before installing.
     */
    suspend fun stageUriToCache(context: Context, uri: Uri, defaultName: String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val scanDir = File(context.cacheDir, "av_scan").apply { mkdirs() }
                val safeName = defaultName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val outFile = File(scanDir, "${System.currentTimeMillis()}_$safeName")
                val input = if (uri.scheme.equals("file", ignoreCase = true)) {
                    uri.path?.let { File(it).takeIf(File::isFile)?.inputStream() }
                } else {
                    context.contentResolver.openInputStream(uri)
                } ?: return@runCatching null

                input.use { src ->
                    outFile.outputStream().use { dst -> src.copyTo(dst) }
                }
                outFile
            }.getOrNull()
        }

    /**
     * Runs full offline + cloud Antivirus scan on [file] (`.zip` or `.apk`).
     */
    suspend fun scanFile(context: Context, file: File): PluginScanReport =
        withContext(Dispatchers.IO) {
            val offlineReport = scanArchiveFileOffline(context, file)
            val (vtStatus, pithusStatus) = AppSafetyChecker.evaluateFileSha256(offlineReport.sha256)
            val finalVerdict = computeVerdict(
                findings = offlineReport.findings,
                virusTotal = vtStatus,
                pithus = pithusStatus,
            )
            offlineReport.copy(
                verdict = finalVerdict,
                virusTotal = vtStatus,
                pithus = pithusStatus,
            )
        }

    /**
     * Synchronous offline-only archive check for engine-level guards (such as [moe.shizuku.manager.module.AdbModuleManager]).
     */
    fun scanFileSync(context: Context?, file: File): PluginScanReport =
        scanArchiveFileOffline(context, file)

    internal fun scanArchiveFileOffline(context: Context?, file: File): PluginScanReport {
        val findings = mutableListOf<AntivirusFinding>()
        val isApk = file.name.endsWith(".apk", ignoreCase = true)
        val sha256 = AppSafetyChecker.computeFileSha256(file)
            ?: computeSha256Fallback(file)
        var entriesScanned = 0

        if (!file.isFile || !file.canRead() || file.length() == 0L) {
            findings += AntivirusFinding(
                ThreatSeverity.HIGH,
                "Unreadable File",
                file.name,
                "Archive is missing, empty, or cannot be read.",
            )
            return PluginScanReport(
                targetName = file.name,
                filePath = file.absolutePath,
                sha256 = sha256,
                fileSizeBytes = file.length(),
                entriesScanned = 0,
                verdict = AntivirusVerdict.SUSPICIOUS,
                findings = findings,
                isApk = isApk,
            )
        }

        val apkDeclaredPermissions = LinkedHashSet<String>()
        var hasDex = false
        var hasModuleProp = false
        var totalBytesRead = 0L

        runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entriesScanned++
                    if (entriesScanned > MAX_ARCHIVE_ENTRIES) {
                        findings += AntivirusFinding(
                            ThreatSeverity.HIGH,
                            "Archive Anomaly",
                            file.name,
                            "Archive contains more than $MAX_ARCHIVE_ENTRIES entries (possible zip bomb).",
                        )
                        break
                    }

                    val rawName = entry.name
                    val normalized = rawName.replace('\\', '/')
                    if (normalized.startsWith("/") || normalized.contains('\u0000') ||
                        normalized.split('/').any { it == ".." }
                    ) {
                        findings += AntivirusFinding(
                            ThreatSeverity.CRITICAL,
                            "Zip-Slip Path Traversal",
                            rawName,
                            "Malicious archive entry attempts to write outside its target directory.",
                        )
                        continue
                    }
                    if (entry.isDirectory) continue

                    val lower = normalized.lowercase(Locale.ROOT)
                    if (lower.endsWith("module.prop")) hasModuleProp = true
                    if (lower.endsWith(".dex")) hasDex = true

                    if (entry.size > 64L * 1024L * 1024L) {
                        findings += AntivirusFinding(
                            ThreatSeverity.HIGH,
                            "Oversized Entry",
                            rawName,
                            "Entry size (${entry.size} bytes) exceeds safe extraction threshold.",
                        )
                        continue
                    }

                    // Unexpected native ELF executables inside module ZIP or APK assets/raw.
                    // Never trust entry.size alone (-1L streaming entries or spoofed zip-bomb sizes):
                    // always stream through readBoundedEntryBytes with a cumulative cap.
                    val expectElf = (isApk && lower.startsWith("lib/") && lower.endsWith(".so")) ||
                        (!isApk && isExpectedModuleBinaryPath(lower))
                    val remainingBudget = (MAX_TOTAL_SCAN_BYTES - totalBytesRead).coerceAtLeast(0L)
                    if (remainingBudget == 0L) {
                        findings += AntivirusFinding(
                            ThreatSeverity.HIGH,
                            "Archive Anomaly",
                            file.name,
                            "Cumulative decompressed payload exceeds $MAX_TOTAL_SCAN_BYTES bytes (possible zip bomb).",
                        )
                        break
                    }

                    when {
                        isApk && lower == "androidmanifest.xml" -> {
                            val cap = minOf(MAX_TEXT_SCAN_BYTES, remainingBudget)
                            val read = zip.getInputStream(entry).use { readBoundedEntryBytes(it, cap) }
                            totalBytesRead += read.bytes.size
                            if (read.truncated) {
                                findings += AntivirusFinding(
                                    ThreatSeverity.HIGH,
                                    "Oversized Manifest",
                                    rawName,
                                    "AndroidManifest.xml exceeded $MAX_TEXT_SCAN_BYTES bytes.",
                                )
                            } else {
                                scanBinaryManifest(read.bytes, apkDeclaredPermissions, findings)
                            }
                        }

                        isApk && lower.startsWith("classes") && lower.endsWith(".dex") -> {
                            val cap = minOf(MAX_DEX_SCAN_BYTES, remainingBudget)
                            val read = zip.getInputStream(entry).use { readBoundedEntryBytes(it, cap) }
                            totalBytesRead += read.bytes.size
                            if (read.truncated) {
                                findings += AntivirusFinding(
                                    ThreatSeverity.MEDIUM,
                                    "Oversized DEX Entry",
                                    rawName,
                                    "DEX entry exceeded $MAX_DEX_SCAN_BYTES-byte scan window.",
                                )
                            }
                            if (read.bytes.isNotEmpty()) {
                                val ascii = extractPrintableStrings(read.bytes)
                                scanApkDexText(rawName, ascii, findings)
                            }
                        }

                        !expectElf && isTextEntry(lower) -> {
                            val cap = minOf(MAX_TEXT_SCAN_BYTES, remainingBudget)
                            val read = zip.getInputStream(entry).use { readBoundedEntryBytes(it, cap) }
                            totalBytesRead += read.bytes.size
                            if (read.truncated) {
                                val isWebAsset = !isApk && (lower.startsWith("webroot/") || lower.endsWith(".js") || lower.endsWith(".json") || lower.endsWith(".css"))
                                findings += AntivirusFinding(
                                    if (isWebAsset) ThreatSeverity.LOW else ThreatSeverity.HIGH,
                                    "Oversized Entry",
                                    rawName,
                                    "Text/script entry exceeded scan window ($MAX_TEXT_SCAN_BYTES bytes).",
                                )
                            }
                            if (hasElfMagic(read.bytes)) {
                                findings += AntivirusFinding(
                                    ThreatSeverity.HIGH,
                                    "Hidden Native Executable",
                                    rawName,
                                    "Contains native ELF binary disguised with a text/script extension.",
                                )
                            } else {
                                val text = read.bytes.toString(StandardCharsets.UTF_8)
                                scanText(rawName, text, findings)
                            }
                        }

                        !expectElf -> {
                            val headerCap = minOf(1024L, remainingBudget)
                            val read = zip.getInputStream(entry).use { readBoundedEntryBytes(it, headerCap) }
                            totalBytesRead += read.bytes.size
                            if (hasElfMagic(read.bytes)) {
                                findings += AntivirusFinding(
                                    ThreatSeverity.HIGH,
                                    "Hidden Native Executable",
                                    rawName,
                                    if (isApk) {
                                        "Contains native ELF binary outside standard APK `lib/` directory."
                                    } else {
                                        "Contains native ELF binary outside standard module binary directories."
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure { err ->
            findings += AntivirusFinding(
                ThreatSeverity.HIGH,
                "Corrupt Archive",
                file.name,
                err.message ?: "Archive could not be parsed as a valid ZIP/APK.",
            )
        }

        if (!isApk && !hasModuleProp && hasDex) {
            findings += AntivirusFinding(
                ThreatSeverity.HIGH,
                "Disguised APK/DEX",
                file.name,
                "ZIP archive contains Android bytecode (`*.dex`) without `.apk` extension.",
            )
        }

        if (isApk) {
            evaluateApkPermissionCombos(apkDeclaredPermissions, findings)
        }

        val signerSha256 = if (isApk && context != null) {
            extractArchiveSignerSha256(context, file)
        } else null

        val verdict = computeVerdict(
            findings = findings,
            virusTotal = SafetyCheckStatus.KeyRequired,
            pithus = SafetyCheckStatus.KeyRequired,
        )

        return PluginScanReport(
            targetName = file.name,
            filePath = file.absolutePath,
            sha256 = sha256,
            fileSizeBytes = file.length(),
            entriesScanned = entriesScanned,
            verdict = verdict,
            findings = findings
                .distinctBy { "${it.severity}:${it.category}:${it.location}:${it.detail}" }
                .sortedByDescending { severityRank(it.severity) },
            signerSha256 = signerSha256,
            isApk = isApk,
        )
    }

    internal fun computeVerdict(
        findings: List<AntivirusFinding>,
        virusTotal: SafetyCheckStatus,
        pithus: SafetyCheckStatus,
    ): AntivirusVerdict {
        val cloudMalicious = (virusTotal is SafetyCheckStatus.Done && !virusTotal.positive) ||
            (pithus is SafetyCheckStatus.Done && !pithus.positive)
        if (cloudMalicious) return AntivirusVerdict.MALICIOUS

        if (findings.any { it.severity == ThreatSeverity.CRITICAL }) {
            return AntivirusVerdict.MALICIOUS
        }
        val highCount = findings.count { it.severity == ThreatSeverity.HIGH }
        if (highCount >= 2) return AntivirusVerdict.MALICIOUS
        if (highCount == 1 || findings.any { it.severity == ThreatSeverity.MEDIUM }) {
            return AntivirusVerdict.SUSPICIOUS
        }
        return AntivirusVerdict.CLEAN
    }

    private fun scanText(location: String, text: String, findings: MutableList<AntivirusFinding>) {
        for (rule in scriptRules) {
            if (rule.regex.containsMatchIn(text)) {
                findings += AntivirusFinding(rule.severity, rule.category, location, rule.detail)
            }
        }
    }

    private fun scanBinaryManifest(
        bytes: ByteArray,
        outPermissions: MutableSet<String>,
        findings: MutableList<AntivirusFinding>,
    ) {
        // Android binary AXML stores strings in either UTF-16LE or UTF-8 string pool.
        val combined = extractPrintableStrings(bytes) + "\n" + extractUtf16LeStrings(bytes)
        for (perm in spywarePermissions) {
            if (combined.contains(perm)) {
                outPermissions += perm
            }
        }
        if (combined.contains("android.permission.INTERNET")) {
            outPermissions += "android.permission.INTERNET"
        }
        if (combined.contains("android.permission.SYSTEM_ALERT_WINDOW")) {
            outPermissions += "android.permission.SYSTEM_ALERT_WINDOW"
        }
        if (combined.contains("android.permission.BIND_DEVICE_ADMIN")) {
            findings += AntivirusFinding(
                ThreatSeverity.MEDIUM,
                "Device Admin Permission",
                "AndroidManifest.xml",
                "Requests Device Admin (`BIND_DEVICE_ADMIN`); verify why a plugin needs device wipe/lock policy.",
            )
        }
    }

    private fun evaluateApkPermissionCombos(
        perms: Set<String>,
        findings: MutableList<AntivirusFinding>,
    ) {
        val hasInternet = "android.permission.INTERNET" in perms
        val hasA11y = "android.permission.BIND_ACCESSIBILITY_SERVICE" in perms
        val hasSms = "android.permission.READ_SMS" in perms || "android.permission.RECEIVE_SMS" in perms
        val hasCallLog = "android.permission.READ_CALL_LOG" in perms

        if (hasA11y && hasInternet && (hasSms || "android.permission.SYSTEM_ALERT_WINDOW" in perms)) {
            findings += AntivirusFinding(
                ThreatSeverity.HIGH,
                "High-Risk Overlay/Accessibility Combo",
                "AndroidManifest.xml",
                "Combines Accessibility Service + Internet with Overlay or SMS permissions.",
            )
        }
        if (hasSms && hasInternet) {
            findings += AntivirusFinding(
                ThreatSeverity.HIGH,
                "SMS + Network Access",
                "AndroidManifest.xml",
                "Requests SMS read/receive permissions alongside full Internet access.",
            )
        }
        if (hasCallLog && hasInternet) {
            findings += AntivirusFinding(
                ThreatSeverity.MEDIUM,
                "Call Log + Network Access",
                "AndroidManifest.xml",
                "Requests Call Log access alongside Internet permission.",
            )
        }
    }

    private fun scanApkDexText(
        location: String,
        asciiStrings: String,
        findings: MutableList<AntivirusFinding>,
    ) {
        for ((severity, category, needle) in suspiciousApkStrings) {
            if (needle == "curl ") continue
            if (asciiStrings.contains(needle, ignoreCase = false)) {
                findings += AntivirusFinding(
                    severity,
                    category,
                    location,
                    "DEX bytecode references `$needle`.",
                )
            }
        }
        if (Regex("(?i)(curl|wget)\\b[^\\n|]*\\|\\s*(sh|ash|bash)\\b").containsMatchIn(asciiStrings)) {
            findings += AntivirusFinding(
                ThreatSeverity.CRITICAL,
                "Shell RCE in APK",
                location,
                "APK bytecode contains `curl/wget | sh` shell execution command.",
            )
        }
    }

    private fun isTextEntry(lowerName: String): Boolean {
        val fileName = lowerName.substringAfterLast('/')
        if (fileName in setOf("module.prop", "action.sh", "service.sh", "post-fs-data.sh", "install.sh")) {
            return true
        }
        return textExtensions.any { lowerName.endsWith(it) }
    }

    private fun readBoundedEntryBytes(input: InputStream, maxBytes: Long): BoundedReadResult {
        val out = ByteArrayOutputStream(minOf(maxBytes, 65536L).toInt().coerceAtLeast(1024))
        val buf = ByteArray(8192)
        var total = 0L
        var truncated = false
        while (true) {
            val remaining = (maxBytes + 1L) - total
            if (remaining <= 0L) {
                truncated = true
                break
            }
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            val keep = minOf(n.toLong(), (maxBytes - total).coerceAtLeast(0L)).toInt()
            if (keep > 0) out.write(buf, 0, keep)
            total += n
            if (total > maxBytes) {
                truncated = true
                break
            }
        }
        return BoundedReadResult(out.toByteArray(), truncated)
    }

    private fun severityRank(severity: ThreatSeverity): Int = severity.ordinal

    private fun isExpectedModuleBinaryPath(lower: String): Boolean {
        val clean = lower.trimStart('/')
        if (clean == "meta-inf/com/google/android/update-binary") return true
        if (clean.startsWith("zygisk/") && clean.endsWith(".so")) return true
        if (clean.startsWith("bin/") || clean.startsWith("xbin/") ||
            clean.startsWith("system/bin/") || clean.startsWith("system/xbin/") ||
            clean.startsWith("vendor/bin/") || clean.startsWith("tools/") ||
            clean.startsWith("axbin/") || clean.startsWith("files/")
        ) return true
        if ((clean.startsWith("lib/") || clean.startsWith("lib64/") ||
                clean.startsWith("libs/") || clean.startsWith("system/lib/") ||
                clean.startsWith("system/lib64/") || clean.startsWith("vendor/lib/") ||
                clean.startsWith("vendor/lib64/")) && clean.endsWith(".so")
        ) return true
        return false
    }

    private fun isExpectedModuleBinaryPath(lowerPath: String): Boolean {
        val stripped = if (lowerPath.count { it == '/' } >= 2) {
            lowerPath.substringAfter('/')
        } else {
            lowerPath
        }
        val candidates = listOf(lowerPath, stripped)
        return candidates.any { p ->
            p.startsWith("bin/") ||
                p.startsWith("xbin/") ||
                p.startsWith("libs/") ||
                p.startsWith("lib/") ||
                p.startsWith("jni/") ||
                p.startsWith("system/bin/") ||
                p.startsWith("system/xbin/") ||
                p.startsWith("system/lib/") ||
                p.startsWith("system/lib64/") ||
                p.startsWith("vendor/bin/") ||
                p.startsWith("vendor/lib") ||
                p.endsWith(".so")
        }
    }

    private fun severityRank(severity: ThreatSeverity): Int = when (severity) {
        ThreatSeverity.CRITICAL -> 4
        ThreatSeverity.HIGH -> 3
        ThreatSeverity.MEDIUM -> 2
        ThreatSeverity.LOW -> 1
        ThreatSeverity.INFO -> 0
    }

    private fun hasElfMagic(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x7F.toByte() &&
            bytes[1] == 'E'.code.toByte() &&
            bytes[2] == 'L'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

    private fun extractPrintableStrings(bytes: ByteArray): String {
        val sb = StringBuilder(minOf(bytes.size, 65536))
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            if (c in 32..126 || c == 10 || c == 13 || c == 9) {
                sb.append(c.toChar())
            } else {
                sb.append(' ')
            }
        }
        return sb.toString()
    }

    private fun extractUtf16LeStrings(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size / 2)
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                sb.append(lo.toChar())
            } else {
                sb.append(' ')
            }
            i += 2
        }
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    private fun extractArchiveSignerSha256(context: Context, apkFile: File): String? = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return@runCatching null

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

    private fun computeSha256Fallback(file: File): String {
        if (!file.isFile || !file.canRead()) return ""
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
        }.getOrDefault("")
    }
}
