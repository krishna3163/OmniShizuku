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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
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
 * Floating Material 3 popup handler for system APK install intents (`ACTION_VIEW` /
 * `ACTION_INSTALL_PACKAGE` / `ACTION_SEND`). Shows a centered app-centric card with the app icon,
 * package/version metadata, install status pill, Material 3 Expressive wavy progress indicator,
 * and stacked tonal action buttons.
 */
class InstallApkActivity : ComponentActivity() {

    private enum class InstallRelation(val badgeLabel: String, val primaryButtonLabel: String) {
        NEW_INSTALL("New install", "Install"),
        UPDATE("Update", "Update"),
        IDENTICAL("Identical", "Reinstall"),
        DOWNGRADE("Downgrade", "Downgrade")
    }

    private data class StagedPackage(
        val file: File,
        val displayName: String,
        val sizeBytes: Long,
        val appLabel: String?,
        val packageName: String?,
        val versionName: String?,
        val versionCode: Long?,
        val appIcon: ImageBitmap?,
        val relation: InstallRelation,
        val installedVersionName: String?,
        val installedVersionCode: Long?
    )

    private sealed interface PopupState {
        data object Loading : PopupState
        data class Ready(
            val pkg: StagedPackage,
            val shizukuReady: Boolean,
            val statusNote: String?
        ) : PopupState
        data class Installing(
            val pkg: StagedPackage,
            val statusLine: String
        ) : PopupState
        data class Done(
            val pkg: StagedPackage,
            val output: String
        ) : PopupState
        data class Error(
            val message: String,
            val pkg: StagedPackage? = null
        ) : PopupState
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
                    onOpenApp = { packageName ->
                        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                        if (launchIntent != null) {
                            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launchIntent)
                        }
                        finish()
                    },
                    onRunInBackground = {
                        moveTaskToBack(true)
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
        onOpenApp: (String) -> Unit,
        onRunInBackground: () -> Unit,
        onDismiss: () -> Unit
    ) {
        val scope = rememberCoroutineScope()
        var state by remember { mutableStateOf<PopupState>(PopupState.Loading) }

        LaunchedEffect(uri) {
            runCatching { reportFullyDrawn() }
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
        val currentPkg = when (current) {
            is PopupState.Loading -> null
            is PopupState.Ready -> current.pkg
            is PopupState.Installing -> current.pkg
            is PopupState.Done -> current.pkg
            is PopupState.Error -> current.pkg
        }

        Dialog(
            onDismissRequest = {
                if (!isInstalling) onDismiss()
            },
            properties = DialogProperties(
                dismissOnBackPress = !isInstalling,
                dismissOnClickOutside = !isInstalling,
                usePlatformDefaultWidth = false
            )
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .widthIn(max = 340.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Centered app icon
                    PackageAppIcon(icon = currentPkg?.appIcon)

                    Spacer(modifier = Modifier.height(16.dp))

                    when (current) {
                        is PopupState.Loading -> {
                            Text(
                                text = stringResource(R.string.install_action),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Reading package…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(20.dp))
                            StackedActionButton(
                                text = stringResource(android.R.string.cancel),
                                onClick = onDismiss
                            )
                        }

                        is PopupState.Ready -> {
                            val pkg = current.pkg
                            TitleWithBadge(
                                title = pkg.appLabel ?: pkg.displayName,
                                showBadge = true,
                                onBadgeClick = { onOpenFullInstaller(pkg.file) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            CenteredMetaBlock(pkg)
                            Spacer(modifier = Modifier.height(14.dp))
                            StatusPill(text = pkg.relation.badgeLabel)

                            if (!current.shizukuReady && current.statusNote != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = current.statusNote,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StackedActionButton(
                                    text = pkg.relation.primaryButtonLabel,
                                    enabled = current.shizukuReady,
                                    isPrimary = true,
                                    onClick = {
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
                                                is AppInstall.Outcome.Done ->
                                                    PopupState.Done(pkg, outcome.output)
                                                is AppInstall.Outcome.Failed ->
                                                    PopupState.Error(
                                                        message = outcome.message.ifBlank { "Installation failed." },
                                                        pkg = pkg
                                                    )
                                            }
                                        }
                                    }
                                )
                                StackedActionButton(
                                    text = stringResource(android.R.string.cancel),
                                    onClick = onDismiss
                                )
                            }
                        }

                        is PopupState.Installing -> {
                            val pkg = current.pkg
                            TitleWithBadge(
                                title = pkg.appLabel ?: pkg.displayName,
                                showBadge = false,
                                onBadgeClick = {}
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            CenteredMetaBlock(pkg)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = current.statusLine.ifBlank { "Installing…" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(22.dp))
                            StackedActionButton(
                                text = "Run in background",
                                isPrimary = true,
                                onClick = onRunInBackground
                            )
                        }

                        is PopupState.Done -> {
                            val pkg = current.pkg
                            val launchPkgName = pkg.packageName?.takeIf { packageManager.getLaunchIntentForPackage(it) != null }
                            val canOpen = launchPkgName != null

                            TitleWithBadge(
                                title = pkg.appLabel ?: pkg.displayName,
                                showBadge = true,
                                onBadgeClick = { onOpenFullInstaller(pkg.file) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            CenteredMetaBlock(pkg)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Install success",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (launchPkgName != null) {
                                    StackedActionButton(
                                        text = "Open",
                                        isPrimary = true,
                                        onClick = { onOpenApp(launchPkgName) }
                                    )
                                }
                                StackedActionButton(
                                    text = "Done",
                                    isPrimary = !canOpen,
                                    onClick = onDismiss
                                )
                            }
                        }

                        is PopupState.Error -> {
                            val pkg = current.pkg
                            if (pkg != null) {
                                TitleWithBadge(
                                    title = pkg.appLabel ?: pkg.displayName,
                                    showBadge = true,
                                    onBadgeClick = { onOpenFullInstaller(pkg.file) }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                CenteredMetaBlock(pkg)
                            } else {
                                Text(
                                    text = stringResource(R.string.install_action),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = current.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (pkg != null) {
                                    StackedActionButton(
                                        text = "More options",
                                        isPrimary = true,
                                        onClick = { onOpenFullInstaller(pkg.file) }
                                    )
                                }
                                StackedActionButton(
                                    text = "Close",
                                    onClick = onDismiss
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PackageAppIcon(icon: ImageBitmap?) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
    }

    @Composable
    private fun TitleWithBadge(
        title: String,
        showBadge: Boolean,
        onBadgeClick: () -> Unit
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (showBadge) {
                Spacer(modifier = Modifier.size(8.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(onClick = onBadgeClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    @Composable
    private fun CenteredMetaBlock(pkg: StagedPackage) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            pkg.packageName?.takeIf { it.isNotBlank() }?.let { packageName ->
                Text(
                    text = "Package: $packageName",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val versionLine = buildString {
                if (!pkg.versionName.isNullOrBlank()) append(pkg.versionName)
                if (pkg.versionCode != null && pkg.versionCode > 0L) {
                    if (isNotEmpty()) append(" ")
                    append("(${pkg.versionCode})")
                }
            }
            if (versionLine.isNotBlank()) {
                Text(
                    text = "Version: $versionLine",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = Formatter.formatFileSize(this@InstallApkActivity, pkg.sizeBytes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    @Composable
    private fun StatusPill(text: String) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @Composable
    private fun StackedActionButton(
        text: String,
        onClick: () -> Unit,
        enabled: Boolean = true,
        isPrimary: Boolean = false
    ) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = if (isPrimary) {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    private fun checkShizukuStatus(): Pair<Boolean, String?> {
        if (!Shizuku.pingBinder()) {
            return false to "Shizuku is not running. Start Shizuku or tap the badge for more options."
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ||
                Shizuku.getUid() >= 0
        }.getOrDefault(false)
        if (!granted) {
            return false to "Shizuku binder is unreachable. Restart Shizuku or tap the badge for more options."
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
        val appIcon = info?.applicationInfo?.let { ai ->
            runCatching {
                val sizePx = (72 * resources.displayMetrics.density).toInt().coerceAtLeast(96)
                packageManager.getApplicationIcon(ai).toBitmap(width = sizePx, height = sizePx).asImageBitmap()
            }.getOrNull()
        }
        val versionCode = info?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        }

        val installedInfo = info?.packageName?.let { pkgName ->
            runCatching {
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    packageManager.getPackageInfo(pkgName, 0)
                }
            }.getOrNull()
        }
        val installedCode = installedInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode
            else @Suppress("DEPRECATION") it.versionCode.toLong()
        }
        val relation = when {
            installedCode == null || versionCode == null -> InstallRelation.NEW_INSTALL
            versionCode > installedCode -> InstallRelation.UPDATE
            versionCode == installedCode -> InstallRelation.IDENTICAL
            else -> InstallRelation.DOWNGRADE
        }

        return StagedPackage(
            file = copied,
            displayName = rawName.ifBlank { copied.name },
            sizeBytes = copied.length(),
            appLabel = appLabel?.takeIf { it.isNotBlank() },
            packageName = info?.packageName,
            versionName = info?.versionName,
            versionCode = versionCode,
            appIcon = appIcon,
            relation = relation,
            installedVersionName = installedInfo?.versionName,
            installedVersionCode = installedCode
        )
    }
}
