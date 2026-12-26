package moe.shizuku.manager.ai.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.ai.provider.AIAuthFormat
import moe.shizuku.manager.ai.provider.AIConnectionTester
import moe.shizuku.manager.ai.provider.AIPreferencesStore
import moe.shizuku.manager.ai.provider.AIProviderConfig
import moe.shizuku.manager.ai.provider.AIProviderManager
import moe.shizuku.manager.ai.provider.AIProviderRegistry
import moe.shizuku.manager.ai.provider.AIProviderType
import moe.shizuku.manager.ai.provider.AIRequestFormat
import moe.shizuku.manager.ai.provider.AISecureKeyStore
import moe.shizuku.manager.ui.compose.GroupDivider
import moe.shizuku.manager.ui.compose.SettingsGroup
import moe.shizuku.manager.ui.compose.ShizukuExpressiveTheme
import moe.shizuku.manager.ui.compose.ShizukuLazyScaffold
import moe.shizuku.manager.ui.theme.OmniTokens

/**
 * Settings → Omni AI → AI Providers
 * Manages universal AI providers, Keystore-encrypted credentials, default settings,
 * and opt-in Cloud AI privacy controls using the OmniShizuku M3 Expressive theme.
 */
@Composable
fun OmniAiProvidersScreen(
    onNavigateUp: () -> Unit,
    onOpenChat: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var configs by remember { mutableStateOf(AIProviderManager.listConfigs()) }
    var prefs by remember { mutableStateOf(AIProviderManager.getPreferences()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<AIProviderConfig?>(null) }
    var testingId by remember { mutableStateOf<String?>(null) }
    var testMessages by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }

    fun refresh() {
        configs = AIProviderManager.listConfigs()
        prefs = AIProviderManager.getPreferences()
    }

    ShizukuExpressiveTheme {
        ShizukuLazyScaffold(
            title = "Omni AI Providers",
            onNavigateUp = onNavigateUp,
            actions = {
                TextButton(onClick = {
                    editingConfig = null
                    showEditor = true
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Provider")
                }
            },
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "API keys are encrypted with Android Keystore and never stored in plain text or shared in logs. Personal client-side keys are sent only to your chosen provider (or optional proxy backend).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open AI Chat")
                    }
                    OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                        Text("Diagnostic History")
                    }
                }
            }

            item {
                SettingsGroup(title = "Configured Providers") {
                    if (configs.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                "No AI providers configured yet",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                "OmniShizuku offline diagnostics still work without an API key. Add OpenAI, Gemini, Claude, Groq, OpenRouter, Ollama, or a custom endpoint anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = {
                                editingConfig = null
                                showEditor = true
                            }) {
                                Text("Add Provider")
                            }
                        }
                    } else {
                        configs.forEachIndexed { idx, cfg ->
                            if (idx > 0) GroupDivider()
                            val hasKey = AIProviderManager.hasApiKey(cfg.id)
                            val testing = testingId == cfg.id
                            val statusPair = testMessages[cfg.id]
                            ProviderCardItem(
                                config = cfg,
                                hasApiKey = hasKey,
                                isTesting = testing,
                                testResult = statusPair,
                                onSetDefault = {
                                    AIProviderManager.setDefault(cfg.id)
                                    refresh()
                                },
                                onToggleEnabled = { enabled ->
                                    AIProviderManager.setEnabled(cfg.id, enabled)
                                    refresh()
                                },
                                onEdit = {
                                    editingConfig = cfg
                                    showEditor = true
                                },
                                onTest = {
                                    scope.launch {
                                        testingId = cfg.id
                                        val res = AIConnectionTester.test(cfg, AIProviderManager.getApiKey(cfg.id))
                                        testMessages = testMessages + (cfg.id to (res.success to res.message))
                                        testingId = null
                                    }
                                },
                                onDelete = {
                                    AIProviderManager.deleteConfig(cfg.id)
                                    refresh()
                                },
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroup(title = "Default AI & Privacy Settings") {
                    PreferenceSwitchRow(
                        title = "Enable Omni AI",
                        summary = "Master switch for AI chat and AI-enriched diagnostics",
                        checked = prefs.aiEnabled,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(aiEnabled = it))
                            refresh()
                        },
                    )
                    GroupDivider()
                    PreferenceSwitchRow(
                        title = "Streaming Responses",
                        summary = "Stream tokens live in Omni AI Chat when supported",
                        checked = prefs.streamingEnabled,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(streamingEnabled = it))
                            refresh()
                        },
                    )
                    GroupDivider()
                    PreferenceSwitchRow(
                        title = "Automatic Error Diagnosis",
                        summary = "Generate instant local explanations when operations fail",
                        checked = prefs.autoErrorDiagnosisEnabled,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(autoErrorDiagnosisEnabled = it))
                            refresh()
                        },
                    )
                    GroupDivider()
                    PreferenceSwitchRow(
                        title = "Confirm Before Suggested Fixes",
                        summary = "Always require user approval before state-changing actions",
                        checked = prefs.confirmBeforeSuggestedFixes,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(confirmBeforeSuggestedFixes = it))
                            refresh()
                        },
                    )
                    GroupDivider()
                    PreferenceSwitchRow(
                        title = "Wi-Fi Only Diagnostic Uploads",
                        summary = "Avoid sending diagnostic context over metered mobile data",
                        checked = prefs.wifiOnlyDiagnosticUploads,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(wifiOnlyDiagnosticUploads = it))
                            refresh()
                        },
                    )
                    GroupDivider()
                    PreferenceSwitchRow(
                        title = "Cloud AI Privacy Consent (Opt-In)",
                        summary = "Allow sending sanitized errors (no keys/tokens/Logcat dumps) to your chosen cloud provider",
                        checked = prefs.cloudAiPrivacyConsent,
                        onCheckedChange = {
                            AIProviderManager.updatePreferences(prefs.copy(cloudAiPrivacyConsent = it))
                            refresh()
                        },
                    )
                }
            }
        }
    }

    if (showEditor) {
        ProviderConfigDialog(
            initial = editingConfig,
            onDismiss = { showEditor = false },
            onSave = { updated, newKey ->
                AIProviderManager.saveConfig(updated, newKey)
                showEditor = false
                refresh()
            },
        )
    }
}

