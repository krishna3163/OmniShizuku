package moe.shizuku.manager.ui.screen

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import moe.shizuku.manager.install.engine.AdbVerificationStatus
import moe.shizuku.manager.install.engine.ApkValidationReport
import moe.shizuku.manager.install.engine.ApkValidator
import moe.shizuku.manager.install.engine.InstallBackendMode
import moe.shizuku.manager.install.engine.InstallExecutionEngine
import moe.shizuku.manager.install.engine.InstallExecutionResult
import moe.shizuku.manager.install.engine.InstallHistoryStore
import moe.shizuku.manager.install.engine.InstallProfileStore
import moe.shizuku.manager.install.engine.InstallReasonOption
import moe.shizuku.manager.install.engine.InstallUiMode
import moe.shizuku.manager.install.engine.PackageSourceOption
import moe.shizuku.manager.install.engine.ToastPreference
import moe.shizuku.manager.ui.component.televisionTextInput
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.R
import moe.shizuku.manager.files.PrivilegedFiles
import moe.shizuku.manager.install.AppInstall
import moe.shizuku.manager.install.PackageInspect
import moe.shizuku.manager.ui.component.PillButton
import moe.shizuku.manager.ui.component.ScrollToTopButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TopAppBarDefaults
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.ui.component.SegmentedColumn
import moe.shizuku.manager.ui.component.SegmentedListItem

/** Where a package may be put, as `pm` numbers it. */
private val Locations = listOf(
    0 to R.string.install_location_auto,
    1 to R.string.install_location_internal,
    2 to R.string.install_location_shared
)

/**
 * The compiler filters `pm` takes for an install's own dexopt, by name.
 *
 * Left as `pm` spells them: they are its vocabulary, and a translation of "speed-profile" into
 * something friendlier would be a translation back again the moment it is in the log.
 */
private val DexoptFilters = listOf(
    R.string.install_dexopt_default to "",
    R.string.install_dexopt_verify to "verify",
    R.string.install_dexopt_quicken to "quicken",
    R.string.install_dexopt_speed_profile to "speed-profile",
    R.string.install_dexopt_speed to "speed",
    R.string.install_dexopt_everything to "everything"
)

/** Who it is installed for. `all` is also what puts it on a work profile. */
private val Users = listOf(
    "current" to R.string.install_user_current,
    "all" to R.string.install_user_all
)

private const val MAX_BATCH_INSTALLS = 50

private data class BatchInstallResult(
    val name: String,
    val outcome: AppInstall.Outcome,
    val output: String
)

