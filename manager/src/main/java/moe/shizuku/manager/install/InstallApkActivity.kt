package moe.shizuku.manager.install

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.MainActivity
import moe.shizuku.manager.R
import moe.shizuku.manager.home.HomeActivity
import moe.shizuku.manager.ui.theme.ShizukuTheme
import rikka.shizuku.Shizuku
import java.io.File

/**
 * Floating popup handler for system APK install intents (`ACTION_VIEW` / `ACTION_INSTALL_PACKAGE` /
 * `ACTION_SEND`). Shows an in-place confirmation dialog over the calling app instead of redirecting
 * into the full OmniShizuku app. Users can still tap "More options" to open the full installer.
 */
class InstallApkActivity : ComponentActivity() {

    private data class StagedPackage(
        val file: File,
        val displayName: String,
        val sizeBytes: Long,
        val appLabel: String?,
        val packageName: String?,
        val versionName: String?,
        val versionCode: Long?
    )

    private sealed interface PopupState {
        data object Loading : PopupState
        data class Ready(val pkg: StagedPackage, val shizukuReady: Boolean, val statusNote: String?) : PopupState
        data class Installing(val pkg: StagedPackage, val lastLine: String) : PopupState
        data class Done(val pkg: StagedPackage, val output: String) : PopupState
        data class Error(val message: String, val pkg: StagedPackage? = null) : PopupState
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri = resolveApkUri(intent)
        if (uri == null) {
            finish()
            return
        }

