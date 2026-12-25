package moe.shizuku.manager.shell

import moe.shizuku.manager.ui.components.selection.OmniSwitchRow

import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.theme.OmniMonoTextStyle

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.ShizukuStateMachine
import moe.shizuku.manager.security.SensitiveClipboard

private const val PREFS = "local_shell"
private val LOCAL_SHELL_REDACT_REGEX = Regex("""(?i)(token|password|passwd|secret|key|auth)=([^\s]+)""")

/** Local shell preferences that do not require Shizuku. */
object LocalShellManager {
    private const val KEY_DEFAULT_CMD = "shell_default_cmd"

    fun getDefaultCommand(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DEFAULT_CMD, null)

    fun setDefaultCommand(context: Context, cmd: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_DEFAULT_CMD, cmd).apply()
    }
}

private data class QuickPreset(
    val title: String,
    val command: String,
    val description: String
)

private val QUICK_PRESETS = listOf(
    QuickPreset("List Installed Apps", "pm list packages -3", "Show all 3rd-party user installed packages"),
    QuickPreset("Battery Status", "dumpsys battery", "Battery level, health, temperature, and charging status"),
    QuickPreset("Memory Info", "dumpsys meminfo", "System RAM usage, memory buckets, and allocations"),
    QuickPreset("System Properties", "getprop ro.build.version.release && getprop ro.product.model", "Android version and device hardware model"),
    QuickPreset("Storage Space", "df -h", "Disk capacity, free space, and mount points"),
    QuickPreset("Process List", "ps -A", "Running processes, PIDs, and user ownership")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalShellScreen(
    bottomPadding: Dp = 0.dp,
    embedded: Boolean = false,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val terminalListState = rememberLazyListState()

    var commandText by remember {
        mutableStateOf(LocalShellManager.getDefaultCommand(context) ?: "pm list packages -3")
    }
    var selectedBackend by remember { mutableStateOf(ShellBackend.LOCAL) }
    var isRunning by remember { mutableStateOf(false) }
    var outputLines by remember { mutableStateOf<List<ShellLine>>(emptyList()) }
    var exitCode by remember { mutableStateOf<Int?>(null) }
    var executionDurationMs by remember { mutableStateOf<Long?>(null) }
    var commandHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var outputFilter by remember { mutableStateOf("") }

    val session = remember { ShellSession() }
    val daemonState by ShizukuStateMachine.asFlow()
        .collectAsStateWithLifecycle(initialValue = ShizukuStateMachine.get())
    val shizukuRunning = daemonState == ShizukuStateMachine.State.RUNNING
    var runningJob by remember { mutableStateOf<Job?>(null) }
    var timeoutSeconds by remember { mutableStateOf(30L) }

    // IntentShell configuration state
    val executionPrefs = remember { context.getSharedPreferences("execution", Context.MODE_PRIVATE) }
    var intentShellEnabled by remember {
        mutableStateOf(executionPrefs.getBoolean("enabled", false))
    }
    var intentShellKey by remember {
        var key = executionPrefs.getString("key", null)
        if (key == null) {
            key = java.util.UUID.randomUUID().toString().replace("-", "")
            executionPrefs.edit().putString("key", key).apply()
        }
        mutableStateOf(key)
    }

    fun redactCommand(raw: String): String =
        raw.replace(LOCAL_SHELL_REDACT_REGEX, "$1=***")

    fun executeCommand(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty() || isRunning) return

        isRunning = true
        exitCode = null
        executionDurationMs = null
        val displayCmd = redactCommand(trimmed)
        outputLines = listOf(ShellLine("$ $displayCmd", ShellLine.Kind.COMMAND))
        commandHistory = (listOf(displayCmd) + commandHistory.filterNot { it == displayCmd }).take(20)

        runningJob = scope.launch {
            val startTime = System.currentTimeMillis()
            val accumulator = mutableListOf(ShellLine("$ $displayCmd", ShellLine.Kind.COMMAND))

            val code = withContext(Dispatchers.IO) {
                withTimeoutOrNull(timeoutSeconds * 1000L) {
                    session.run(selectedBackend, trimmed) { line ->
                        synchronized(accumulator) {
                            accumulator.add(line)
                            if (accumulator.size > 800) {
                                accumulator.removeAt(1)
                            }
                            outputLines = accumulator.toList()
                        }
                    }
                } ?: run {
                    synchronized(accumulator) {
                        accumulator.add(ShellLine("Timed out after ${timeoutSeconds}s", ShellLine.Kind.ERROR))
                        outputLines = accumulator.toList()
                    }
                    -124
                }
            }

            val elapsed = System.currentTimeMillis() - startTime
            outputLines = accumulator.toList()
            exitCode = code
            executionDurationMs = elapsed
            isRunning = false
            runningJob = null

            if (accumulator.isNotEmpty()) {
                terminalListState.scrollToItem((accumulator.size - 1).coerceAtLeast(0))
            }
        }
    }

    Scaffold(
        topBar = {
            if (!embedded) {
                TopAppBar(
                    title = { Column { Text("LocalShell"); Text("Local ADB/IntentShell bridge where supported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (outputLines.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val text = outputLines.joinToString("\n") { it.text }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("OmniShizuku Shell Output", text))
                                    Toast.makeText(context, "Output copied to clipboard", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Output")
                            }
                            IconButton(
                                onClick = {
                                    outputLines = emptyList()
                                    exitCode = null
                                    executionDurationMs = null
                                }
                            ) {
                                Icon(Icons.Outlined.ClearAll, contentDescription = "Clear Output")
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Command Console",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Run shell commands directly in the local process sandbox or elevate through Shizuku ADB / Root.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Backend Selector
            item {
                Text(
                    text = "Execution Backend",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedBackend == ShellBackend.LOCAL,
                        onClick = { selectedBackend = ShellBackend.LOCAL },
                        label = { Text("Local Process") },
                        leadingIcon = if (selectedBackend == ShellBackend.LOCAL) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = selectedBackend == ShellBackend.SHIZUKU,
                        onClick = { selectedBackend = ShellBackend.SHIZUKU },
                        label = { Text("Shizuku ADB") },
                        leadingIcon = if (selectedBackend == ShellBackend.SHIZUKU) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = selectedBackend == ShellBackend.ROOT,
                        onClick = { selectedBackend = ShellBackend.ROOT },
                        label = { Text("Root (su)") },
                        leadingIcon = if (selectedBackend == ShellBackend.ROOT) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (shizukuRunning) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = if (shizukuRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (shizukuRunning) {
                                "Shizuku is running. ADB and Root backends are available when granted."
                            } else {
                                "Shizuku is not running. Local Process still works in the app sandbox; elevated commands are unavailable."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shizukuRunning) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Command Input Field
            item {
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    label = { Text("Shell Command") },
                    placeholder = { Text("e.g. pm list packages, getprop, dumpsys") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { executeCommand(commandText) }),
                    trailingIcon = {
                        if (commandText.isNotEmpty()) {
                            IconButton(onClick = { commandText = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear text")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (commandHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        commandHistory.forEach { histCmd ->
                            AssistChip(
                                onClick = { commandText = histCmd },
                                label = { Text(histCmd, maxLines = 1, fontFamily = OmniMonoTextStyle.fontFamily) }
                            )
                        }
                    }
                }
            }

            // Execution Controls & Save Default
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OmniPrimaryButton(
                        onClick = { executeCommand(commandText) },
                        enabled = !isRunning && commandText.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Running...")
                        } else {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run")
                        }
                    }

                    if (isRunning) {
                        OmniOutlinedButton(
                            onClick = { session.stop() }
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stop", color = MaterialTheme.colorScheme.error)
                        }
                    }

                    OmniOutlinedButton(
                        onClick = {
                            LocalShellManager.setDefaultCommand(context, commandText)
                            Toast.makeText(context, "Saved as default command", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }
            }

            // Terminal Output Window
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Terminal Output",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            executionDurationMs?.let { ms ->
                                Text(
                                    text = "${ms}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            exitCode?.let { code ->
                                val chipColor = if (code == 0) OmniTokens.brandPrimary() else MaterialTheme.colorScheme.error
                                Text(
                                    text = "exit: $code",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = chipColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = outputFilter,
                            onValueChange = { outputFilter = it },
                            placeholder = { Text("Filter output...") },
                            trailingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        if (isRunning) {
                            OmniOutlinedButton(onClick = {
                                runningJob?.cancel()
                                runningJob = null
                                isRunning = false
                                outputLines = outputLines + ShellLine("Cancelled by user", ShellLine.Kind.ERROR)
                            }) { Text("Cancel") }
                        } else if (outputLines.isNotEmpty()) {
                            IconButton(onClick = {
                                val text = outputLines.joinToString("\n") { it.text }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("OmniShizuku Shell Output", text))
                                Toast.makeText(context, "Output copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Output")
                            }
                            IconButton(onClick = {
                                outputLines = emptyList()
                                exitCode = null
                                executionDurationMs = null
                            }) {
                                Icon(Icons.Outlined.ClearAll, contentDescription = "Clear Output")
                            }
                        }
                    }

                    val filteredLines = remember(outputLines, outputFilter) {
                        if (outputFilter.isBlank()) outputLines
                        else outputLines.filter { it.text.contains(outputFilter, ignoreCase = true) }
                    }

                    if (filteredLines.isEmpty()) {
                        Text(
                            text = if (outputLines.isEmpty()) "> Ready. Tap 'Run' or choose a quick preset below." else "No lines match \"$outputFilter\"",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = OmniMonoTextStyle.fontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        SelectionContainer {
                            LazyColumn(
                                state = terminalListState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 100.dp, max = 320.dp)
                            ) {
                                items(filteredLines.size) { index ->
                                    val line = filteredLines[index]
                                    val color = when (line.kind) {
                                        ShellLine.Kind.COMMAND -> OmniTokens.brandPrimary()
                                        ShellLine.Kind.ERROR -> MaterialTheme.colorScheme.error
                                        ShellLine.Kind.INFO -> MaterialTheme.colorScheme.tertiary
                                        ShellLine.Kind.EXIT -> MaterialTheme.colorScheme.outline
                                        ShellLine.Kind.OUTPUT -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        fontFamily = OmniMonoTextStyle.fontFamily,
                                        color = color,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Quick Presets
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Quick Presets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Tap any preset to load and execute it immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(QUICK_PRESETS) { preset ->
                Surface(
                    onClick = {
                        commandText = preset.command
                        executeCommand(preset.command)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(preset.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${preset.command} — ${preset.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.PlayArrow,
                                    contentDescription = "Execute ${preset.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // IntentShell Section
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.VpnKey, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Text(
                        text = "IntentShell Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Execute raw adb commands on-demand through intents. Locks for 5 minutes after usage of a wrong access key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OmniSwitchRow(
                            title = "Accept adb intents",
                            subtitle = "Allow commands via IntentReceiver broadcast",
                            checked = intentShellEnabled,
                            onCheckedChange = { checked ->
                                intentShellEnabled = checked
                                executionPrefs.edit().putBoolean("enabled", checked).apply()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Access Key", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(intentShellKey, style = MaterialTheme.typography.bodyMedium, fontFamily = OmniMonoTextStyle.fontFamily)
                            }
                            IconButton(onClick = {
                                val copied = SensitiveClipboard.put(context, "access_key", intentShellKey)
                                Toast.makeText(
                                    context,
                                    if (copied) "Key copied to clipboard" else "Could not copy key",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy access key")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(bottomPadding + 16.dp))
            }
        }
    }
}
