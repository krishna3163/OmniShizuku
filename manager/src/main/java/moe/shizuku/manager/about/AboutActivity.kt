@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package moe.shizuku.manager.about

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.dolphy.DOLPHY_COMPANION_PACKAGE
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.module.update.SheveryAppUpdateDialog
import moe.shizuku.manager.module.update.SheveryAppUpdateResult
import moe.shizuku.manager.module.update.SheveryUpdateChecker
import moe.shizuku.manager.settings.DeveloperFeatures
import moe.shizuku.manager.ui.compose.*
import moe.shizuku.manager.utils.CustomTabsHelper

class AboutActivity : AppActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val scope = rememberCoroutineScope()
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var appUpdateResult by remember { mutableStateOf<SheveryAppUpdateResult?>(null) }

            ShizukuExpressiveTheme {
                ShizukuLazyScaffold(
                    title = stringResource(R.string.action_about),
                    onNavigateUp = { finish() }
                ) {
                    item { AboutHeroCard() }
                    item { Spacer(Modifier.height(14.dp)) }
                    item { AboutBuildMetadataCard() }
                    item { Spacer(Modifier.height(14.dp)) }
                    item {
                        SettingsGroup(title = stringResource(R.string.shevery_update_group_title)) {
                            SettingsRow(
                                icon = R.drawable.ic_outline_notifications_active_24,
                                title = stringResource(R.string.shevery_update_check_title),
                                summary = stringResource(R.string.shevery_update_check_summary),
                                onClick = {
                                    scope.launch {
                                        isCheckingUpdate = true
                                        val result = SheveryUpdateChecker.getInstance().checkAppUpdate(this@AboutActivity)
                                        if (result.error == null) {
                                            if (result.hasUpdate && result.downloadUrl != null) {
                                                ModuleSettings.clearDismissedUpdate()
                                                ModuleSettings.setPendingUpdate(
                                                    version = result.latestVersion ?: "",
                                                    url = result.downloadUrl ?: "",
                                                    detectedAt = System.currentTimeMillis()
                                                )
                                            } else {
                                                ModuleSettings.clearPendingUpdate()
                                            }
                                        }
                                        appUpdateResult = result
                                        isCheckingUpdate = false
                                    }
                                }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(14.dp)) }
                    item { AboutCompanionsCard() }
                    item { Spacer(Modifier.height(14.dp)) }
                    item { AboutDeveloperCard() }
                    item { Spacer(Modifier.height(14.dp)) }
                    item {
                        ExpandableAboutSection(
                            title = "Release Notes",
                            subtitle = "What's new in ${BuildConfig.VERSION_NAME}",
                            icon = Icons.Outlined.NewReleases,
                            initiallyExpanded = true
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("• Fixed Dolphy Store HTTP 403 rate-limiting via raw dolphy-plugins-v1 catalog & signed companion management.", style = MaterialTheme.typography.bodySmall)
                                Text("• Unified Material 3 White/Yellow/Dark design across Shizuku, Root, AxManager, Magisk & Dolphy stores.", style = MaterialTheme.typography.bodySmall)
                                Text("• Added modular APK Installer Lab with Shizuku/Root/Dhizuku/Standard/No-Privilege backends, signature & ABI checks.", style = MaterialTheme.typography.bodySmall)
                                Text("• Added Real DNS-over-TLS Benchmark ('Find Best DNS') and multi-backend Private DNS fix.", style = MaterialTheme.typography.bodySmall)
                                Text("• Added dedicated System Tools pill hub (Local Shell, Terminal Apps, Shell, Logs) & measurable Optimization Score.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                    item {
                        ExpandableAboutSection(
                            title = "Licenses & Open-Source Acknowledgements",
                            subtitle = "GPL-3.0, upstream forks & third-party notices",
                            icon = Icons.Outlined.Gavel
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AcknowledgementItem("GNU General Public License v3.0", "OmniShizuku is open-source software licensed under GPL-3.0.") {
                                    CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "${BuildConfig.GITHUB_REPO_URL}/blob/main/LICENSE")
                                }
                                AcknowledgementItem("Shizuku (RikkaApps)", "Upstream Shizuku API & binder bridge (Apache-2.0 / MIT)") {
                                    CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "https://github.com/RikkaApps/Shizuku")
                                }
                                AcknowledgementItem("Shevery / Shizuku-Next / thedjchi", "Material 3 Expressive Compose fork architecture (Apache-2.0)") {
                                    CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "https://github.com/HmnDev-Tech/shevery")
                                }
                                AcknowledgementItem("ShizuTools, EnforceDoze, ShizuWall, Dolphy & Essentials", "Community utilities, firewall, Exodus tracker DB (ODbL), Quick-Tile-Settings & IRDB") {
                                    CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "${BuildConfig.GITHUB_REPO_URL}/blob/main/NOTICE")
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                    item {
                        ExpandableAboutSection(
                            title = "Third-Party Dependencies",
                            subtitle = "Core AndroidX, Compose & cryptographic libraries",
                            icon = Icons.Outlined.Extension
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("• Jetpack Compose BOM & Material 3 Expressive UI", style = MaterialTheme.typography.bodySmall)
                                Text("• AndroidX Room, WorkManager & Lifecycle", style = MaterialTheme.typography.bodySmall)
                                Text("• Android apksig & ARSCLib (APK verification & inspection)", style = MaterialTheme.typography.bodySmall)
                                Text("• libsu (Root shell management) & Dhizuku-API", style = MaterialTheme.typography.bodySmall)
                                Text("• OkHttp, Kotlinx Serialization, BouncyCastle & ZXing", style = MaterialTheme.typography.bodySmall)
                                Text("• Sentry Android SDK (GlitchTip crash & performance diagnostics)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                    item {
                        ExpandableAboutSection(
                            title = "Privacy, Terms & Support Links",
                            subtitle = "GlitchTip & Bugsink crash diagnostics • Community & issue tracker",
                            icon = Icons.Outlined.PrivacyTip
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "GlitchTip (Sentry-compatible SDK) is connected with low-overhead tracing (0.01 sample rate), and manual log export or an optional custom Bugsink/GlitchTip DSN remains available.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "https://t.me/OmniShizuku") }) {
                                        Text("Telegram Community")
                                    }
                                    OutlinedButton(onClick = { CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, BuildConfig.GITHUB_REPO_URL) }) {
                                        Text("GitHub Repo")
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = "OmniShizuku • Open Source GPLv3",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp)
                        )
                    }
                }

                if (isCheckingUpdate) {
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text(stringResource(R.string.shevery_update_check_title)) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                                Text(stringResource(R.string.shevery_update_checking))
                            }
                        },
                        confirmButton = {},
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.extraLarge
                    )
                }

                appUpdateResult?.let { result ->
                    SheveryAppUpdateDialog(
                        result = result,
                        onDismiss = { appUpdateResult = null }
                    )
                }
            }
        }
    }

    @Composable
    private fun AboutHeroCard() {
        val context = LocalContext.current
        val appIcon = remember(context) {
            runCatching {
                context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192).asImageBitmap()
            }.getOrNull()
        }

        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = "OmniShizuku Logo",
                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(22.dp))
                    )
                }
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .combinedClickable(
                                onClick = {
                                    Toast.makeText(
                                        context,
                                        "Channel: ${BuildConfig.BUILD_CHANNEL} • Long-press to unlock developer tools",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onLongClick = {
                                    DeveloperFeatures.unlockEssentialsHub(context)
                                    Toast.makeText(context, R.string.developer_essentials_hub_unlocked, Toast.LENGTH_SHORT).show()
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    @Composable
    private fun AboutBuildMetadataCard() {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Build Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                MetadataRow("Application ID", BuildConfig.APPLICATION_ID)
                MetadataRow("Version", "${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})")
                MetadataRow("Build Channel", BuildConfig.BUILD_CHANNEL)
                MetadataRow("Build Date", BuildConfig.BUILD_DATE_UTC)
                MetadataRow("Git Commit", BuildConfig.GIT_COMMIT_HASH)
                MetadataRow("Device API", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            }
        }
    }

    @Composable
    private fun MetadataRow(label: String, value: String) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        }
    }

    @Composable
    private fun AboutCompanionsCard() {
        val context = LocalContext.current
        val companions = remember(context) {
            listOf(
                "Dolphy Hardware Lab" to DOLPHY_COMPANION_PACKAGE,
                "Universal Debloater" to "com.krishna.omnishizuku.plugin.debloater",
                "EnforceDoze" to "com.krishna.omnishizuku.plugin.enforcedoze",
                "ShizuTools Suite" to "com.krishna.omnishizuku.plugin.shizutools"
            ).map { (name, pkg) ->
                val ver = runCatching {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0).versionName
                }.getOrNull()
                Triple(name, pkg, ver)
            }
        }

        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Installed Companions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                companions.forEach { (name, _, ver) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = if (ver != null) "Installed (v$ver)" else "Not installed",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ver != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun AboutDeveloperCard() {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Developer Information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Krishna (krishna3163)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Lead Architect & Maintainer of OmniShizuku — multi-backend privilege automation, Material 3 UI, and companion plugin ecosystem.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "https://github.com/krishna3163") }) {
                        Text("GitHub Profile")
                    }
                    OutlinedButton(onClick = { CustomTabsHelper.launchUrlOrCopy(this@AboutActivity, "${BuildConfig.GITHUB_REPO_URL}/releases") }) {
                        Text("Releases")
                    }
                }
            }
        }
    }

    @Composable
    private fun ExpandableAboutSection(
        title: String,
        subtitle: String,
        icon: ImageVector,
        initiallyExpanded: Boolean = false,
        content: @Composable () -> Unit
    ) {
        var expanded by remember { mutableStateOf(initiallyExpanded) }
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded }
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(
                        if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null
                    )
                }
                AnimatedVisibility(visible = expanded) {
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
                        HorizontalDivider(Modifier.padding(bottom = 10.dp))
                        content()
                    }
                }
            }
        }
    }

    @Composable
    private fun AcknowledgementItem(title: String, summary: String, onClick: () -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
