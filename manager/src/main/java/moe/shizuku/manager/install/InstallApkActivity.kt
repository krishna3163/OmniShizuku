package moe.shizuku.manager.install

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R
import moe.shizuku.manager.home.HomeActivity
import java.io.File

/**
 * Handles system APK install intents (`ACTION_VIEW` / `ACTION_INSTALL_PACKAGE`) so
 * OmniShizuku appears as an install handler in "Open with" / package installer pickers.
 */
class InstallApkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri = resolveApkUri(intent)
        if (uri == null) {
            finish()
            return
        }

        // Copy off the main thread so large APKs never block Activity.onCreate() / cause ANRs,
        // while keeping this Activity alive until the sender's URI grant is no longer needed.
        java.util.concurrent.Executors.newSingleThreadExecutor().execute {
            val staged = copyToCache(uri)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (staged == null) {
                    Toast.makeText(
                        this,
                        getString(R.string.install_could_not_read),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@runOnUiThread
                }

                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        putExtra(HomeActivity.EXTRA_INSTALL_APK_PATH, staged.absolutePath)
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }
                )
                finish()
            }
        }
    }

    private fun resolveApkUri(intent: Intent?): Uri? {
        intent ?: return null
        val direct = when (intent.action) {
            Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
        return direct ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun copyToCache(uri: Uri): File? {
        val baseCache = externalCacheDir ?: cacheDir
        val dir = File(baseCache, "incoming_apks").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000L }
            ?.forEach { runCatching { it.delete() } }

        val rawName = runCatching {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty()
        val ext = when {
            rawName.endsWith(".apks", true) -> "apks"
            rawName.endsWith(".xapk", true) -> "xapk"
            rawName.endsWith(".apkm", true) -> "apkm"
            rawName.endsWith(".zip", true) -> "zip"
            else -> "apk"
        }
        val target = File(dir, "incoming-${System.currentTimeMillis()}.$ext")
        return runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out ->
                    input.copyTo(out)
                }
            } ?: return null
            target.takeIf { it.isFile && it.length() > 0L }
        }.getOrElse {
            runCatching { target.delete() }
            null
        }
    }
}
