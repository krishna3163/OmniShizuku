package moe.shizuku.manager.ui.screen

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.shell.ShellBackend
import moe.shizuku.manager.shell.ShellSession
import org.json.JSONObject

private const val AI_ENDPOINT = "https://omnishiziku-telegram-bot.krishna427549.workers.dev/ask"

private data class AiResponse(
    val reply: String,
    val command: String? = null
)

@Composable
fun OmniAiAssistantDialog(
    initialQuery: String = "",
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf(initialQuery) }
    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var aiResponse by remember { mutableStateOf<AiResponse?>(null) }
    var pendingConfirmCommand by remember { mutableStateOf<String?>(null) }
    var commandOutput by remember { mutableStateOf<String?>(null) }
    var isRunningCommand by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("OmniShizuku AI Assistant") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        isLoading = true
                        errorText = null
                        aiResponse = null
                        commandOutput = null
                        scope.launch {
                            try {
                                aiResponse = queryAiEndpoint(q)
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
                    Text(if (isLoading) "Thinking..." else "Ask AI")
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

                aiResponse?.let { res ->
                    Text(
                        text = res.reply,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    res.command?.let { cmd ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Suggested Command",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = cmd,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(modifier = Modifier.height(8.dp))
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

                commandOutput?.let { out ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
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

private suspend fun queryAiEndpoint(question: String): AiResponse = withContext(Dispatchers.IO) {
    val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
    val workerResult = runCatching {
        val conn = (URL(AI_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        try {
            val payload = JSONObject().apply {
                put("question", question)
                put("deviceInfo", deviceInfo)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
                BufferedReader(InputStreamReader(stream, decoder)).use { it.readText() }
            } else ""
            val trimmed = body.trim()
            if (!trimmed.startsWith("{")) {
                throw IllegalStateException("Cloudflare AI returned HTTP $code")
            }
            val json = JSONObject(trimmed)
            if (code !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(json.optString("error", "Request failed ($code)"))
            }
            val cmd = if (json.isNull("command")) null else json.optString("command").takeIf { it.isNotBlank() }
            AiResponse(reply = json.optString("reply", ""), command = cmd)
        } finally {
            runCatching { conn.disconnect() }
        }
    }
    if (workerResult.isSuccess) return@withContext workerResult.getOrThrow()

    // Fallback to active AI provider configured in OmniShizuku Settings
    val active = moe.shizuku.manager.commandium.AiProviderRepository.getActive()
    val apiKey = active?.let { moe.shizuku.manager.commandium.AiProviderRepository.getKey(it.id) }.orEmpty()
    val systemPrompt = """
        You are the OmniShizuku AI Assistant on $deviceInfo.
        OmniShizuku is an advanced Android Shizuku/ADB manager featuring:
        - Shizuku binder server (Wireless ADB, Root, Locked-boot & Watchdog auto-start)
        - Module Runner & Store (Magisk/AxManager ZIPs, Plugin Antivirus Scanner, WebUI)
        - Labs Suite (SoundMaster DSP & AutoEQ, EnforceDoze, SystemUI Tuner, QuickTiles)
        - System Tuning & Optimizer (live telemetry, CPU/GPU governors, Memory/ZRAM, dexopt)
        - Universal Android Debloater (UAD), App Manager, Battery Center, Power Controls
        - Stealth/Hex APK generator & ShizukuCompat/DhizukuCompat stubs
        Answer concisely. If an ADB shell command helps, include it clearly.
    """.trimIndent()
    if (active != null && active.baseUrl.isNotBlank() && active.model.isNotBlank() && apiKey.isNotBlank()) {
        val res = moe.shizuku.manager.utils.AiClient.chatCompletion(
            baseUrl = active.baseUrl,
            apiKey = apiKey,
            model = active.model,
            systemPrompt = systemPrompt,
            userPrompt = question
        )
        res.onSuccess { text ->
            return@withContext AiResponse(reply = text.trim(), command = null)
        }
    }

    // Offline local advisor fallback
    val offline = moe.shizuku.manager.commandium.LocalDeviceAiAdvisor.offlineAssist("omnishizuku", question)
    AiResponse(
        reply = offline.ifBlank {
            "Cloudflare AI endpoint is currently unavailable (${workerResult.exceptionOrNull()?.message}). Configure an AI provider key in Settings → AI Providers for full responses."
        },
        command = null
    )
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
