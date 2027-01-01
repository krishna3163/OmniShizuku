package moe.shizuku.manager.ui.screen

import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.theme.OmniMonoTextStyle

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.ui.theme.LocalAmoledTheme
import kotlinx.coroutines.launch
import moe.shizuku.manager.Helps
import moe.shizuku.manager.R
import moe.shizuku.manager.agy.AgyCliEngine
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.ui.component.SegmentedColumn
import moe.shizuku.manager.ui.component.SegmentedListItem
import moe.shizuku.manager.ui.theme.OmniTokens
import moe.shizuku.manager.utils.CustomTabsHelper
import rikka.compatibility.DeviceCompatibility
import rikka.shizuku.Shizuku

private const val SH_NAME = "rish"
private const val DEX_NAME = "rish_shizuku.dex"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    bottomPadding: Dp = 0.dp,
    embedded: Boolean = false,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) writeRish(context, tree)
    }

    val compatibleApps = remember(context) {
        listOf(
            Triple("Termux", "com.termux", "Recommended for rish CLI & full UNIX environment"),
            Triple("Termux:API", "com.termux.api", "Optional addon for hardware/clipboard APIs in Termux"),
            Triple("MT Manager", "bin.mt.plus", "Dual-pane file manager & embedded terminal"),
            Triple("FoxMMM / MMRL", "com.dergoogler.mmrl", "Module & shell script integration client")
        ).map { (name, pkg, desc) ->
            val installed = runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
            arrayOf(name, pkg, desc, installed.toString())
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding)) {
        if (!embedded) {
            TopAppBar(
                title = { Column { Text(stringResource(R.string.tools_terminal)); Text("Launch and integrate supported terminal apps.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                listOf(
                    "Embedded AGY Shell" to Icons.Rounded.Terminal,
                    "Terminal Apps & rish" to null
                ).forEachIndexed { idx, (label, icon) ->
                    val selected = selectedTab == idx
                    Surface(
                        onClick = { selectedTab = idx },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (icon != null) {
                                Icon(
                                    icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        if (selectedTab == 0) {
            EmbeddedAgyTerminal(modifier = Modifier.fillMaxSize())
        } else {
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
                        Text(
                            "Detected Compatible Terminal Apps",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    item {
                        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                            compatibleApps.forEach { row ->
                                val appName = row[0]
                                val pkg = row[1]
                                val desc = row[2]
                                val installed = row[3] == "true"
                                item {
                                    SegmentedListItem(
                                        headlineContent = { Text("$appName · ${if (installed) "Installed" else "Not installed"}") },
                                        supportingContent = { Text("$pkg — $desc") },
                                        trailingContent = {
                                            if (installed) {
                                                OmniTextButton(onClick = {
                                                    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                                                    if (intent != null) {
                                                        runCatching { context.startActivity(intent) }
                                                            .onFailure {
                                                                Toast.makeText(context, "$appName cannot be launched", Toast.LENGTH_SHORT).show()
                                                            }
                                                    } else Toast.makeText(context, "$appName cannot be launched directly", Toast.LENGTH_SHORT).show()
                                                }) { Text("Launch") }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        SegmentedColumn(modifier = Modifier.fillMaxWidth()) {
                            item {
                                SegmentedListItem(
                                    headlineContent = { Text(stringResource(R.string.terminal_tutorial_1)) },
                                    supportingContent = {
                                        Text(
                                            stringResource(
                                                R.string.terminal_tutorial_1_description,
                                                SH_NAME,
                                                DEX_NAME
                                            )
                                        )
                                    },
                                    onClick = {
                                        try {
                                            picker.launch(null)
                                        } catch (_: ActivityNotFoundException) {
                                            Toast.makeText(context, "No file picker available on this device.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                            item {
                                SegmentedListItem(
                                    headlineContent = { Text(stringResource(R.string.terminal_tutorial_2)) },
                                    supportingContent = {
                                        Column {
                                            Text(
                                                stringResource(
                                                    R.string.terminal_tutorial_2_description,
                                                    "Termux",
                                                    "PKG",
                                                    "com.termux",
                                                    "com.termux"
                                                )
                                            )
                                            Text(
                                                text = "cp /sdcard/chosen-folder/* /data/data/terminal.package.name/files",
                                                fontFamily = OmniMonoTextStyle.fontFamily,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                )
                            }
                            item {
                                SegmentedListItem(
                                    headlineContent = { Text(stringResource(R.string.terminal_tutorial_3)) },
                                    supportingContent = {
                                        Text(
                                            text = "sh /path/to/$SH_NAME",
                                            fontFamily = OmniMonoTextStyle.fontFamily,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                )
                            }
                            item {
                                SegmentedListItem(
                                    headlineContent = { Text(stringResource(R.string.settings_help)) },
                                    onClick = {
                                        CustomTabsHelper.launchUrlOrCopy(context, Helps.RISH.get())
                                    }
                                )
                            }
                        }
                    }

                    if (runCatching { DeviceCompatibility.isMiui() }.getOrNull() == true) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.terminal_tutorial_miui),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.terminal_tutorial_miui_2),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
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
    }
}

@Composable
private fun EmbeddedAgyTerminal(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var commandInput by rememberSaveable { mutableStateOf("agy help") }
    var outputText by rememberSaveable {
        mutableStateOf(
            "⚡ OmniShizuku AGY Shell Initialized.\nPrivilege: Autonomous (UID 2000 / UID 0)\nPre-installed: AGY CLI & Gemini Assistant.\n\nType 'agy help' or select a quick action below to begin."
        )
    }
    var isRunning by remember { mutableStateOf(false) }
    var lastFailed by remember { mutableStateOf(false) }
    var lastExecutedCmd by remember { mutableStateOf("") }
    var executionMs by remember { mutableStateOf<Long?>(null) }

    // Terminal appearance is persisted: font size and the AMOLED-friendly black console.
    var fontSize by remember { mutableStateOf(TerminalPrefs.getFontSize(context)) }
    var blackTheme by rememberSaveable { mutableStateOf(TerminalPrefs.isBlackTheme(context)) }
    val commandHistory = remember { mutableStateListOf<String>() }
    var historyIndex by remember { mutableIntStateOf(-1) }

    val isBinderAlive = remember { Shizuku.pingBinder() }
    val uid = runCatching { if (isBinderAlive) Shizuku.getUid() else -1 }.getOrDefault(-1)

    val quickChips = remember {
        listOf(
            "agy help",
            "agy info",
            "agy fix",
            "agy optimize",
            "agy bug-report",
            "pm list packages -3",
            "dumpsys battery",
            "df -h"
        )
    }

    fun runCmd(targetCmd: String) {
        val trimmed = targetCmd.trim()
        if (trimmed.isBlank() || isRunning) return

        if (commandHistory.lastOrNull() != trimmed) commandHistory.add(trimmed)
        historyIndex = -1
        isRunning = true
        lastFailed = false
        lastExecutedCmd = trimmed
        executionMs = null
        outputText = "Executing: $trimmed ...\n"

        scope.launch {
            val start = System.currentTimeMillis()
            val (result, failed) = AgyCliEngine.runAgyOrShell(context, trimmed)
            executionMs = System.currentTimeMillis() - start
            outputText = if (result.length > 32_000) {
                "... (truncated ${result.length - 32_000} chars)\n" + result.takeLast(32_000)
            } else {
                result
            }
            lastFailed = failed
            isRunning = false
        }
    }

    fun applyQuickKey(key: String) {
        when (key) {
            "Esc" -> commandInput = ""
            "Tab" -> commandInput += "  "
            "^C" -> {
                isRunning = false
                outputText += "\n^C (Interrupted)"
                commandInput = ""
            }
            "^D" -> {
                isRunning = false
                outputText += "\n^D (EOF)"
                commandInput = ""
            }
            "←" -> if (commandInput.isNotEmpty()) commandInput = commandInput.dropLast(1)
            "→" -> commandInput += " "
            "↑" -> {
                if (commandHistory.isNotEmpty()) {
                    historyIndex = if (historyIndex < 0) commandHistory.lastIndex
                    else (historyIndex - 1).coerceAtLeast(0)
                    commandInput = commandHistory[historyIndex]
                }
            }
            "↓" -> {
                if (historyIndex >= 0) {
                    historyIndex = if (historyIndex + 1 > commandHistory.lastIndex) -1 else historyIndex + 1
                    commandInput = if (historyIndex >= 0) commandHistory[historyIndex] else ""
                }
            }
            else -> commandInput += key
        }
    }

    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (LocalAmoledTheme.current) {
                        Modifier.border(
                            width = OmniTokens.hairlineWidth,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = OmniTokens.shapeMedium
                        )
                    } else {
                        Modifier
                    }
                ),
            shape = OmniTokens.shapeMedium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isBinderAlive) Icons.Rounded.CheckCircle else Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = if (isBinderAlive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isBinderAlive) "Shizuku Active (UID $uid)" else "Shizuku Not Running",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = executionMs?.let { "${it}ms" } ?: "AGY Pre-installed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Quick action chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickChips.forEach { chip ->
                FilterChip(
                    selected = commandInput == chip,
                    onClick = {
                        commandInput = chip
                        runCmd(chip)
                    },
                    label = {
                        Text(
                            text = chip,
                            style = TextStyle(fontFamily = OmniMonoTextStyle.fontFamily, fontSize = 11.sp),
                            maxLines = 1
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
        }

        // Quick-key bar: terminal keys a phone keyboard does not have.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Esc", "Tab", "^C", "^D", "↑", "↓", "←", "→", "|", "/").forEach { key ->
                FilterChip(
                    selected = false,
                    onClick = { applyQuickKey(key) },
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    label = {
                        Text(
                            text = key,
                            style = TextStyle(fontFamily = OmniMonoTextStyle.fontFamily, fontSize = 11.sp)
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            }
        }

        // Input Field & Run Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) },
                placeholder = { Text("e.g. agy help, agy fix, pm list packages") },
                textStyle = TextStyle(fontFamily = OmniMonoTextStyle.fontFamily, fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { runCmd(commandInput) }),
                shape = RoundedCornerShape(16.dp)
            )

            Button(
                onClick = { runCmd(commandInput) },
                enabled = !isRunning && commandInput.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(54.dp)
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Run")
                }
            }
        }

        // Failure Action Row
        val isMissingApiKeyNotice = outputText.contains("API Key required", ignoreCase = true) ||
            outputText.contains("No AI API Key", ignoreCase = true)
        val isAgyCmd = AgyCliEngine.isAgyCommand(lastExecutedCmd)
        if (lastFailed && !isMissingApiKeyNotice && !isAgyCmd) {
            val isBinderAliveNow = Shizuku.pingBinder()
            if (isBinderAliveNow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            commandInput = "agy fix"
                            runCmd("agy fix")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AGY Auto-Fix", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val reportCmd = "agy bug-report Command '$lastExecutedCmd' failed"
                            commandInput = reportCmd
                            runCmd(reportCmd)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Report Bug", fontSize = 12.sp)
                    }
                }
            }
        }

        // Terminal Output Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (blackTheme) Color.Black else MaterialTheme.colorScheme.surfaceContainerLowest
            )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top header bar of terminal
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CONSOLE OUTPUT",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = OmniMonoTextStyle.fontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                fontSize = (fontSize - 1f).coerceAtLeast(9f)
                                TerminalPrefs.setFontSize(context, fontSize)
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("A-", fontSize = 11.sp)
                        }
                        TextButton(
                            onClick = {
                                fontSize = (fontSize + 1f).coerceAtMost(20f)
                                TerminalPrefs.setFontSize(context, fontSize)
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("A+", fontSize = 11.sp)
                        }
                        IconButton(
                            onClick = {
                                blackTheme = !blackTheme
                                TerminalPrefs.setBlackTheme(context, blackTheme)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Outlined.DarkMode,
                                contentDescription = "Toggle black console",
                                modifier = Modifier.size(16.dp),
                                tint = if (blackTheme) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Terminal Output", outputText))
                                Toast.makeText(context, "Output copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                        }

                        IconButton(
                            onClick = { outputText = "Console cleared." },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Output text container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(12.dp)
                ) {
                    val terminalScroll = rememberScrollState()
                    SelectionContainer {
                        Text(
                            text = outputText,
                            style = TextStyle(
                                fontFamily = OmniMonoTextStyle.fontFamily,
                                fontSize = fontSize.sp,
                                lineHeight = (fontSize * 1.45f).sp,
                                color = when {
                                    lastFailed -> MaterialTheme.colorScheme.error
                                    blackTheme -> Color(0xFFE6E6E6)
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(terminalScroll)
                        )
                    }
                }
            }
        }
    }
}

private object TerminalPrefs {
    private const val PREFS = "omnishizuku_terminal"
    private const val KEY_FONT_SIZE = "font_size"
    private const val KEY_BLACK_THEME = "black_console"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getFontSize(context: Context): Float = prefs(context).getFloat(KEY_FONT_SIZE, 12f)

    fun setFontSize(context: Context, size: Float) {
        prefs(context).edit().putFloat(KEY_FONT_SIZE, size.coerceIn(9f, 20f)).apply()
    }

    fun isBlackTheme(context: Context): Boolean = prefs(context).getBoolean(KEY_BLACK_THEME, false)

    fun setBlackTheme(context: Context, black: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLACK_THEME, black).apply()
    }
}

private fun writeRish(context: Context, tree: Uri) {
    val cr = context.contentResolver
    val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val child = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    runCatching {
        cr.query(
            child,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val name = cursor.getString(1)
                if (name == SH_NAME || name == DEX_NAME) {
                    runCatching {
                        DocumentsContract.deleteDocument(
                            cr,
                            DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        )
                    }
                }
            }
        }
    }

    fun writeToDocument(name: String) {
        runCatching {
            val created = DocumentsContract.createDocument(cr, doc, "application/octet-stream", name) ?: return
            cr.openOutputStream(created)?.use { output ->
                context.assets.open(name).use { input ->
                    if (name == SH_NAME) {
                        input.bufferedReader().use {
                            output.write(it.readText().replace("MANAGER_PKG", context.packageName).toByteArray())
                        }
                    } else {
                        input.copyTo(output)
                    }
                }
            }
        }
    }

    writeToDocument(SH_NAME)
    writeToDocument(DEX_NAME)
}
