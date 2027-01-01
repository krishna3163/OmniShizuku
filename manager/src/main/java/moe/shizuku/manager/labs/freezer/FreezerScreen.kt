package moe.shizuku.manager.labs.freezer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabCapability
import moe.shizuku.manager.labs.common.LabOperationHistoryStore
import moe.shizuku.manager.labs.common.LabOperationResult
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxActions
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxPermissionBanner
import moe.shizuku.manager.labs.toolbox.ToolboxSegmentedRow
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.ui.component.AppIcon

/**
 * FreezerScreen redesigned to match newui.zip (#055 & #056) in Material 3 Expressive:
 * - Minimal top bar (Back, QS Tile, Star)
 * - Plug-in Socket Hero Card with Snowflake AcUnit icon
 * - Bold title & subtitle
 * - Primary Off/On switch card (toggles auto-freeze / applies freeze to picked apps)
 * - Bright "Pick apps" pill button -> opens full-screen "Which ones to freeze?" picker (#056)
 * - Status summary card + quick Thaw all / frozen list
 * - "How" segmented card ("Pause it" = SUSPEND | "Turn it off" = DISABLE_USER)
 * - Tip row + expandable "How it works" accordion
 *
 * Preserves 100% of OmniShizuku's FreezerRepository, PIN lock, and critical package safeguards.
 */
