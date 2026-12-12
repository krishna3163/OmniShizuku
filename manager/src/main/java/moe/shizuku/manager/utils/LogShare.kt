package moe.shizuku.manager.utils

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.AppConstants
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import java.io.File

private const val SHARED_LOG = "shizuku-log.txt"
const val BUG_REPORT_EMAIL = "kk3163019@gmail.com"
private val reportScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/**
 * Hands [file] to whatever the user picks from the Android share sheet via [FileProvider].
 */
fun shareFile(context: Context, file: File): Boolean =
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, null).apply {
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.onFailure {
        Diag.warn(AppConstants.TAG, "could not share a log", it)
    }.getOrDefault(false)

/**
 * Writes the diagnostic log file and hands it to the Android share sheet.
 */
suspend fun shareAppLog(context: Context): Boolean {
    val file = writeDiagnosticReportFile(context) ?: return false
    return shareFile(context, file)
}

/**
 * Launches Gmail (or another email/share client if Gmail is absent) with device/app diagnostics,
 * crash details, and the full [SHARED_LOG] attached via [FileProvider].
 */
suspend fun shareAppLogByGmail(context: Context, crashDetails: String): Boolean {
    val summary = withContext(Dispatchers.IO) {
        buildDiagnosticSummary(
            appName = "OmniShizuku",
            packageName = context.packageName,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            shizukuRunning = ShizukuStateMachine.isRunning(),
            localCrashCaptureEnabled = ShizukuSettings.isCrashReportsEnabled(),
            extraDetails = crashDetails,
            pendingCrash = FirebaseTelemetry.readPendingCrashSummary(context),
        )
    }

    val file = writeDiagnosticReportFile(context, summary)
    val uri = file?.let {
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        }.getOrNull()
    }

    val subject = "OmniShizuku Bug Report (${BuildConfig.VERSION_NAME})"
    val pm = context.packageManager

    val opened = if (uri != null) {
        val gmailIntent = buildEmailWithAttachmentIntent(
            uri = uri,
            subject = subject,
            body = summary,
            packageName = "com.google.android.gm",
            newTask = context !is Activity,
        )
        val launchedGmail = gmailIntent.resolveActivity(pm) != null && runCatching {
            context.startActivity(gmailIntent)
            true
        }.getOrDefault(false)

        if (launchedGmail) {
            true
        } else {
            val genericSend = buildEmailWithAttachmentIntent(
                uri = uri,
                subject = subject,
                body = summary,
                packageName = null,
                newTask = context !is Activity,
            )
            val chooser = Intent.createChooser(genericSend, "Send bug report").apply {
                clipData = ClipData.newRawUri(SHARED_LOG, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    } else {
        false
    }

    if (opened) {
        FirebaseTelemetry.logEvent(context, "bug_report_gmail_opened")
        return true
    }

    // Fallback when no ACTION_SEND file handler works: mailto: URI with recipient, subject, and body.
    val mailto = Intent(Intent.ACTION_SENDTO, buildMailtoUri(BUG_REPORT_EMAIL, subject, summary)).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(Intent.createChooser(mailto, "Send bug report").apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        FirebaseTelemetry.logEvent(context, "bug_report_mailto_fallback")
        true
    }.onFailure { err ->
        Diag.warn(AppConstants.TAG, "could not open Gmail or any mail client for bug report", err)
    }.getOrDefault(false)
}

/**
 * Starts [shareAppLogByGmail] on a process-level coroutine scope so closing a dialog cannot
 * cancel log collection before Gmail launches.
 */
fun launchBugReportByGmail(context: Context, details: String = "Manual bug report from settings") {
    val appContext = context.applicationContext ?: context
    reportScope.launch {
        val ok = shareAppLogByGmail(appContext, details)
        if (!ok) {
            Toast.makeText(appContext, R.string.log_share_failed, Toast.LENGTH_LONG).show()
        }
    }
}

private suspend fun writeDiagnosticReportFile(context: Context, header: String? = null): File? =
    withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, SHARED_LOG)
        if (!Diag.write(file)) return@withContext null
        if (!header.isNullOrBlank()) {
            runCatching {
                val logs = file.readText()
                file.writeText("$header\n\n--- Diagnostic Logs ---\n$logs")
            }
        }
        file
    }

private fun buildEmailWithAttachmentIntent(
    uri: Uri,
    subject: String,
    body: String,
    packageName: String?,
    newTask: Boolean,
): Intent = Intent(Intent.ACTION_SEND).apply {
    if (!packageName.isNullOrBlank()) setPackage(packageName)
    type = "text/plain"
    putExtra(Intent.EXTRA_EMAIL, arrayOf(BUG_REPORT_EMAIL))
    putExtra(Intent.EXTRA_SUBJECT, subject)
    putExtra(Intent.EXTRA_TEXT, body)
    putExtra(Intent.EXTRA_STREAM, uri)
    clipData = ClipData.newRawUri(SHARED_LOG, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

internal fun buildDiagnosticSummary(
    appName: String,
    packageName: String,
    versionName: String,
    versionCode: Int,
    manufacturer: String,
    model: String,
    androidRelease: String,
    sdkInt: Int,
    shizukuRunning: Boolean,
    localCrashCaptureEnabled: Boolean,
    extraDetails: String,
    pendingCrash: String? = null,
): String = buildString {
    appendLine("$appName Bug Report")
    appendLine("App: $packageName ($versionName / $versionCode)")
    appendLine("Device: $manufacturer $model")
    appendLine("Android: $androidRelease (SDK $sdkInt)")
    appendLine("Shizuku running: $shizukuRunning")
    appendLine("Local crash capture enabled: $localCrashCaptureEnabled")
    if (extraDetails.isNotBlank()) {
        appendLine()
        appendLine(extraDetails.trim())
    }
    if (!pendingCrash.isNullOrBlank()) {
        appendLine()
        appendLine("Last captured crash:")
        appendLine(pendingCrash.trim())
    }
    appendLine()
    appendLine("Describe what happened (steps to reproduce):")
}

internal fun buildMailtoUri(email: String, subject: String, body: String): Uri =
    Uri.parse(
        "mailto:${Uri.encode(email, "@")}" +
            "?subject=${Uri.encode(subject)}" +
            "&body=${Uri.encode(body.take(4000))}"
    )
