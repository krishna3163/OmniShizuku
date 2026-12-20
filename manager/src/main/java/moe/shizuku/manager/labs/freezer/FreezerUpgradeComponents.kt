// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * Copyright (C) 2026 OmniShizuku Contributors
 */

package moe.shizuku.manager.labs.freezer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.labs.common.components.LabActionButton
import moe.shizuku.manager.labs.common.components.LabAdvancedSlider
import moe.shizuku.manager.labs.common.components.LabAdvancedSwitch
import moe.shizuku.manager.labs.common.components.LabButtonVariant
import moe.shizuku.manager.labs.common.components.LabCardStatus
import moe.shizuku.manager.labs.common.components.LabEmptyState
import moe.shizuku.manager.labs.common.components.LabHoldToConfirmButton
import moe.shizuku.manager.labs.common.components.LabInfoCard
import moe.shizuku.manager.labs.common.components.LabOperationProgressCard
import moe.shizuku.manager.labs.common.components.LabOperationState
import moe.shizuku.manager.labs.common.components.LabProfilePreset
import moe.shizuku.manager.labs.common.components.LabSectionHeader
import moe.shizuku.manager.labs.common.components.LabSegmentedSelector

/**
 * Displays real package counts computed from verified [FreezerAppSnapshot] records.
 */