/**
 * Installing a package with the flags a terminal would need a cable for.
 *
 * Everything on this screen exists to become a word in one command line - see [AppInstall] for
 * what runs - so it is a form and a log, and deliberately not a package installer: the system is
 * never asked what to do, and this app never becomes the thing Android routes installs through.
 *
 * The output is shown rather than swallowed because `pm` says useful things: which split failed to
 * verify, that a newer build is already installed, that a signature does not match the one on the
 * device. A line reading "install failed" would throw all of that away.
 *
 * [path] comes from a file already on disk, which is how the file browser gets here; with none,
 * the screen asks for one and puts a copy where the shell can read it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallerScreen(path: String?, bottomPadding: Dp, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeProfile by remember { mutableStateOf(InstallProfileStore.getActive(context)) }
    var allProfiles by remember { mutableStateOf(InstallProfileStore.loadAll(context)) }
    var backends by remember { mutableStateOf(InstallExecutionEngine.probeBackends(context)) }
    var adbVerifyStatus by remember { mutableStateOf<AdbVerificationStatus?>(null) }
    var deviceUsers by remember { mutableStateOf(listOf("current" to "Current User", "all" to "All Users")) }
    var validationReport by remember { mutableStateOf<ApkValidationReport?>(null) }
    var selectedSplits by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastExecutionResult by remember { mutableStateOf<InstallExecutionResult?>(null) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAdvancedSettings by remember { mutableStateOf(false) }
    var target by remember(path) { mutableStateOf(path) }
    var staged by remember { mutableStateOf<String?>(null) }
    var options by remember(activeProfile.id) {
        mutableStateOf(
            AppInstall.Options(
                replace = true,
                downgrade = activeProfile.allowDowngrade,
                grantAll = activeProfile.grantAllPermissions,
                allowTest = activeProfile.allowTest,
                skipVerification = activeProfile.autoApproveSession,
                bypassLowTargetSdk = activeProfile.bypassLowTargetSdk,
                user = activeProfile.userId,
                installerPackage = activeProfile.installSource.takeIf { it.isNotBlank() },
                dexoptFilter = activeProfile.dexoptFilter.takeIf { it.isNotBlank() },
                installReason = activeProfile.installReason,
                packageSource = activeProfile.packageSource,
                requestUpdateOwnership = activeProfile.requestUpdateOwnership
            )
        )
    }
    var lastOptions by remember { mutableStateOf<AppInstall.Options?>(null) }
    var running by remember { mutableStateOf(false) }
    var installPercent by remember { mutableIntStateOf(0) }
    var installStatusLabel by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<AppInstall.Outcome?>(null) }

    LaunchedEffect(Unit) {
        backends = withContext(Dispatchers.IO) { InstallExecutionEngine.probeBackends(context) }
        adbVerifyStatus = InstallExecutionEngine.probeAdbVerification(context)
        deviceUsers = InstallExecutionEngine.probeDeviceUsers()
    }

    // What the package says about itself, read as soon as one is chosen: this is the screen's
    // only chance to be told before it is installed rather than after.
    var details by remember { mutableStateOf<PackageInspect.Details?>(null) }
    var installed by remember { mutableStateOf<PackageInspect.Installed?>(null) }
    var reading by remember { mutableStateOf(false) }
    var unreadable by remember { mutableStateOf(false) }
    var batchQueue by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var batchNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var batchSelected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var batchResults by remember { mutableStateOf<List<BatchInstallResult>>(emptyList()) }
    var batchRunning by remember { mutableStateOf(false) }
    var batchCurrent by remember { mutableIntStateOf(0) }
    var batchSelectionWarning by remember { mutableStateOf(false) }

    LaunchedEffect(target) {
        val file = target
        details = null
        installed = null
        validationReport = null
        lastExecutionResult = null
        unreadable = false
        if (file == null) return@LaunchedEffect
        if (isArchive(file)) {
            val localFile = java.io.File(file)
            if (localFile.isFile) {
                val rep = ApkValidator.inspect(context, localFile, null, null, null, null)
                validationReport = rep
                selectedSplits = if (activeProfile.selectAllSplitsDefault) {
                    rep.splitEntries.filter { it.compatible || it.isBase }.map { it.displayName }.toSet()
                } else {
                    rep.splitEntries.filter { it.isBase }.map { it.displayName }.toSet()
                }
            }
            return@LaunchedEffect
        }
        reading = true
        val read = withContext(Dispatchers.IO) { PackageInspect.read(context, file) }
        val there = read?.let { withContext(Dispatchers.IO) { PackageInspect.installed(it.packageName) } }
        val localFile = java.io.File(file)
        val report = if (localFile.isFile) {
            ApkValidator.inspect(
                context = context,
                localFile = localFile,
                packageName = read?.packageName,
                apkVersionCode = read?.versionCode,
                minSdk = read?.minSdk,
                targetSdk = read?.targetSdk,
                requestedPermissions = read?.permissions.orEmpty()
            )
        } else null
        reading = false
        details = read
        installed = there
        validationReport = report
        unreadable = read == null
    }

    suspend fun perform(file: String, silent: Boolean = false) {
        val baseOptions = options.copy(
            selectedSplitNames = selectedSplits.takeIf { it.isNotEmpty() }
        )
        val chosenOptions = if (silent) {
            baseOptions.copy(replace = true, skipVerification = true)
        } else {
            baseOptions
        }
        val effectiveProfile = if (silent && activeProfile.backend == InstallBackendMode.NO_PRIVILEGE) {
            activeProfile
        } else {
            activeProfile.copy(autoApproveSession = silent || activeProfile.autoApproveSession)
        }
        running = true
        installPercent = 10
        installStatusLabel = if (silent) "Silent install · validating signature & backend..." else "Validating package & backend..."
        output = ""
        result = null
        lastExecutionResult = null
        lastOptions = chosenOptions

        val execRes = InstallExecutionEngine.execute(
            context = context,
            stagedTarget = file,
            localFile = java.io.File(file).takeIf { it.isFile },
            packageName = details?.packageName,
            label = details?.let { PackageInspect.title(it, "") } ?: file.substringAfterLast('/'),
            version = details?.versionName ?: "1.0",
            profile = effectiveProfile,
            options = chosenOptions,
            validation = validationReport,
            onProgressLog = { line ->
                output += "$line\n"
                installPercent = (installPercent + 15).coerceAtMost(95)
                installStatusLabel = "Executing via ${effectiveProfile.backend.title} ($installPercent%)..."
            }
        )
        installPercent = 100
        output = execRes.logs.ifBlank { execRes.message }
        lastExecutionResult = execRes
        result = if (execRes.success) {
            AppInstall.Outcome.Done(execRes.message, emptyList())
        } else {
            AppInstall.Outcome.Failed("${execRes.reason.label}: ${execRes.message}")
        }
        val toastPref = activeProfile.effectiveToastPreference()
        val shouldToast = when (toastPref) {
            ToastPreference.NEVER -> false
            ToastPreference.ALWAYS -> true
            ToastPreference.IMPORTANT_ONLY -> !execRes.success || silent
        }
        if (shouldToast) {
            Toast.makeText(context, execRes.message, Toast.LENGTH_SHORT).show()
        }
        running = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val chosen = uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            running = true
            output = ""
            result = null

            // A picked file has a uri and no path, and the shell needs a path. The copy is what
            // turns one into the other, into the one directory both processes can reach.
            val copied = withContext(Dispatchers.IO) { stage(context, chosen) }
            running = false
            if (copied == null) {
                result = AppInstall.Outcome.Failed(
                    context.getString(R.string.install_could_not_read)
                )
                return@launch
            }

            // Choosing a second package replaces the first: the old copy is nobody's now.
            val previous = staged
            if (previous != null && previous != copied) {
                withContext(Dispatchers.IO) { runCatching { PrivilegedFiles.delete(previous) } }
            }

            // Chosen, not installed. Picking a file and pressing Install are two decisions, and
            // running the install from the picker's callback is what made a second press fail on
            // a copy that had already been cleaned up.
            staged = copied
            target = copied
        }
    }

    val batchPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { selected ->
        batchQueue = selected.take(MAX_BATCH_INSTALLS)
        batchNames = batchQueue.mapIndexed { index, uri ->
            displayName(context, uri) ?: context.getString(R.string.install_bulk_file, index + 1)
        }
        batchSelected = if (activeProfile.selectAllApksBatchDefault) batchQueue.indices.toSet() else emptySet()
        batchSelectionWarning = selected.size > MAX_BATCH_INSTALLS
        batchResults = emptyList()
        batchCurrent = 0
    }

    fun installBatch() {
        val selectedIndices = batchSelected.sorted().filter { it in batchQueue.indices }
        if (batchRunning || selectedIndices.isEmpty()) return
        val queue = selectedIndices.map { batchQueue[it] }
        val selectedOptions = options
        batchResults = emptyList()
        batchRunning = true
        scope.launch {
            val completed = mutableListOf<BatchInstallResult>()
            queue.forEachIndexed { index, uri ->
                batchCurrent = index + 1
                val name = batchNames.getOrNull(index)
                    ?: context.getString(R.string.install_bulk_file, index + 1)
                val file = withContext(Dispatchers.IO) { stage(context, uri) }
                if (file == null) {
                    completed += BatchInstallResult(
                        name,
                        AppInstall.Outcome.Failed(context.getString(R.string.install_could_not_read)),
                        ""
                    )
                } else {
                    val output = StringBuilder()
                    val outcome = runCatching {
                        AppInstall.install(file, selectedOptions) { output.append(it) }
                    }.getOrElse { error ->
                        AppInstall.Outcome.Failed(error.message ?: error.javaClass.simpleName)
                    }
                    withContext(Dispatchers.IO) {
                        runCatching { PrivilegedFiles.delete(file) }
                    }
                    completed += BatchInstallResult(name, outcome, output.toString())
                }
                batchResults = completed.toList()
            }
            batchRunning = false
        }
    }

    // The staged copy is left until the screen is, which is what keeps a second press working.
    DisposableEffect(Unit) {
        onDispose {
            val leftover = staged
            if (leftover != null) {
                // A plain thread rather than the screen's scope: that scope is cancelled on the
                // way out, which is exactly when this has to run.
                Thread { runCatching { PrivilegedFiles.delete(leftover) } }.start()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(ToolboxPalette.BgCanvas)) {
        TopAppBar(
            title = { Text("APK Installer Lab") },
            windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = ToolboxPalette.BgCanvas,
                titleContentColor = ToolboxPalette.TextPrimary,
                navigationIconContentColor = ToolboxPalette.TextPrimary,
                actionIconContentColor = ToolboxPalette.TextPrimary
            ),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = { showHistorySheet = true }) {
                    Icon(Icons.Outlined.History, contentDescription = "Install History")
                }
                IconButton(onClick = { showProfileEditor = true }) {
                    Icon(Icons.Outlined.Save, contentDescription = "Edit Install Profile")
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
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
            item {
                val activeBackendInfo = backends.firstOrNull { it.backend == activeProfile.backend }
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Profile: ${activeProfile.name}", style = MaterialTheme.typography.titleSmall)
                                Text(activeProfile.description, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                            }
                            TextButton(onClick = { showProfileEditor = true }) { Text("Save / Edit") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allProfiles.forEach { prof ->
                                FilterChip(
                                    selected = prof.id == activeProfile.id,
                                    onClick = {
                                        activeProfile = prof
                                        InstallProfileStore.setActive(context, prof.id)
                                    },
                                    label = { Text(prof.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ToolboxPalette.ActivePillBg,
                                        selectedLabelColor = ToolboxPalette.ActivePillText,
                                        containerColor = ToolboxPalette.SocketHoleDark,
                                        labelColor = ToolboxPalette.TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = prof.id == activeProfile.id,
                                        borderColor = ToolboxPalette.Divider,
                                        selectedBorderColor = ToolboxPalette.ActivePillBg
                                    )
                                )
                            }
                        }
                        Text("Authorization Backend", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InstallBackendMode.entries.forEach { mode ->
                                val avail = backends.firstOrNull { it.backend == mode }
                                FilterChip(
                                    selected = activeProfile.backend == mode,
                                    onClick = {
                                        activeProfile = activeProfile.copy(backend = mode)
                                        InstallProfileStore.saveProfile(context, activeProfile)
                                    },
                                    label = { Text(if (avail?.available == true) mode.title else "${mode.title} (Unavailable)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ToolboxPalette.ActivePillBg,
                                        selectedLabelColor = ToolboxPalette.ActivePillText,
                                        containerColor = ToolboxPalette.SocketHoleDark,
                                        labelColor = ToolboxPalette.TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = activeProfile.backend == mode,
                                        borderColor = ToolboxPalette.Divider,
                                        selectedBorderColor = ToolboxPalette.ActivePillBg
                                    )
                                )
                            }
                        }
                        if (activeBackendInfo != null && !activeBackendInfo.available) {
                            Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                color = ToolboxPalette.SwitchOrange.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        activeBackendInfo.reason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (activeProfile.backend == InstallBackendMode.STANDARD && !InstallExecutionEngine.canInstallUnknownApps(context)) {
                                        TextButton(onClick = { InstallExecutionEngine.openUnknownSourcesSettings(context) }) {
                                            Text("Grant")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    SegmentedListItem(
                        headlineContent = {
                            Text(
                                target?.substringAfterLast('/')
                                    ?: stringResource(R.string.install_no_file),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                target ?: stringResource(R.string.install_choose_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton(
                                    enabled = !running && !batchRunning,
                                    onClick = { picker.launch(arrayOf("*/*")) }
                                ) { Text(stringResource(R.string.install_choose)) }
                                PillButton(
                                    enabled = !running && !batchRunning,
                                    onClick = { batchPicker.launch(arrayOf("*/*")) }
                                ) { Text(stringResource(R.string.install_bulk)) }
                            }
                        },
                        centerSlots = true
                    )
                }
            }

            val chosen = target
            if (chosen != null) {
                // A zip has no package of its own to describe; what can be said about it is that
                // everything inside goes, which is the thing the details below cannot say.
                if (isArchive(chosen)) {
                    item { BundleNoteCard(isZip = chosen.endsWith(".zip", ignoreCase = true)) }
                    validationReport?.let { rep ->
                        item { ValidationInspectionCard(report = rep, minSdk = null, targetSdk = null) }
                        if (rep.splitEntries.isNotEmpty()) {
                            item {
                                SplitSelectorCard(
                                    splits = rep.splitEntries,
                                    selectedSplits = selectedSplits,
                                    onToggleSplit = { name ->
                                        selectedSplits = if (name in selectedSplits) {
                                            selectedSplits - name
                                        } else {
                                            selectedSplits + name
                                        }
                                    },
                                    onSelectAll = {
                                        selectedSplits = rep.splitEntries.map { it.displayName }.toSet()
                                    }
                                )
                            }
                        }
                    }
                } else {
                    item { PackageDetailsCard(details, installed, reading, unreadable) }
                    validationReport?.let { rep ->
                        item { ValidationInspectionCard(report = rep, minSdk = details?.minSdk, targetSdk = details?.targetSdk) }
                    }
                }
            }

            if (batchQueue.isNotEmpty()) {
                item {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.install_bulk_queue, batchQueue.size),
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (batchSelectionWarning) {
                                Text(
                                    stringResource(R.string.install_bulk_limit, MAX_BATCH_INSTALLS),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.SwitchOrange
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { batchSelected = batchQueue.indices.toSet() }) { Text("Select all") }
                                TextButton(onClick = { batchSelected = emptySet() }) { Text("Clear") }
                            }
                            batchQueue.forEachIndexed { index, _ ->
                                val name = batchNames.getOrNull(index)
                                    ?: stringResource(R.string.install_bulk_file, index + 1)
                                val checked = index in batchSelected
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.Checkbox(
                                        checked = checked,
                                        enabled = !batchRunning,
                                        onCheckedChange = {
                                            batchSelected = if (checked) batchSelected - index else batchSelected + index
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = ToolboxPalette.SwitchOrange,
                                            uncheckedColor = ToolboxPalette.TextMuted,
                                            checkmarkColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    Text(
                                        text = if (batchRunning && batchCurrent == index + 1) {
                                            stringResource(R.string.install_bulk_current, name)
                                        } else {
                                            name
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                            }
                            PillButton(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !running && !batchRunning,
                                onClick = { installBatch() }
                            ) {
                                Text(
                                    if (batchRunning) {
                                        stringResource(
                                            R.string.install_bulk_running,
                                            batchCurrent,
                                            batchQueue.size
                                        )
                                    } else {
                                        stringResource(R.string.install_bulk_action, batchQueue.size)
                                    }
                                )
                            }
                            batchResults.forEach { entry ->
                                val success = entry.outcome is AppInstall.Outcome.Done
                                Text(
                                    text = if (success) {
                                        stringResource(R.string.install_bulk_installed, entry.name)
                                    } else {
                                        stringResource(R.string.install_bulk_failed, entry.name)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (success) OmniTokens.brandPrimary() else ToolboxPalette.SwitchOrange
                                )
                                if (!success) {
                                    val message = (entry.outcome as? AppInstall.Outcome.Failed)?.message.orEmpty()
                                    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
                                }
                                val detail = detail(entry.output)
                                if (detail.isNotBlank()) {
                                    Text(
                                        detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = ToolboxPalette.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    SegmentedColumn {
                        Toggle(
                            R.string.install_replace,
                            R.string.install_replace_desc,
                            options.replace
                        ) { options = options.copy(replace = it) }
                        Toggle(
                            R.string.install_downgrade,
                            R.string.install_downgrade_desc,
                            options.downgrade
                        ) { options = options.copy(downgrade = it) }
                        Toggle(
                            R.string.install_grant_all,
                            R.string.install_grant_all_desc,
                            options.grantAll
                        ) { options = options.copy(grantAll = it) }
                        Toggle(
                            R.string.install_allow_test,
                            R.string.install_allow_test_desc,
                            options.allowTest
                        ) { options = options.copy(allowTest = it) }
                        Toggle(
                            R.string.install_keep_running,
                            R.string.install_keep_running_desc,
                            options.keepRunning
                        ) { options = options.copy(keepRunning = it) }
                        Toggle(
                            R.string.install_skip_verification,
                            R.string.install_skip_verification_desc,
                            options.skipVerification
                        ) { options = options.copy(skipVerification = it) }
                        Toggle(
                            R.string.install_bypass_sdk,
                            R.string.install_bypass_sdk_desc,
                            options.bypassLowTargetSdk
                        ) { options = options.copy(bypassLowTargetSdk = it) }
                        Toggle(
                            R.string.install_instant,
                            R.string.install_instant_desc,
                            options.instant
                        ) { options = options.copy(instant = it) }
                        Toggle(
                            R.string.install_rollback,
                            R.string.install_rollback_desc,
                            options.rollback
                        ) { options = options.copy(rollback = it) }
                        Toggle(
                            R.string.install_ignore_dexopt,
                            R.string.install_ignore_dexopt_desc,
                            options.ignoreDexoptProfile
                        ) { options = options.copy(ignoreDexoptProfile = it) }
                    }
                }
            }

            item {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    SegmentedColumn {
                        Choice(
                            R.string.install_user,
                            deviceUsers.firstOrNull { it.first == options.user }?.second ?: "Current User",
                            deviceUsers.map { (value, label) -> label to value }
                        ) { options = options.copy(user = it) }
                        Choice(
                            R.string.install_location,
                            stringResource(
                                Locations.first { it.first == options.location }.second
                            ),
                            Locations.map { (value, label) ->
                                stringResource(label) to value.toString()
                            }
                        ) { options = options.copy(location = it.toIntOrNull() ?: 0) }
                        Choice(
                            R.string.install_dexopt,
                            options.dexoptFilter ?: stringResource(R.string.install_dexopt_default),
                            DexoptFilters.map { (label, value) -> stringResource(label) to value }
                        ) { options = options.copy(dexoptFilter = it.ifBlank { null }) }
                    }
                }
            }

            item {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Installer Settings & Policies", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { showAdvancedSettings = !showAdvancedSettings }) {
                                Text(if (showAdvancedSettings) "Hide" else "Expand")
                            }
                        }
                        if (showAdvancedSettings) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SegmentedColumn {
                                    Toggle(
                                        R.string.install_downgrade,
                                        R.string.install_downgrade_desc,
                                        activeProfile.blockSignatureMismatch
                                    ) {
                                        activeProfile = activeProfile.copy(blockSignatureMismatch = it)
                                        InstallProfileStore.saveProfile(context, activeProfile)
                                    }
                                    Toggle(
                                        R.string.install_skip_verification,
                                        R.string.install_skip_verification_desc,
                                        activeProfile.blockUnknownSignature
                                    ) {
                                        activeProfile = activeProfile.copy(blockUnknownSignature = it)
                                        InstallProfileStore.saveProfile(context, activeProfile)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = activeProfile.installMode == InstallUiMode.SESSION,
                                        onClick = {
                                            activeProfile = activeProfile.copy(installMode = InstallUiMode.SESSION)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Session Mode") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.installMode == InstallUiMode.SESSION,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    FilterChip(
                                        selected = activeProfile.installMode == InstallUiMode.DIALOG,
                                        onClick = {
                                            activeProfile = activeProfile.copy(installMode = InstallUiMode.DIALOG)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Dialog Mode") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.installMode == InstallUiMode.DIALOG,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    FilterChip(
                                        selected = activeProfile.autoDeleteSource,
                                        onClick = {
                                            activeProfile = activeProfile.copy(autoDeleteSource = !activeProfile.autoDeleteSource)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Auto-Delete APK") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.autoDeleteSource,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    FilterChip(
                                        selected = activeProfile.manualDexOpt,
                                        onClick = {
                                            activeProfile = activeProfile.copy(manualDexOpt = !activeProfile.manualDexOpt)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Manual DexOpt") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.manualDexOpt,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    FilterChip(
                                        selected = activeProfile.selectAllSplitsDefault,
                                        onClick = {
                                            activeProfile = activeProfile.copy(selectAllSplitsDefault = !activeProfile.selectAllSplitsDefault)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Select All Splits") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.selectAllSplitsDefault,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    FilterChip(
                                        selected = activeProfile.selectAllApksBatchDefault,
                                        onClick = {
                                            activeProfile = activeProfile.copy(selectAllApksBatchDefault = !activeProfile.selectAllApksBatchDefault)
                                            InstallProfileStore.saveProfile(context, activeProfile)
                                        },
                                        label = { Text("Select All Batch") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ToolboxPalette.ActivePillBg,
                                            selectedLabelColor = ToolboxPalette.ActivePillText,
                                            containerColor = ToolboxPalette.SocketHoleDark,
                                            labelColor = ToolboxPalette.TextSecondary
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = activeProfile.selectAllApksBatchDefault,
                                            borderColor = ToolboxPalette.Divider,
                                            selectedBorderColor = ToolboxPalette.ActivePillBg
                                        )
                                    )
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        FilterChip(
                                            selected = options.requestUpdateOwnership,
                                            onClick = {
                                                options = options.copy(requestUpdateOwnership = !options.requestUpdateOwnership)
                                            },
                                            label = { Text("Update Ownership") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ToolboxPalette.ActivePillBg,
                                                selectedLabelColor = ToolboxPalette.ActivePillText,
                                                containerColor = ToolboxPalette.SocketHoleDark,
                                                labelColor = ToolboxPalette.TextSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = options.requestUpdateOwnership,
                                                borderColor = ToolboxPalette.Divider,
                                                selectedBorderColor = ToolboxPalette.ActivePillBg
                                            )
                                        )
                                    }
                                }
                                Text("Toast Notifications", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ToastPreference.entries.forEach { pref ->
                                        FilterChip(
                                            selected = activeProfile.effectiveToastPreference() == pref,
                                            onClick = {
                                                activeProfile = activeProfile.copy(
                                                    toastPreference = pref,
                                                    showToast = pref != ToastPreference.NEVER
                                                )
                                                InstallProfileStore.saveProfile(context, activeProfile)
                                            },
                                            label = { Text(pref.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ToolboxPalette.ActivePillBg,
                                                selectedLabelColor = ToolboxPalette.ActivePillText,
                                                containerColor = ToolboxPalette.SocketHoleDark,
                                                labelColor = ToolboxPalette.TextSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = activeProfile.effectiveToastPreference() == pref,
                                                borderColor = ToolboxPalette.Divider,
                                                selectedBorderColor = ToolboxPalette.ActivePillBg
                                            )
                                        )
                                    }
                                }
                                Text("Installation Reason", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    InstallReasonOption.entries.forEach { reason ->
                                        FilterChip(
                                            selected = options.installReason == reason.code,
                                            onClick = {
                                                options = options.copy(installReason = reason.code)
                                                activeProfile = activeProfile.copy(installReason = reason.code)
                                                InstallProfileStore.saveProfile(context, activeProfile)
                                            },
                                            label = { Text(reason.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = ToolboxPalette.ActivePillBg,
                                                selectedLabelColor = ToolboxPalette.ActivePillText,
                                                containerColor = ToolboxPalette.SocketHoleDark,
                                                labelColor = ToolboxPalette.TextSecondary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = options.installReason == reason.code,
                                                borderColor = ToolboxPalette.Divider,
                                                selectedBorderColor = ToolboxPalette.ActivePillBg
                                            )
                                        )
                                    }
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Text("Package Source (Android 13+)", style = MaterialTheme.typography.labelMedium)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PackageSourceOption.entries.forEach { srcOpt ->
                                            FilterChip(
                                                selected = options.packageSource == srcOpt.code,
                                                onClick = {
                                                    options = options.copy(packageSource = srcOpt.code)
                                                    activeProfile = activeProfile.copy(packageSource = srcOpt.code)
                                                    InstallProfileStore.saveProfile(context, activeProfile)
                                                },
                                                label = { Text(srcOpt.label) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ToolboxPalette.ActivePillBg,
                                                    selectedLabelColor = ToolboxPalette.ActivePillText,
                                                    containerColor = ToolboxPalette.SocketHoleDark,
                                                    labelColor = ToolboxPalette.TextSecondary
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = options.packageSource == srcOpt.code,
                                                    borderColor = ToolboxPalette.Divider,
                                                    selectedBorderColor = ToolboxPalette.ActivePillBg
                                                )
                                            )
                                        }
                                    }
                                }
                                adbVerifyStatus?.let { adbSt ->
                                    Surface(
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                        color = ToolboxPalette.SocketHoleDark
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Advanced: ADB Install Verification", style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                "${adbSt.capabilityNote} Changing `verifier_verify_adb_installs` does NOT disable Play Protect or system package installer warnings.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ToolboxPalette.TextSecondary
                                            )
                                            if (adbSt.supported) {
                                                OutlinedButton(border = BorderStroke(1.dp, ToolboxPalette.Divider), colors = ButtonDefaults.outlinedButtonColors(contentColor = ToolboxPalette.TextPrimary), onClick = {
                                                    scope.launch {
                                                        val next = !(adbSt.enabled ?: true)
                                                        InstallExecutionEngine.setAdbVerification(context, next)
                                                        adbVerifyStatus = InstallExecutionEngine.probeAdbVerification(context)
                                                    }
                                                }) {
                                                    Text(if (adbSt.enabled == false) "Enable ADB Verify" else "Disable ADB Verify (Global)")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = options.installerPackage.orEmpty(),
                            onValueChange = { entered ->
                                options = options.copy(installerPackage = entered.ifBlank { null })
                            },
                            label = { Text(stringResource(R.string.install_spoof_source)) },
                            supportingText = {
                                Text(stringResource(R.string.install_spoof_source_desc))
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().televisionTextInput(OutlinedTextFieldDefaults.shape), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ToolboxPalette.SocketHoleDark, unfocusedContainerColor = ToolboxPalette.SocketHoleDark, focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey, unfocusedBorderColor = ToolboxPalette.Divider, focusedTextColor = ToolboxPalette.TextPrimary, unfocusedTextColor = ToolboxPalette.TextPrimary, focusedLabelColor = ToolboxPalette.PlugActiveLight, unfocusedLabelColor = ToolboxPalette.TextSecondary, cursorColor = ToolboxPalette.SwitchOrange))

                        // Sits under the spoofed source because it is the same claim from the other
                        // end: which package the app is told installed it, and which URI it is
                        // told sent it there.
                        OutlinedTextField(
                            value = options.referrer.orEmpty(),
                            onValueChange = { entered ->
                                options = options.copy(referrer = entered.ifBlank { null })
                            },
                            label = { Text(stringResource(R.string.install_referrer)) },
                            supportingText = { Text(stringResource(R.string.install_referrer_desc)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .televisionTextInput(OutlinedTextFieldDefaults.shape), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ToolboxPalette.SocketHoleDark, unfocusedContainerColor = ToolboxPalette.SocketHoleDark, focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey, unfocusedBorderColor = ToolboxPalette.Divider, focusedTextColor = ToolboxPalette.TextPrimary, unfocusedTextColor = ToolboxPalette.TextPrimary, focusedLabelColor = ToolboxPalette.PlugActiveLight, unfocusedLabelColor = ToolboxPalette.TextSecondary, cursorColor = ToolboxPalette.SwitchOrange))
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PillButton(
                        modifier = Modifier.weight(1f),
                        enabled = target != null && !running && !batchRunning,
                        onClick = { target?.let { file -> scope.launch { perform(file, silent = false) } } }
                    ) { Text(stringResource(R.string.install_action)) }

                    androidx.compose.material3.FilledTonalButton(
                        modifier = Modifier.weight(1f),
                        enabled = target != null && !running && !batchRunning,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ToolboxPalette.PlugActiveBlueGrey,
                            contentColor = ToolboxPalette.TextPrimary,
                            disabledContainerColor = ToolboxPalette.SocketHoleDark,
                            disabledContentColor = ToolboxPalette.TextMuted
                        ),
                        onClick = { target?.let { file -> scope.launch { perform(file, silent = true) } } }
                    ) { Text("Silent Install") }
                }
            }

            if (running) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = installStatusLabel.ifBlank { stringResource(R.string.install_running) },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "$installPercent%",
                                style = MaterialTheme.typography.labelLarge,
                                color = OmniTokens.brandPrimary()
                            )
                        }
                        LinearWavyProgressIndicator(
                            progress = { installPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // One card for the whole answer. The verdict used to be printed above the card as
            // well, which said the same thing twice; and what the card is for is not only whether
            // it worked but what it ran with, since the options are the reason this screen exists.
            if (result != null || output.isNotEmpty()) {
                item {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            result?.let { outcome ->
                                Text(
                                    text = when (outcome) {
                                        is AppInstall.Outcome.Done ->
                                            stringResource(R.string.install_done)
                                        is AppInstall.Outcome.Failed ->
                                            stringResource(R.string.install_failed, outcome.message)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = when (outcome) {
                                        is AppInstall.Outcome.Done ->
                                            OmniTokens.brandPrimary()
                                        is AppInstall.Outcome.Failed ->
                                            ToolboxPalette.SwitchOrange
                                    }
                                )

                                // The options the install was given, as rows: what each one
                                // became, and - where it became nothing - that it is not on this
                                // platform, which is the only way a switch that did nothing is
                                // told apart from one that did.
                                val rows = appliedRows(lastOptions, outcome.flags)
                                if (rows.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.install_options_heading),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ToolboxPalette.TextSecondary,
                                        modifier = Modifier.padding(top = 10.dp)
                                    )
                                    rows.forEach { row ->
                                        Row(
                                            modifier = Modifier.padding(top = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                if (row.applied) Icons.Outlined.CheckCircle
                                                else Icons.Outlined.RemoveCircleOutline,
                                                contentDescription = null,
                                                tint = if (row.applied) {
                                                    OmniTokens.brandPrimary()
                                                } else {
                                                    ToolboxPalette.TextSecondary
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = row.label,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                row.note?.let { note ->
                                                    Text(
                                                        text = note,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ToolboxPalette.TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val rest = detail(output)
                            if (rest.isNotEmpty()) {
                                Text(
                                    text = rest,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier
                                        .padding(top = 10.dp)
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                        }
                    }
                }
            }
            }

            ScrollToTopButton(
                listState = listState,
                bottomPadding = bottomPadding,
                modifier = Modifier.align(Alignment.BottomEnd)
            )
        }
    }

    if (showProfileEditor) {
        var profName by remember(activeProfile.id) { mutableStateOf(activeProfile.name) }
        var profDesc by remember(activeProfile.id) { mutableStateOf(activeProfile.description) }
        var profCustomCmd by remember(activeProfile.id) { mutableStateOf(activeProfile.customCommandTemplate) }
        AlertDialog(
            onDismissRequest = { showProfileEditor = false },
            containerColor = ToolboxPalette.CardSurfaceElevated,
            titleContentColor = ToolboxPalette.TextPrimary,
            textContentColor = ToolboxPalette.TextSecondary,
            title = { Text("Save Install Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = profName, onValueChange = { profName = it }, label = { Text("Profile Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ToolboxPalette.SocketHoleDark, unfocusedContainerColor = ToolboxPalette.SocketHoleDark, focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey, unfocusedBorderColor = ToolboxPalette.Divider, focusedTextColor = ToolboxPalette.TextPrimary, unfocusedTextColor = ToolboxPalette.TextPrimary, focusedLabelColor = ToolboxPalette.PlugActiveLight, unfocusedLabelColor = ToolboxPalette.TextSecondary, cursorColor = ToolboxPalette.SwitchOrange))
                    OutlinedTextField(value = profDesc, onValueChange = { profDesc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ToolboxPalette.SocketHoleDark, unfocusedContainerColor = ToolboxPalette.SocketHoleDark, focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey, unfocusedBorderColor = ToolboxPalette.Divider, focusedTextColor = ToolboxPalette.TextPrimary, unfocusedTextColor = ToolboxPalette.TextPrimary, focusedLabelColor = ToolboxPalette.PlugActiveLight, unfocusedLabelColor = ToolboxPalette.TextSecondary, cursorColor = ToolboxPalette.SwitchOrange))
                    if (activeProfile.backend == InstallBackendMode.CUSTOM) {
                        OutlinedTextField(value = profCustomCmd, onValueChange = { profCustomCmd = it }, label = { Text("Custom Shell Template") }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ToolboxPalette.SocketHoleDark, unfocusedContainerColor = ToolboxPalette.SocketHoleDark, focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey, unfocusedBorderColor = ToolboxPalette.Divider, focusedTextColor = ToolboxPalette.TextPrimary, unfocusedTextColor = ToolboxPalette.TextPrimary, focusedLabelColor = ToolboxPalette.PlugActiveLight, unfocusedLabelColor = ToolboxPalette.TextSecondary, cursorColor = ToolboxPalette.SwitchOrange))
                    }
                }
            },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.SwitchOrange, contentColor = ToolboxPalette.TextPrimary), onClick = {
                    val saved = activeProfile.copy(
                        id = if (profName == activeProfile.name) activeProfile.id else "prof_${System.currentTimeMillis()}",
                        name = profName.ifBlank { "Custom Profile" },
                        description = profDesc,
                        customCommandTemplate = profCustomCmd,
                        allowDowngrade = options.downgrade,
                        grantAllPermissions = options.grantAll,
                        allowTest = options.allowTest,
                        bypassLowTargetSdk = options.bypassLowTargetSdk,
                        userId = options.user,
                        installSource = options.installerPackage.orEmpty(),
                        dexoptFilter = options.dexoptFilter.orEmpty()
                    )
                    InstallProfileStore.saveProfile(context, saved)
                    allProfiles = InstallProfileStore.loadAll(context)
                    activeProfile = saved
                    showProfileEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        InstallProfileStore.duplicateProfile(context, activeProfile.id)?.let { dup ->
                            allProfiles = InstallProfileStore.loadAll(context)
                            activeProfile = dup
                        }
                        showProfileEditor = false
                    }) { Text("Duplicate") }
                    TextButton(onClick = {
                        allProfiles = InstallProfileStore.resetToDefaults(context)
                        activeProfile = allProfiles.first()
                        showProfileEditor = false
                    }) { Text("Reset") }
                    TextButton(onClick = { showProfileEditor = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showHistorySheet) {
        val entries = remember { InstallHistoryStore.load(context) }
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }, containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installer History & Diagnostics", style = MaterialTheme.typography.titleLarge)
                if (entries.isEmpty()) {
                    Text("No installation records yet.", color = ToolboxPalette.TextSecondary)
                } else {
                    entries.take(25).forEach { entry ->
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            color = ToolboxPalette.CardSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${entry.label} (${entry.packageName})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${entry.reason.label} · ${entry.backend} · ${entry.durationMs}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.reason.name == "SUCCESS") ToolboxPalette.PlugActiveLight else ToolboxPalette.SwitchOrange
                                )
                                if (entry.diagnostic.isNotBlank()) {
                                    Text(entry.diagnostic, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ValidationInspectionCard(
    report: ApkValidationReport,
    minSdk: Int?,
    targetSdk: Int?
) {
    val sizeMb = String.format(java.util.Locale.US, "%.2f MB", report.fileSizeBytes / (1024f * 1024f))
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pre-Flight Validation & Security", style = MaterialTheme.typography.titleSmall)
            Text(
                "Size: $sizeMb • Schemes: ${report.signatureSchemes.ifEmpty { listOf("none") }.joinToString(", ")} • Min SDK: ${minSdk ?: "?"} • Target SDK: ${targetSdk ?: "?"}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Version Check: ${report.versionComparison.label}",
                style = MaterialTheme.typography.bodySmall,
                color = if (report.isDowngrade) ToolboxPalette.SwitchOrange else ToolboxPalette.TextPrimary
            )
            Text(
                "ABIs: ${report.abis.ifEmpty { listOf("Universal / Pure DEX") }.joinToString(", ")} (${if (report.abiCompatible) "Compatible" else "Incompatible"})",
                style = MaterialTheme.typography.bodySmall,
                color = if (report.abiCompatible) ToolboxPalette.PlugActiveLight else ToolboxPalette.SwitchOrange
            )
            report.signerSha256?.let { sha ->
                Text("Signer SHA-256: ${sha.take(24)}…", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
            }
            if (report.specialPermissions.isNotEmpty()) {
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = ToolboxPalette.SocketHoleDark
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Special Permissions (Manual User Approval Required)",
                            style = MaterialTheme.typography.labelMedium
                        )
                        report.specialPermissions.forEach { sp ->
                            Text(
                                "• ${sp.title}: ${sp.explanation}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                    }
                }
            }
            if (report.warnings.isNotEmpty()) {
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = ToolboxPalette.SwitchOrange.copy(alpha = 0.16f)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        report.warnings.forEach { warn ->
                            Text("• $warn", style = MaterialTheme.typography.labelSmall, color = ToolboxPalette.TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitSelectorCard(
    splits: List<moe.shizuku.manager.install.engine.SplitApkEntry>,
    selectedSplits: Set<String>,
    onToggleSplit: (String) -> Unit,
    onSelectAll: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Split APKs (${selectedSplits.size}/${splits.size})", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onSelectAll) { Text("Select All") }
            }
            splits.forEach { split ->
                val checked = split.displayName in selectedSplits
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = checked,
                        onCheckedChange = { onToggleSplit(split.displayName) },
                        colors = CheckboxDefaults.colors(
                                            checkedColor = ToolboxPalette.SwitchOrange,
                                            uncheckedColor = ToolboxPalette.TextMuted,
                                            checkmarkColor = ToolboxPalette.ActivePillBg
                                        )
                    )
                    Column(Modifier.weight(1f)) {
                        Text(split.displayName, style = MaterialTheme.typography.bodySmall)
                        val sizeKb = split.sizeBytes / 1024
                        val tag = buildString {
                            if (split.isBase) append("Base • ")
                            split.abiHint?.let { append("$it • ") }
                            append("${sizeKb} KB")
                            if (!split.compatible) append(" • Incompatible ABI")
                        }
                        Text(
                            tag,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (split.compatible) ToolboxPalette.TextSecondary else ToolboxPalette.SwitchOrange
                        )
                    }
                }
            }
        }
    }
}

/**
 * The package, as its own manifest declares it.
 *
 * Above the options, because this is the part that decides whether to go on: an app built for an
 * Android older than the block allows, or one asking for permissions nobody expected, is worth
 * seeing while there is still a decision to make.
 */
@Composable
private fun PackageDetailsCard(
    details: PackageInspect.Details?,
    installed: PackageInspect.Installed?,
    reading: Boolean,
    unreadable: Boolean
) {
    var permissionsOpen by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
        SegmentedColumn {
            when {
                reading -> item {
                    SegmentedListItem(
                        headlineContent = { Text(stringResource(R.string.install_details_reading)) },
                        leadingContent = { LoadingIndicator() },
                        centerSlots = true
                    )
                }

                unreadable -> item {
                    SegmentedListItem(
                        headlineContent = {
                            Text(stringResource(R.string.install_details_unreadable))
                        },
                        centerSlots = true
                    )
                }

                details != null -> {
                    item {
                        SegmentedListItem(
                            headlineContent = { Text(PackageInspect.title(details, "")) },
                            supportingContent = { Text(details.packageName) },
                            leadingContent = {
                                Icon(
                                    Icons.Outlined.Android,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            centerSlots = true
                        )
                    }
                    item {
                        Detail(
                            stringResource(R.string.install_details_version),
                            "${details.versionName ?: "-"}  (${details.versionCode})"
                        )
                    }
                    item {
                        val android = PackageInspect.androidName(details.targetSdk)
                        Detail(
                            stringResource(R.string.install_details_target),
                            if (android.isEmpty()) {
                                details.targetSdk.toString()
                            } else {
                                "${details.targetSdk}  \u00b7  Android $android"
                            }
                        )
                    }
                    item {
                        // The one row that cannot come from the file: whether the phone already
                        // has it, and how this file compares with what is there. It is what makes
                        // the switches above a decision rather than a guess - replacing is on by
                        // default because installing over an app that is already there is refused
                        // without it, and this is the row that says whether that is the case.
                        val installedVersion = installed?.versionName
                            ?: installed?.versionCode?.toString()
                        val comparison = when {
                            installed == null ->
                                stringResource(R.string.install_details_not_installed_note)

                            details.versionCode > 0 && installed.versionCode != null &&
                                details.versionCode > installed.versionCode ->
                                stringResource(R.string.install_details_update)

                            details.versionCode > 0 && installed.versionCode != null &&
                                details.versionCode < installed.versionCode ->
                                stringResource(
                                    R.string.install_details_downgrade,
                                    installedVersion.orEmpty()
                                )

                            else -> stringResource(R.string.install_details_same)
                        }

                        SegmentedListItem(
                            headlineContent = { Text(stringResource(R.string.install_details_installed)) },
                            supportingContent = { Text(comparison) },
                            trailingContent = {
                                Text(
                                    installedVersion
                                        ?: stringResource(R.string.install_details_not_installed),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ToolboxPalette.TextSecondary
                                )
                            },
                            centerSlots = true
                        )
                    }
                    item {
                        SegmentedListItem(
                            headlineContent = {
                                Text(
                                    stringResource(
                                        R.string.install_details_permissions,
                                        details.permissions.size
                                    )
                                )
                            },
                            // Closed, the three that matter most are named; open, the rows below
                            // carry the whole list rather than the same three in a smaller font.
                            supportingContent = {
                                if (!permissionsOpen) Text(permissionPreview(details.permissions))
                            },
                            trailingContent = {
                                Icon(
                                    if (permissionsOpen) Icons.Outlined.KeyboardArrowUp
                                    else Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = null
                                )
                            },
                            onClick = { permissionsOpen = !permissionsOpen },
                            centerSlots = true
                        )
                    }
                    if (permissionsOpen) {
                        details.permissions.forEach { permission ->
                            item {
                                Text(
                                    text = permission,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = ToolboxPalette.TextSecondary,
                                    modifier = Modifier.padding(start = 16.dp, top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The first few permissions by their last name, so the row says something with the list shut. */
private fun permissionPreview(permissions: List<String>): String {
    if (permissions.isEmpty()) return ""
    val named = permissions.take(3).joinToString("\n") { it.substringAfterLast('.') }
    return if (permissions.size > 3) "$named\n\u2026" else named
}

/** One line of a package's details: what it is called on the left, what it says on the right. */
@Composable
private fun Detail(label: String, value: String) {
    SegmentedListItem(
        headlineContent = { Text(label) },
        trailingContent = {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = ToolboxPalette.TextSecondary
            )
        },
        centerSlots = true
    )
}

/** One flag, as a switch with the reason it exists underneath it. */
@Composable
private fun Toggle(label: Int, description: Int, checked: Boolean, onChecked: (Boolean) -> Unit) {
    SegmentedListItem(
        headlineContent = { Text(stringResource(label)) },
        supportingContent = { Text(stringResource(description)) },
        switchState = checked,
        onClick = { onChecked(!checked) }
    )
}

/** One of a few answers, as a row that opens into them. */
@Composable
private fun Choice(
    label: Int,
    current: String,
    choices: List<Pair<String, String>>,
    onPick: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }

    SegmentedListItem(
        headlineContent = { Text(stringResource(label)) },
        supportingContent = { Text(current) },
        trailingContent = { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null) },
        onClick = { open = true },
        centerSlots = true
    )

    DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = ToolboxPalette.CardSurfaceElevated) {
        choices.forEach { (text, value) ->
            DropdownMenuItem(
                text = { Text(text) },
                onClick = {
                    open = false
                    onPick(value)
                }
            )
        }
    }
}

/** One line of the report: an option that was switched on, and what became of it. */
private data class AppliedRow(val label: String, val applied: Boolean, val note: String?)

/**
 * What the install was told to do, read back from the command it ran.
 *
 * From the options rather than from the flags, because the question this list answers is about the
 * switches: one that did nothing has to appear as not applied, where a list built out of the flags
 * would simply leave it out and look identical to one nobody turned on.
 *
 * `null` options - an install that never got as far as a command, like a package that could not be
 * read - produce no rows at all, since nothing was applied and there is nothing to report.
 */
@Composable
private fun appliedRows(options: AppInstall.Options?, flags: List<String>): List<AppliedRow> {
    if (options == null) return emptyList()

    val rows = ArrayList<AppliedRow>()
    val unsupported = stringResource(R.string.install_option_unsupported)

    if (options.replace) {
        rows += AppliedRow(stringResource(R.string.install_replace), flags.contains("-r"), null)
    }
    if (options.downgrade) {
        rows += AppliedRow(stringResource(R.string.install_downgrade), flags.contains("-d"), null)
    }
    if (options.grantAll) {
        rows += AppliedRow(stringResource(R.string.install_grant_all), flags.contains("-g"), null)
    }
    if (options.allowTest) {
        rows += AppliedRow(stringResource(R.string.install_allow_test), flags.contains("-t"), null)
    }
    if (options.keepRunning) {
        rows += AppliedRow(
            stringResource(R.string.install_keep_running),
            flags.contains("--dont-kill"),
            null
        )
    }
    if (options.skipVerification) {
        rows += AppliedRow(
            stringResource(R.string.install_skip_verification),
            flags.contains("--skip-verification"),
            null
        )
    }
    if (options.bypassLowTargetSdk) {
        // The one flag with a floor under it: before Android 14 there is no switch to pass, and
        // the row says so rather than leaving the reader to guess why it is not in the command.
        val exists = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        rows += AppliedRow(
            stringResource(R.string.install_bypass_sdk),
            flags.contains("--bypass-low-target-sdk-block"),
            if (exists) null else unsupported
        )
    }

    if (options.instant) {
        rows += AppliedRow(
            stringResource(R.string.install_instant),
            flags.contains("--instant"),
            null
        )
    }
    if (options.rollback) {
        rows += AppliedRow(
            stringResource(R.string.install_rollback),
            flags.contains("--enable-rollback"),
            null
        )
    }
    if (options.ignoreDexoptProfile) {
        rows += AppliedRow(
            stringResource(R.string.install_ignore_dexopt),
            flags.contains("--ignore-dexopt-profile"),
            null
        )
    }
    options.dexoptFilter?.let { filter ->
        rows += AppliedRow(
            stringResource(R.string.install_dexopt) + ": $filter",
            flags.contains("--dexopt-compiler-filter"),
            null
        )
    }
    options.referrer?.let { uri ->
        rows += AppliedRow(
            stringResource(R.string.install_referrer) + ": $uri",
            flags.contains("--referrer"),
            null
        )
    }

    // These three are always part of the command: the user it is installed for, and the two that
    // say the same thing twice if reported only when they differ from nothing.
    rows += AppliedRow(
        stringResource(R.string.install_user) + ": " + stringResource(
            Users.firstOrNull { it.first == options.user }?.second ?: R.string.install_user_current
        ),
        flags.contains("--user"),
        null
    )

    if (options.location in 1..2) {
        rows += AppliedRow(
            stringResource(R.string.install_location) + ": " + stringResource(
                Locations.firstOrNull { it.first == options.location }?.second
                    ?: R.string.install_location_auto
            ),
            flags.contains("--install-location"),
            null
        )
    }

    options.installerPackage?.let { name ->
        rows += AppliedRow(
            stringResource(R.string.install_spoof_source) + ": $name",
            flags.contains("-i"),
            null
        )
    }

    return rows
}

/**
 * What `pm` said beyond its verdict.
 *
 * Its first line is "Success" or "Failure [...]" and the card states that already, so repeating it
 * underneath would be the same sentence twice. What is left is the part worth reading: which split
 * failed to verify, that the signatures differ, or the trace of a command that never ran.
 */
private fun detail(output: String): String = output.lineSequence()
    .map { it.trim() }
    .filterNot { it.startsWith("Success") || it.startsWith("Failure") }
    .filter { it.isNotEmpty() }
    .joinToString("\n")

/**
 * Puts a picked file where the shell can read it.
 *
 * The two processes can both see `/data/local/tmp` and disagree about almost everything else, and
 * the copy goes through the same descriptor route the rest of the file work uses, so a file from
 * any provider lands somewhere the install command can name.
 *
 * Returns the path, or null when the file could not be read at all.
 */
private suspend fun stage(context: Context, uri: Uri): String? = runCatching {
    val name = displayName(context, uri) ?: "package.apk"

    val input = context.contentResolver.openInputStream(uri) ?: return null
    input.use { source -> AppInstall.stage(source, name) }
}.getOrNull()

/** Whether [path] is an archive of packages rather than one package. */
private fun isArchive(path: String): Boolean =
    listOf(".apks", ".apkm", ".xapk", ".zip").any { path.endsWith(it, ignoreCase = true) }

/** What a zip does, in the place its package details would otherwise be. */
@Composable
private fun BundleNoteCard(isZip: Boolean) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = ToolboxPalette.CardSurface, border = BorderStroke(1.dp, ToolboxPalette.Divider)) {
        SegmentedListItem(
            headlineContent = {
                Text(
                    stringResource(
                        if (isZip) R.string.install_zip_bundle else R.string.install_split_bundle
                    )
                )
            },
            supportingContent = {
                Text(
                    stringResource(
                        if (isZip) {
                            R.string.install_zip_bundle_desc
                        } else {
                            R.string.install_split_bundle_desc
                        }
                    )
                )
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Android,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
            },
            centerSlots = true
        )
    }
}

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }
}.getOrNull()
