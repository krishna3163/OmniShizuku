@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package moe.shizuku.manager.about

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.module.update.SheveryAppUpdateDialog
import moe.shizuku.manager.module.update.SheveryAppUpdateResult
import moe.shizuku.manager.module.update.SheveryUpdateChecker
import moe.shizuku.manager.R
import moe.shizuku.manager.app.AppActivity
import moe.shizuku.manager.settings.DeveloperFeatures
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.SettingsRow
import moe.shizuku.manager.ui.compose.GroupDivider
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
                    item {
                        AboutHeader()
                    }
                    
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    item {
                        AboutDescriptionCard()
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    item {
                        AboutDeveloperCard()
                    }

                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }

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
                                        // Keep the home card in sync: refresh pending update on a live check,
                                        // and clear it once no newer release exists (so it never advertises an old version.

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

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    item {
                        AboutVersioningCard()
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    item {
                        AboutLinksGroup()
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    item {
                        AboutLicensesGroup()
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Open Source Project",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)
                        )
                    }
                }

                if (isCheckingUpdate) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {},
                        title = { Text(stringResource(R.string.shevery_update_check_title)) },
                        text = {
                            androidx.compose.foundation.layout.Row(
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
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
    private fun AboutHeader() {
        val context = androidx.compose.ui.platform.LocalContext.current
        val appIcon = remember(context) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(context.packageName)
                val bitmap = drawable.toBitmap(192, 192)
                bitmap.asImageBitmap()
            }.getOrNull()
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(vertical = 32.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = "App Icon",
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .combinedClickable(
                                onClick = {
                                    Toast.makeText(
                                        context,
                                        "OmniShizuku v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Long-press to unlock developer tools",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onLongClick = {
                                    DeveloperFeatures.unlockEssentialsHub(context)
                                    Toast.makeText(
                                        context,
                                        R.string.developer_essentials_hub_unlocked,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

            }
        }
    }

    @Composable
    private fun AboutDescriptionCard() {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "What is OmniShizuku?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = "OmniShizuku is the universal Android system evolution bridging normal applications with privileged APIs directly via Root, Wireless ADB, and Dhizuku Device Owner. Engineered for smartphones, Android TV, Wear OS smartwatches, and tablets.",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    @Composable
    private fun AboutDeveloperCard() {
        val context = this@AboutActivity
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Creator & Lead Architect",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = "Krishna (krishna3163)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Lead Architect & Developer of OmniShizuku. Creator of Multi-Platform Android TV and Wear OS support, modern CI/CD automation, and unified privilege systems.",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                OutlinedButton(
                    onClick = {
                        CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163")
                    }
                ) {
                    Text("Visit GitHub Profile")
                }
            }
        }
    }

    @Composable
    private fun AboutVersioningCard() {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = "Release v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    text = "OmniShizuku brings together Shizuku ADB, Dhizuku Device Owner, and universal multi-device support across smartphone, Android TV, and Wear OS platforms.",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    @Composable
    private fun AboutLinksGroup() {
        val context = this@AboutActivity
        SettingsGroup(title = "Resources & Community") {
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = stringResource(R.string.about_source_code_button),
                summary = "github.com/krishna3163/OmniShizuku",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163/OmniShizuku")
               }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = "Developer GitHub",
                summary = "github.com/krishna3163",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_notifications_active_24,
                title = "Releases & Updates",
                summary = "github.com/krishna3163/OmniShizuku/releases",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163/OmniShizuku/releases")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Join Telegram Community",
                summary = "t.me/OmniShizuku",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://t.me/OmniShizuku")
                }
            )
        }
    }

    @Composable
    private fun AboutLicensesGroup() {
        val context = this@AboutActivity
        SettingsGroup(title = "License & Third-Party Credits") {
            SettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = "GNU General Public License v3.0",
                summary = "OmniShizuku is licensed under GPL-3.0. Tap to view LICENSE.",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163/OmniShizuku/blob/main/LICENSE")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Upstream Shizuku (RikkaApps)",
                summary = "Apache-2.0 (`api/` MIT) · combined under GPL-3.0",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/RikkaApps/Shizuku")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Shizuku Forks (Shevery, Shizuku-Next, thedjchi)",
                summary = "Upstream fork architectures & Compose UI base (Apache-2.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/HmnDev-Tech/shevery")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "ShizuTools & UAD-NG",
                summary = "MixedAudio, SoundMaster, LookBack, ThemePatcher, Freeze, Debloater (GPL-3.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/legendsayantan/ShizuTools")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "EnforceDoze (Akylas / ForceDoze)",
                summary = "Aggressive Doze service, sensor control & tunables (GPL-3.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/Akylas/EnforceDoze")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "ShizuWall & Exodus Privacy",
                summary = "Native firewall & DEX scanner (GPL-3.0); tracker DB (ODbL v1.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/AhmetCanArslan/ShizuWall")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Quick-Tile-Settings (RBN-Apps)",
                summary = "Private DNS & USB Debugging QS tiles, auto-revert & shortcuts (GPL-3.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/RBN-Apps/Quick-Tile-Settings")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Dolphy-App (unvoiddd)",
                summary = "Dolphy module integration (GPL-3.0; Flipper-IRDB CC0-1.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/unvoiddd/Dolphy-App")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "wallpaper-apis (you-apps / @Bnyro)",
                summary = "Maven Central wallpaper library for standalone plugin-wallyou (GPL-3.0)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://repo1.maven.org/maven2/io/github/you-apps/wallpaper-apis/")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_baseline_link_24,
                title = "Essentials & Shizuku-Keeper",
                summary = "Caffeinate, battery/watermark utils & wireless boot autostart (MIT)",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/sameerasw/essentials")
                }
            )
            GroupDivider()
            SettingsRow(
                icon = R.drawable.ic_outline_info_24,
                title = "Full Third-Party Notices",
                summary = "View NOTICE for ShizuStore, AxManager, ADNS, ShizuPlus, BlurView & DFRoot note",
                onClick = {
                    CustomTabsHelper.launchUrlOrCopy(context, "https://github.com/krishna3163/OmniShizuku/blob/main/NOTICE")
                }
            )
        }
    }
}
