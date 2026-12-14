@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.ui.screen

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

data class ApkAnalysisReport(
    val sourceName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val activitiesCount: Int,
    val servicesCount: Int,
    val receiversCount: Int,
    val providersCount: Int,
    val abis: List<String>,
    val dexCount: Int,
    val fileSizeBytes: Long
)

@Composable
fun ApkAnalyzerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var primaryReport by remember { mutableStateOf<ApkAnalysisReport?>(null) }
    var compareReport by remember { mutableStateOf<ApkAnalysisReport?>(null) }
    var loading by remember { mutableStateOf(false) }

    val primaryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                loading = true
                primaryReport = analyzeApkUri(context, uri)
                loading = false
            }
        }
    }

    val comparePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                loading = true
                compareReport = analyzeApkUri(context, uri)
                loading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("APK Analyzer", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    primaryReport?.let { rep ->
                        IconButton(
                            onClick = { shareReportMarkdown(context, rep, compareReport) }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Export report")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            primaryPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                        }
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick APK")
                    }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = primaryReport != null,
                        onClick = {
                            comparePicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                        }
                    ) {
                        Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compare APK")
                    }
                }
            }

            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            primaryReport?.let { rep ->
                item {
                    ApkSummaryCard("Primary APK: ${rep.sourceName}", rep)
                }
                compareReport?.let { cmp ->
                    item {
                        ApkCompareCard(rep, cmp)
                    }
                }
                item {
                    Text(
                        "Requested Permissions (${rep.permissions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                itemsIndexed(rep.permissions, key = { idx, p -> "$p#$idx" }) { _, perm ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = perm,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            } ?: run {
                if (!loading) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Select any .apk file to inspect package name, SDK versions, native ABIs, DEX count, components, and permissions — or compare two APK builds side by side.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkSummaryCard(title: String, r: ApkAnalysisReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Package: ${r.packageName}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            Text("Version: ${r.versionName} (${r.versionCode})")
            Text("SDK: min ${r.minSdk} / target ${r.targetSdk}")
            Text("Size: ${String.format("%.2f", r.fileSizeBytes / (1024f * 1024f))} MB • DEX files: ${r.dexCount}")
            Text("Native ABIs: ${if (r.abis.isEmpty()) "None (pure DEX)" else r.abis.joinToString(", ")}")
            Text("Components: ${r.activitiesCount} Activities, ${r.servicesCount} Services, ${r.receiversCount} Receivers, ${r.providersCount} Providers")
        }
    }
}

@Composable
private fun ApkCompareCard(a: ApkAnalysisReport, b: ApkAnalysisReport) {
    val sizeDiffMb = (b.fileSizeBytes - a.fileSizeBytes) / (1024f * 1024f)
    val addedPerms = b.permissions.toSet() - a.permissions.toSet()
    val removedPerms = a.permissions.toSet() - b.permissions.toSet()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Comparison vs ${b.sourceName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Version: ${a.versionName} (${a.versionCode}) → ${b.versionName} (${b.versionCode})")
            Text("Size delta: ${if (sizeDiffMb >= 0) "+" else ""}${String.format("%.2f", sizeDiffMb)} MB")
            Text("DEX delta: ${a.dexCount} → ${b.dexCount}")
            Text("Added permissions: ${addedPerms.size} • Removed: ${removedPerms.size}")
        }
    }
}

private suspend fun analyzeApkUri(context: Context, uri: Uri): ApkAnalysisReport? = withContext(Dispatchers.IO) {
    val tempFile = File.createTempFile("inspect_", ".apk", context.cacheDir)
    return@withContext try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { out -> input.copyTo(out) }
        } ?: return@withContext null

        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS
        @Suppress("DEPRECATION")
        val pkgInfo: PackageInfo? = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageArchiveInfo(
                tempFile.absolutePath,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            context.packageManager.getPackageArchiveInfo(tempFile.absolutePath, flags)
        }

        val abis = sortedSetOf<String>()
        var dexCount = 0
        runCatching {
            ZipFile(tempFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("classes") && name.endsWith(".dex")) dexCount++
                    if (name.startsWith("lib/") && name.count { it == '/' } >= 2) {
                        abis.add(name.substringAfter("lib/").substringBefore('/'))
                    }
                }
            }
        }

        val appInfo = pkgInfo?.applicationInfo
        @Suppress("DEPRECATION")
        val versionCode = if (Build.VERSION.SDK_INT >= 28) pkgInfo?.longVersionCode ?: 0L else (pkgInfo?.versionCode?.toLong() ?: 0L)
        ApkAnalysisReport(
            sourceName = uri.lastPathSegment ?: tempFile.name,
            packageName = pkgInfo?.packageName ?: "Unknown / Invalid APK",
            versionName = pkgInfo?.versionName ?: "—",
            versionCode = versionCode,
            minSdk = if (Build.VERSION.SDK_INT >= 24) appInfo?.minSdkVersion ?: 0 else 0,
            targetSdk = appInfo?.targetSdkVersion ?: 0,
            permissions = pkgInfo?.requestedPermissions?.toList().orEmpty().sorted(),
            activitiesCount = pkgInfo?.activities?.size ?: 0,
            servicesCount = pkgInfo?.services?.size ?: 0,
            receiversCount = pkgInfo?.receivers?.size ?: 0,
            providersCount = pkgInfo?.providers?.size ?: 0,
            abis = abis.toList(),
            dexCount = dexCount,
            fileSizeBytes = tempFile.length()
        )
    } catch (_: Throwable) {
        null
    } finally {
        tempFile.delete()
    }
}

private fun shareReportMarkdown(context: Context, rep: ApkAnalysisReport, cmp: ApkAnalysisReport?) {
    val md = buildString {
        appendLine("# APK Analysis: ${rep.packageName}")
        appendLine("- Version: ${rep.versionName} (${rep.versionCode})")
        appendLine("- SDK: min ${rep.minSdk} / target ${rep.targetSdk}")
        appendLine("- ABIs: ${rep.abis.joinToString(", ").ifEmpty { "None" }}")
        appendLine("- DEX count: ${rep.dexCount}")
        appendLine("- Permissions (${rep.permissions.size}):")
        rep.permissions.forEach { appendLine("  - $it") }
        if (cmp != null) {
            appendLine()
            appendLine("## Compared against: ${cmp.packageName} (${cmp.versionName})")
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "APK Report: ${rep.packageName}")
        putExtra(Intent.EXTRA_TEXT, md)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share APK Report")) }
        .onFailure { Toast.makeText(context, it.message ?: "Share failed", Toast.LENGTH_SHORT).show() }
}
