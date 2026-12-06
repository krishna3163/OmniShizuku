package moe.shizuku.manager.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.feature.plugin.PluginGuideTemplates

/**
 * `(i)` Developer & AI Plugin Builder Guide shown inside Labs and Labs Store.
 *
 * Gives users and AI models ready-to-copy prompts, MCP config, plugin APK/WebUI contracts,
 * security audit prompts, and instructions to adapt any open-source Shizuku app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabsAiGuideDialog(
    onDismiss: () -> Unit,
    onOpenUploadPlugin: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Make Plugin", "AI Prompts", "MCP", "APIs & Shizuku")

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
        title = { Text("Plugin Maker, MCP & AI Guide") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            Text(
                                text = "Turn any tool or open-source Shizuku app into an OmniShizuku plugin",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "1. ADB Module ZIP (.zip): Package `module.prop`, `webroot/index.html`, `action.sh`, and `service.sh` into a `.zip` file. Install it from Labs Store -> Install Local ZIP or Plugin Hub.\n\n" +
                                    "2. Any Open-Source Shizuku App (.apk): Users can install any standalone open-source Shizuku app (WallYou, ShizuCallRecorder, etc.) via Plugin Hub -> Add Plugin (package ID + GitHub repo) or implement `OmniPluginContract` with zero code copied into OmniShizuku.\n\n" +
                                    "3. Build with Any AI Model: Copy the AI Maker Prompt (next tab) into Claude, Gemini, ChatGPT, Qwen, or a local LLM to generate a complete plugin in seconds.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onOpenUploadPlugin()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload / Submit Your Plugin")
                            }
                        }

                        1 -> {
                            GuideCopyBlock(
                                title = "AI Plugin Maker Prompt (works with any AI model)",
                                body = PluginGuideTemplates.AI_PLUGIN_MAKER_PROMPT,
                                buttonLabel = "Copy Plugin Maker Prompt",
                                onCopy = { copyText("AI Plugin Maker Prompt", PluginGuideTemplates.AI_PLUGIN_MAKER_PROMPT) }
                            )
                            GuideCopyBlock(
                                title = "AI Security Audit Prompt (run on any downloaded ZIP before install)",
                                body = PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT,
                                buttonLabel = "Copy Security Audit Prompt",
                                onCopy = { copyText("AI Security Audit Prompt", PluginGuideTemplates.AI_SECURITY_AUDIT_PROMPT) }
                            )
                        }

                        2 -> {
                            GuideCopyBlock(
                                title = "omnishizuku-fixer MCP Server Config & Tools",
                                body = PluginGuideTemplates.MCP_CONFIG_SNIPPET,
                                buttonLabel = "Copy MCP Config",
                                onCopy = { copyText("MCP Setup", PluginGuideTemplates.MCP_CONFIG_SNIPPET) }
                            )
                        }

                        3 -> {
                            GuideCopyBlock(
                                title = "Plugin APK Intent Contract & WebUI JS Bridge",
                                body = PluginGuideTemplates.PLUGIN_API_CONTRACT_SNIPPET,
                                buttonLabel = "Copy API Reference",
                                onCopy = { copyText("Plugin API Contract", PluginGuideTemplates.PLUGIN_API_CONTRACT_SNIPPET) }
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
}

@Composable
private fun GuideCopyBlock(
    title: String,
    body: String,
    buttonLabel: String,
    onCopy: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            SelectionContainer {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = onCopy) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(buttonLabel)
            }
        }
    }
}