        setContent {
            ShizukuTheme {
                InstallPopupDialog(
                    uri = uri,
                    onOpenFullInstaller = { file ->
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                putExtra(HomeActivity.EXTRA_INSTALL_APK_PATH, file.absolutePath)
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                )
                            }
                        )
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    @Composable
    private fun InstallPopupDialog(
        uri: Uri,
        onOpenFullInstaller: (File) -> Unit,
        onDismiss: () -> Unit
    ) {
        val scope = rememberCoroutineScope()
        var state by remember { mutableStateOf<PopupState>(PopupState.Loading) }

        LaunchedEffect(uri) {
            state = PopupState.Loading
            val (staged, status) = withContext(Dispatchers.IO) {
                val pkg = copyAndInspect(uri)
                val shizukuStatus = if (pkg != null) checkShizukuStatus() else (false to null)
                pkg to shizukuStatus
            }
            if (staged == null) {
                state = PopupState.Error(getString(R.string.install_could_not_read))
            } else {
                val (ready, note) = status
                state = PopupState.Ready(staged, ready, note)
            }
        }

        val current = state
        val isInstalling = current is PopupState.Installing
        val titleText = when (current) {
            is PopupState.Loading -> getString(R.string.install_action)
            is PopupState.Ready -> current.pkg.appLabel ?: current.pkg.displayName
            is PopupState.Installing -> current.pkg.appLabel ?: current.pkg.displayName
            is PopupState.Done -> getString(R.string.install_action)
            is PopupState.Error -> getString(R.string.install_action)
        }

        AlertDialog(
            onDismissRequest = {
                if (!isInstalling) onDismiss()
            },
            title = {
                Text(
                    text = titleText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (current) {
                        is PopupState.Loading -> {
                            Text(
                                text = "Reading package…",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        is PopupState.Ready -> {
                            PackageMetaRows(current.pkg)
                            if (!current.shizukuReady && current.statusNote != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = current.statusNote,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        is PopupState.Installing -> {
                            PackageMetaRows(current.pkg)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (current.lastLine.isNotBlank()) {
                                Text(
                                    text = current.lastLine,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is PopupState.Done -> {
                            Text(
                                text = "Installed ${current.pkg.appLabel ?: current.pkg.displayName}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                            if (current.output.isNotBlank()) {
                                Text(
                                    text = current.output.trim(),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is PopupState.Error -> {
                            Text(
                                text = current.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                when (current) {
                    is PopupState.Ready -> {
                        TextButton(
                            enabled = current.shizukuReady,
                            onClick = {
                                val pkg = current.pkg
                                state = PopupState.Installing(pkg, "Installing…")
                                scope.launch {
                                    val outcome = AppInstall.install(
                                        target = pkg.file.absolutePath,
                                        options = AppInstall.Options(),
                                        onOutput = { line ->
                                            val trimmed = line.trim()
                                            if (trimmed.isNotEmpty()) {
                                                state = PopupState.Installing(pkg, trimmed)
                                            }
                                        }
                                    )
                                    state = when (outcome) {
                                        is AppInstall.Outcome.Done -> PopupState.Done(pkg, outcome.output)
                                        is AppInstall.Outcome.Failed -> PopupState.Error(
                                            message = outcome.message.ifBlank { "Installation failed." },
                                            pkg = pkg
                                        )
                                    }
                                }
                            }
                        ) {
                            Text(text = stringResource(R.string.install_action))
                        }
                    }

                    is PopupState.Done -> {
                        TextButton(onClick = onDismiss) {
                            Text(text = "Done")
                        }
                    }

                    is PopupState.Error -> {
                        TextButton(onClick = onDismiss) {
                            Text(text = "Close")
                        }
                    }

                    else -> {}
                }
            },
            dismissButton = {
                when (current) {
                    is PopupState.Ready -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onOpenFullInstaller(current.pkg.file) }) {
                                Text(text = "More options")
                            }
                            TextButton(onClick = onDismiss) {
                                Text(text = stringResource(android.R.string.cancel))
                            }
                        }
                    }

                    is PopupState.Error -> {
                        current.pkg?.let { pkg ->
                            TextButton(onClick = { onOpenFullInstaller(pkg.file) }) {
                                Text(text = "More options")
                            }
                        }
                    }

                    is PopupState.Loading -> {
                        TextButton(onClick = onDismiss) {
                            Text(text = stringResource(android.R.string.cancel))
                        }
                    }

                    else -> {}
                }
            }
        )
    }

    @Composable
    private fun PackageMetaRows(pkg: StagedPackage) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            pkg.packageName?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val versionPart = buildString {
                if (!pkg.versionName.isNullOrBlank()) append("v${pkg.versionName}")
                if (pkg.versionCode != null && pkg.versionCode > 0L) {
                    if (isNotEmpty()) append(" ")
                    append("(${pkg.versionCode})")
                }
            }
            val sizeText = Formatter.formatFileSize(this@InstallApkActivity, pkg.sizeBytes)
            val meta = listOf(versionPart, sizeText).filter { it.isNotBlank() }.joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    private fun checkShizukuStatus(): Pair<Boolean, String?> {
        if (!Shizuku.pingBinder()) {
            return false to "Shizuku is not running. Start Shizuku or tap More options."
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ||
                Shizuku.getUid() >= 0
        }.getOrDefault(false)
        if (!granted) {
            return false to "Shizuku binder is unreachable. Restart Shizuku or tap More options."
        }
        return true to null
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

    private fun copyAndInspect(uri: Uri): StagedPackage? {
        val baseCache = externalCacheDir ?: cacheDir
        val dir = File(baseCache, "incoming_apks").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000L }
            ?.forEach { runCatching { it.delete() } }

        val rawName = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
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
        val copied = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out ->
                    input.copyTo(out)
                }
            } ?: return null
            target.takeIf { it.isFile && it.length() > 0L }
        }.getOrElse {
            runCatching { target.delete() }
            null
        } ?: return null

        val info = if (ext == "apk") {
            runCatching {
                @Suppress("DEPRECATION")
                val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageArchiveInfo(
                        copied.absolutePath,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    packageManager.getPackageArchiveInfo(copied.absolutePath, 0)
                }
                pi?.apply {
                    applicationInfo?.sourceDir = copied.absolutePath
                    applicationInfo?.publicSourceDir = copied.absolutePath
                }
            }.getOrNull()
        } else {
            null
        }

        val appLabel = info?.applicationInfo?.let { ai ->
            runCatching { packageManager.getApplicationLabel(ai).toString() }.getOrNull()
        }
        val versionCode = info?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        }

        return StagedPackage(
            file = copied,
            displayName = rawName.ifBlank { copied.name },
            sizeBytes = copied.length(),
            appLabel = appLabel?.takeIf { it.isNotBlank() },
            packageName = info?.packageName,
            versionName = info?.versionName,
            versionCode = versionCode
        )
    }
}
