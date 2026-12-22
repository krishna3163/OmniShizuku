package moe.shizuku.manager.feature.plugin

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniCircularProgress
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniExpressiveCard
import moe.shizuku.manager.ui.components.navigation.OmniTopAppBar
import moe.shizuku.manager.ui.components.selection.OmniSwitchRow
import moe.shizuku.manager.ui.screen.PluginAntivirusDialog
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniSpacing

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
            OmniTopAppBar(
                title = spec.title,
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
                .padding(
                    start = OmniSpacing.ScreenHorizontal,
                    end = OmniSpacing.ScreenHorizontal,
                    top = OmniSpacing.Sm,
                    bottom = bottomPadding + OmniSpacing.Xxl
                ),
            verticalArrangement = Arrangement.spacedBy(OmniSpacing.Lg)
        ) {
            OmniExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(OmniSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Md)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = OmniShapes.Medium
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
                    if (loading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
                        ) {
                            OmniCircularProgress(modifier = Modifier.size(18.dp))
                            Text("Checking plugin status...", style = MaterialTheme.typography.labelMedium)
                        }
                    } else if (installed) {
                        val ver = livePlugin.installedVersion?.let { " · v$it" }.orEmpty()
                        val kindLabel = when {
                            livePlugin.definition.componentClassName != null -> "Bundled feature"
                            livePlugin.kind == PluginKind.ADB_MODULE -> "ADB Module WebUI"
                            else -> "Standalone Plugin APK"
                        }
                        OmniStatusBadge(
                            label = "Installed ($kindLabel$ver)",
                            tone = OmniStatusTone.SUCCESS
                        )
                    } else {
                        OmniStatusBadge(
                            label = "Not installed on device yet",
                            tone = OmniStatusTone.NEUTRAL
                        )
                    }
                }
            }

            if (pluginState?.definition?.componentClassName != null) {
                val bundled = requireNotNull(pluginState)
                OmniExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                    OmniSwitchRow(
                        title = "Launch access",
                        subtitle = if (bundled.enabled) {
                            "Opening this feature from OmniShizuku is enabled"
                        } else {
                            "Opening is disabled; any existing background service may continue running"
                        },
                        checked = bundled.enabled,
                        enabled = !loading,
                        onCheckedChange = { enabled ->
                            LabPluginManager.setBundledModuleEnabled(context, bundled.id, enabled)
                            refreshTick++
                        }
                    )
                }
            }

            OmniExpressiveCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(OmniSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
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
                    shape = OmniShapes.Medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(OmniSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(OmniSpacing.Sm)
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
                        OmniLinearProgress(
                            progress = if (busyProgress != null) animatedProgress else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                }
            }

            val livePlugin = pluginState
            if (livePlugin?.installed == true) {
                OmniPrimaryButton(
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
                    Spacer(Modifier.width(OmniSpacing.Sm))
                    Text("Open ${spec.title}")
                }
            } else if (livePlugin != null) {
                OmniPrimaryButton(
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
                    Spacer(Modifier.width(OmniSpacing.Sm))
                    Text("Scan & Install Plugin")
                }
            }

            OmniTonalButton(
                onClick = onOpenLabsStore,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Storefront, contentDescription = null)
                Spacer(Modifier.width(OmniSpacing.Sm))
                Text("Browse All Plugins in Labs Store")
            }

            OmniOutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null)
                Spacer(Modifier.width(OmniSpacing.Sm))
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
