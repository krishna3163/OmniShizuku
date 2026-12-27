// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.launch
import moe.shizuku.manager.ui.components.actions.OmniButton
import moe.shizuku.manager.ui.components.actions.OmniButtonSize
import moe.shizuku.manager.ui.components.actions.OmniButtonVariant
import moe.shizuku.manager.ui.components.actions.OmniFAB
import moe.shizuku.manager.ui.components.actions.OmniFabSize
import moe.shizuku.manager.ui.components.actions.OmniIconButton
import moe.shizuku.manager.ui.components.actions.OmniIconButtonVariant
import moe.shizuku.manager.ui.components.actions.OmniMenuAction
import moe.shizuku.manager.ui.components.actions.OmniSplitButton
import moe.shizuku.manager.ui.components.communication.OmniAlert
import moe.shizuku.manager.ui.components.communication.OmniCircularProgress
import moe.shizuku.manager.ui.components.communication.OmniEmptyState
import moe.shizuku.manager.ui.components.communication.OmniErrorState
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.ui.components.communication.OmniStatusBadge
import moe.shizuku.manager.ui.components.communication.OmniStatusTone
import moe.shizuku.manager.ui.components.containment.OmniCard
import moe.shizuku.manager.ui.components.containment.OmniCardVariant
import moe.shizuku.manager.ui.components.containment.OmniGlassSurface
import moe.shizuku.manager.ui.components.containment.OmniSectionHeader
import moe.shizuku.manager.ui.components.containment.OmniSurface
import moe.shizuku.manager.ui.components.core.OmniSurfaceState
import moe.shizuku.manager.ui.components.feedback.OmniBottomSheet
import moe.shizuku.manager.ui.components.feedback.OmniConfirmation
import moe.shizuku.manager.ui.components.feedback.OmniDialog
import moe.shizuku.manager.ui.components.feedback.OmniTooltip
import moe.shizuku.manager.ui.components.navigation.OmniTopAppBar
import moe.shizuku.manager.ui.components.progress.OmniDownloadProgress
import moe.shizuku.manager.ui.components.progress.OmniSkeleton
import moe.shizuku.manager.ui.components.selection.OmniRadioButton
import moe.shizuku.manager.ui.components.selection.OmniSegmentedControl
import moe.shizuku.manager.ui.components.selection.OmniSlider
import moe.shizuku.manager.ui.components.textinput.OmniDropdown
import moe.shizuku.manager.ui.components.textinput.OmniSearchField
import moe.shizuku.manager.ui.components.textinput.OmniTextField
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import moe.shizuku.manager.ui.theme.LocalOmniSemanticColors
import moe.shizuku.manager.ui.theme.OmniDesignTokens
import moe.shizuku.manager.ui.theme.OmniShizukuAmoledColorScheme
import moe.shizuku.manager.ui.theme.OmniShizukuDarkColorScheme
import moe.shizuku.manager.ui.theme.OmniShizukuLightColorScheme
import moe.shizuku.manager.ui.theme.OmniShizukuShapes
import moe.shizuku.manager.ui.theme.resolveOmniSemanticColors

