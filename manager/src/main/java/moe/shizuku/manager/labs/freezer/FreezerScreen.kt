package moe.shizuku.manager.labs.freezer

import android.content.Context
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabCapabilityBanner
import moe.shizuku.manager.labs.common.LabConfirmationDialog
import moe.shizuku.manager.labs.common.LabOperationEngine
import moe.shizuku.manager.labs.common.LabOperationHistoryDialog
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.common.LabToolId
import moe.shizuku.manager.labs.common.components.LabOperationState
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.ui.component.LabToolScaffold
import moe.shizuku.manager.ui.theme.OmniTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun FreezerScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stateStore by remember { mutableStateOf(FreezerRepository.loadState(context)) }
    var unlocked by rememberSaveable { mutableStateOf(!stateStore.securityConfig.pinEnabled) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var capability by remember { mutableStateOf<LabCapability?>(null) }
    var apps by remember { mutableStateOf<List<FreezableApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(FreezerFilter.ALL) }
    var sortOrder by rememberSaveable { mutableStateOf(FreezerSortOrder.NAME_ASC) }
    var selectedCategory by rememberSaveable { mutableStateOf(AppCategory.ALL) }
    var selectedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detailApp by remember { mutableStateOf<FreezableApp?>(null) }
    var pendingSystemFreezeApp by remember { mutableStateOf<FreezableApp?>(null) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    val appsListState = rememberLazyListState()

    var userProtectedPackages by remember { mutableStateOf(FreezerUpgradeStore.loadUserProtectedPackages(context)) }
    var upgradeFavorites by remember { mutableStateOf(FreezerUpgradeStore.loadFavoritePackages(context)) }
    var presets by remember { mutableStateOf(FreezerUpgradeStore.loadPresets(context)) }
    var selectedPresetId by rememberSaveable { mutableStateOf("") }
    var showPresetEditor by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<FreezerPreset?>(null) }
    var pendingDeletePreset by remember { mutableStateOf<FreezerPreset?>(null) }
    var pendingApplyPreset by remember { mutableStateOf<FreezerPreset?>(null) }
    var upgradeHistory by remember { mutableStateOf(FreezerUpgradeStore.loadHistory(context)) }
    var automationPrefs by remember { mutableStateOf(FreezerUpgradeStore.loadAutomationPrefs(context)) }

    var batchOpState by remember { mutableStateOf(LabOperationState.IDLE) }
    var batchProgress by remember { mutableStateOf<FreezerBatchProgress?>(null) }
    var cancelBatchRequested by remember { mutableStateOf(false) }
    var reconciliationReport by remember { mutableStateOf<FreezerReconciliationReport?>(null) }
    var reconciling by remember { mutableStateOf(false) }

    val batchExecutor = remember(context) {
        FreezerBatchExecutor(gateway = FreezerRepositoryPackageGateway(context))
    }

    val historyEntries by LabOperationHistoryStore.entries.collectAsStateWithLifecycle()
    val freezerHistory = remember(historyEntries) {
        historyEntries.filter { it.toolId == LabToolId.FREEZER }
    }

    fun appendUpgradeHistory(entries: List<FreezerHistoryEntry>) {
        if (entries.isEmpty()) return
        var latest = upgradeHistory
        entries.forEach { entry ->
            latest = FreezerUpgradeStore.appendHistory(context, entry)
        }
        upgradeHistory = latest
    }

    fun runReconciliation(
        currentApps: List<FreezableApp>,
        currentState: FreezerStateStore,
        currentProtected: Set<String>,
        currentFavorites: Set<String>,
        currentCapability: LabCapability?
    ) {
        val snapshots = currentApps.map { app ->
            app.toSnapshot(
                userProtectedPackages = currentProtected,
                favoritePackages = currentFavorites,
                recentManagedTimestamps = currentState.recentFrozenTimestamps
            )
        }
        reconciliationReport = FreezerBatchExecutor.reconcileReport(
            apps = snapshots,
            managedFrozenPackages = currentState.managedFrozenPackages,
            capabilityAvailable = currentCapability?.isAvailable == true,
            checkedAtMs = System.currentTimeMillis()
        )
    }

    fun reload() {
        if (reconciling) return
        scope.launch {
            loading = true
            reconciling = true
            try {
                LabOperationHistoryStore.ensureLoaded(context)
                val loadedState = FreezerRepository.loadState(context)
                val loadedProtected = FreezerUpgradeStore.loadUserProtectedPackages(context)
                val loadedFavorites = FreezerUpgradeStore.loadFavoritePackages(context)
                val loadedPresets = FreezerUpgradeStore.loadPresets(context)
                val loadedHistory = FreezerUpgradeStore.loadHistory(context)
                val loadedAutomation = FreezerUpgradeStore.loadAutomationPrefs(context)
                val loadedCapability = FreezerRepository.checkCapability(context)
                val loadedApps = FreezerRepository.loadInstalledApps(context)

                stateStore = loadedState
                userProtectedPackages = loadedProtected
                upgradeFavorites = loadedFavorites
                presets = loadedPresets
                if (selectedPresetId.isBlank() && loadedPresets.isNotEmpty()) {
                    selectedPresetId = loadedPresets.first().id
                }
                upgradeHistory = loadedHistory
                automationPrefs = loadedAutomation
                capability = loadedCapability
                apps = loadedApps
                runReconciliation(
                    currentApps = loadedApps,
                    currentState = loadedState,
                    currentProtected = loadedProtected,
                    currentFavorites = loadedState.favorites + loadedFavorites,
                    currentCapability = loadedCapability
                )
            } finally {
                reconciling = false
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        reload()
    }

    if (!unlocked) {
        LabToolScaffold(
            title = "App Freezer",
            description = "Protected by Freezer PIN / Biometric lock",
            onBack = onBack,
            bottomPadding = bottomPadding
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("Unlock App Freezer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it; pinError = null },
                    label = { Text("Enter PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = pinError != null
                )
                pinError?.let {
                    Text(it, color = OmniTokens.semanticError(), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        if (FreezerRepository.verifyPin(context, pinInput)) {
                            unlocked = true
                            pinInput = ""
                        } else {
                            pinError = "Incorrect PIN"
                        }
                    }) {
                        Text("Unlock")
                    }
                    if (stateStore.securityConfig.biometricEnabled) {
                        OutlinedButton(onClick = {
                            triggerBiometricUnlock(context) {
                                unlocked = true
                            }
                        }) {
                            Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Biometric")
                        }
                    }
                }
            }
        }
        return
    }

    val filteredApps = remember(apps, searchQuery, filter, sortOrder, selectedCategory) {
        apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.appName.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (filter) {
                FreezerFilter.ALL -> true
                FreezerFilter.USER -> !app.isSystemApp
                FreezerFilter.SYSTEM -> app.isSystemApp
                FreezerFilter.FROZEN -> app.isFrozen
                FreezerFilter.UNFROZEN -> !app.isFrozen
            }
            val matchesCategory = selectedCategory == AppCategory.ALL || app.category == selectedCategory
            matchesQuery && matchesFilter && matchesCategory
        }.let { list ->
            when (sortOrder) {
                FreezerSortOrder.NAME_ASC -> list.sortedWith(
                    compareByDescending<FreezableApp> { it.isFavorite }.thenBy { it.appName.lowercase() }
                )
                FreezerSortOrder.INSTALL_DATE_DESC -> list.sortedByDescending { it.firstInstallTimeMs }
                FreezerSortOrder.LAST_USED_DESC -> list.sortedByDescending { it.lastLaunchTimeMs ?: 0L }
                FreezerSortOrder.SIZE_DESC -> list.sortedByDescending { it.installedSizeBytes ?: 0L }
            }
        }
    }

    val mergedFavorites = remember(stateStore.favorites, upgradeFavorites) {
        stateStore.favorites + upgradeFavorites
    }

    val appSnapshots = remember(apps, userProtectedPackages, mergedFavorites, stateStore.recentFrozenTimestamps) {
        apps.map { app ->
            app.toSnapshot(
                userProtectedPackages = userProtectedPackages,
                favoritePackages = mergedFavorites,
                recentManagedTimestamps = stateStore.recentFrozenTimestamps
            )
        }
    }

    val overviewStats = remember(appSnapshots, selectedPackages) {
        FreezerLogic.computeStats(appSnapshots, selectedPackages)
    }

    val freezeBatchPlan = remember(appSnapshots, selectedPackages) {
        FreezerLogic.planBatchOperation(appSnapshots, selectedPackages, targetFrozen = true)
    }

    val unfreezeBatchPlan = remember(appSnapshots, selectedPackages) {
        FreezerLogic.planBatchOperation(appSnapshots, selectedPackages, targetFrozen = false)
    }

    val emergencyRestoreTargets = remember(appSnapshots, stateStore.managedFrozenPackages) {
        FreezerBatchExecutor.planEmergencyRestore(appSnapshots, stateStore.managedFrozenPackages)
    }

    val dashboard = remember(apps, stateStore, capability) {
        val frozenCount = apps.count { it.isFrozen }
        val systemCount = apps.count { it.isSystemApp }
        FreezerDashboardStats(
            totalInstalled = apps.size,
            frozenCount = frozenCount,
            activeCount = apps.size - frozenCount,
            systemCount = systemCount,
            userCount = apps.size - systemCount,
            freezeMethod = stateStore.freezeMethod,
            permissionStatus = capability?.status ?: moe.shizuku.manager.labs.common.PermissionStatus.SHIZUKU_DISCONNECTED,
            activeMode = capability?.activeMode
        )
    }

    fun runBatchOperation(targets: Set<String>, targetFrozen: Boolean, clearAfter: Boolean = false, label: String? = null) {
        if (targets.isEmpty() || busy) return
        scope.launch {
            busy = true
            cancelBatchRequested = false
            batchOpState = LabOperationState.RUNNING
            val (result, entries) = batchExecutor.executeBatch(
                apps = appSnapshots,
                selectedPackages = targets,
                targetFrozen = targetFrozen,
                cooldownMs = automationPrefs.batchCooldownMs.toLong(),
                isCancelled = { cancelBatchRequested },
                onProgress = { batchProgress = it }
            )
            appendUpgradeHistory(entries)
            batchOpState = when {
                result.cancelled -> LabOperationState.CANCELLED
                result.failedCount > 0 -> LabOperationState.FAILED
                else -> LabOperationState.SUCCESS
            }
            val verb = if (targetFrozen) "Froze" else "Unfroze"
            val suffix = label?.let { " in $it" } ?: ""
            val detail = buildString {
                append("$verb ${result.completedCount} app(s)$suffix")
                if (result.failedCount > 0) append(" · ${result.failedCount} failed")
                if (result.skippedCount > 0) append(" · ${result.skippedCount} skipped")
                if (result.cancelled) append(" (cancelled)")
            }
            Toast.makeText(context, detail, Toast.LENGTH_SHORT).show()
            if (clearAfter) selectedPackages = emptySet()
            busy = false
            reload()
        }
    }

    if (showHistoryDialog) {
        LabOperationHistoryDialog(
            title = "Freezer Operation History",
            entries = freezerHistory,
            onClear = { LabOperationHistoryStore.clear(context, LabToolId.FREEZER) },
            onDismiss = { showHistoryDialog = false }
        )
    }

    pendingSystemFreezeApp?.let { target ->
        LabConfirmationDialog(
            title = "Freeze ${target.appName}?",
            message = buildString {
                append("Package: ${target.packageName}\n")
                if (target.protectionReason != null) {
                    append("\nWARNING: ${target.protectionReason}\n")
                } else {
                    append("\nThis is a system application. Freezing it may affect device features until re-enabled in Recovery.\n")
                }
                append("\nApp data will NOT be deleted.")
            },
            confirmLabel = "Freeze Anyway",
            isDestructive = target.isProtectedCritical,
            onConfirm = {
                pendingSystemFreezeApp = null
                scope.launch {
                    busy = true
                    val res = FreezerRepository.freezePackage(
                        context = context,
                        packageName = target.packageName,
                        allowProtectedOverride = target.isProtectedCritical
                    )
                    appendUpgradeHistory(
                        listOf(
                            batchExecutor.recordSpecialOperation(
                                packageName = target.packageName,
                                appLabel = target.appName,
                                action = FreezerOperationAction.FREEZE,
                                executionMode = capability?.activeMode?.name ?: "UNAVAILABLE",
                                succeeded = res is LabOperationResult.Success,
                                errorSummary = (res as? LabOperationResult.Failure)?.message
                            )
                        )
                    )
                    Toast.makeText(context, resMessage(res), Toast.LENGTH_SHORT).show()
                    busy = false
                    reload()
                }
            },
            onDismiss = { pendingSystemFreezeApp = null }
        )
    }

    if (showPresetEditor) {
        FreezerPresetEditorDialog(
            initialPreset = editingPreset,
            existingPresets = presets,
            candidateApps = appSnapshots,
            onDismiss = {
                showPresetEditor = false
                editingPreset = null
            },
            onSave = { name, type, targetPackages ->
                val protectedSet = userProtectedPackages +
                    apps.filter { it.isProtectedCritical }.map { it.packageName }
                val now = System.currentTimeMillis()
                val existing = editingPreset
                val nextPreset = if (existing == null) {
                    FreezerLogic.createPreset(
                        id = "preset-${UUID.randomUUID()}",
                        name = name,
                        type = type,
                        targetPackages = targetPackages,
                        protectedPackages = protectedSet,
                        existingPresets = presets,
                        nowMs = now
                    )
                } else {
                    FreezerLogic.updatePreset(
                        existing = existing,
                        name = name,
                        type = type,
                        targetPackages = targetPackages,
                        protectedPackages = protectedSet,
                        existingPresets = presets,
                        nowMs = now
                    )
                }
                if (nextPreset != null) {
                    presets = FreezerUpgradeStore.upsertPreset(context, nextPreset, protectedSet)
                    selectedPresetId = nextPreset.id
                    Toast.makeText(
                        context,
                        if (existing == null) "Created preset \"${nextPreset.name}\"" else "Updated preset \"${nextPreset.name}\"",
                        Toast.LENGTH_SHORT
                    ).show()
                    showPresetEditor = false
                    editingPreset = null
                }
            }
        )
    }

    pendingDeletePreset?.let { preset ->
        LabConfirmationDialog(
            title = "Delete \"${preset.name}\"?",
            message = "This removes only the saved preset metadata. No installed apps will be frozen or unfrozen.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                pendingDeletePreset = null
                presets = FreezerUpgradeStore.deletePreset(context, preset.id)
                if (selectedPresetId == preset.id) {
                    selectedPresetId = presets.firstOrNull()?.id.orEmpty()
                }
                Toast.makeText(context, "Deleted preset \"${preset.name}\"", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingDeletePreset = null }
        )
    }

    pendingApplyPreset?.let { preset ->
        val plan = FreezerLogic.planBatchOperation(appSnapshots, preset.targetPackages, targetFrozen = true)
        FreezerPresetPreviewDialog(
            preset = preset,
            plan = plan,
            onConfirmApply = {
                pendingApplyPreset = null
                runBatchOperation(preset.targetPackages, targetFrozen = true, label = preset.name)
            },
            onDismiss = { pendingApplyPreset = null }
        )
    }

    detailApp?.let { app ->
        val isUserProtected = app.packageName in userProtectedPackages
        FreezerAppDetailDialog(
            app = app,
            isUserProtected = isUserProtected,
            onToggleProtected = {
                val nextProtected = !isUserProtected
                userProtectedPackages = FreezerUpgradeStore.setUserProtected(context, app.packageName, nextProtected)
                appendUpgradeHistory(
                    listOf(
                        FreezerHistoryEntry(
                            id = "protect-${System.nanoTime()}",
                            packageName = app.packageName,
                            appLabel = app.appName,
                            action = if (nextProtected) FreezerOperationAction.PROTECT else FreezerOperationAction.UNPROTECT,
                            timestampMs = System.currentTimeMillis(),
                            executionMode = "Local",
                            succeeded = true
                        )
                    )
                )
                Toast.makeText(
                    context,
                    if (nextProtected) "${app.appName} protected" else "${app.appName} unprotected",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { detailApp = null },
            onFreezeOrDefrost = {
                detailApp = null
                if (!app.isFrozen && isUserProtected) {
                    Toast.makeText(context, "Marked as protected by user. Unprotect first.", Toast.LENGTH_SHORT).show()
                } else if (!app.isFrozen && (app.isSystemApp || app.isProtectedCritical) && stateStore.securityConfig.confirmSystemApps) {
                    pendingSystemFreezeApp = app
                } else {
                    scope.launch {
                        busy = true
                        val snapshot = app.toSnapshot(userProtectedPackages, mergedFavorites, stateStore.recentFrozenTimestamps)
                        val result = batchExecutor.executeSingle(snapshot, targetFrozen = !app.isFrozen)
                        result.historyEntry?.let { appendUpgradeHistory(listOf(it)) }
                        val msg = if (result.succeeded) {
                            if (app.isFrozen) "Defrosted ${app.appName}" else "Frozen ${app.appName}"
                        } else {
                            result.errorSummary ?: "Operation failed"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        busy = false
                        reload()
                    }
                }
            },
            onDefrostAndLaunch = {
                detailApp = null
                scope.launch {
                    busy = true
                    val res = FreezerRepository.defrostAndLaunch(context, app.packageName)
                    appendUpgradeHistory(
                        listOf(
                            batchExecutor.recordSpecialOperation(
                                packageName = app.packageName,
                                appLabel = app.appName,
                                action = FreezerOperationAction.DEFROST_AND_LAUNCH,
                                executionMode = capability?.activeMode?.name ?: "UNAVAILABLE",
                                succeeded = res is LabOperationResult.Success,
                                errorSummary = (res as? LabOperationResult.Failure)?.message
                            )
                        )
                    )
                    Toast.makeText(context, resMessage(res), Toast.LENGTH_SHORT).show()
                    busy = false
                    reload()
                }
            },
            onRestorePrevious = {
                detailApp = null
                scope.launch {
                    busy = true
                    val res = FreezerRepository.restorePreviousState(context, app.packageName)
                    appendUpgradeHistory(
                        listOf(
                            batchExecutor.recordSpecialOperation(
                                packageName = app.packageName,
                                appLabel = app.appName,
                                action = FreezerOperationAction.RESTORE_PREVIOUS,
                                executionMode = capability?.activeMode?.name ?: "UNAVAILABLE",
                                succeeded = res is LabOperationResult.Success,
                                errorSummary = (res as? LabOperationResult.Failure)?.message
                            )
                        )
                    )
                    Toast.makeText(context, resMessage(res), Toast.LENGTH_SHORT).show()
                    busy = false
                    reload()
                }
            },
            onPinShortcut = {
                val ok = FreezerRepository.pinDefrostAndLaunchShortcut(context, app)
                Toast.makeText(
                    context,
                    if (ok) "Shortcut request sent to launcher" else "Launcher does not support pinned shortcuts",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onToggleFavorite = {
                val nowFav = app.packageName !in mergedFavorites
                stateStore = FreezerRepository.updateState(context) { st ->
                    val favs = st.favorites.toMutableSet()
                    if (nowFav) favs.add(app.packageName) else favs.remove(app.packageName)
                    st.copy(favorites = favs)
                }
                upgradeFavorites = FreezerUpgradeStore.setFavorite(context, app.packageName, nowFav)
                detailApp = null
                reload()
            },
            onOpenAppInfo = { FreezerRepository.openAppInfo(context, app.packageName) },
            onOpenStore = { FreezerRepository.openInstallSource(context, app.packageName, app.installerPackage) }
        )
    }

    if (showSecurityDialog) {
        FreezerSecuritySettingsDialog(
            state = stateStore,
            onSave = { newState ->
                FreezerRepository.saveState(context, newState)
                stateStore = newState
                showSecurityDialog = false
            },
            onSetPin = { pin ->
                FreezerRepository.setPin(context, pin)
                stateStore = FreezerRepository.loadState(context)
            },
            onClearPin = {
                FreezerRepository.clearPin(context)
                stateStore = FreezerRepository.loadState(context)
            },
            onDismiss = { showSecurityDialog = false }
        )
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            initialPackages = selectedPackages,
            onCreate = { name ->
                val group = FreezerCustomGroup(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    packages = selectedPackages
                )
                stateStore = FreezerRepository.updateState(context) {
                    it.copy(customGroups = it.customGroups + group)
                }
                showCreateGroupDialog = false
                Toast.makeText(context, "Created group \"$name\"", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCreateGroupDialog = false }
        )
    }

    if (showInfoDialog) {
        FreezerInfoDialog(
            capability = capability,
            dashboard = dashboard,
            freezeMethod = stateStore.freezeMethod,
            onGrantShizuku = { LabOperationEngine.requestShizukuPermissionIfNeeded() },
            onDismiss = { showInfoDialog = false }
        )
    }

    val showCapabilityBanner by remember {
        derivedStateOf {
            selectedTab != 0 || (
                appsListState.firstVisibleItemIndex == 0 &&
                    appsListState.firstVisibleItemScrollOffset < 24
                )
        }
    }

    LabToolScaffold(
        title = "App Freezer",
        onBack = onBack,
        bottomPadding = bottomPadding,
        actions = {
            IconButton(onClick = { showInfoDialog = true }) {
                Icon(Icons.Outlined.Info, contentDescription = "About App Freezer")
            }
            IconButton(onClick = { showHistoryDialog = true }) {
                Icon(Icons.Outlined.History, contentDescription = "Operation History")
            }
            IconButton(onClick = { showSecurityDialog = true }) {
                Icon(Icons.Outlined.Settings, contentDescription = "Freezer Security & Method")
            }
            IconButton(onClick = { reload() }, enabled = !loading && !busy) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            capability?.takeUnless { it.isAvailable }?.let { cap ->
                AnimatedVisibility(
                    visible = showCapabilityBanner,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        LabCapabilityBanner(
                            capability = cap,
                            actionLabel = "Grant Shizuku",
                            onAction = { LabOperationEngine.requestShizukuPermissionIfNeeded() }
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                listOf("Apps", "Frozen", "Groups", "Auto", "Recovery").forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            when (selectedTab) {
                0 -> FreezerAppsTab(
                    listState = appsListState,
                    overviewStats = overviewStats,
                    freezeBatchPlan = freezeBatchPlan,
                    unfreezeBatchPlan = unfreezeBatchPlan,
                    batchOpState = batchOpState,
                    batchProgress = batchProgress,
                    onCancelBatch = { cancelBatchRequested = true },
                    userProtectedPackages = userProtectedPackages,
                    apps = filteredApps,
                    loading = loading,
                    busy = busy,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    filter = filter,
                    onFilterChange = { filter = it },
                    sortOrder = sortOrder,
                    onSortChange = { sortOrder = it },
                    selectedCategory = selectedCategory,
                    onCategoryChange = { selectedCategory = it },
                    selectedPackages = selectedPackages,
                    onToggleSelect = { pkg ->
                        selectedPackages = if (pkg in selectedPackages) selectedPackages - pkg else selectedPackages + pkg
                    },
                    onSelectAll = {
                        selectedPackages = filteredApps
                            .filterNot { it.isProtectedCritical || it.packageName in userProtectedPackages }
                            .map { it.packageName }
                            .toSet()
                    },
                    onClearSelection = { selectedPackages = emptySet() },
                    onFreezeSelected = { runBatchOperation(selectedPackages, targetFrozen = true, clearAfter = true) },
                    onDefrostSelected = { runBatchOperation(selectedPackages, targetFrozen = false, clearAfter = true) },
                    onFreezeAndLock = {
                        scope.launch {
                            busy = true
                            val eligible = selectedPackages.filterNot { it in userProtectedPackages }
                            val res = FreezerRepository.freezeAndLockScreen(context, eligible)
                            val mode = capability?.activeMode?.name ?: "UNAVAILABLE"
                            appendUpgradeHistory(
                                listOf(
                                    batchExecutor.recordSpecialOperation(
                                        packageName = if (eligible.size == 1) eligible.first() else "batch:${eligible.size}",
                                        appLabel = "Freeze & Lock (${eligible.size} app(s))",
                                        action = FreezerOperationAction.FREEZE_AND_LOCK,
                                        executionMode = mode,
                                        succeeded = res is LabOperationResult.Success,
                                        errorSummary = (res as? LabOperationResult.Failure)?.message
                                    )
                                )
                            )
                            Toast.makeText(context, resMessage(res), Toast.LENGTH_SHORT).show()
                            selectedPackages = emptySet()
                            busy = false
                            reload()
                        }
                    },
                    onCreateGroup = { showCreateGroupDialog = true },
                    onAppClick = { detailApp = it },
                    onQuickToggle = { app ->
                        if (!app.isFrozen && app.packageName in userProtectedPackages) {
                            Toast.makeText(context, "Marked as protected by user. Unprotect first.", Toast.LENGTH_SHORT).show()
                        } else if (!app.isFrozen && (app.isSystemApp || app.isProtectedCritical) && stateStore.securityConfig.confirmSystemApps) {
                            pendingSystemFreezeApp = app
                        } else {
                            scope.launch {
                                busy = true
                                val snapshot = app.toSnapshot(userProtectedPackages, mergedFavorites, stateStore.recentFrozenTimestamps)
                                val result = batchExecutor.executeSingle(snapshot, targetFrozen = !app.isFrozen)
                                result.historyEntry?.let { appendUpgradeHistory(listOf(it)) }
                                val msg = if (result.succeeded) {
                                    if (app.isFrozen) "Defrosted ${app.appName}" else "Frozen ${app.appName}"
                                } else {
                                    result.errorSummary ?: "Operation failed"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                busy = false
                                reload()
                            }
                        }
                    }
                )
                1 -> FreezerFrozenTab(
                    frozenApps = apps.filter { it.isFrozen },
                    recentMap = stateStore.recentFrozenTimestamps,
                    busy = busy,
                    onDefrostAll = {
                        scope.launch {
                            busy = true
                            val (ok, fail) = FreezerRepository.defrostAllManaged(context)
                            Toast.makeText(context, "Defrosted $ok app(s) ($fail failed)", Toast.LENGTH_SHORT).show()
                            busy = false
                            reload()
                        }
                    },
                    onDefrostAndLaunch = { app ->
                        scope.launch {
                            busy = true
                            val res = FreezerRepository.defrostAndLaunch(context, app.packageName)
                            appendUpgradeHistory(
                                listOf(
                                    batchExecutor.recordSpecialOperation(
                                        packageName = app.packageName,
                                        appLabel = app.appName,
                                        action = FreezerOperationAction.DEFROST_AND_LAUNCH,
                                        executionMode = capability?.activeMode?.name ?: "UNAVAILABLE",
                                        succeeded = res is LabOperationResult.Success,
                                        errorSummary = (res as? LabOperationResult.Failure)?.message
                                    )
                                )
                            )
                            Toast.makeText(context, resMessage(res), Toast.LENGTH_SHORT).show()
                            busy = false
                            reload()
                        }
                    },
                    onDefrost = { app ->
                        scope.launch {
                            busy = true
                            val snapshot = app.toSnapshot(userProtectedPackages, mergedFavorites, stateStore.recentFrozenTimestamps)
                            val result = batchExecutor.executeSingle(snapshot, targetFrozen = false)
                            result.historyEntry?.let { appendUpgradeHistory(listOf(it)) }
                            val msg = if (result.succeeded) "Defrosted ${app.appName}" else (result.errorSummary ?: "Operation failed")
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            busy = false
                            reload()
                        }
                    }
                )
                2 -> FreezerGroupsTab(
                    groups = stateStore.customGroups,
                    presets = presets,
                    selectedPresetId = selectedPresetId,
                    onPresetSelected = { selectedPresetId = it.id },
                    onCreatePreset = {
                        editingPreset = null
                        showPresetEditor = true
                    },
                    onEditPreset = { preset ->
                        editingPreset = preset
                        showPresetEditor = true
                    },
                    onDeletePreset = { preset ->
                        pendingDeletePreset = preset
                    },
                    onPreviewApplyPreset = { preset ->
                        pendingApplyPreset = preset
                    },
                    busy = busy,
                    onFreezeGroup = { group ->
                        runBatchOperation(group.packages, targetFrozen = true, label = group.name)
                    },
                    onDefrostGroup = { group ->
                        runBatchOperation(group.packages, targetFrozen = false, label = group.name)
                    },
                    onPinGroup = { group ->
                        val ok = FreezerRepository.pinFreezeGroupShortcut(context, group)
                        Toast.makeText(
                            context,
                            if (ok) "Pinned group shortcut" else "Launcher does not support pinned shortcuts",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onDeleteGroup = { group ->
                        stateStore = FreezerRepository.updateState(context) {
                            it.copy(customGroups = it.customGroups.filterNot { g -> g.id == group.id })
                        }
                    }
                )
                3 -> FreezerAutomationTab(
                    config = stateStore.autoConfig,
                    automationPrefs = automationPrefs,
                    hasRequiredPermission = capability?.isAvailable == true,
                    apps = apps,
                    userProtectedPackages = userProtectedPackages,
                    onUpdateAutomationPrefs = { newPrefs ->
                        FreezerUpgradeStore.saveAutomationPrefs(context, newPrefs)
                        automationPrefs = newPrefs
                        val synced = stateStore.autoConfig.copy(
                            enabled = newPrefs.enabled,
                            skipWhileCharging = newPrefs.preserveWhileCharging,
                            screenOffDelaySeconds = newPrefs.screenOffDelaySeconds.toInt()
                        )
                        stateStore = FreezerRepository.updateState(context) { it.copy(autoConfig = synced) }
                        FreezerAutoService.sync(context, synced.enabled)
                    },
                    onUpdate = { newCfg ->
                        stateStore = FreezerRepository.updateState(context) { it.copy(autoConfig = newCfg) }
                        val syncedPrefs = automationPrefs.copy(
                            enabled = newCfg.enabled,
                            preserveWhileCharging = newCfg.skipWhileCharging,
                            screenOffDelaySeconds = newCfg.screenOffDelaySeconds.toFloat()
                        )
                        FreezerUpgradeStore.saveAutomationPrefs(context, syncedPrefs)
                        automationPrefs = syncedPrefs
                        FreezerAutoService.sync(context, newCfg.enabled)
                    }
                )
                4 -> FreezerRecoveryTab(
                    disabledApps = apps.filter { !it.isEnabled || it.isSuspended },
                    emergencyRestoreCount = emergencyRestoreTargets.size,
                    operationState = batchOpState,
                    historyEntries = upgradeHistory,
                    reconciliationReport = reconciliationReport,
                    isReconciling = reconciling,
                    onRecheckDeviceState = { reload() },
                    busy = busy,
                    onEmergencyRestore = {
                        runBatchOperation(emergencyRestoreTargets, targetFrozen = false, label = "Recovery")
                    },
                    onClearHistory = {
                        FreezerUpgradeStore.clearHistory(context)
                        upgradeHistory = emptyList()
                    },
                    onEnable = { app ->
                        scope.launch {
                            busy = true
                            val snapshot = app.toSnapshot(userProtectedPackages, mergedFavorites, stateStore.recentFrozenTimestamps)
                            val result = batchExecutor.executeSingle(snapshot, targetFrozen = false)
                            result.historyEntry?.let { appendUpgradeHistory(listOf(it)) }
                            val msg = if (result.succeeded) "Re-enabled ${app.appName}" else (result.errorSummary ?: "Operation failed")
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            busy = false
                            reload()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FreezerAppsTab(
    listState: LazyListState,
    overviewStats: FreezerOverviewStats,
    freezeBatchPlan: FreezerBatchPlan,
    unfreezeBatchPlan: FreezerBatchPlan,
    batchOpState: LabOperationState,
    batchProgress: FreezerBatchProgress?,
    onCancelBatch: () -> Unit,
    userProtectedPackages: Set<String>,
    apps: List<FreezableApp>,
    loading: Boolean,
    busy: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filter: FreezerFilter,
    onFilterChange: (FreezerFilter) -> Unit,
    sortOrder: FreezerSortOrder,
    onSortChange: (FreezerSortOrder) -> Unit,
    selectedCategory: AppCategory,
    onCategoryChange: (AppCategory) -> Unit,
    selectedPackages: Set<String>,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onFreezeSelected: () -> Unit,
    onDefrostSelected: () -> Unit,
    onFreezeAndLock: () -> Unit,
    onCreateGroup: () -> Unit,
    onAppClick: (FreezableApp) -> Unit,
    onQuickToggle: (FreezableApp) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (batchOpState != LabOperationState.IDLE) {
            FreezerBatchProgressPanel(
                state = batchOpState,
                currentPackage = batchProgress?.currentPackage,
                completedCount = batchProgress?.completedCount ?: 0,
                totalCount = batchProgress?.totalCount ?: 0,
                failedCount = batchProgress?.failedCount ?: 0,
                skippedCount = batchProgress?.skippedCount ?: 0,
                onCancel = onCancelBatch,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        AnimatedVisibility(
            visible = selectedPackages.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FreezerBatchToolbar(
                    freezePlan = freezeBatchPlan,
                    unfreezePlan = unfreezeBatchPlan,
                    operationState = batchOpState,
                    onFreezeSelected = onFreezeSelected,
                    onUnfreezeSelected = onDefrostSelected,
                    onClearSelection = onClearSelection
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSelectAll, enabled = !busy) {
                        Icon(Icons.Outlined.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Select Eligible")
                    }
                    OutlinedButton(onClick = onFreezeAndLock, enabled = !busy) { Text("Freeze & Lock") }
                    OutlinedButton(onClick = onCreateGroup, enabled = !busy) { Text("Save Group") }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Collapsible header: stats, search, filters, and sort scroll away with the list
            item(key = "freezer_dashboard_summary") {
                FreezerOverviewStatsPanel(stats = overviewStats)
            }

            item(key = "freezer_search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search apps or package names") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item(key = "freezer_filter_chips") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FreezerFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { onFilterChange(f) },
                                label = { Text(f.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { onCategoryChange(cat) },
                                label = { Text(cat.label) }
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FreezerSortOrder.entries.forEach { s ->
                            FilterChip(
                                selected = sortOrder == s,
                                onClick = { onSortChange(s) },
                                label = { Text(s.label) }
                            )
                        }
                    }
                }
            }

            if (loading) {
                item(key = "freezer_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                items(apps, key = { it.packageName }) { app ->
                    val isSelected = app.packageName in selectedPackages
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ),
                        border = if (app.isFrozen) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAppClick(app) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleSelect(app.packageName) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                    contentDescription = "Select ${app.appName}"
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            AppIcon(packageName = app.packageName, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (app.packageName in userProtectedPackages || app.isProtectedCritical) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Outlined.Shield,
                                            contentDescription = "Protected",
                                            tint = OmniTokens.semanticWarning(),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    if (app.isFavorite) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Outlined.Star,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(if (app.isFrozen) "Frozen" else "Active")
                                        append(" · ")
                                        append(if (app.isSystemApp) "System" else "User")
                                        append(" · v${app.versionName}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (app.isFrozen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onQuickToggle(app) },
                                enabled = !busy
                            ) {
                                Icon(
                                    imageVector = if (app.isFrozen) Icons.Outlined.WbSunny else Icons.Outlined.AcUnit,
                                    contentDescription = if (app.isFrozen) "Defrost" else "Freeze",
                                    tint = if (app.isFrozen) OmniTokens.semanticWarning() else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FreezerFrozenTab(
    frozenApps: List<FreezableApp>,
    recentMap: Map<String, Long>,
    busy: Boolean,
    onDefrostAll: () -> Unit,
    onDefrostAndLaunch: (FreezableApp) -> Unit,
    onDefrost: (FreezableApp) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${frozenApps.size} frozen app(s)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onDefrostAll, enabled = !busy && frozenApps.isNotEmpty()) {
                Text("Defrost All Managed")
            }
        }
        Spacer(Modifier.height(8.dp))
        if (frozenApps.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No frozen apps.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(frozenApps, key = { it.packageName }) { app ->
                    val ts = recentMap[app.packageName]
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(packageName = app.packageName, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.appName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = ts?.let { "Frozen ${fmt.format(Date(it))}" } ?: app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDefrostAndLaunch(app) }, enabled = !busy) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = "Defrost & Launch")
                            }
                            IconButton(onClick = { onDefrost(app) }, enabled = !busy) {
                                Icon(Icons.Outlined.WbSunny, contentDescription = "Defrost")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FreezerGroupsTab(
    groups: List<FreezerCustomGroup>,
    presets: List<FreezerPreset>,
    selectedPresetId: String,
    onPresetSelected: (FreezerPreset) -> Unit,
    onCreatePreset: () -> Unit,
    onEditPreset: (FreezerPreset) -> Unit,
    onDeletePreset: (FreezerPreset) -> Unit,
    onPreviewApplyPreset: (FreezerPreset) -> Unit,
    busy: Boolean,
    onFreezeGroup: (FreezerCustomGroup) -> Unit,
    onDefrostGroup: (FreezerCustomGroup) -> Unit,
    onPinGroup: (FreezerCustomGroup) -> Unit,
    onDeleteGroup: (FreezerCustomGroup) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "freezer_presets_selector") {
            FreezerPresetSelectorCard(
                presets = presets,
                selectedPresetId = selectedPresetId,
                onPresetSelected = onPresetSelected,
                onPreviewApply = onPreviewApplyPreset,
                onCreatePreset = onCreatePreset,
                onEditPreset = onEditPreset,
                onDeletePreset = onDeletePreset
            )
        }
        if (groups.isEmpty()) {
            item(key = "freezer_groups_empty") {
                Text(
                    "Select apps in the Apps tab and tap \"Save Group\" to create a batch freeze group.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                )
            }
        } else {
            items(groups, key = { it.id }) { group ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(group.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${group.packages.size} app(s)", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { onDeleteGroup(group) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete group")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onFreezeGroup(group) }, enabled = !busy) { Text("Freeze Group") }
                            OutlinedButton(onClick = { onDefrostGroup(group) }, enabled = !busy) { Text("Defrost") }
                            OutlinedButton(onClick = { onPinGroup(group) }) { Text("Pin Shortcut") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FreezerAutomationTab(
    config: FreezerAutoConfig,
    automationPrefs: FreezerUpgradeAutomationPrefs,
    hasRequiredPermission: Boolean,
    apps: List<FreezableApp>,
    userProtectedPackages: Set<String>,
    onUpdateAutomationPrefs: (FreezerUpgradeAutomationPrefs) -> Unit,
    onUpdate: (FreezerAutoConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FreezerAutomationControlsCard(
            automationEnabled = automationPrefs.enabled,
            preserveWhileCharging = automationPrefs.preserveWhileCharging,
            screenOffDelaySeconds = automationPrefs.screenOffDelaySeconds,
            batchCooldownMs = automationPrefs.batchCooldownMs,
            hasRequiredPermission = hasRequiredPermission,
            onAutomationEnabledChange = { onUpdateAutomationPrefs(automationPrefs.copy(enabled = it)) },
            onPreserveWhileChargingChange = { onUpdateAutomationPrefs(automationPrefs.copy(preserveWhileCharging = it)) },
            onScreenOffDelayCommitted = { onUpdateAutomationPrefs(automationPrefs.copy(screenOffDelaySeconds = it)) },
            onBatchCooldownCommitted = { onUpdateAutomationPrefs(automationPrefs.copy(batchCooldownMs = it)) }
        )

        ToggleRow("Freeze on screen off", config.freezeOnScreenOff) {
            onUpdate(config.copy(freezeOnScreenOff = it))
        }
        ToggleRow("Exclude critical & system apps", config.excludeSystemApps) {
            onUpdate(config.copy(excludeSystemApps = it))
        }
        ToggleRow("Exclude alarm clock apps", config.excludeAlarmApps) {
            onUpdate(config.copy(excludeAlarmApps = it))
        }
        ToggleRow("Exclude messaging apps", config.excludeMessagingApps) {
            onUpdate(config.copy(excludeMessagingApps = it))
        }
        ToggleRow("Exclude navigation apps", config.excludeNavigationApps) {
            onUpdate(config.copy(excludeNavigationApps = it))
        }

        Text(
            "Target apps for auto-freeze (${config.targetPackages.size} selected)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        apps.filter { !it.isSystemApp && !it.isProtectedCritical && it.packageName !in userProtectedPackages }.take(40).forEach { app ->
            val checked = app.packageName in config.targetPackages
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = if (checked) config.targetPackages - app.packageName else config.targetPackages + app.packageName
                        onUpdate(config.copy(targetPackages = next))
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun FreezerRecoveryTab(
    disabledApps: List<FreezableApp>,
    emergencyRestoreCount: Int,
    operationState: LabOperationState,
    historyEntries: List<FreezerHistoryEntry>,
    reconciliationReport: FreezerReconciliationReport?,
    isReconciling: Boolean,
    onRecheckDeviceState: () -> Unit,
    busy: Boolean,
    onEmergencyRestore: () -> Unit,
    onClearHistory: () -> Unit,
    onEnable: (FreezableApp) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "recovery_reconciliation_card") {
            FreezerReconciliationCard(
                report = reconciliationReport,
                isChecking = isReconciling,
                onRecheck = onRecheckDeviceState
            )
        }
        item(key = "recovery_emergency_panel") {
            FreezerRecoveryPanel(
                frozenUserAppCount = emergencyRestoreCount,
                operationState = operationState,
                onEmergencyRestoreUserApps = onEmergencyRestore
            )
        }
        item(key = "recovery_info_banner") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Emergency Recovery lists all currently disabled or suspended packages so you can immediately re-enable a launcher or system component.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        items(disabledApps, key = { it.packageName }) { app ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(packageName = app.packageName, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.appName, fontWeight = FontWeight.SemiBold)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(onClick = { onEnable(app) }, enabled = !busy) {
                            Text("Re-enable")
                        }
                    }
                }
            }
        item(key = "recovery_history_section") {
            FreezerHistorySection(
                entries = historyEntries.take(20),
                onClearHistory = onClearHistory
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FreezerAppDetailDialog(
    app: FreezableApp,
    isUserProtected: Boolean,
    onToggleProtected: () -> Unit,
    onDismiss: () -> Unit,
    onFreezeOrDefrost: () -> Unit,
    onDefrostAndLaunch: () -> Unit,
    onRestorePrevious: () -> Unit,
    onPinShortcut: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenStore: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.appName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Package: ${app.packageName}", style = MaterialTheme.typography.bodySmall)
                Text("Version: ${app.versionName} (${app.versionCode})", style = MaterialTheme.typography.bodySmall)
                app.installedSizeBytes?.let { bytes ->
                    Text("APK size: ${"%.1f".format(bytes / (1024f * 1024f))} MB", style = MaterialTheme.typography.bodySmall)
                }
                Text("Type: ${if (app.isSystemApp) "System App" else "User App"} · ${app.category.label}", style = MaterialTheme.typography.bodySmall)
                Text("State: ${if (app.isFrozen) "Frozen" else "Active"}", style = MaterialTheme.typography.bodySmall)
                app.protectionReason?.let { reason ->
                    Text("Protection: $reason", style = MaterialTheme.typography.labelSmall, color = OmniTokens.semanticWarning())
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenAppInfo) { Text("App Info") }
                    OutlinedButton(onClick = onOpenStore) { Text("Store") }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (app.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorite"
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPinShortcut) { Text("Pin Shortcut") }
                    OutlinedButton(onClick = onRestorePrevious) { Text("Restore State") }
                }
                if (!app.isProtectedCritical) {
                    OutlinedButton(onClick = onToggleProtected) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isUserProtected) "Remove Protection" else "Protect from Freezing")
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.isFrozen) {
                    OutlinedButton(onClick = onDefrostAndLaunch) { Text("Defrost & Launch") }
                }
                Button(onClick = onFreezeOrDefrost) {
                    Text(if (app.isFrozen) "Defrost" else "Freeze")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun FreezerSecuritySettingsDialog(
    state: FreezerStateStore,
    onSave: (FreezerStateStore) -> Unit,
    onSetPin: (String) -> Unit,
    onClearPin: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMethod by remember { mutableStateOf(state.freezeMethod) }
    var confirmSystem by remember { mutableStateOf(state.securityConfig.confirmSystemApps) }
    var biometric by remember { mutableStateOf(state.securityConfig.biometricEnabled) }
    var newPin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Freezer Method & Security") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Freeze Mechanism", style = MaterialTheme.typography.labelLarge)
                FreezeMethod.entries.forEach { method ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMethod = method },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = selectedMethod == method,
                            onClick = { selectedMethod = method }
                        )
                        Column {
                            Text(method.label, style = MaterialTheme.typography.bodyMedium)
                            Text(method.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                ToggleRow("Confirm before freezing system apps", confirmSystem) { confirmSystem = it }
                ToggleRow("Allow Biometric unlock", biometric) { biometric = it }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text(if (state.securityConfig.pinEnabled) "Change PIN" else "Set Freezer PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (newPin.length >= 4) {
                        OutlinedButton(onClick = { onSetPin(newPin); newPin = "" }) {
                            Text("Save PIN")
                        }
                    }
                    if (state.securityConfig.pinEnabled) {
                        OutlinedButton(onClick = onClearPin) { Text("Remove PIN") }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    state.copy(
                        freezeMethod = selectedMethod,
                        securityConfig = state.securityConfig.copy(
                            confirmSystemApps = confirmSystem,
                            biometricEnabled = biometric
                        )
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    initialPackages: Set<String>,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create App Group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Creating group with ${initialPackages.size} selected app(s).")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name.trim()) }, enabled = name.trim().isNotEmpty()) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun triggerBiometricUnlock(context: Context, onUnlocked: () -> Unit) {
    val activity = context as? FragmentActivity ?: return
    val manager = BiometricManager.from(context)
    val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
    if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
        Toast.makeText(context, "Biometric hardware unavailable", Toast.LENGTH_SHORT).show()
        return
    }
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onUnlocked()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock App Freezer")
        .setSubtitle("Authenticate to access frozen apps")
        .setNegativeButtonText("Use PIN")
        .build()
    prompt.authenticate(info)
}

@Composable
private fun FreezerInfoDialog(
    capability: LabCapability?,
    dashboard: FreezerDashboardStats,
    freezeMethod: FreezeMethod,
    onGrantShizuku: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = { Text("About App Freezer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Freeze, defrost, organize, and automate app states safely without deleting app data.",
                    style = MaterialTheme.typography.bodyMedium
                )
                capability?.let { cap ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (cap.isAvailable) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (cap.isAvailable) {
                                    "Status: Ready${cap.activeMode?.let { " (${it.name})" } ?: ""}"
                                } else {
                                    "Status: Action Required"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(cap.statusReason, style = MaterialTheme.typography.bodySmall)
                            cap.oemNote?.let { note ->
                                Text(note, style = MaterialTheme.typography.labelSmall)
                            }
                            if (!cap.isAvailable) {
                                TextButton(onClick = onGrantShizuku) {
                                    Text("Grant Shizuku")
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Freeze Mechanism", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text("${freezeMethod.label} — ${freezeMethod.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("App Summary", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Total: ${dashboard.totalInstalled} · Frozen: ${dashboard.frozenCount} · Active: ${dashboard.activeCount}\nUser: ${dashboard.userCount} · System: ${dashboard.systemCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "Tip: Use the Recovery tab if any disabled system app or launcher needs to be re-enabled immediately.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun resMessage(result: LabOperationResult<*>): String = when (result) {
    is LabOperationResult.Success -> result.message
    is LabOperationResult.Failure -> result.message
}
