package moe.shizuku.manager.settings

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.AppLocale
import moe.shizuku.manager.utils.CrashReporter
import moe.shizuku.manager.utils.shareAppLogByGmail
import moe.shizuku.manager.utils.shareAppLogByTelegram
import moe.shizuku.manager.utils.shareAppLog

class CrashReportActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val allowRestart = intent.getBooleanExtra(EXTRA_ALLOW_RESTART, false)
        val details = buildString {
            append("Uncaught crash in OmniShizuku ")
            append(BuildConfig.VERSION_NAME)
            append(" (")
            append(BuildConfig.VERSION_CODE)
            append(')')
        }
        val dsn = moe.shizuku.manager.ShizukuSettings.getBugsinkDsn()

        suspend fun dispatchBugsinkIfConfigured() {
            if (dsn.isNotBlank()) {
                moe.shizuku.manager.utils.BugsinkReporter.sendAnonymousCrash(
                    dsn = dsn,
                    title = details,
                    stackOrSummary = moe.shizuku.manager.utils.FirebaseTelemetry.readPendingCrashSummary(this).orEmpty()
                )
            }
        }

        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.crash_report_title)
            .setMessage(getString(R.string.crash_report_message) + "\n\n" + getString(R.string.crash_report_export_privacy_note))
            .setCancelable(false)
            .setPositiveButton(R.string.crash_report_yes) { _, _ ->
                lifecycleScope.launch {
                    dispatchBugsinkIfConfigured()
                    val opened = shareAppLogByGmail(this@CrashReportActivity, details)
                    if (!opened) {
                        Toast.makeText(
                            this@CrashReportActivity,
                            R.string.log_share_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    finish()
                }
            }
            .setNegativeButton("Telegram") { _, _ ->
                lifecycleScope.launch {
                    dispatchBugsinkIfConfigured()
                    val opened = shareAppLogByTelegram(this@CrashReportActivity, details)
                    if (!opened) {
                        Toast.makeText(
                            this@CrashReportActivity,
                            R.string.log_share_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    finish()
                }
            }
            .setNeutralButton(R.string.crash_report_export_logs) { _, _ ->
                lifecycleScope.launch {
                    val ok = shareAppLog(this@CrashReportActivity)
                    if (!ok) {
                        Toast.makeText(
                            this@CrashReportActivity,
                            R.string.log_share_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

        if (allowRestart) {
            builder.setPositiveButton(R.string.crash_report_restart) { _, _ ->
                CrashReporter.restart(this)
            }
        }

        builder.show()
    }

    companion object {
        const val EXTRA_ALLOW_RESTART = "allow_restart"
    }
}