private enum class GalleryPreviewTheme(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

/**
 * Internal showcase screen for OmniShizuku's Universal Compose UI Component System.
 * Allows live inspection of Light, Dark, and AMOLED themes plus Loading, Disabled,
 * Error, Success, and interactive states.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OmniComponentGalleryScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var previewTheme by remember { mutableStateOf(GalleryPreviewTheme.DARK) }
    var globalLoading by remember { mutableStateOf(false) }
    var globalEnabled by remember { mutableStateOf(true) }

    val colorScheme = when (previewTheme) {
        GalleryPreviewTheme.LIGHT -> OmniShizukuLightColorScheme
        GalleryPreviewTheme.DARK -> OmniShizukuDarkColorScheme
        GalleryPreviewTheme.AMOLED -> OmniShizukuAmoledColorScheme
    }
    val isDark = previewTheme != GalleryPreviewTheme.LIGHT
    val isAmoled = previewTheme == GalleryPreviewTheme.AMOLED
    val semanticColors = resolveOmniSemanticColors(isDark = isDark, isAmoled = isAmoled)

    CompositionLocalProvider(
        LocalAmoledTheme provides isAmoled,
        LocalOmniSemanticColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = OmniShizukuShapes
        ) {
            GalleryContent(
                previewTheme = previewTheme,
                onThemeChange = { previewTheme = it },
                globalLoading = globalLoading,
                onToggleLoading = { globalLoading = !globalLoading },
                globalEnabled = globalEnabled,
                onToggleEnabled = { globalEnabled = !globalEnabled },
                onBack = onBack,
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun GalleryContent(
    previewTheme: GalleryPreviewTheme,
    onThemeChange: (GalleryPreviewTheme) -> Unit,
    globalLoading: Boolean,
    onToggleLoading: () -> Unit,
    globalEnabled: Boolean,
    onToggleEnabled: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val spacing = OmniDesignTokens.spacing
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var inputText by remember { mutableStateOf("OmniShizuku") }
    var selectedRadio by remember { mutableIntStateOf(0) }
    var sliderValue by remember { mutableFloatStateOf(0.65f) }
    var dropdownValue by remember { mutableStateOf("Balanced") }
    var showDialog by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OmniTopAppBar(
                title = "Component Gallery",
                navigationIcon = {
                    if (onBack != null) {
                        OmniIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            OmniFAB(
                icon = Icons.Filled.Add,
                contentDescription = "Gallery Action",
                onClick = { scope.launch { snackbarHostState.showSnackbar("FAB clicked") } },
                size = OmniFabSize.STANDARD,
                enabled = globalEnabled,
                isLoading = globalLoading
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = spacing.ScreenHorizontal, vertical = spacing.Md),
            verticalArrangement = Arrangement.spacedBy(spacing.Lg)
        ) {
            // Controls
            item {
                OmniSectionHeader(title = "Interactive Controls")
                Spacer(Modifier.height(spacing.Sm))
                OmniSegmentedControl(
                    options = GalleryPreviewTheme.entries.map { it.label },
                    selectedIndex = previewTheme.ordinal,
                    onSelected = { onThemeChange(GalleryPreviewTheme.entries[it]) }
                )
                Spacer(Modifier.height(spacing.Sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.Sm)
                ) {
                    OmniButton(
                        text = if (globalLoading) "Loading: ON" else "Loading: OFF",
                        onClick = onToggleLoading,
                        variant = if (globalLoading) OmniButtonVariant.PRIMARY else OmniButtonVariant.TONAL,
                        size = OmniButtonSize.SMALL
                    )
                    OmniButton(
                        text = if (globalEnabled) "Enabled: ON" else "Enabled: OFF",
                        onClick = onToggleEnabled,
                        variant = if (globalEnabled) OmniButtonVariant.OUTLINED else OmniButtonVariant.DESTRUCTIVE,
                        size = OmniButtonSize.SMALL
                    )
                }
            }

            // Actions
            item {
                OmniSectionHeader(title = "Actions")
                Spacer(Modifier.height(spacing.Sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.Sm)
                ) {
                    OmniButton("Primary", {}, variant = OmniButtonVariant.PRIMARY, enabled = globalEnabled, isLoading = globalLoading)
                    OmniButton("Tonal", {}, variant = OmniButtonVariant.TONAL, enabled = globalEnabled, isLoading = globalLoading)
                    OmniButton("Outlined", {}, variant = OmniButtonVariant.OUTLINED, enabled = globalEnabled, isLoading = globalLoading)
                    OmniButton("Elevated", {}, variant = OmniButtonVariant.ELEVATED, enabled = globalEnabled, isLoading = globalLoading)
                    OmniButton("Text", {}, variant = OmniButtonVariant.TEXT, enabled = globalEnabled, isLoading = globalLoading)
                    OmniButton("Delete", {}, variant = OmniButtonVariant.DESTRUCTIVE, leadingIcon = Icons.Filled.Delete, enabled = globalEnabled, isLoading = globalLoading)
                }
                Spacer(Modifier.height(spacing.Sm))
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.Sm), verticalAlignment = Alignment.CenterVertically) {
                    OmniIconButton(Icons.Filled.Settings, "Standard", {}, variant = OmniIconButtonVariant.STANDARD, enabled = globalEnabled, isLoading = globalLoading)
                    OmniIconButton(Icons.Filled.Edit, "Filled", {}, variant = OmniIconButtonVariant.FILLED, enabled = globalEnabled, isLoading = globalLoading)
                    OmniIconButton(Icons.Filled.PlayArrow, "Tonal", {}, variant = OmniIconButtonVariant.TONAL, enabled = globalEnabled, isLoading = globalLoading)
                    OmniIconButton(Icons.Filled.Info, "Outlined", {}, variant = OmniIconButtonVariant.OUTLINED, enabled = globalEnabled, isLoading = globalLoading)
                }
                Spacer(Modifier.height(spacing.Sm))
                OmniSplitButton(
                    text = "Run Action",
                    onClick = { scope.launch { snackbarHostState.showSnackbar("Primary split action") } },
                    leadingIcon = Icons.Filled.PlayArrow,
                    enabled = globalEnabled,
                    isLoading = globalLoading,
                    menuActions = listOf(
                        OmniMenuAction("edit", "Edit", Icons.Filled.Edit, onClick = {}),
                        OmniMenuAction("delete", "Delete", Icons.Filled.Delete, destructive = true, onClick = {})
                    )
                )
            }

            // Containers
            item {
                OmniSectionHeader(title = "Containers")
                Spacer(Modifier.height(spacing.Sm))
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniCard(variant = OmniCardVariant.EXPRESSIVE, enabled = globalEnabled, onClick = {}) {
                        Text("Expressive Card", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(spacing.Lg))
                    }
                    OmniCard(variant = OmniCardVariant.FILLED, enabled = globalEnabled, onClick = {}) {
                        Text("Filled Card", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(spacing.Lg))
                    }
                    OmniCard(variant = OmniCardVariant.OUTLINED, enabled = globalEnabled, onClick = {}) {
                        Text("Outlined Card", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(spacing.Lg))
                    }
                    OmniSurface(state = OmniSurfaceState.SELECTED) {
                        Text("Selected OmniSurface", style = MaterialTheme.typography.bodyMedium)
                    }
                    OmniGlassSurface {
                        Text("Lightweight OmniGlassSurface (no blur overhead)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Communication
            item {
                OmniSectionHeader(title = "Communication")
                Spacer(Modifier.height(spacing.Sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.Sm), verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniStatusBadge("Connected", OmniStatusTone.SUCCESS)
                    OmniStatusBadge("Warning", OmniStatusTone.WARNING)
                    OmniStatusBadge("Error", OmniStatusTone.ERROR)
                    OmniStatusBadge("Info", OmniStatusTone.INFO)
                    OmniStatusBadge("Idle", OmniStatusTone.NEUTRAL)
                }
                Spacer(Modifier.height(spacing.Sm))
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniAlert("Ready", "All checks passed cleanly.", tone = OmniStatusTone.SUCCESS, icon = Icons.Filled.CheckCircle)
                    OmniAlert("Heads Up", "Wireless debugging port may change after reboot.", tone = OmniStatusTone.WARNING, icon = Icons.Filled.Warning)
                    OmniEmptyState("No Plugins Found", "Try a different filter or search keyword.")
                    OmniErrorState("Sync Failed", "Unable to reach GitHub catalog.", retryLabel = "Retry", onRetry = {})
                }
            }

            // Progress
            item {
                OmniSectionHeader(title = "Progress")
                Spacer(Modifier.height(spacing.Sm))
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniLinearProgress(progress = if (globalLoading) null else sliderValue)
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.Md), verticalAlignment = Alignment.CenterVertically) {
                        OmniCircularProgress()
                        OmniSkeleton(modifier = Modifier.weight(1f))
                    }
                    OmniDownloadProgress(
                        title = "plugin-pack.zip",
                        subtitle = "${(sliderValue * 100).toInt()}% • 12.4 / 19.0 MB",
                        progress = if (globalLoading) null else sliderValue,
                        actionLabel = "Cancel",
                        onAction = {}
                    )
                }
            }

            // Selection
            item {
                OmniSectionHeader(title = "Selection")
                Spacer(Modifier.height(spacing.Sm))
                OmniSlider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    label = "Progress / Level",
                    valueText = "${(sliderValue * 100).toInt()}%",
                    enabled = globalEnabled
                )
                OmniRadioButton(selected = selectedRadio == 0, onClick = { selectedRadio = 0 }, label = "Auto (mDNS)", subtitle = "Recommended wireless mode", enabled = globalEnabled)
                OmniRadioButton(selected = selectedRadio == 1, onClick = { selectedRadio = 1 }, label = "Manual Port", subtitle = "Enter host and port directly", enabled = globalEnabled)
            }

            // Inputs
            item {
                OmniSectionHeader(title = "Inputs")
                Spacer(Modifier.height(spacing.Sm))
                Column(verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniSearchField(query = searchQuery, onQueryChange = { searchQuery = it }, placeholder = "Search components...")
                    OmniTextField(value = inputText, onValueChange = { inputText = it }, label = "Display Name")
                    OmniDropdown(
                        label = "Profile",
                        options = listOf("Balanced", "Performance", "Battery Saver"),
                        selectedOption = dropdownValue,
                        onOptionSelected = { dropdownValue = it },
                        enabled = globalEnabled
                    )
                }
            }

            // Feedback
            item {
                OmniSectionHeader(title = "Feedback")
                Spacer(Modifier.height(spacing.Sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.Sm), verticalArrangement = Arrangement.spacedBy(spacing.Sm)) {
                    OmniButton("Dialog", { showDialog = true }, variant = OmniButtonVariant.OUTLINED, size = OmniButtonSize.SMALL)
                    OmniButton("Confirm", { showConfirm = true }, variant = OmniButtonVariant.DESTRUCTIVE, size = OmniButtonSize.SMALL)
                    OmniButton("Bottom Sheet", { showSheet = true }, variant = OmniButtonVariant.TONAL, size = OmniButtonSize.SMALL)
                    OmniTooltip(text = "Accessible OmniTooltip preview") {
                        OmniButton("Tooltip", {}, variant = OmniButtonVariant.TEXT, size = OmniButtonSize.SMALL)
                    }
                }
                Spacer(Modifier.height(spacing.Xxxl))
            }
        }
    }

    if (showDialog) {
        OmniDialog(
            title = "Sample OmniDialog",
            onDismissRequest = { showDialog = false },
            confirmButton = { OmniButton("Close", { showDialog = false }, size = OmniButtonSize.SMALL) }
        ) {
            Text("Driven entirely by OmniDesignTokens.")
        }
    }
    if (showConfirm) {
        OmniConfirmation(
            title = "Delete Item?",
            message = "This action cannot be undone.",
            confirmText = "Delete",
            destructive = true,
            onConfirm = { showConfirm = false },
            onDismiss = { showConfirm = false }
        )
    }
    if (showSheet) {
        OmniBottomSheet(onDismissRequest = { showSheet = false }, title = "Sample Bottom Sheet") {
            Text("Standardized modal bottom sheet using OmniShapes.BottomSheet.")
            Spacer(Modifier.height(spacing.Lg))
            OmniButton("Done", { showSheet = false }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(spacing.Lg))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OmniComponentGalleryPreview() {
    OmniComponentGalleryScreen()
}
