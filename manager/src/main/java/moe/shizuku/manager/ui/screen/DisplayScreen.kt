package moe.shizuku.manager.ui.screen

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DisplaySettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.display.DisplayChange
import moe.shizuku.manager.display.DisplayConfigurationStore
import moe.shizuku.manager.display.DisplayConfigurationValidator
import moe.shizuku.manager.display.DisplayInformation
import moe.shizuku.manager.display.DisplayProfile
import moe.shizuku.manager.display.DisplayProfileManager
import moe.shizuku.manager.display.DisplayRepository
import moe.shizuku.manager.display.DisplayRollbackManager
import moe.shizuku.manager.display.DisplayRollbackState
import moe.shizuku.manager.display.PendingDisplayChange
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedCard
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.ShizukuStateMachine

/** The value a row shows when the platform has no override for it. */
private const val DEFAULT = "default"
private val DENSITY_RANGE = 160..640
private val DENSITY_HARD_RANGE = 100..1000
private val REFRESH_HARD_RANGE = 24..240

private data class DisplayValue(val current: String?)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DisplayScreen(bottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var running by remember { mutableStateOf(ShizukuStateMachine.isRunning()) }
    var size by remember { mutableStateOf<DisplayValue?>(null) }
    var density by remember { mutableStateOf<DisplayValue?>(null) }
    var minHz by remember { mutableStateOf<String?>(null) }
    var maxHz by remember { mutableStateOf<String?>(null) }
    var modes by remember { mutableStateOf<List<Int>>(emptyList()) }
    var displayInfo by remember { mutableStateOf<DisplayInformation?>(null) }
    var profiles by remember { mutableStateOf<List<DisplayProfile>>(emptyList()) }
    var profileName by remember { mutableStateOf("") }
    var pendingChange by remember { mutableStateOf<PendingDisplayChange?>(null) }
    var remainingSeconds by remember { mutableLongStateOf(0L) }
    var showInfoDialog by remember { mutableStateOf(false) }

    var sizeField by remember { mutableStateOf("") }
    var densityField by remember { mutableStateOf("") }
    var minField by remember { mutableStateOf("") }
    var maxField by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch {
            val info = withContext(Dispatchers.IO) {
                if (ShizukuStateMachine.update() != ShizukuStateMachine.State.RUNNING) {
                    return@withContext null
                }
                DisplayRepository.read(context)
            }
            running = info != null
            displayInfo = info
            pendingChange = withContext(Dispatchers.IO) {
                DisplayConfigurationStore(context).pending()
                    ?.takeIf { it.state == DisplayRollbackState.AWAITING_CONFIRMATION }
            }
            if (info != null) {
                size = DisplayValue(info.snapshot.size)
                density = DisplayValue(info.snapshot.density?.toString())
                minHz = info.snapshot.minRefreshRate
                maxHz = info.snapshot.peakRefreshRate
                modes = info.modes
                    .flatMap { it.supportedRefreshRates }
                    .map { it.roundToInt() }
                    .filter { it in 1..240 }
                    .distinct()
                    .sorted()
                if (sizeField.isBlank()) sizeField = info.snapshot.size.orEmpty()
                if (densityField.isBlank()) {
                    densityField = (info.snapshot.density ?: info.logicalDensity).toString()
                }
                if (minField.isBlank()) minField = info.snapshot.minRefreshRate.orEmpty()
                if (maxField.isBlank()) maxField = info.snapshot.peakRefreshRate.orEmpty()
                profiles = DisplayProfileManager.merge(
                    DisplayConfigurationStore(context).profiles(),
                    info.snapshot
                )
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    fun applyChange(@StringRes what: Int, change: DisplayChange) {
        if (!ShizukuStateMachine.isRunning()) {
            Toast.makeText(context, R.string.display_needs_shizuku, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val result = DisplayRollbackManager.beginTemporary(
                context = context,
                change = change,
                modes = displayInfo?.modes.orEmpty()
            )
            Toast.makeText(
                context,
                context.getString(
                    if (result.applied) R.string.display_applied else R.string.display_failed,
                    context.getString(what)
                ),
                Toast.LENGTH_SHORT
            ).show()
            pendingChange = result.pending
            refresh()
        }
    }

    fun resetChange(@StringRes what: Int, reset: suspend () -> Boolean) {
        if (!ShizukuStateMachine.isRunning()) {
            Toast.makeText(context, R.string.display_needs_shizuku, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { reset() }
            Toast.makeText(
                context,
                context.getString(if (ok) R.string.display_applied else R.string.display_failed, context.getString(what)),
                Toast.LENGTH_SHORT
            ).show()
            refresh()
        }
    }

    fun invalid() {
        Toast.makeText(context, R.string.display_invalid, Toast.LENGTH_SHORT).show()
    }

    fun applySize(customSize: String = sizeField) {
        val value = customSize.trim()
        val error = DisplayConfigurationValidator.validateSize(value, displayInfo?.modes.orEmpty())
        if (error != null) return invalid()
        sizeField = value
        applyChange(R.string.display_resolution, DisplayChange(size = value))
    }

    fun applyNumber(@StringRes what: Int, value: String, range: IntRange) {
        val number = value.trim().toIntOrNull() ?: return invalid()
        if (number !in range) return invalid()
        val change = when (what) {
            R.string.display_density -> DisplayChange(density = number)
            R.string.display_min_refresh -> DisplayChange(minRefreshRate = number.toString())
            else -> DisplayChange(peakRefreshRate = number.toString())
        }
        applyChange(what, change)
    }

    LaunchedEffect(pendingChange) {
        val pending = pendingChange ?: return@LaunchedEffect
        while (true) {
            val seconds = ((pending.deadlineMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            remainingSeconds = seconds
            if (seconds == 0L) {
                val restored = DisplayRollbackManager.reject(context)
                pendingChange = null
                Toast.makeText(
                    context,
                    context.getString(if (restored) R.string.display_restored else R.string.display_failed, context.getString(R.string.display_resolution)),
                    Toast.LENGTH_SHORT
                ).show()
                refresh()
                break
            }
            delay(1_000L)
        }
    }

    if (pendingChange != null) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.display_confirm_title)) },
            text = {
                Text(stringResource(R.string.display_confirm_message, remainingSeconds))
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        DisplayRollbackManager.confirm(context)
                        pendingChange = null
                        Toast.makeText(context, R.string.display_confirmed, Toast.LENGTH_SHORT).show()
                        refresh()
                    }
                }) {
                    Text(stringResource(R.string.display_keep_changes))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        val restored = DisplayRollbackManager.reject(context)
                        pendingChange = null
                        Toast.makeText(
                            context,
                            context.getString(if (restored) R.string.display_restored else R.string.display_failed, context.getString(R.string.display_resolution)),
                            Toast.LENGTH_SHORT
                        ).show()
                        refresh()
                    }
                }) {
                    Text(stringResource(R.string.display_restore))
                }
            }
        )
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
            title = { Text(stringResource(R.string.tab_display)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.labs_display_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(
                            if (running) R.string.display_description else R.string.display_needs_shizuku
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (running) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showInfoDialog = false }) { Text("Close") }
            }
        )
    }

    val resolutionPresets = remember(displayInfo) {
        val info = displayInfo ?: return@remember emptyList<String>()
        buildList {
            add("${info.physicalWidth}x${info.physicalHeight}")
            info.modes.forEach { mode ->
                val label = "${mode.width}x${mode.height}"
                if (label !in this) add(label)
            }
        }
    }

    val densityPresets = remember(displayInfo) {
        val nativeDpi = displayInfo?.physicalDensity ?: displayInfo?.logicalDensity ?: 420
        listOf(
            "Compact" to (nativeDpi - 60).coerceIn(DENSITY_RANGE),
            "Default" to nativeDpi.coerceIn(DENSITY_RANGE),
            "Large" to (nativeDpi + 60).coerceIn(DENSITY_RANGE),
            "XL" to (nativeDpi + 110).coerceIn(DENSITY_RANGE)
        ).distinctBy { it.second }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.tab_display),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showInfoDialog = true }) {
                    Icon(Icons.Outlined.Info, contentDescription = "Display info")
                }
                IconButton(onClick = { refresh() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 4.dp,
                    end = 16.dp,
                    bottom = bottomPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!running) {
                    item(key = "shizuku_warning") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.display_needs_shizuku),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                item(key = "display_info") {
                    DisplayInformationCard(
                        info = displayInfo,
                        enabled = running,
                        onRestoreLast = {
                            scope.launch {
                                val restored = DisplayRollbackManager.restoreLast(context)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (restored) R.string.display_restored else R.string.display_failed,
                                        context.getString(R.string.display_profile)
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                refresh()
                            }
                        }
                    )
                }

                item(key = "display_profiles") {
                    DisplayProfilesCard(
                        profiles = profiles,
                        enabled = running,
                        name = profileName,
                        onNameChange = { profileName = it },
                        onSave = {
                            val name = profileName.trim()
                            if (name.isBlank()) {
                                invalid()
                            } else {
                                val saved = DisplayProfile(
                                    name,
                                    DisplayChange(
                                        size = sizeField.trim().takeIf(String::isNotBlank),
                                        density = densityField.trim().toIntOrNull(),
                                        minRefreshRate = minField.trim().takeIf(String::isNotBlank),
                                        peakRefreshRate = maxField.trim().takeIf(String::isNotBlank)
                                    )
                                )
                                val store = DisplayConfigurationStore(context)
                                store.saveProfiles(store.profiles().filterNot { it.name == name } + saved)
                                profileName = ""
                                displayInfo?.snapshot?.let { snapshot ->
                                    profiles = DisplayProfileManager.merge(store.profiles(), snapshot)
                                }
                                Toast.makeText(context, R.string.display_profile_saved, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onApply = { profile -> applyChange(R.string.display_profile, profile.change) }
                    )
                }

                item(key = "display_resolution") {
                    ResolutionControlCard(
                        title = stringResource(R.string.display_resolution),
                        summary = stringResource(R.string.display_resolution_summary),
                        current = size?.current,
                        nativeResolution = displayInfo?.let { "${it.physicalWidth}x${it.physicalHeight}" },
                        presets = resolutionPresets,
                        field = sizeField,
                        onFieldChange = { sizeField = it },
                        enabled = running,
                        onPickPreset = { applySize(it) },
                        onApply = { applySize() },
                        onReset = {
                            resetChange(R.string.display_resolution) {
                                DisplayRepository.reset(context, resetSize = true, resetDensity = false, resetRefresh = false)
                            }
                        }
                    )
                }

                item(key = "display_density") {
                    DensitySliderCard(
                        title = stringResource(R.string.display_density),
                        summary = stringResource(R.string.display_density_summary),
                        current = density?.current,
                        nativeDpi = displayInfo?.logicalDensity ?: 420,
                        presets = densityPresets,
                        field = densityField,
                        onFieldChange = { densityField = it },
                        enabled = running,
                        onApply = {
                            applyNumber(R.string.display_density, densityField, DENSITY_HARD_RANGE)
                        },
                        onReset = {
                            resetChange(R.string.display_density) {
                                DisplayRepository.reset(context, resetSize = false, resetDensity = true, resetRefresh = false)
                            }
                        }
                    )
                }

                item(key = "display_min_refresh") {
                    RefreshControlCard(
                        title = stringResource(R.string.display_min_refresh),
                        summary = stringResource(R.string.display_min_refresh_summary),
                        current = minHz,
                        rates = modes,
                        field = minField,
                        onFieldChange = { minField = it },
                        enabled = running,
                        onPick = { rate ->
                            minField = rate.toString()
                            applyChange(R.string.display_min_refresh, DisplayChange(minRefreshRate = rate.toString()))
                        },
                        onApplyManual = {
                            applyNumber(R.string.display_min_refresh, minField, REFRESH_HARD_RANGE)
                        },
                        onReset = {
                            resetChange(R.string.display_min_refresh) {
                                DisplayRepository.reset(context, false, false, true)
                            }
                        }
                    )
                }

                item(key = "display_max_refresh") {
                    RefreshControlCard(
                        title = stringResource(R.string.display_max_refresh),
                        summary = stringResource(R.string.display_max_refresh_summary),
                        current = maxHz,
                        rates = modes,
                        field = maxField,
                        onFieldChange = { maxField = it },
                        enabled = running,
                        onPick = { rate ->
                            maxField = rate.toString()
                            applyChange(R.string.display_max_refresh, DisplayChange(peakRefreshRate = rate.toString()))
                        },
                        onApplyManual = {
                            applyNumber(R.string.display_max_refresh, maxField, REFRESH_HARD_RANGE)
                        },
                        onReset = {
                            resetChange(R.string.display_max_refresh) {
                                DisplayRepository.reset(context, false, false, true)
                            }
                        }
                    )
                }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String,
    badge: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayInformationCard(
    info: DisplayInformation?,
    enabled: Boolean,
    onRestoreLast: () -> Unit
) {
    SegmentedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(
                icon = Icons.Outlined.DisplaySettings,
                title = stringResource(R.string.display_information),
                badge = info?.let { "${it.currentRefreshRate.roundToInt()} Hz" }
            )
            if (info == null) {
                Text(
                    stringResource(R.string.display_information_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DisplayStatPill(
                        label = "Physical",
                        value = "${info.physicalWidth}×${info.physicalHeight}",
                        modifier = Modifier.weight(1f)
                    )
                    DisplayStatPill(
                        label = "Logical",
                        value = "${info.logicalWidth}×${info.logicalHeight}",
                        modifier = Modifier.weight(1f)
                    )
                    DisplayStatPill(
                        label = "DPI",
                        value = info.logicalDensity.toString(),
                        modifier = Modifier.weight(0.75f)
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CapabilityChip(text = "Mode #${info.currentModeId}")
                    CapabilityChip(text = "${info.modes.size} modes")
                    CapabilityChip(
                        text = if (info.hdrTypes.isEmpty()) "No HDR" else "HDR ${info.hdrTypes.joinToString()}"
                    )
                    CapabilityChip(
                        text = if (info.wideColorGamut) "Wide Gamut" else "sRGB"
                    )
                }

                FilledTonalButton(
                    onClick = onRestoreLast,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.display_restore_last))
                }
            }
        }
    }
}

@Composable
private fun DisplayStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CapabilityChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DisplayProfilesCard(
    profiles: List<DisplayProfile>,
    enabled: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onApply: (DisplayProfile) -> Unit
) {
    SegmentedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                icon = Icons.Outlined.Save,
                title = stringResource(R.string.display_profiles)
            )
            Text(
                stringResource(R.string.display_profiles_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text(stringResource(R.string.display_custom_profile_name)) }
                )
                FilledTonalButton(
                    onClick = onSave,
                    enabled = enabled && name.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
            if (profiles.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    profiles.forEach { profile ->
                        FilterChip(
                            selected = false,
                            onClick = { onApply(profile) },
                            enabled = enabled,
                            label = { Text(profile.name) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResolutionControlCard(
    title: String,
    summary: String,
    current: String?,
    nativeResolution: String?,
    presets: List<String>,
    field: String,
    onFieldChange: (String) -> Unit,
    enabled: Boolean,
    onPickPreset: (String) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit
) {
    SegmentedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                icon = Icons.Outlined.AspectRatio,
                title = title,
                badge = current ?: DEFAULT
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (presets.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { preset ->
                        val isNative = preset == nativeResolution
                        FilterChip(
                            selected = current == preset || (current == null && isNative),
                            onClick = { onPickPreset(preset) },
                            enabled = enabled,
                            label = { Text(if (isNative) "$preset (Native)" else preset) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = field,
                onValueChange = onFieldChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                placeholder = { Text("e.g. 1080x2400") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OmniTokens.brandPrimary(),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApply,
                    enabled = enabled && field.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.display_apply))
                }
                OutlinedButton(
                    onClick = onReset,
                    enabled = enabled
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.display_reset))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DensitySliderCard(
    title: String,
    summary: String,
    current: String?,
    nativeDpi: Int,
    presets: List<Pair<String, Int>>,
    field: String,
    onFieldChange: (String) -> Unit,
    enabled: Boolean,
    onApply: () -> Unit,
    onReset: () -> Unit
) {
    val parsedDpi = field.trim().toIntOrNull() ?: current?.toIntOrNull() ?: nativeDpi
    val sliderDpi = parsedDpi.coerceIn(DENSITY_RANGE)

    SegmentedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                icon = Icons.Outlined.Tune,
                title = title,
                badge = "${current ?: DEFAULT} dpi"
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Selected DPI",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$parsedDpi dpi",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                val next = (parsedDpi - 10).coerceIn(DENSITY_HARD_RANGE)
                                onFieldChange(next.toString())
                            },
                            enabled = enabled,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Decrease DPI")
                        }
                        Slider(
                            value = sliderDpi.toFloat(),
                            onValueChange = { onFieldChange(it.roundToInt().toString()) },
                            valueRange = DENSITY_RANGE.first.toFloat()..DENSITY_RANGE.last.toFloat(),
                            enabled = enabled,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val next = (parsedDpi + 10).coerceIn(DENSITY_HARD_RANGE)
                                onFieldChange(next.toString())
                            },
                            enabled = enabled,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "Increase DPI")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${DENSITY_RANGE.first}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${DENSITY_RANGE.last}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { (label, dpi) ->
                    FilterChip(
                        selected = parsedDpi == dpi,
                        onClick = { onFieldChange(dpi.toString()) },
                        enabled = enabled,
                        label = { Text("$label · $dpi") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApply,
                    enabled = enabled,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.display_apply))
                }
                OutlinedButton(
                    onClick = onReset,
                    enabled = enabled
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.display_reset))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefreshControlCard(
    title: String,
    summary: String,
    current: String?,
    rates: List<Int>,
    field: String,
    onFieldChange: (String) -> Unit,
    enabled: Boolean,
    onPick: (Int) -> Unit,
    onApplyManual: () -> Unit,
    onReset: () -> Unit
) {
    val currentRate = current?.toFloatOrNull()?.roundToInt()

    SegmentedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                icon = Icons.Outlined.Speed,
                title = title,
                badge = currentRate?.let { "$it Hz" } ?: DEFAULT
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (rates.isEmpty()) {
                val parsedRate = field.trim().toIntOrNull()?.coerceIn(REFRESH_HARD_RANGE) ?: 60
                Text(
                    text = stringResource(R.string.display_modes_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onFieldChange((parsedRate - 5).coerceIn(REFRESH_HARD_RANGE).toString()) },
                        enabled = enabled,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Outlined.Remove, contentDescription = "Decrease Hz")
                    }
                    Slider(
                        value = parsedRate.toFloat(),
                        onValueChange = { onFieldChange(it.roundToInt().toString()) },
                        valueRange = REFRESH_HARD_RANGE.first.toFloat()..REFRESH_HARD_RANGE.last.toFloat(),
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = { onFieldChange((parsedRate + 5).coerceIn(REFRESH_HARD_RANGE).toString()) },
                        enabled = enabled,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Increase Hz")
                    }
                }
                OutlinedTextField(
                    value = field,
                    onValueChange = onFieldChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    suffix = { Text("Hz") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OmniTokens.brandPrimary(),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            } else {
                if (rates.size >= 2) {
                    val selectedIdx = rates.indexOf(currentRate ?: rates.first()).coerceAtLeast(0)
                    Slider(
                        value = selectedIdx.toFloat(),
                        onValueChange = { idx ->
                            val picked = rates[idx.roundToInt().coerceIn(0, rates.lastIndex)]
                            onFieldChange(picked.toString())
                        },
                        onValueChangeFinished = {
                            val picked = field.trim().toIntOrNull()
                            if (picked != null && picked in rates) onPick(picked)
                        },
                        valueRange = 0f..rates.lastIndex.toFloat(),
                        steps = (rates.size - 2).coerceAtLeast(0),
                        enabled = enabled
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rates.forEach { rate ->
                        FilterChip(
                            selected = currentRate == rate,
                            onClick = { onPick(rate) },
                            enabled = enabled,
                            label = { Text(stringResource(R.string.display_hz, rate)) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (rates.isEmpty()) {
                    Button(
                        onClick = onApplyManual,
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.display_apply))
                    }
                }
                OutlinedButton(
                    onClick = onReset,
                    enabled = enabled,
                    modifier = if (rates.isNotEmpty()) Modifier.fillMaxWidth() else Modifier
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.display_reset))
                }
            }
        }
    }
}