@Composable
fun FreezerScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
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

    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var activeSection by rememberSaveable { mutableIntStateOf(0) } // 0=Main, 1=Groups, 2=Auto, 3=Recovery
    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }

    BackHandler(enabled = showPicker || activeSection != 0) {
        when {
            showPicker -> showPicker = false
            activeSection != 0 -> activeSection = 0
        }
    }

    fun reload() {
        scope.launch {
            loading = true
            LabOperationHistoryStore.ensureLoaded(context)
            stateStore = FreezerRepository.loadState(context)
            capability = FreezerRepository.checkCapability(context)
            apps = withContext(Dispatchers.IO) { FreezerRepository.loadInstalledApps(context) }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    // ── PIN Gate (Preserved from original FreezerScreen) ─────────────────────
    if (!unlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ToolboxPalette.BgCanvas)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HexSocketBadge(icon = Icons.Outlined.Lock, size = 56.dp, containerColor = ToolboxPalette.SocketStripBg)
                Text("Freezer locked", color = ToolboxPalette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it; pinError = null },
                    placeholder = { Text("Enter PIN", color = ToolboxPalette.TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                        unfocusedContainerColor = ToolboxPalette.BgCanvas,
                        focusedTextColor = ToolboxPalette.TextPrimary,
                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                        focusedBorderColor = ToolboxPalette.ActivePillBg,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                pinError?.let { err ->
                    Text(err, color = Color(0xFFF87171), fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (FreezerRepository.verifyPin(context, pinInput)) {
                            unlocked = true
                        } else {
                            pinError = "Wrong PIN"
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Unlock", fontWeight = FontWeight.SemiBold) }
                if (stateStore.securityConfig.biometricEnabled) {
                    Button(
                        onClick = { triggerBiometricUnlock(context) { unlocked = true } },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ToolboxPalette.CardSurfaceElevated,
                            contentColor = ToolboxPalette.TextPrimary,
                        ),
                    ) {
                        Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Biometric", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        return
    }

    val frozenApps = remember(apps) { apps.filter { it.isFrozen } }
    val managedSet = stateStore.managedFrozenPackages
    val isMasterOn = stateStore.autoConfig.enabled || frozenApps.isNotEmpty()
    val isFavorite = "freezer" in favorites
    val methodIndex = if (stateStore.freezeMethod == FreezeMethod.SUSPEND) 0 else 1

    // ── Full-screen App Picker ("Which ones to freeze?" — newui.zip #056) ────
    if (showPicker) {
        FreezerAppPickerSheet(
            apps = apps,
            initialSelected = frozenApps.map { it.packageName }.toSet() + managedSet,
            loading = loading,
            onDismiss = { showPicker = false },
            onApplySelection = { newSelected ->
                showPicker = false
                scope.launch {
                    busy = true
                    val currentFrozen = frozenApps.map { it.packageName }.toSet()
                    val toFreeze = (newSelected - currentFrozen).filter { pkg ->
                        val app = apps.firstOrNull { it.packageName == pkg }
                        app != null && !app.isProtectedCritical
                    }
                    val toThaw = currentFrozen - newSelected
                    var okCount = 0
                    var failCount = 0
                    withContext(Dispatchers.IO) {
                        toFreeze.forEach { pkg ->
                            if (FreezerRepository.freezePackage(context, pkg) is LabOperationResult.Success) okCount++ else failCount++
                        }
                        toThaw.forEach { pkg ->
                            if (FreezerRepository.defrostPackage(context, pkg) is LabOperationResult.Success) okCount++ else failCount++
                        }
                    }
                    busy = false
                    Toast.makeText(
                        context,
                        when {
                            toFreeze.isEmpty() && toThaw.isEmpty() -> "No changes"
                            failCount == 0 -> "Updated $okCount app(s)"
                            else -> "Updated $okCount, failed $failCount"
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                    reload()
                }
            },
        )
        return
    }

    // ── Main Freezer Screen (newui.zip #055) ─────────────────────────────────
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // Top Bar: Back, Security (PIN/Biometric), Tile Pin, Favorite Star
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = ToolboxPalette.TextPrimary)
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showSecurityDialog = true }) {
                Icon(Icons.Outlined.Lock, contentDescription = "Security & Method", tint = ToolboxPalette.TextSecondary)
            }
            IconButton(onClick = {
                Toast.makeText(context, "Quick Settings tile available for Freezer", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Outlined.GridView, contentDescription = "Quick tile", tint = ToolboxPalette.TextSecondary)
            }
            IconButton(onClick = {
                favorites = ToolboxActions.toggleFavorite(context, "freezer")
            }) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
        }

        ToolboxSegmentedRow(
            options = listOf("Freezer", "Groups", "Auto", "Recovery"),
            selectedIndex = activeSection,
            onSelect = { activeSection = it },
        )
        Spacer(Modifier.height(12.dp))

        if (activeSection != 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .padding(bottom = bottomPadding),
            ) {
                when (activeSection) {
                    1 -> Column(Modifier.fillMaxSize()) {
                        Button(
                            onClick = { showCreateGroupDialog = true },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText,
                            ),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New App Group", fontWeight = FontWeight.SemiBold)
                        }
                        FreezerGroupsTab(
                            groups = stateStore.customGroups,
                            busy = busy,
                            onFreezeGroup = { group ->
                                scope.launch {
                                    busy = true
                                    withContext(Dispatchers.IO) {
                                        group.packages.forEach { FreezerRepository.freezePackage(context, it) }
                                    }
                                    busy = false
                                    reload()
                                }
                            },
                            onDefrostGroup = { group ->
                                scope.launch {
                                    busy = true
                                    withContext(Dispatchers.IO) {
                                        group.packages.forEach { FreezerRepository.defrostPackage(context, it) }
                                    }
                                    busy = false
                                    reload()
                                }
                            },
                            onPinGroup = { group ->
                                Toast.makeText(context, "Group '${group.name}' ready for shortcuts", Toast.LENGTH_SHORT).show()
                            },
                            onDeleteGroup = { group ->
                                stateStore = FreezerRepository.updateState(context) { s ->
                                    s.copy(customGroups = s.customGroups.filterNot { it.id == group.id })
                                }
                            },
                        )
                    }
                    2 -> FreezerAutomationTab(
                        config = stateStore.autoConfig,
                        apps = apps,
                        onUpdate = { nextCfg ->
                            stateStore = FreezerRepository.updateState(context) { it.copy(autoConfig = nextCfg) }
                        },
                    )
                    else -> FreezerRecoveryTab(
                        disabledApps = apps.filter { !it.isEnabled },
                        busy = busy,
                        onEnable = { app ->
                            scope.launch {
                                busy = true
                                withContext(Dispatchers.IO) { FreezerRepository.defrostPackage(context, app.packageName) }
                                busy = false
                                reload()
                            }
                        },
                    )
                }
            }
            if (showSecurityDialog) {
                FreezerSecuritySettingsDialog(
                    state = stateStore,
                    onSave = { next -> stateStore = FreezerRepository.updateState(context) { next } },
                    onSetPin = { pin -> FreezerRepository.setPin(context, pin); stateStore = FreezerRepository.loadState(context) },
                    onClearPin = { FreezerRepository.clearPin(context); stateStore = FreezerRepository.loadState(context) },
                    onDismiss = { showSecurityDialog = false },
                )
            }
            if (showCreateGroupDialog) {
                CreateGroupDialog(
                    initialPackages = frozenApps.map { it.packageName }.toSet(),
                    onCreate = { name ->
                        val pkgs = frozenApps.map { it.packageName }.toSet()
                        val newGroup = FreezerCustomGroup(id = "grp_${System.currentTimeMillis()}", name = name, packages = pkgs)
                        stateStore = FreezerRepository.updateState(context) { it.copy(customGroups = it.customGroups + newGroup) }
                        showCreateGroupDialog = false
                    },
                    onDismiss = { showCreateGroupDialog = false },
                )
            }
            return
        }

        // Hero Plug-In Socket Card (Snowflake AcUnit plugged in when ON)
        FreezerHeroSocketCard(isActive = isMasterOn)

        Spacer(Modifier.height(18.dp))
        Text(
            text = "Freezer",
            color = ToolboxPalette.TextPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Freeze apps until you need them",
            color = ToolboxPalette.TextSecondary,
            fontSize = 14.sp,
        )

        // Permission banner only when Shizuku / capability is unavailable
        if (capability != null && !capability!!.isAvailable) {
            Spacer(Modifier.height(14.dp))
            ToolboxPermissionBanner(
                text = "Needs Shizuku access to freeze or pause apps",
                onClick = { reload() },
            )
        }

        Spacer(Modifier.height(16.dp))

        // Primary Off / On Switch Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ToolboxPalette.CardSurface)
                .clickable(enabled = !busy) {
                    val nextOn = !isMasterOn
                    scope.launch {
                        busy = true
                        withContext(Dispatchers.IO) {
                            stateStore = FreezerRepository.updateState(context) { st ->
                                st.copy(autoConfig = st.autoConfig.copy(enabled = nextOn))
                            }
                            if (!nextOn && frozenApps.isNotEmpty()) {
                                FreezerRepository.defrostAllManaged(context)
                            }
                        }
                        busy = false
                        reload()
                    }
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isMasterOn) "On" else "Off",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (busy) {
                    Spacer(Modifier.width(10.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = ToolboxPalette.ActivePillBg,
                    )
                }
            }
            Switch(
                checked = isMasterOn,
                enabled = !busy,
                onCheckedChange = { nextOn ->
                    scope.launch {
                        busy = true
                        withContext(Dispatchers.IO) {
                            stateStore = FreezerRepository.updateState(context) { st ->
                                st.copy(autoConfig = st.autoConfig.copy(enabled = nextOn))
                            }
                            if (!nextOn && frozenApps.isNotEmpty()) {
                                FreezerRepository.defrostAllManaged(context)
                            }
                        }
                        busy = false
                        reload()
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ToolboxPalette.ActivePillText,
                    checkedTrackColor = ToolboxPalette.ActivePillBg,
                    uncheckedThumbColor = ToolboxPalette.TextSecondary,
                    uncheckedTrackColor = ToolboxPalette.SocketHoleDark,
                ),
            )
        }

        Spacer(Modifier.height(12.dp))

        // Bright Full-Width Pill "Pick apps" Button (#055)
        Button(
            onClick = { showPicker = true },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = ToolboxPalette.ActivePillBg,
                contentColor = ToolboxPalette.ActivePillText,
            ),
        ) {
            Icon(Icons.Outlined.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Pick apps", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(12.dp))

        // Status / Picked Apps Summary Card (#055)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(ToolboxPalette.CardSurface)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (frozenApps.isEmpty() && !loading) {
                Text(
                    text = "No apps picked yet. Good ones: apps you open once a month and that never stop running.",
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            } else if (loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ToolboxPalette.TextSecondary)
                    Spacer(Modifier.width(10.dp))
                    Text("Checking installed apps...", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${frozenApps.size} frozen app(s)",
                        color = ToolboxPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Surface(
                        color = ToolboxPalette.CardSurfaceElevated,
                        shape = CircleShape,
                        modifier = Modifier.clickable(enabled = !busy) {
                            scope.launch {
                                busy = true
                                val (ok, fail) = withContext(Dispatchers.IO) {
                                    FreezerRepository.defrostAllManaged(context)
                                }
                                busy = false
                                Toast.makeText(context, "Thawed $ok app(s)" + if (fail > 0) " ($fail failed)" else "", Toast.LENGTH_SHORT).show()
                                reload()
                            }
                        },
                    ) {
                        Text(
                            "Thaw all",
                            color = ToolboxPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                frozenApps.take(6).forEach { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        FreezerRepository.defrostAndLaunch(context, app.packageName)
                                    }
                                    if (res !is LabOperationResult.Success) {
                                        Toast.makeText(context, "Couldn't launch ${app.appName}", Toast.LENGTH_SHORT).show()
                                    }
                                    reload()
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(packageName = app.packageName, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.appName, color = ToolboxPalette.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.packageName, color = ToolboxPalette.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("Thaw & open", color = ToolboxPalette.TextSecondary, fontSize = 11.sp)
                    }
                }
                if (frozenApps.size > 6) {
                    Text(
                        text = "+${frozenApps.size - 6} more frozen — tap Pick apps to manage",
                        color = ToolboxPalette.TextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // "How" Card: Pause it | Turn it off (#055)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ToolboxPalette.CardSurface)
                .padding(16.dp),
        ) {
            Text(
                text = "How",
                color = ToolboxPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(12.dp))
            ToolboxSegmentedRow(
                options = listOf("Pause it", "Turn it off"),
                selectedIndex = methodIndex,
                onSelect = { idx ->
                    val nextMethod = if (idx == 0) FreezeMethod.SUSPEND else FreezeMethod.DISABLE_USER
                    stateStore = FreezerRepository.updateState(context) { it.copy(freezeMethod = nextMethod) }
                },
            )
        }

        Spacer(Modifier.height(10.dp))

        ToolboxTipRow(
            text = "Paused apps stay on your home screen in gray and can't run or notify. Turned off apps disappear until you thaw them, and lose their spot on the home screen.",
        )

        Spacer(Modifier.height(10.dp))

        HowItWorksCard(
            text = "Freezer uses Shizuku to run pm suspend (Pause it) or pm disable-user --user 0 (Turn it off) without deleting your app data. Critical Android system packages are automatically protected so you can't lock yourself out.",
        )

        Spacer(Modifier.height(bottomPadding + 32.dp))
    }

    if (showSecurityDialog) {
        FreezerSecuritySettingsDialog(
            state = stateStore,
            onSave = { next -> stateStore = FreezerRepository.updateState(context) { next } },
            onSetPin = { pin -> FreezerRepository.setPin(context, pin); stateStore = FreezerRepository.loadState(context) },
            onClearPin = { FreezerRepository.clearPin(context); stateStore = FreezerRepository.loadState(context) },
            onDismiss = { showSecurityDialog = false },
        )
    }
    if (showCreateGroupDialog) {
        CreateGroupDialog(
            initialPackages = frozenApps.map { it.packageName }.toSet(),
            onCreate = { name ->
                val pkgs = frozenApps.map { it.packageName }.toSet()
                val newGroup = FreezerCustomGroup(id = "grp_${System.currentTimeMillis()}", name = name, packages = pkgs)
                stateStore = FreezerRepository.updateState(context) { it.copy(customGroups = it.customGroups + newGroup) }
                showCreateGroupDialog = false
            },
            onDismiss = { showCreateGroupDialog = false },
        )
    }
}

@Composable
private fun FreezerHeroSocketCard(isActive: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(ToolboxPalette.SocketStripBg.copy(alpha = 0.55f)),
    ) {
        val cordColor = if (isActive) ToolboxPalette.ActivePillBg else ToolboxPalette.TextMuted.copy(alpha = 0.65f)
        val stripColor = ToolboxPalette.SocketStripBg.copy(alpha = 0.85f)
        val holeColor = ToolboxPalette.SocketHoleDark
        val pinDotColor = ToolboxPalette.TextSecondary.copy(alpha = 0.7f)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val leftX = size.width * 0.27f
            val rightX = size.width * 0.68f
            // Curved cord from bottom-left into snowflake plug
            val cord = Path().apply {
                moveTo(0f, size.height)
                cubicTo(size.width * 0.10f, size.height * 0.78f, size.width * 0.12f, cy, leftX, cy)
            }
            drawPath(
                path = cord,
                color = cordColor,
                style = Stroke(width = 12f, cap = StrokeCap.Round),
            )
            // Right socket plate & empty 3-pin holes
            drawRoundRect(
                color = stripColor,
                topLeft = Offset(rightX - 108f, cy - 100f),
                size = Size(216f, 200f),
                cornerRadius = CornerRadius(48f, 48f),
            )
            drawCircle(holeColor, radius = 62f, center = Offset(rightX, cy))
            drawCircle(pinDotColor, radius = 9f, center = Offset(rightX - 24f, cy - 8f))
            drawCircle(pinDotColor, radius = 9f, center = Offset(rightX + 24f, cy - 8f))
            drawCircle(pinDotColor, radius = 10f, center = Offset(rightX, cy + 16f))
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 66.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            HexSocketBadge(
                icon = Icons.Outlined.AcUnit,
                size = 64.dp,
                containerColor = if (isActive) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketStripBg,
                contentColor = if (isActive) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
            )
        }
    }
}

/**
 * Exact "Which ones to freeze?" full-screen app picker matching newui.zip #056.
 */
@Composable
private fun FreezerAppPickerSheet(
    apps: List<FreezableApp>,
    initialSelected: Set<String>,
    loading: Boolean,
    onDismiss: () -> Unit,
    onApplySelection: (Set<String>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("user") } // "user" | "system" | "all"
    var selected by remember { mutableStateOf(initialSelected) }

    val filtered = remember(apps, query, tab) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            val tabOk = when (tab) {
                "user" -> !app.isSystemApp
                "system" -> app.isSystemApp
                else -> true
            }
            val qOk = q.isBlank() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            tabOk && qOk
        }.sortedBy { it.appName.lowercase() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(8.dp))
            // Header: Close X + "Which ones to freeze?"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = ToolboxPalette.TextPrimary)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Which ones to freeze?",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Search Pill
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps", color = ToolboxPalette.TextMuted, fontSize = 14.sp) },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                    unfocusedContainerColor = ToolboxPalette.CardSurface,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = ToolboxPalette.TextPrimary,
                    unfocusedTextColor = ToolboxPalette.TextPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            // Filter Pills: Your apps | System | All
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("user" to "Your apps", "system" to "System", "all" to "All").forEach { (id, label) ->
                    val isSel = tab == id
                    Surface(
                        color = if (isSel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                        shape = CircleShape,
                        modifier = Modifier.clickable { tab = id },
                    ) {
                        Text(
                            text = label,
                            color = if (isSel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ToolboxPalette.ActivePillBg)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isChecked = app.packageName in selected
                        val disabled = app.isProtectedCritical
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !disabled) {
                                    selected = if (isChecked) selected - app.packageName else selected + app.packageName
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(packageName = app.packageName, size = 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    color = if (disabled) ToolboxPalette.TextMuted else ToolboxPalette.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (disabled) "Protected system app" else app.packageName,
                                    color = ToolboxPalette.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(if (isChecked) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated)
                                    .border(1.dp, if (isChecked) ToolboxPalette.ActivePillBg else Color.Transparent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isChecked) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = ToolboxPalette.ActivePillText,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Bottom "✓ Done" Pill Button (#056)
        Button(
            onClick = { onApplySelection(selected) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .height(50.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = ToolboxPalette.ActivePillBg,
                contentColor = ToolboxPalette.ActivePillText,
            ),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Done", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
