package moe.shizuku.manager.ui.screen

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.shell.ShellBackend
import moe.shizuku.manager.shell.ShellSession
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.utils.AiChatHistoryStore
import moe.shizuku.manager.utils.AiClient
import moe.shizuku.manager.utils.AiExplainUtil
import moe.shizuku.manager.utils.LocalAiChatMessage

@Composable
fun OmniAiAssistantDialog(
    initialQuery: String = "",
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf(initialQuery) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var chatMessages by remember { mutableStateOf(AiChatHistoryStore.load()) }
    var pendingConfirmCommand by remember { mutableStateOf<String?>(null) }
    var commandOutput by remember { mutableStateOf<String?>(null) }
    var isRunningCommand by remember { mutableStateOf(false) }
    val providerLabel = remember { AiExplainUtil.activeProviderLabel() }
    val chatScrollState = rememberScrollState()

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            chatScrollState.animateScrollTo(chatScrollState.maxValue)
        }
    }

    val sendMessage: () -> Unit = {
        val q = question.trim()
        if (q.isNotEmpty() && !isLoading) {
            question = ""
            isLoading = true
            errorText = null
            commandOutput = null
            chatMessages = AiChatHistoryStore.append(
                LocalAiChatMessage(role = "user", text = q)
            )
            scope.launch {
                try {
                    val (reply, cmd) = queryAiWithLocalContext(q, chatMessages.dropLast(1))
                    chatMessages = AiChatHistoryStore.append(
                        LocalAiChatMessage(role = "assistant", text = reply, command = cmd)
                    )
                } catch (e: Exception) {
                    errorText = e.message ?: "Failed to contact AI."
                } finally {
                    isLoading = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassPillSurface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(28.dp),
            containerColor = GlassPillDefaults.containerColor(alpha = 0.84f),
            borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.56f),
            borderWidth = 1.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header with circular AI badge + provider pill + clear/close actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "OmniShizuku AI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        GlassPillSurface(
                            containerColor = GlassPillDefaults.activePillColor(alpha = 0.28f),
                            borderBrush = SolidColor(GlassPillDefaults.activePillBorderColor(alpha = 0.45f)),
                            borderWidth = 0.75.dp
                        ) {
                            Text(
                                text = providerLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (chatMessages.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                AiChatHistoryStore.clear()
                                chatMessages = emptyList()
                                errorText = null
                                commandOutput = null
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear Chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Translucent message list container
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.42f),
                    borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.34f),
                    borderWidth = 0.75.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 380.dp)
                            .verticalScroll(chatScrollState)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (chatMessages.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = "Ask anything about OmniShizuku, Shizuku modules, ADB commands, or device optimization. Chat history stays on your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            chatMessages.forEach { msg ->
                                val isUser = msg.role == "user"
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                                ) {
                                    GlassPillSurface(
                                        shape = RoundedCornerShape(
                                            topStart = 20.dp,
                                            topEnd = 20.dp,
                                            bottomStart = if (isUser) 20.dp else 6.dp,
                                            bottomEnd = if (isUser) 6.dp else 20.dp
                                        ),
                                        containerColor = if (isUser) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
                                        } else {
                                            GlassPillDefaults.containerColor(alpha = 0.64f)
                                        },
                                        borderBrush = SolidColor(
                                            if (isUser) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            } else {
                                                GlassPillDefaults.containerBorderColor(alpha = 0.42f)
                                            }
                                        ),
                                        borderWidth = 0.75.dp,
                                        modifier = Modifier.widthIn(max = 290.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = if (isUser) "You" else "OmniShizuku AI",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isUser) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                }
                                            )
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isUser) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                            msg.command?.let { cmd ->
                                                GlassPillSurface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                    borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.4f),
                                                    borderWidth = 0.75.dp
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Terminal,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = cmd,
                                                                fontFamily = FontFamily.Monospace,
                                                                style = MaterialTheme.typography.labelSmall
                                                            )
                                                        }
                                                        OutlinedButton(
                                                            onClick = { pendingConfirmCommand = cmd },
                                                            enabled = !isRunningCommand,
                                                            shape = RoundedCornerShape(999.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text(if (isRunningCommand) "Running..." else "Run with Permission")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isLoading) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Thinking...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        errorText?.let { err ->
                            GlassPillSurface(
                                shape = RoundedCornerShape(14.dp),
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                borderBrush = SolidColor(MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                borderWidth = 0.75.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = err,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        commandOutput?.let { out ->
                            GlassPillSurface(
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.45f),
                                borderWidth = 0.75.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Command Output",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = out,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                // Sleek oval/pill glass message composer bar with inline send button
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    containerColor = GlassPillDefaults.containerColor(alpha = 0.72f),
                    borderBrush = GlassPillDefaults.containerBorderBrush(alpha = 0.58f),
                    borderWidth = 1.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (question.isEmpty()) {
                                Text(
                                    text = "Ask anything...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                            BasicTextField(
                                value = question,
                                onValueChange = { question = it },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        FilledIconButton(
                            onClick = sendMessage,
                            enabled = question.isNotBlank() && !isLoading,
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingConfirmCommand?.let { cmdToRun ->
        AlertDialog(
            onDismissRequest = { pendingConfirmCommand = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Confirm Command Execution") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow OmniShizuku to execute this command via Shizuku?")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = cmdToRun,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    onClick = {
                        pendingConfirmCommand = null
                        isRunningCommand = true
                        commandOutput = null
                        scope.launch {
                            commandOutput = executeShizukuCommand(cmdToRun)
                            isRunningCommand = false
                        }
                    }
                ) {
                    Text("Allow & Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCommand = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private suspend fun queryAiWithLocalContext(
    question: String,
    history: List<LocalAiChatMessage>
): Pair<String, String?> = withContext(Dispatchers.IO) {
    val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
    val historyBlock = history.takeLast(6).joinToString("\n") { msg ->
        val who = if (msg.role == "user") "User" else "Assistant"
        "$who: ${msg.text.take(300)}"
    }
    val contextualQuestion = if (historyBlock.isBlank()) {
        question
    } else {
        "Conversation history:\n$historyBlock\n\nCurrent question: $question"
    }

    // If user configured their own AI provider + API key, use it; otherwise default to OmniShizuku Cloudflare AI.
    val userProvider = AiExplainUtil.resolveUserProvider()
    if (userProvider != null) {
        val (baseUrl, model, apiKey) = userProvider
        val systemPrompt = """
            You are the OmniShizuku AI Assistant on $deviceInfo.
            OmniShizuku is an advanced Android Shizuku/ADB manager featuring:
            - Shizuku binder server (Wireless ADB, Root, Locked-boot & Watchdog auto-start)
            - Module Runner & Store (Magisk/AxManager ZIPs, Plugin Antivirus Scanner, WebUI)
            - Labs Suite (SoundMaster DSP & AutoEQ, EnforceDoze, SystemUI Tuner, QuickTiles)
            - System Tuning & Optimizer (live telemetry, CPU/GPU governors, Memory/ZRAM, dexopt)
            - Universal Android Debloater (UAD), App Manager, Battery Center, Power Controls
            Answer concisely and remember the conversation history. If an ADB shell command helps, include it clearly.
        """.trimIndent()
        val res = AiClient.chatCompletion(
            baseUrl = baseUrl,
            apiKey = apiKey,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = contextualQuestion
        )
        res.onSuccess { text ->
            return@withContext text.trim() to null
        }
    }

    val workerResult = AiExplainUtil.queryCloudflareWorker(contextualQuestion, deviceInfo)
    if (workerResult.isSuccess) return@withContext workerResult.getOrThrow()

    val offline = moe.shizuku.manager.commandium.LocalDeviceAiAdvisor.offlineAssist("omnishizuku", question)
    val reply = offline.ifBlank {
        "Cloudflare AI endpoint is currently unavailable (${workerResult.exceptionOrNull()?.message}). Configure an AI provider key in Settings → AI Providers for full responses."
    }
    reply to null
}

private suspend fun executeShizukuCommand(command: String): String = withContext(Dispatchers.IO) {
    val lines = mutableListOf<String>()
    val session = ShellSession()
    val exitCode = session.run(ShellBackend.SHIZUKU, command) { line ->
        lines.add(line.text)
    }
    val output = lines.joinToString("\n").trim()
    if (output.isEmpty()) "Exited with code $exitCode" else "$output\n(exit code $exitCode)"
}
