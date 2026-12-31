@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package moe.shizuku.manager.module.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.R
import moe.shizuku.manager.module.ModuleSettings
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.SettingsRow
import moe.shizuku.manager.ui.compose.SwitchSettingsRow
import moe.shizuku.manager.ui.theme.OmniShapes
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.CustomTabsHelper
import moe.shizuku.manager.utils.SafeIntentUtils

@Composable
fun AppUpdateSettingsGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var appUpdateChannel by remember { mutableStateOf(ModuleSettings.getAppUpdateChannel()) }
    var appAutoCheck by remember { mutableStateOf(ModuleSettings.isAppUpdateAutoCheckEnabled()) }
    var appUpdateFrequency by remember { mutableStateOf(ModuleSettings.getAppUpdateFrequency()) }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateResult by remember { mutableStateOf<SheveryAppUpdateResult?>(null) }

    val pendingVersion = remember { mutableStateOf<String?>(null) }
    val pendingUrl = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val storedVersion = ModuleSettings.getPendingUpdateVersion()
        val storedUrl = ModuleSettings.getPendingUpdateUrl()
        val storedValid = !storedVersion.isNullOrEmpty() && !storedUrl.isNullOrEmpty() &&
            SheveryUpdateChecker.isTagNewerThanInstalled(storedVersion) &&
            !ModuleSettings.isUpdateDismissed(storedVersion)
        if (storedValid) {
            pendingVersion.value = storedVersion
            pendingUrl.value = storedUrl
        } else {
            ModuleSettings.clearPendingUpdate()
            pendingVersion.value = null
            pendingUrl.value = null
        }
    }
    val version = pendingVersion.value
    val url = pendingUrl.value
    val showPendingInstall = remember { mutableStateOf(false) }
    if (!version.isNullOrEmpty() && !url.isNullOrEmpty()) {
        if (showPendingInstall.value) {
            SheveryAppUpdateDialog(
                result = SheveryAppUpdateResult(
                    hasUpdate = true,
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestVersion = version,
                    releaseTitle = null,
                    releaseNotes = null,
                    downloadUrl = url,
                    htmlUrl = null,
                    isPreRelease = false,
                    publishedAt = null,
                    error = null
                ),
                onDismiss = { showPendingInstall.value = false },
            )
        }
        Surface(
            onClick = { showPendingInstall.value = true },
            shape = OmniShapes.Dialog,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(OmniTokens.hairlineWidth, OmniTokens.hairlineColor()),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_outline_info_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_update_available_title, version),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.home_update_available_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                IconButton(
                    onClick = {
                        ModuleSettings.dismissPendingUpdate(version)
                        pendingVersion.value = null
                        pendingUrl.value = null
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss update",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }

    SettingsGroup(title = stringResource(R.string.shevery_update_group_title)) {
        SettingsRow(
            icon = R.drawable.ic_server_restart,
            title = stringResource(R.string.shevery_update_check_title),
            summary = stringResource(R.string.shevery_update_check_summary) + " (${BuildConfig.VERSION_NAME})",
            onClick = {
                scope.launch {
                    isCheckingAppUpdate = true
                    try {
                        appUpdateResult = SheveryUpdateChecker.getInstance().checkAppUpdate(context)
                    } catch (e: Exception) {
                        appUpdateResult = SheveryAppUpdateResult(
                            hasUpdate = false,
                            currentVersion = BuildConfig.VERSION_NAME,
                            latestVersion = null,
                            releaseTitle = null,
                            releaseNotes = null,
                            downloadUrl = null,
                            htmlUrl = null,
                            isPreRelease = false,
                            publishedAt = null,
                            error = e.message ?: "check_failed"
                        )
                    } finally {
                        isCheckingAppUpdate = false
                    }
                }
            }
        )
        GroupDivider()
        AppUpdateChannelDropdown(
            selected = appUpdateChannel,
            onSelect = {
                appUpdateChannel = it
                ModuleSettings.setAppUpdateChannel(it)
            }
        )
        GroupDivider()
        SwitchSettingsRow(
            icon = R.drawable.ic_outline_notifications_active_24,
            title = stringResource(R.string.shevery_update_auto_check),
            summary = stringResource(R.string.shevery_update_auto_check_summary),
            checked = appAutoCheck,
            onCheckedChange = {
                appAutoCheck = it
                ModuleSettings.setAppUpdateAutoCheckEnabled(it)
            }
        )
        if (appAutoCheck) {
            GroupDivider()
            UpdateFrequencyDropdown(
                selected = appUpdateFrequency,
                onSelect = {
                    appUpdateFrequency = it
                    ModuleSettings.setAppUpdateFrequency(it)
                }
            )
        }
    }

    if (isCheckingAppUpdate) {
        AlertDialog(
            onDismissRequest = { isCheckingAppUpdate = false },
            title = { Text(stringResource(R.string.shevery_update_check_title)) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    LoadingIndicator(modifier = Modifier.size(28.dp))
                    Text(stringResource(R.string.shevery_update_checking))
                }
            },
            confirmButton = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = OmniShapes.Dialog
        )
    }

    appUpdateResult?.let { result ->
        SheveryAppUpdateDialog(
            result = result,
            onDismiss = { appUpdateResult = null }
        )
    }
}

@Composable
private fun AppUpdateChannelDropdown(
    selected: ModuleSettings.AppUpdateChannel,
    onSelect: (ModuleSettings.AppUpdateChannel) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val entries = ModuleSettings.AppUpdateChannel.entries

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        SettingsRow(
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            icon = R.drawable.ic_outline_info_24,
            title = stringResource(R.string.shevery_update_channel),
            summary = stringResource(selected.labelRes),
            onClick = { expanded = true },
            trailing = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            }
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            entries.forEach { channel ->
                DropdownMenuItem(
                    text = { Text(stringResource(channel.labelRes)) },
                    onClick = {
                        onSelect(channel)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
internal fun SheveryAppUpdateDialog(
    result: SheveryAppUpdateResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val updateState by AppUpdateController.state.collectAsStateWithLifecycle()

    LaunchedEffect(updateState.pendingConfirmIntent) {
        val pending = updateState.pendingConfirmIntent ?: return@LaunchedEffect
        val launched = runCatching {
            if (SafeIntentUtils.isSafeInstallerIntent(context, pending)) {
                val safeIntent = SafeIntentUtils.sanitizeInstallerIntent(pending).apply {
                    if (context !is android.app.Activity) {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(safeIntent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        AppUpdateController.consumePendingConfirmIntent()
        if (launched) onDismiss()
    }

    val latestVersion = result.latestVersion
    if (result.hasUpdate && !latestVersion.isNullOrBlank()) {
        val sheetState = when (updateState.phase) {
            AppUpdatePhase.Idle -> if (updateState.pendingConfirmIntent != null) {
                InAppUpdateState.ReadyToInstall
            } else {
                InAppUpdateState.Available
            }
            AppUpdatePhase.Downloading -> InAppUpdateState.Downloading(
                progress = updateState.progress,
                downloadedBytes = updateState.downloadedBytes,
                totalBytes = updateState.totalBytes,
                bytesPerSecond = updateState.bytesPerSecond,
                etaSeconds = updateState.etaSeconds,
                isInstalling = false
            )
            AppUpdatePhase.Installing -> InAppUpdateState.Downloading(
                progress = 1f,
                downloadedBytes = updateState.downloadedBytes,
                totalBytes = updateState.totalBytes,
                bytesPerSecond = 0L,
                etaSeconds = 0L,
                isInstalling = true
            )
            AppUpdatePhase.Failed -> InAppUpdateState.Error(
                updateState.errorMessage ?: stringResource(R.string.shevery_update_install_failed_title)
            )
        }

        val info = remember(result, latestVersion, sheetState) {
            UpdateInfo(
                installedVersion = result.currentVersion,
                newVersion = latestVersion,
                appName = "OmniShizuku",
                isPreRelease = result.isPreRelease,
                downloadSizeBytes = result.downloadSizeBytes,
                changelogMarkdown = result.releaseNotes.orEmpty(),
                downloadUrl = result.downloadUrl ?: result.htmlUrl.orEmpty(),
                releaseUrl = result.htmlUrl,
                updateState = sheetState
            )
        }

        InAppUpdateBottomSheet(
            updateInfo = info,
            onUpdateClick = { AppUpdateController.startUpdate(context, result) },
            onInstallClick = {
                val pending = updateState.pendingConfirmIntent
                if (pending != null && SafeIntentUtils.isSafeInstallerIntent(context, pending)) {
                    runCatching {
                        val safeIntent = SafeIntentUtils.sanitizeInstallerIntent(pending).apply {
                            if (context !is android.app.Activity) {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                        context.startActivity(safeIntent)
                        AppUpdateController.consumePendingConfirmIntent()
                        onDismiss()
                    }
                } else {
                    AppUpdateController.startUpdate(context, result)
                }
            },
            onRetryClick = { AppUpdateController.startUpdate(context, result) },
            onIgnoreClick = {
                ModuleSettings.dismissPendingUpdate(latestVersion)
                AppUpdateController.resetError()
                onDismiss()
            },
            onLaterClick = {
                AppUpdateController.resetError()
                onDismiss()
            },
            onCancelDownloadClick = {
                AppUpdateController.cancelUpdate(context)
                onDismiss()
            },
            onDismissRequest = {
                AppUpdateController.resetError()
                onDismiss()
            },
            onLinkClick = { url -> CustomTabsHelper.launchUrlOrCopy(context, url) }
        )
        return
    }

    // Compact dialog for up-to-date or error check results
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            if (result.error != null) {
                Text(stringResource(R.string.shevery_update_check_failed, result.error))
            } else {
                Text(stringResource(R.string.shevery_update_up_to_date, result.currentVersion))
            }
        },
        text = if (result.error != null) {
            { Text(result.error, style = MaterialTheme.typography.bodyMedium) }
        } else {
            null
        },
        confirmButton = {},
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = OmniShapes.Dialog
    )
}