@Composable
private fun ProviderCardItem(
    config: AIProviderConfig,
    hasApiKey: Boolean,
    isTesting: Boolean,
    testResult: Pair<Boolean, String>?,
    onSetDefault: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (config.isDefault) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = config.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (config.isDefault) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(config.type.displayName)
                            if (config.selectedModel.isNotBlank()) append(" • ${config.selectedModel}")
                            append(" • ")
                            append(
                                when {
                                    config.type.isLocal && !config.type.requiresApiKey -> "Local endpoint"
                                    hasApiKey -> "Key saved"
                                    else -> "Key missing"
                                },
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = config.enabled, onCheckedChange = onToggleEnabled)
            }

            if (isTesting) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text("Testing connection...", style = MaterialTheme.typography.labelSmall)
                }
            } else if (testResult != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (testResult.first) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = OmniTokens.semanticSuccess(), modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = testResult.second,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (testResult.first) OmniTokens.semanticSuccess() else OmniTokens.semanticError(),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!config.isDefault) {
                    TextButton(onClick = onSetDefault) { Text("Set Default") }
                }
                TextButton(onClick = onTest) { Text("Test") }
                TextButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete provider", tint = OmniTokens.semanticError())
                }
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ProviderConfigDialog(
    initial: AIProviderConfig?,
    onDismiss: () -> Unit,
    onSave: (AIProviderConfig, String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedType by remember { mutableStateOf(initial?.type ?: AIProviderType.OPENROUTER) }
    var displayName by remember { mutableStateOf(initial?.displayName ?: selectedType.displayName) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: selectedType.defaultBaseUrl) }
    var model by remember { mutableStateOf(initial?.selectedModel.orEmpty()) }
    var apiKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var authFormat by remember { mutableStateOf(initial?.authFormat ?: selectedType.defaultAuthFormat) }
    var requestFormat by remember { mutableStateOf(initial?.requestFormat ?: selectedType.defaultRequestFormat) }
    var organizationId by remember { mutableStateOf(initial?.organizationId.orEmpty()) }
    var projectId by remember { mutableStateOf(initial?.projectId.orEmpty()) }
    var temperature by remember { mutableFloatStateOf(initial?.temperature ?: 0.2f) }
    var discoveredModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var typeMenuOpen by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val existingMasked = remember(initial?.id) {
        if (initial != null && AIProviderManager.hasApiKey(initial.id)) {
            AISecureKeyStore.maskKey(AIProviderManager.getApiKey(initial.id))
        } else {
            ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add AI Provider" else "Edit AI Provider") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = { typeMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Provider: ${selectedType.displayName}")
                }
                DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                    AIProviderType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type.displayName) },
                            onClick = {
                                typeMenuOpen = false
                                selectedType = type
                                displayName = type.displayName
                                baseUrl = type.defaultBaseUrl
                                authFormat = type.defaultAuthFormat
                                requestFormat = type.defaultRequestFormat
                            },
                        )
                    }
                }
                if (selectedType.setupHint.isNotBlank()) {
                    Text(
                        text = selectedType.setupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("API Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (authFormat != AIAuthFormat.NONE) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text(if (existingMasked.isNotBlank()) "API Key ($existingMasked)" else "API Key") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Toggle visibility")
                                }
                                IconButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.primaryClip?.getItemAt(0)?.text?.toString()?.let { apiKey = it.trim() }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, "Paste API key")
                                }
                                if (apiKey.isNotEmpty()) {
                                    IconButton(onClick = { apiKey = "" }) {
                                        Icon(Icons.Rounded.Clear, "Clear API key")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model ID (manual or discovered)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedType == AIProviderType.OPENAI || selectedType == AIProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = organizationId,
                        onValueChange = { organizationId = it },
                        label = { Text("Organization ID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = projectId,
                        onValueChange = { projectId = it },
                        label = { Text("Project ID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Temperature: ${"%.2f".format(temperature)}", style = MaterialTheme.typography.labelMedium)
                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val draft = (initial ?: AIPreferencesStore.createConfig(selectedType)).copy(
                            type = selectedType,
                            displayName = displayName,
                            baseUrl = baseUrl,
                            selectedModel = model,
                            authFormat = authFormat,
                            requestFormat = requestFormat,
                            temperature = temperature,
                        )
                        val keyToUse = apiKey.ifBlank { initial?.let { AIProviderManager.getApiKey(it.id) }.orEmpty() }
                        scope.launch {
                            statusText = "Discovering models..."
                            val res = AIProviderRegistry.resolve(draft).listModels(keyToUse)
                            res.onSuccess { list ->
                                discoveredModels = list.map { it.id }.take(12)
                                statusText = "Found ${list.size} models."
                            }.onFailure { err ->
                                statusText = err.message ?: "Model discovery failed."
                            }
                        }
                    }) {
                        Text("Discover Models")
                    }
                    OutlinedButton(onClick = {
                        val draft = (initial ?: AIPreferencesStore.createConfig(selectedType)).copy(
                            type = selectedType,
                            displayName = displayName,
                            baseUrl = baseUrl,
                            selectedModel = model,
                            authFormat = authFormat,
                            requestFormat = requestFormat,
                            temperature = temperature,
                        )
                        val keyToUse = apiKey.ifBlank { initial?.let { AIProviderManager.getApiKey(it.id) }.orEmpty() }
                        scope.launch {
                            statusText = "Testing..."
                            val result = AIConnectionTester.test(draft, keyToUse)
                            statusText = result.message
                        }
                    }) {
                        Text("Test")
                    }
                }
                if (discoveredModels.isNotEmpty()) {
                    discoveredModels.take(6).forEach { m ->
                        FilterChip(
                            selected = model == m,
                            onClick = { model = m },
                            label = { Text(m, maxLines = 1) },
                        )
                    }
                }
                statusText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = initial ?: AIPreferencesStore.createConfig(selectedType)
                    val updated = base.copy(
                        type = selectedType,
                        displayName = displayName.trim().ifBlank { selectedType.displayName },
                        baseUrl = baseUrl.trim(),
                        selectedModel = model.trim(),
                        authFormat = authFormat,
                        requestFormat = requestFormat,
                        organizationId = organizationId.trim(),
                        projectId = projectId.trim(),
                        temperature = temperature,
                    )
                    onSave(updated, apiKey.ifBlank { null })
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
