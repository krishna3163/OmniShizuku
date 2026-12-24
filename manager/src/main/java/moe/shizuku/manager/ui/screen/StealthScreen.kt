@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package moe.shizuku.manager.ui.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.component.PillButton
import moe.shizuku.manager.ui.component.PillButtonQuiet
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.R
import moe.shizuku.manager.stealth.Action
import moe.shizuku.manager.stealth.ApkType
import moe.shizuku.manager.stealth.StealthTutorialViewModel
import moe.shizuku.manager.stealth.UiState
import moe.shizuku.manager.stealth.MAX_DISPLAY_NAME_LENGTH
import moe.shizuku.manager.stealth.validateDisplayName
import moe.shizuku.manager.stealth.validatePackageName
import moe.shizuku.manager.ui.component.SegmentedColumn
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.ApkUtils.ORIGINAL_PACKAGE_NAME
import moe.shizuku.manager.utils.Diag
import moe.shizuku.manager.utils.ApkUtils.buildApkFilename
import moe.shizuku.manager.utils.ApkUtils.installPackage
import moe.shizuku.manager.utils.ApkUtils.uninstallPackage
import moe.shizuku.manager.utils.ApkUtils.wakeStub
import rikka.core.util.ClipboardUtils
import java.io.File

private const val codeSnippet = """
import android.content.Context
import rikka.shizuku.ShizukuProvider

private fun Context.shizukuPermission() =
    sequenceOf("com.krishna.omnishizuku.permission.API_V23", ShizukuProvider.PERMISSION)
        .mapNotNull { permission -> runCatching { packageManager.getPermissionInfo(permission, 0) }.getOrNull() }
        .firstOrNull()

fun Context.isShizukuInstalled() =
    shizukuPermission() != null

fun Context.getShizukuPackageName() =
    shizukuPermission()?.packageName
"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StealthScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: StealthTutorialViewModel = viewModel()
    val state by vm.uiState.observeAsState(UiState.Idle(Action.HIDE))

    var packageName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var outDir by remember { mutableStateOf<Uri?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingUninstall by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            outDir = tree
            vm.createApk(ApkType.CLONE)
        }
    }

    LaunchedEffect(state) {
        when (val s = state) {
            is UiState.Pending -> when (s.apkType) {
                ApkType.CLONE -> {
                    val dir = outDir
                    if (dir != null) {
                        runCatching { exportApk(context, dir, s.apk) }
                            .onFailure {
                                // The stack is what says where an unexplained NPE came from; the
                                // dialog only has room for the sentence.
                                Diag.error("Stealth", "Could not save the repackaged APK", it)
                                error = it.message ?: it.javaClass.simpleName
                            }
                            .onSuccess { pendingUninstall = true }
                    }
                    vm.refresh()
                }

                ApkType.STUB -> {
                    context.installPackage(s.apk) { ok, msg ->
                        vm.refresh()
                        if (ok) {
                            // Straight after the install, and not on first use: a stub that has
                            // never been started is stopped as far as the platform is concerned,
                            // and stops taking broadcasts - which for an automation app means
                            // silently doing nothing. See wakeStub.
                            wakeStub(context, ORIGINAL_PACKAGE_NAME)
                        } else {
                            error = msg ?: "Install failed"
                        }
                    }
                }
            }

            is UiState.Error -> {
                error = s.error.message ?: s.error.javaClass.simpleName
                vm.refresh()
            }

            else -> Unit
        }
    }

    val action = (state as? UiState.Idle)?.action ?: Action.HIDE
    val busy = state is UiState.Loading || state is UiState.Pending
    val packageNameError = packageName.validatePackageName()
    val displayNameError = displayName.validateDisplayName()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Column { Text(stringResource(R.string.tools_stealth)); Text("Configure supported visibility controls. Detection evasion is not guaranteed.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        )

        if (busy) {
            // The wavy bar is Material 3's expressive indeterminate progress: it reads
            // as "something is running" at a glance without a track to fill.
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
            item {
                val (status, guidance, badgeText) = when (action) {
                    Action.HIDE -> Triple("Original app is visible", "Create a renamed copy to hide the original package name.", "VISIBLE · Default")
                    Action.UNHIDE -> Triple("Original package name is hidden", "Use Unhide to restore the compatibility forwarder for the hidden copy.", "HIDDEN · Stealth Active")
                    Action.REHIDE -> Triple("Renamed copy is active", "Use the action below to remove this copy and rebuild the hidden setup.", "REHIDE · Copy Active")
                }
                val isHidden = action != Action.HIDE
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (isHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(status, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(guidance, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isHidden) Color(0xFF166534) else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isHidden) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (ClipboardUtils.put(context, codeSnippet)) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.toast_copied_to_clipboard),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Shizuku Hidden Status Notice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = stringResource(R.string.stealth_warning_compatibility),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = stringResource(R.string.stealth_warning_compatibility_2),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                                        Text(
                                            "Tap to copy developer code snippet",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.stealth_warning_compatibility_3),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(
                            text = stringResource(R.string.stealth_warning_detection),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Text("Post-Installation Steps", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        StealthStepRow(Icons.Outlined.Sync, stringResource(R.string.stealth_info_reconfigure))
                        StealthStepRow(Icons.Outlined.Description, stringResource(R.string.stealth_info_rish))
                        StealthStepRow(Icons.Outlined.Link, stringResource(R.string.stealth_info_intents))
                        StealthStepRow(Icons.Outlined.VpnKey, stringResource(R.string.stealth_info_update))
                    }
                }
            }

            if (action == Action.HIDE) {
                item {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        modifier = Modifier.fillMaxWidth().televisionTextInput(OutlinedTextFieldDefaults.shape),
                        label = { Text(stringResource(R.string.stealth_package_name)) },
                        supportingText = {
                            Text(
                                packageNameError?.let { stringResource(it) }
                                    ?: stringResource(R.string.stealth_package_name_helper_text)
                            )
                        },
                        isError = packageNameError != null,
                        singleLine = true
                    )
                }

                // The package name is what other apps address the copy by; this is what a person
                // sees it called. Both are the copy's, so both are asked for before it is built -
                // the APK carries the name, and changing it afterwards means hiding again.
                item {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        modifier = Modifier.fillMaxWidth().televisionTextInput(OutlinedTextFieldDefaults.shape),
                        label = { Text(stringResource(R.string.stealth_display_name)) },
                        supportingText = {
                            Text(
                                displayNameError?.let {
                                    stringResource(it, MAX_DISPLAY_NAME_LENGTH)
                                } ?: stringResource(R.string.stealth_display_name_helper_text)
                            )
                        },
                        isError = displayNameError != null,
                        singleLine = true
                    )
                }
            }

            // The stub is the part of this screen nobody expects: Unhide does not put the app
            // back, it puts a forwarding name back. Said here, next to the button, because the
            // label alone cannot carry that.
            if (action != Action.HIDE) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                            Text(
                                text = stringResource(R.string.stealth_stub_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    onClick = {
                        when (action) {
                            Action.HIDE -> {
                                vm.setPackageName(packageName.ifEmpty { null })
                                vm.setDisplayName(displayName.ifEmpty { null })
                                try {
                                    picker.launch(null)
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                                }
                            }

                            Action.UNHIDE -> vm.createApk(ApkType.STUB)

                            Action.REHIDE -> context.uninstallPackage(ORIGINAL_PACKAGE_NAME) { _, _ ->
                                vm.refresh()
                            }
                        }
                    },
                    enabled = !busy && (
                        action != Action.HIDE ||
                            (packageNameError == null && displayNameError == null)
                        )
                ) {
                    Icon(
                        if (action == Action.HIDE) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            when (action) {
                                Action.HIDE -> R.string.stealth_hide
                                Action.UNHIDE -> R.string.stealth_unhide
                                else -> R.string.stealth_hide
                            }
                        )
                    )
                }
            }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = 16.dp,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }

    if (pendingUninstall) {
        AlertDialog(
            onDismissRequest = { pendingUninstall = false },
            title = { Text(stringResource(R.string.stealth_uninstall_required)) },
            text = { Text(stringResource(R.string.stealth_uninstall_message)) },
            confirmButton = {
                PillButton(onClick = {
                    pendingUninstall = false
                    context.uninstallPackage(ORIGINAL_PACKAGE_NAME) { _, _ -> vm.refresh() }
                }) { Text(stringResource(R.string.stealth_uninstall)) }
            },
            dismissButton = {
                PillButtonQuiet(onClick = { pendingUninstall = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    error?.let { message ->
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text(stringResource(R.string.error)) },
            text = { Text(message) },
            confirmButton = {
                PillButton(onClick = { error = null }) { Text(stringResource(android.R.string.ok)) }
            }
        )
    }
}

@Composable
private fun StealthStepRow(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp).padding(top = 2.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun exportApk(context: Context, outDir: Uri, apk: File) {
    val cr = context.contentResolver

    // The picker offers folders from any provider, and only a tree the platform can name by id
    // can be written to this way. Asking here turns an opaque failure from inside the framework
    // into a sentence about the folder.
    val treeDocumentId = runCatching { DocumentsContract.getTreeDocumentId(outDir) }
        .getOrElse {
            throw IllegalStateException(
                "That folder cannot be written to. Pick one on internal storage.", it
            )
        }
    val docUri = DocumentsContract.buildDocumentUriUsingTree(outDir, treeDocumentId)
    val doc = try {
        DocumentsContract.createDocument(
            cr, docUri, "application/vnd.android.package-archive", buildApkFilename()
        )
    } catch (e: Exception) {
        throw IllegalStateException("The folder refused a new file: ${e.message}", e)
    } ?: throw IllegalStateException("Could not create a file in the selected folder")

    val output = cr.openOutputStream(doc)
        ?: throw IllegalStateException("The new file could not be opened for writing")
    output.use { out ->
        apk.inputStream().use { input -> input.copyTo(out) }
    }
}
