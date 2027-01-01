package moe.shizuku.manager.shell

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.screen.TerminalScreen
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme

private val TERMUX_QUICK_TOKENS = listOf(
    "|" to " | ",
    "-" to "-",
    "/" to "/",
    "~" to "~",
    "&&" to " && ",
    "ls -la" to "ls -la",
    "pwd" to "pwd",
    "pm list -3" to "pm list packages -3",
    "getprop" to "getprop ro.build.version.release",
    "ps -A" to "ps -A",
    "dumpsys bat" to "dumpsys battery",
    "clear" to "clear"
)

/**
 * Unified Termux-style Terminal consolidating Shell, Local Shell, and Terminal Integrations
 * into one Material 3 Expressive glassmorphic console.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedTerminalScreen(
    bottomPadding: Dp = 0.dp,
    embedded: Boolean = false,
    initialSection: Int = 0, // 0 = Console, 1 = Integrations (rish / Termux)
    initialBackend: ShellBackend = ShellBackend.SHIZUKU,
    onBack: (() -> Unit)? = null
) {
    ShizukuExpressiveTheme {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val session = ShellContinuity.session
        val lines = ShellContinuity.lines
        val listState = rememberLazyListState()

        var section by rememberSaveable { mutableIntStateOf(initialSection.coerceIn(0, 1)) }
        var backend by rememberSaveable { mutableStateOf(initialBackend) }
        var input by rememberSaveable { mutableStateOf("") }
        var isRunning by remember { mutableStateOf(false) }
        var cwdLabel by remember { mutableStateOf(session.cwd) }
        val commandHistory = remember { mutableStateListOf<String>() }
        var historyCursor by remember { mutableIntStateOf(-1) }

        // Drain streaming output emitted on background threads.
        LaunchedEffect(Unit) {
            for (line in ShellContinuity.incoming) {
                lines.add(line)
                cwdLabel = session.cwd
            }
        }

        // Auto-scroll to latest line as output streams in.
        LaunchedEffect(lines.size) {
            if (lines.isNotEmpty()) {
                listState.animateScrollToItem(lines.lastIndex)
            }
        }

        fun runCommand(raw: String) {
            val cmd = raw.trim()
            if (cmd.isEmpty() || isRunning) return
            if (cmd == "clear") {
                lines.clear()
                input = ""
                historyCursor = -1
                return
            }
            if (commandHistory.lastOrNull() != cmd) {
                commandHistory.add(cmd)
            }
            historyCursor = -1
            input = ""
            isRunning = true

            val promptChar = when (backend) {
                ShellBackend.ROOT -> "#"
                ShellBackend.SHIZUKU -> "$"
                ShellBackend.LOCAL -> "%"
            }
            ShellContinuity.incoming.trySend(ShellLine("${backend.name.lowercase()} $promptChar $cmd", ShellLine.Kind.COMMAND))

            scope.launch {
                val exitCode = withContext(Dispatchers.IO) {
                    runCatching {
                        session.run(backend, cmd) { outLine ->
                            ShellContinuity.incoming.trySend(outLine)
                        }
                    }.getOrElse { err ->
                        ShellContinuity.incoming.trySend(
                            ShellLine(err.message ?: "Command failed", ShellLine.Kind.ERROR)
                        )
                        -1
                    }
                }
                cwdLabel = session.cwd
                if (exitCode != 0) {
                    ShellContinuity.incoming.trySend(
                        ShellLine("[exit $exitCode]", ShellLine.Kind.EXIT)
                    )
                }
                isRunning = false
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .padding(
                    start = if (embedded) 10.dp else 14.dp,
                    end = if (embedded) 10.dp else 14.dp,
                    top = if (embedded) 4.dp else 8.dp,
                    bottom = bottomPadding + 10.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Glassmorphic Header + Section Switcher
            GlassPillSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.50f),
                borderWidth = 0.85.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!embedded && onBack != null) {
                            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.70f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OmniShizuku Terminal",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = cwdLabel,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (section == 0) {
                            IconButton(
                                onClick = {
                                    val text = lines.joinToString("\n") { it.text }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Terminal Output", text))
                                    Toast.makeText(context, "Terminal output copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy output",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { lines.clear() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteSweep,
                                    contentDescription = "Clear terminal",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Pill switcher: Console vs Integrations (rish / Termux) + Backend pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("Console", "rish / Apps").forEachIndexed { idx, label ->
                            val selected = section == idx
                            TerminalPillChip(
                                label = label,
                                selected = selected,
                                accentSecondary = false,
                                onClick = { section = idx }
                            )
                        }
                        if (section == 0) {
                            Spacer(Modifier.width(4.dp))
                            ShellBackend.entries.forEach { target ->
                                val label = when (target) {
                                    ShellBackend.SHIZUKU -> "Shizuku"
                                    ShellBackend.LOCAL -> "Local"
                                    ShellBackend.ROOT -> "Root (su)"
                                }
                                TerminalPillChip(
                                    label = label,
                                    selected = backend == target,
                                    accentSecondary = true,
                                    onClick = { backend = target }
                                )
                            }
                        }
                    }
                }
            }

            if (section == 1) {
                Box(modifier = Modifier.weight(1f)) {
                    TerminalScreen(
                        bottomPadding = 0.dp,
                        embedded = true,
                        onBack = { section = 0 }
                    )
                }
            } else {
                // Translucent Termux-style output window
                GlassPillSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
                    borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.44f),
                    borderWidth = 0.85.dp
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (lines.isEmpty()) {
                                item(key = "welcome") {
                                    Text(
                                        text = "OmniShizuku Unified Terminal\n" +
                                            "Backends: Shizuku (ADB) · Local Sandbox · Root (su)\n" +
                                            "Type a command below or tap a quick chip.",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(lines) { line ->
                                val color = when (line.kind) {
                                    ShellLine.Kind.COMMAND -> MaterialTheme.colorScheme.primary
                                    ShellLine.Kind.ERROR -> MaterialTheme.colorScheme.error
                                    ShellLine.Kind.EXIT -> MaterialTheme.colorScheme.tertiary
                                    ShellLine.Kind.INFO -> MaterialTheme.colorScheme.secondary
                                    ShellLine.Kind.OUTPUT -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = line.text,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = color,
                                    fontWeight = if (line.kind == ShellLine.Kind.COMMAND) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                // Termux-style extra keys / quick tokens bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TERMUX_QUICK_TOKENS.forEach { (label, token) ->
                        GlassPillSurface(
                            shape = RoundedCornerShape(999.dp),
                            containerColor = GlassPillDefaults.containerColor(alpha = 0.56f),
                            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.42f),
                            borderWidth = 0.75.dp,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable {
                                if (token == "clear") {
                                    lines.clear()
                                } else if (token.startsWith("ls") || token.startsWith("pwd") ||
                                    token.startsWith("pm ") || token.startsWith("getprop") ||
                                    token.startsWith("ps ") || token.startsWith("dumpsys ")
                                ) {
                                    input = token
                                } else {
                                    input += token
                                }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Oval/pill glassmorphic command composer
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    containerColor = GlassPillDefaults.containerColor(alpha = 0.76f),
                    borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.58f),
                    borderWidth = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when (backend) {
                                ShellBackend.ROOT -> "#"
                                ShellBackend.SHIZUKU -> "$"
                                ShellBackend.LOCAL -> "%"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (input.isEmpty()) {
                                Text(
                                    text = "Enter command...",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = { input = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { runCommand(input) }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (commandHistory.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val nextIdx = if (historyCursor == -1) commandHistory.lastIndex
                                    else (historyCursor - 1).coerceAtLeast(0)
                                    historyCursor = nextIdx
                                    input = commandHistory[nextIdx]
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Previous command",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (historyCursor in commandHistory.indices) {
                                        val nextIdx = historyCursor + 1
                                        if (nextIdx >= commandHistory.size) {
                                            historyCursor = -1
                                            input = ""
                                        } else {
                                            historyCursor = nextIdx
                                            input = commandHistory[nextIdx]
                                        }
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Next command",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        FilledIconButton(
                            onClick = {
                                if (isRunning) session.stop() else runCommand(input)
                            },
                            enabled = isRunning || input.isNotBlank(),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                contentColor = if (isRunning) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.size(38.dp)
                        ) {
                            if (isRunning) {
                                Icon(
                                    Icons.Rounded.Stop,
                                    contentDescription = "Stop",
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Run",
                                    modifier = Modifier.size(16.dp)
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
private fun TerminalPillChip(
    label: String,
    selected: Boolean,
    accentSecondary: Boolean,
    onClick: () -> Unit
) {
    GlassPillSurface(
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) {
            GlassPillDefaults.activePillColor(useSecondary = accentSecondary, alpha = 0.34f)
        } else {
            GlassPillDefaults.containerColor(alpha = 0.42f)
        },
        borderBrush = SolidColor(
            if (selected) {
                GlassPillDefaults.activePillBorderColor(useSecondary = accentSecondary, alpha = 0.65f)
            } else {
                GlassPillDefaults.containerBorderColor(alpha = 0.40f)
            }
        ),
        borderWidth = 0.75.dp,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                if (accentSecondary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