@Composable
fun FreezerOverviewStatsPanel(
    stats: FreezerOverviewStats,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabSectionHeader(
            title = "Overview",
            supportingText = "Counts reflect the latest verified package state on this device."
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabInfoCard(
                title = "Total",
                description = "${stats.unfrozenCount} active",
                icon = Icons.Outlined.Apps,
                metricText = stats.totalCount.toString(),
                modifier = Modifier.weight(1f)
            )
            LabInfoCard(
                title = "Frozen",
                description = if (stats.selectedCount > 0) "${stats.selectedCount} selected" else "Suspended",
                icon = Icons.Outlined.AcUnit,
                status = if (stats.frozenCount > 0) LabCardStatus.ACTIVE else LabCardStatus.READY,
                statusLabel = if (stats.frozenCount > 0) "Active" else "None",
                metricText = stats.frozenCount.toString(),
                modifier = Modifier.weight(1f)
            )
            LabInfoCard(
                title = "Protected",
                description = "Excluded",
                icon = Icons.Outlined.Shield,
                metricText = stats.protectedCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Filter chips and quick-segmented selector for the upgraded App Freezer list.
 */
@Composable
fun FreezerFilterAndSortBar(
    activeFilter: FreezerDashboardFilter,
    onFilterSelected: (FreezerDashboardFilter) -> Unit,
    activeSort: FreezerUpgradeSortOrder,
    onSortSelected: (FreezerUpgradeSortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val primaryOptions = listOf(
            LabProfilePreset("all", "All", payload = FreezerDashboardFilter.ALL),
            LabProfilePreset("frozen", "Frozen", payload = FreezerDashboardFilter.FROZEN),
            LabProfilePreset("unfrozen", "Active", payload = FreezerDashboardFilter.UNFROZEN)
        )
        val selectedPrimaryId = primaryOptions.firstOrNull { it.payload == activeFilter }?.id ?: ""

        LabSegmentedSelector(
            options = primaryOptions,
            selectedId = selectedPrimaryId,
            onSelect = { onFilterSelected(it.payload) }
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
                items = listOf(
                    FreezerDashboardFilter.USER,
                    FreezerDashboardFilter.SYSTEM,
                    FreezerDashboardFilter.PROTECTED,
                    FreezerDashboardFilter.FAVORITES
                ),
                key = { it.name }
            ) { filter ->
                FilterChip(
                    selected = activeFilter == filter,
                    onClick = {
                        onFilterSelected(if (activeFilter == filter) FreezerDashboardFilter.ALL else filter)
                    },
                    label = { Text(filter.label) }
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items = FreezerUpgradeSortOrder.entries, key = { it.name }) { order ->
                FilterChip(
                    selected = activeSort == order,
                    onClick = { onSortSelected(order) },
                    label = { Text("Sort: ${order.label}") }
                )
            }
        }
    }
}

/**
 * Batch operation summary card displaying exact eligible vs skipped counts before execution.
 */
@Composable
fun FreezerBatchToolbar(
    freezePlan: FreezerBatchPlan,
    unfreezePlan: FreezerBatchPlan,
    operationState: LabOperationState,
    onFreezeSelected: () -> Unit,
    onUnfreezeSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (freezePlan.totalRequested == 0) return

    val skippedInfo = if (freezePlan.skippedProtectedPackages.isNotEmpty()) {
        "${freezePlan.skippedProtectedPackages.size} protected app(s) will be skipped."
    } else {
        "No protected apps in current selection."
    }

    LabInfoCard(
        title = "${freezePlan.totalRequested} app(s) selected",
        description = "${freezePlan.eligiblePackages.size} eligible to freeze · " +
            "${unfreezePlan.eligiblePackages.size} eligible to unfreeze. $skippedInfo",
        status = if (freezePlan.skippedProtectedPackages.isNotEmpty()) {
            LabCardStatus.WARNING
        } else {
            LabCardStatus.READY
        },
        statusLabel = if (freezePlan.skippedProtectedPackages.isNotEmpty()) "Protected skipped" else "Ready",
        isWarning = freezePlan.skippedProtectedPackages.isNotEmpty(),
        modifier = modifier,
        actions = {
            TextButton(
                onClick = onClearSelection,
                enabled = !operationState.isBusy
            ) {
                Text("Clear")
            }
            LabActionButton(
                text = "Unfreeze (${unfreezePlan.eligiblePackages.size})",
                onClick = onUnfreezeSelected,
                variant = LabButtonVariant.SECONDARY,
                enabled = unfreezePlan.eligiblePackages.isNotEmpty() && !operationState.isBusy,
                isLoading = operationState.isBusy
            )
            LabActionButton(
                text = "Freeze (${freezePlan.eligiblePackages.size})",
                onClick = onFreezeSelected,
                variant = LabButtonVariant.DESTRUCTIVE,
                enabled = freezePlan.eligiblePackages.isNotEmpty() && !operationState.isBusy,
                isLoading = operationState.isBusy
            )
        }
    )
}

/**
 * Progress panel wired directly to PR #962's [LabOperationProgressCard] and [LabOperationState].
 */
@Composable
fun FreezerBatchProgressPanel(
    state: LabOperationState,
    currentPackage: String?,
    completedCount: Int,
    totalCount: Int,
    failedCount: Int,
    skippedCount: Int,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state == LabOperationState.IDLE) return

    val progress = if (totalCount > 0) {
        (completedCount + failedCount + skippedCount).toFloat() / totalCount.toFloat()
    } else {
        null
    }
    val detail = buildString {
        if (!currentPackage.isNullOrBlank() && state.isBusy) {
            append("Processing $currentPackage · ")
        }
        append("$completedCount done · $failedCount failed · $skippedCount skipped")
    }

    LabOperationProgressCard(
        title = when (state) {
            LabOperationState.CHECKING_CAPABILITY -> "Checking capability"
            LabOperationState.WAITING_FOR_PERMISSION -> "Permission required"
            LabOperationState.RUNNING -> "Running batch operation"
            LabOperationState.ROLLING_BACK -> "Restoring previous state"
            LabOperationState.SUCCESS -> "Batch complete"
            LabOperationState.FAILED -> "Batch finished with errors"
            LabOperationState.CANCELLED -> "Batch cancelled"
            LabOperationState.IDLE -> ""
        },
        state = state,
        detail = detail,
        progress = progress,
        onCancel = if (state.isBusy) onCancel else null,
        modifier = modifier
    )
}

/**
 * Automation controls backed by validated [LabSliderSpec] ranges and opt-in confirmation.
 */
@Composable
fun FreezerAutomationControlsCard(
    automationEnabled: Boolean,
    preserveWhileCharging: Boolean,
    screenOffDelaySeconds: Float,
    batchCooldownMs: Float,
    hasRequiredPermission: Boolean,
    onAutomationEnabledChange: (Boolean) -> Unit,
    onPreserveWhileChargingChange: (Boolean) -> Unit,
    onScreenOffDelayCommitted: (Float) -> Unit,
    onBatchCooldownCommitted: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabSectionHeader(
            title = "Automation",
            supportingText = "Opt-in triggers always skip protected applications."
        )

        LabAdvancedSwitch(
            title = "Auto-freeze on screen off",
            checked = automationEnabled,
            onCheckedChange = onAutomationEnabledChange,
            description = "Freezes only explicitly eligible apps after the configured delay.",
            statusText = if (automationEnabled) "Enabled" else "Off",
            permissionHint = if (!hasRequiredPermission) "Shizuku or root required" else null,
            disabledReason = "Grant Shizuku or root access before enabling automation.",
            enabled = hasRequiredPermission,
            confirmationMessage = "Protected system and user apps will always be skipped. " +
                "Android battery policies may delay scheduled execution."
        )

        LabAdvancedSwitch(
            title = "Pause while charging",
            checked = preserveWhileCharging,
            onCheckedChange = onPreserveWhileChargingChange,
            description = "Skips automated freeze runs when the device is plugged in.",
            enabled = automationEnabled && hasRequiredPermission
        )

        LabAdvancedSlider(
            title = "Screen-off delay",
            value = screenOffDelaySeconds,
            spec = FreezerLogic.SCREEN_OFF_DELAY_SPEC,
            onValueCommitted = onScreenOffDelayCommitted,
            description = "Wait time after screen turns off before checking eligible apps.",
            enabled = automationEnabled && hasRequiredPermission
        )

        LabAdvancedSlider(
            title = "Batch command cooldown",
            value = batchCooldownMs,
            spec = FreezerLogic.BATCH_COOLDOWN_SPEC,
            onValueCommitted = onBatchCooldownCommitted,
            description = "Delay between sequential package operations during batch runs.",
            enabled = hasRequiredPermission
        )
    }
}

/**
 * Preset selector that always previews targets before applying.
 */
@Composable
fun FreezerPresetSelectorCard(
    presets: List<FreezerPreset>,
    selectedPresetId: String,
    onPresetSelected: (FreezerPreset) -> Unit,
    onPreviewApply: (FreezerPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    if (presets.isEmpty()) return
    val selected = presets.firstOrNull { it.id == selectedPresetId } ?: presets.first()
    val options = presets.take(4).map { preset ->
        LabProfilePreset(id = preset.id, label = preset.name, description = preset.description, payload = preset)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabSectionHeader(
            title = "Presets",
            supportingText = "Review affected packages before applying any preset."
        )
        LabSegmentedSelector(
            options = options,
            selectedId = selected.id,
            onSelect = { onPresetSelected(it.payload) }
        )
        LabInfoCard(
            title = selected.name,
            description = "${selected.description} (${selected.targetPackages.size} package(s) configured)",
            status = LabCardStatus.READY,
            statusLabel = selected.type.label,
            actions = {
                LabActionButton(
                    text = "Preview & Apply",
                    onClick = { onPreviewApply(selected) },
                    variant = LabButtonVariant.SECONDARY,
                    enabled = selected.targetPackages.isNotEmpty()
                )
            }
        )
    }
}

/**
 * Emergency recovery panel for unfreezing eligible user-frozen applications safely.
 */
@Composable
fun FreezerRecoveryPanel(
    frozenUserAppCount: Int,
    operationState: LabOperationState,
    onEmergencyRestoreUserApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabSectionHeader(
            title = "Recovery",
            supportingText = "Restores only user-frozen apps and never blindly alters system packages."
        )
        LabInfoCard(
            title = "Emergency unfreeze",
            description = if (frozenUserAppCount > 0) {
                "$frozenUserAppCount user app(s) are currently frozen. Hold below to restore them."
            } else {
                "No user applications are currently frozen."
            },
            icon = Icons.Outlined.Restore,
            status = if (frozenUserAppCount > 0) LabCardStatus.WARNING else LabCardStatus.READY,
            statusLabel = if (frozenUserAppCount > 0) "$frozenUserAppCount frozen" else "Clean",
            isWarning = frozenUserAppCount > 0
        )
        if (frozenUserAppCount > 0) {
            LabHoldToConfirmButton(
                text = "Hold to unfreeze $frozenUserAppCount user app(s)",
                onConfirmed = onEmergencyRestoreUserApps,
                enabled = !operationState.isBusy
            )
        }
    }
}

/**
 * Displays bounded, persisted App Freezer operation history entries.
 */
@Composable
fun FreezerHistorySection(
    entries: List<FreezerHistoryEntry>,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabSectionHeader(
            title = "Operation history",
            supportingText = "Recent verified freeze, unfreeze, and recovery outcomes.",
            trailingAction = if (entries.isNotEmpty()) {
                {
                    TextButton(onClick = onClearHistory) {
                        Text("Clear")
                    }
                }
            } else {
                null
            }
        )

        if (entries.isEmpty()) {
            LabEmptyState(
                title = "No operations yet",
                message = "Freeze, unfreeze, and recovery results will appear here."
            )
        } else {
            entries.forEach { entry ->
                LabInfoCard(
                    title = "${entry.action.label}: ${entry.appLabel}",
                    description = buildString {
                        append(entry.packageName)
                        append(" · ")
                        append(entry.executionMode)
                        if (entry.isAutomated) append(" · Auto")
                        if (!entry.errorSummary.isNullOrBlank()) {
                            append("\n")
                            append(entry.errorSummary)
                        }
                    },
                    status = if (entry.succeeded) LabCardStatus.READY else LabCardStatus.ERROR,
                    statusLabel = if (entry.succeeded) "Succeeded" else "Failed",
                    isWarning = !entry.succeeded
                )
            }
        }
    }
}

