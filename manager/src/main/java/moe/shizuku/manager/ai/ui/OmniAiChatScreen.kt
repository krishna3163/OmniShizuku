// SPDX-FileCopyrightText: 2026 Krishna Kumar
// SPDX-License-Identifier: GPL-3.0-only
package moe.shizuku.manager.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import moe.shizuku.manager.ai.diagnostics.DiagnosticHistoryRepository
import moe.shizuku.manager.ai.diagnostics.DiagnosticPrivacyFilter
import moe.shizuku.manager.ai.provider.AIMessage
import moe.shizuku.manager.ai.provider.AIProviderManager
import moe.shizuku.manager.ai.provider.AIRequest
import moe.shizuku.manager.ai.provider.AIRole
import moe.shizuku.manager.ai.provider.AIStreamEvent
import moe.shizuku.manager.ai.provider.AIStreamingManager
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.theme.OmniTokens

private const val CHAT_SYSTEM_PROMPT =
    "You are Omni AI inside OmniShizuku, an Android utility for Shizuku, ADB, modules, and Labs. " +
        "Provide clear, accurate, beginner-friendly explanations with clean Markdown formatting. " +
        "Never invent device state or claim you inspected logs that were not provided."

/**
 * Full-screen Omni AI Chat experience with live streaming, copy/regenerate/stop/retry,
 * provider indicator, and optional diagnostic log attachment.
 */
@Composable
fun OmniAiChatScreen(
    initialPrompt: String = "",
    bottomPadding: Dp = 0.dp,
    onNavigateUp: () -> Unit,
    onOpenProviders: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val messages = remember { mutableStateListOf<AIMessage>() }
    var input by remember { mutableStateOf(initialPrompt) }
    var attachedLog by remember { mutableStateOf<String?>(null) }
    var isStreaming by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var currentJob by remember { mutableStateOf<Job?>(null) }
    val activeProvider = remember { AIProviderManager.getDefaultConfig() }

    val lastContentLength = messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(messages.size, lastContentLength) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun sendMessage(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || isStreaming) return
        val logSnapshot = attachedLog
        val fullUserText = if (!logSnapshot.isNullOrBlank()) {
            "$cleaned\n\n---\nSanitized diagnostic context:\n${DiagnosticPrivacyFilter.sanitizeLogs(logSnapshot)}"
        } else {
            cleaned
        }
        messages.add(AIMessage(AIRole.USER, fullUserText))
        input = ""
        attachedLog = null
        errorText = null
        isStreaming = true
        val req = AIRequest(
            messages = messages.toList(),
            systemInstruction = CHAT_SYSTEM_PROMPT,
            stream = AIProviderManager.getPreferences().streamingEnabled,
        )
        val assistantIndex = messages.size
        messages.add(AIMessage(AIRole.ASSISTANT, ""))

        val job = scope.launch {
            AIProviderManager.stream(req).collect { event ->
                when (event) {
                    is AIStreamEvent.Delta -> {
                        val prev = messages.getOrNull(assistantIndex)?.content.orEmpty()
                        messages[assistantIndex] = AIMessage(AIRole.ASSISTANT, prev + event.text)
                    }
                    is AIStreamEvent.Completed -> {
                        messages[assistantIndex] = AIMessage(AIRole.ASSISTANT, event.response.text)
                        isStreaming = false
                    }
                    is AIStreamEvent.Failed -> {
                        errorText = event.error.message
                        if (messages.getOrNull(assistantIndex)?.content.isNullOrBlank()) {
                            messages.removeAt(assistantIndex)
                        }
                        isStreaming = false
                    }
                }
            }
        }
        currentJob = job
        AIStreamingManager.track(req.requestId, job)
    }

    ShizukuExpressiveTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Omni AI", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = activeProvider?.let { "${it.displayName} • ${it.selectedModel.ifBlank { "default" }}" }
                                    ?: "No provider configured",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            currentJob?.cancel()
                            isStreaming = false
                            messages.clear()
                            errorText = null
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = "New conversation")
                        }
                        IconButton(onClick = onOpenProviders) {
                            Icon(Icons.Rounded.Settings, contentDescription = "AI Provider settings")
                        }
                    },
                )
            },
        ) { padding ->
            val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
            val navClearance = (bottomPadding - imeBottom).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .padding(bottom = navClearance),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (messages.isEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Ask Omni AI about Shizuku, ADB errors, module installs, SoundMaster, or device compatibility.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                listOf(
                                    "Why is Shizuku not working?",
                                    "Explain INSTALL_FAILED_UPDATE_INCOMPATIBLE",
                                    "How do I fix a permission denied error?",
                                ).forEach { prompt ->
                                    AssistChip(
                                        onClick = { sendMessage(prompt) },
                                        label = { Text(prompt) },
                                    )
                                }
                            }
                        }
                    }
                    items(messages) { msg ->
                        val isUser = msg.role == AIRole.USER
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (isUser) 16.dp else 4.dp,
                                    bottomEnd = if (isUser) 4.dp else 16.dp,
                                ),
                                color = if (isUser) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.widthIn(max = 320.dp),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = msg.content.ifBlank { if (isStreaming && !isUser) "Thinking..." else "" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (!isUser && msg.content.isNotBlank()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Omni AI", msg.content))
                                            }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.ContentCopy, "Copy response", Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = {
                                                val idx = messages.indexOf(msg)
                                                val targetUser = if (idx > 0) {
                                                    messages.subList(0, idx).lastOrNull { it.role == AIRole.USER }?.content
                                                } else {
                                                    messages.lastOrNull { it.role == AIRole.USER }?.content
                                                }
                                                if (!targetUser.isNullOrBlank()) sendMessage(targetUser)
                                            }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Refresh, "Regenerate", Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                errorText?.let { err ->
                    Surface(
                        color = OmniTokens.semanticError().copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = err,
                            color = OmniTokens.semanticError(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                if (!attachedLog.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Attached latest sanitized diagnostic",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { attachedLog = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Remove attachment", Modifier.size(16.dp))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = {
                            DiagnosticHistoryRepository.ensureLoaded()
                            val latest = DiagnosticHistoryRepository.reports.value.firstOrNull()
                            if (latest != null) {
                                attachedLog = DiagnosticPrivacyFilter.buildSafeAiPayload(latest.error)
                            }
                        },
                        label = { Text("Log") },
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Ask Omni AI...") },
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                    )
                    if (isStreaming) {
                        IconButton(onClick = {
                            currentJob?.cancel()
                            if (messages.lastOrNull()?.let { it.role == AIRole.ASSISTANT && it.content.isBlank() } == true) {
                                messages.removeAt(messages.lastIndex)
                            }
                            isStreaming = false
                        }) {
                            Icon(Icons.Rounded.Stop, "Stop generation")
                        }
                    } else {
                        IconButton(
                            onClick = { sendMessage(input) },
                            enabled = input.isNotBlank(),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, "Send message")
                        }
                    }
                }
            }
        }
    }
}
