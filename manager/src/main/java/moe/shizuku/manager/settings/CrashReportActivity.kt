package moe.shizuku.manager.settings

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.utils.AppLocale
import moe.shizuku.manager.utils.CrashReporter
import moe.shizuku.manager.utils.shareAppLogByGmail

class CrashReportActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val allowRestart = intent.getBooleanExtra(EXTRA_ALLOW_RESTART, false)
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.crash_report_title)
            .setMessage(R.string.crash_report_message)
            .setCancelable(false)
            .setPositiveButton(R.string.crash_report_yes) { _, _ ->
                lifecycleScope.launch {
                    val details = buildString {
                        append("OmniShizuku crash report\n")
                        append("App: ")
                        append(BuildConfig.APPLICATION_ID)
                        append("\nAndroid: ")
                        append(Build.VERSION.RELEASE)
                        append(" (SDK ")
                        append(Build.VERSION.SDK_INT)
                        append(")\n")
                        append("Device: ")
                        append(Build.MANUFACTURER)
                        append(' ')
                        append(Build.MODEL)
                    }
                    shareAppLogByGmail(this@CrashReportActivity, details)
                    finishAndRemoveTask()
                }
            }
            .setNegativeButton(R.string.crash_report_no) { _, _ ->
                finishAndRemoveTask()
                CrashReporter.stop()
            }

        if (allowRestart) {
            builder.setNeutralButton(R.string.crash_report_restart) { _, _ ->
                CrashReporter.restart(this)
            }
        }

        builder.show()
    }

    companion object {
        const val EXTRA_ALLOW_RESTART = "allow_restart"
    }
}