/**
 * Individual app row displaying verified freeze status, protection badge, favorite flag,
 * and expandable package details.
 */
@Composable
fun FreezerAppUpgradeCard(
    app: FreezerAppSnapshot,
    isBusy: Boolean,
    onToggleFreeze: (Boolean) -> Unit,
    onToggleProtected: (Boolean) -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val guard = if (!app.isFrozen) {
        FreezerLogic.canTogglePackage(
            app = app,
            targetFrozen = true,
            inFlightPackages = if (isBusy) setOf(app.packageName) else emptySet()
        )
    } else {
        FreezerToggleGuardResult.Allowed
    }

    val status = when {
        app.isProtected -> LabCardStatus.WARNING
        app.isFrozen -> LabCardStatus.ACTIVE
        else -> LabCardStatus.READY
    }
    val statusLabel = when {
        app.isSystemProtected -> "System protected"
        app.isUserProtected -> "Protected"
        app.isFrozen -> "Frozen"
        else -> "Active"
    }

    LabInfoCard(
        title = app.label,
        description = app.packageName,
        status = status,
        statusLabel = statusLabel,
        isWarning = app.isProtected,
        modifier = modifier,
        expandedContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(if (app.isSystemApp) "System app" else "User app")
                            app.versionName?.let { append(" · v$it") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (app.isFavorite) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = "Favorite",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Favorite",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                LabAdvancedSwitch(
                    title = "Frozen",
                    checked = app.isFrozen,
                    onCheckedChange = onToggleFreeze,
                    description = "Suspends the app using the active Shizuku/root mode.",
                    disabledReason = (guard as? FreezerToggleGuardResult.Blocked)?.reason,
                    enabled = guard is FreezerToggleGuardResult.Allowed,
                    isLoading = isBusy
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    LabActionButton(
                        text = if (app.isFavorite) "Unfavorite" else "Favorite",
                        onClick = { onToggleFavorite(!app.isFavorite) },
                        variant = LabButtonVariant.SECONDARY
                    )
                    if (!app.isSystemProtected) {
                        LabActionButton(
                            text = if (app.isUserProtected) "Unprotect" else "Protect",
                            onClick = { onToggleProtected(!app.isUserProtected) },
                            variant = LabButtonVariant.SECONDARY
                        )
                    }
                }
            }
        }
    )
}
