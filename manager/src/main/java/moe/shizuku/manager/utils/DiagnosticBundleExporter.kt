package moe.shizuku.manager.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.manage.ActiveFeaturesRegistry
import rikka.shizuku.Shizuku
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Builds and shares a one-tap redacted ZIP diagnostic bundle containing device summary,
 * Shizuku binder/permission state, active OmniShizuku features, and recent logcat lines.
 */
object DiagnosticBundleExporter {

    internal fun buildBundleEntries(
        deviceSummary: String,
        shizukuSummary: String,
        activeFeaturesSummary: String,
        logcatText: String
    ): Map<String, String> = linkedMapOf(
        "device_summary.txt" to LogRedactor.redact(deviceSummary),
        "shizuku_state.txt" to LogRedactor.redact(shizukuSummary),
        "active_features.txt" to LogRedactor.redact(activeFeaturesSummary),
        "recent_logcat.txt" to LogRedactor.redact(logcatText)
    )

    internal fun writeZipBundle(outFile: File, entries: Map<String, String>) {
        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    suspend fun exportAndShare(context: Context, details: String = ""): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val outDir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
            val outFile = File(outDir, "omnishizuku-diagnostics-$timestamp.zip")

            val deviceSummary = buildString {
                appendLine("App: ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})")
                appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
                if (details.isNotBlank()) {
                    appendLine()
                    appendLine("User Notes:")
                    appendLine(details)
                }
            }

            val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
            val shizukuUid = if (binderAlive) runCatching { Shizuku.getUid() }.getOrNull() else null
            val shizukuVersion = if (binderAlive) runCatching { Shizuku.getVersion() }.getOrNull() else null
            val shizukuSummary = buildString {
                appendLine("Binder alive: $binderAlive")
                appendLine("Server UID: ${shizukuUid ?: "N/A"}")
                appendLine("Server version: ${shizukuVersion ?: "N/A"}")
                appendLine("Shizuku state: ${ShizukuStateMachine.get()}")
            }

            val activeDetails = ActiveFeaturesRegistry.getActiveDetails(context)
            val activeFeaturesSummary = if (activeDetails.isEmpty()) {
                "No active background features reported."
            } else {
                activeDetails.joinToString("\n") { detail ->
                    val summary = kotlinx.coroutines.runBlocking {
                        ActiveFeaturesRegistry.getFeatureSummary(context, detail)
                    }
                    if (summary.isNullOrBlank()) "- ${detail.name}" else "- ${detail.name}: $summary"
                }
            }

            val logcatText = runCatching {
                val proc = ProcessBuilder("logcat", "-d", "-t", "400", "-v", "time")
                    .redirectErrorStream(true)
                    .start()
                val text = proc.inputStream.bufferedReader().use { it.readText() }
                proc.waitFor()
                text
            }.getOrElse { "Failed to capture logcat: ${it.message}" }

            val entries = buildBundleEntries(
                deviceSummary = deviceSummary,
                shizukuSummary = shizukuSummary,
                activeFeaturesSummary = activeFeaturesSummary,
                logcatText = logcatText
            )
            writeZipBundle(outFile, entries)

            withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "OmniShizuku Diagnostic Bundle ($timestamp)")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Export OmniShizuku Diagnostics")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            outFile
        }
    }
}
