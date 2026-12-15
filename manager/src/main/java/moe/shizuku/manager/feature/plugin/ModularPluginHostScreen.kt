package moe.shizuku.manager.feature.plugin

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.module.ModuleWebViewActivity
import moe.shizuku.manager.security.safety.AntivirusVerdict
import moe.shizuku.manager.ui.screen.PluginAntivirusDialog

data class ModularPluginSpec(
    val pluginId: String,
    val title: String,
    val subtitle: String,
    val sizeNote: String,
    val highlights: List<String>,
    val icon: ImageVector = Icons.Outlined.Extension,
    val launchExtras: Map<String, String> = emptyMap(),
)

/**
 * Lightweight core `:manager` host screen for extracted Labs modules and standalone plugin APKs.
 * Launches the installed `OmniPluginContract` APK / ADB Module WebUI directly, or guides the user
 * to Antivirus-scanned installation via Labs Store when the plugin is not yet installed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModularPluginHostScreen(
    spec: ModularPluginSpec,
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
    onOpenLabsStore: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pluginState by remember(spec.pluginId) { mutableStateOf<LabPlugin?>(null) }
    var loading by remember(spec.pluginId) { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var busyProgress by remember { mutableStateOf<Float?>(null) }
    var pendingScan by remember { mutableStateOf<PreparedPluginScan.Scanned?>(null) }

    LaunchedEffect(spec.pluginId, refreshTick) {
        loading = true
        val loaded = LabPluginManager.loadPlugins(context)
        val definitionFallback = BuiltInPluginCatalog.curated.firstOrNull { it.id == spec.pluginId }
        pluginState = loaded.firstOrNull { it.id == spec.pluginId }
            ?: definitionFallback?.let { LabPlugin(definition = it, installed = false) }
        loading = false
    }

    fun handleResult(res: PluginOperationResult) {
        val msg = LabPluginManager.handleResultInUi(
            context = context,
            result = res,
            onOpenModuleWebUi = { moduleId ->
                context.startActivity(
                    Intent(context, ModuleWebViewActivity::class.java)
                        .putExtra(ModuleWebViewActivity.EXTRA_MODULE_ID, moduleId)
                )
            }
        )
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
        refreshTick++
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(spec.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshTick++ }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh status")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Companion Plugin Module",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = spec.sizeNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val livePlugin = pluginState
                    val installed = livePlugin?.installed == true
                    Surface(
                        color = if (installed) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Checking plugin status...", style = MaterialTheme.typography.labelMedium)
                            } else if (installed) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                val ver = livePlugin.installedVersion?.let { " · v$it" }.orEmpty()
                                val kindLabel = when {
                                    livePlugin.definition.componentClassName != null -> "Bundled feature"
                                    livePlugin.kind == PluginKind.ADB_MODULE -> "ADB Module WebUI"
                                    else -> "Standalone Plugin APK"
                                }
                                Text(
                                    "Installed ($kindLabel$ver)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                Icon(
                                    Icons.Outlined.Extension,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Modular Plugin — Not installed on device yet",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            if (pluginState?.definition?.componentClassName != null) {
                val bundled = requireNotNull(pluginState)
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Launch access", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (bundled.enabled) "Opening this feature from OmniShizuku is enabled" else "Opening is disabled; any existing background service may continue running",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = bundled.enabled,
                            onCheckedChange = { enabled ->
                                LabPluginManager.setBundledModuleEnabled(context, bundled.id, enabled)
                                refreshTick++
                            },
                            enabled = !loading
                        )
                    }
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Included Capabilities", style = MaterialTheme.typography.titleSmall)
                    spec.highlights.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            busyMessage?.let { status ->
                val animatedProgress by animateFloatAsState(
                    targetValue = (busyProgress ?: 0f).coerceIn(0f, 1f),
                    animationSpec = tween(durationMillis = 150),
                    label = "pluginDownloadProgress"
                )
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            busyProgress?.let { prog ->
                                Text(
                                    text = "${(prog * 100).toInt().coerceIn(0, 100)}%",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        if (busyProgress != null) {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }

            val livePlugin = pluginState
            if (livePlugin?.installed == true) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = LabPluginManager.launchPlugin(context, livePlugin, spec.launchExtras)
                            handleResult(res)
                        }
                    },
                    enabled = busyMessage == null && (livePlugin.definition.componentClassName == null || livePlugin.enabled),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open ${spec.title}")
                }
            } else if (livePlugin != null) {
                Button(
                    onClick = {
                        scope.launch {
                            busyMessage = "Preparing ${spec.title} for antivirus scan..."
                            when (
                                val prep = LabPluginManager.prepareAndScanPlugin(
                                    context = context,
                                    plugin = livePlugin.definition,
                                    onProgress = { busyProgress = it },
                                    onStatus = { busyMessage = it }
                                )
                            ) {
                                is PreparedPluginScan.Scanned -> {
                                    busyMessage = null; busyProgress = null
                                    pendingScan = prep
                                }
                                is PreparedPluginScan.FallbackBrowser -> {
                                    busyMessage = null; busyProgress = null
                                    handleResult(PluginOperationResult.OpenedBrowser(prep.url))
                                }
                                is PreparedPluginScan.InstalledDirectly -> {
                                    busyMessage = null; busyProgress = null
                                    handleResult(PluginOperationResult.Message(prep.message, prep.success))
                                }
                                is PreparedPluginScan.Error -> {
                                    busyMessage = null; busyProgress = null
                                    Toast.makeText(context, prep.message, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    enabled = busyMessage == null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Scan & Install Plugin")
                }
            }

            FilledTonalButton(
                onClick = onOpenLabsStore,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Storefront, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Browse All Plugins in Labs Store")
            }

            OutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Re-check Installed Plugin")
            }
        }
    }

    pendingScan?.let { scanned ->
        PluginAntivirusDialog(
            scanned = scanned,
            onDismiss = {
                scanned.stagedFile.delete()
                pendingScan = null
            },
            onConfirmInstall = {
                pendingScan = null
                scope.launch {
                    busyMessage = "Installing ${spec.title}..."
                    val res = LabPluginManager.installScannedFile(
                        context = context,
                        scanned = scanned,
                        allowUnsafeOverride = scanned.report.verdict == AntivirusVerdict.MALICIOUS,
                        onStatus = { busyMessage = it }
                    )
                    busyMessage = null; busyProgress = null
                    handleResult(res)
                }
            }
        )
    }
}
