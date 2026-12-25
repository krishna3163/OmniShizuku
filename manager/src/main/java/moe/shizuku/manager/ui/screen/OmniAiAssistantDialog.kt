package moe.shizuku.manager.ui.screen

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.shell.ShellBackend
import moe.shizuku.manager.shell.ShellSession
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("OmniShizuku AI Assistant")
                Text(
                    text = providerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 320.dp)
                        .verticalScroll(chatScrollState),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (chatMessages.isEmpty()) {
                        Text(
                            text = "Ask anything about OmniShizuku, Shizuku modules, ADB commands, or device optimization. Your chat history is saved locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        chatMessages.forEach { msg ->
                            val isUser = msg.role == "user"
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 14.dp,
                                        topEnd = 14.dp,
                                        bottomStart = if (isUser) 14.dp else 4.dp,
                                        bottomEnd = if (isUser) 4.dp else 14.dp
                                    ),
                                    color = if (isUser) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isUser) "You" else "OmniShizuku AI",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isUser) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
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
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text(
                                                        text = cmd,
                                                        fontFamily = FontFamily.Monospace,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    OutlinedButton(
                                                        onClick = { pendingConfirmCommand = cmd },
                                                        enabled = !isRunningCommand,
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    errorText?.let { err ->
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    commandOutput?.let { out ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Command Output",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = out,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Ask anything (e.g. uninstall Samsung Cloud)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                Button(
                    onClick = {
                        val q = question.trim()
                        if (q.isEmpty() || isLoading) return@Button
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
                    },
                    enabled = question.isNotBlank() && !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isLoading) "Thinking..." else "Send")
                }
            }
        },
        dismissButton = {
            if (chatMessages.isNotEmpty()) {
                TextButton(
                    onClick = {
                        AiChatHistoryStore.clear()
                        chatMessages = emptyList()
                        errorText = null
                        commandOutput = null
                    }
                ) {
                    Text("Clear Chat")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )

    pendingConfirmCommand?.let { cmdToRun ->
        AlertDialog(
            onDismissRequest = { pendingConfirmCommand = null },
            title = { Text("Confirm Command Execution") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow OmniShizuku to execute this command via Shizuku?")
                    Text(
                        text = cmdToRun,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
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
