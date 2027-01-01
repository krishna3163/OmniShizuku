package moe.shizuku.manager.ui.screen

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SettingsApplications
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.component.PillButtonQuiet
import moe.shizuku.manager.ui.component.ScrollToTopButton
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuApplication
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.starter.Starter
import rikka.core.util.ClipboardUtils
import org.json.JSONArray

/**
 * The package as it is now, not as it was built.
 *
 * These are the commands the screen asks people to paste into their automation app, and a hidden
 * copy answers to its own name: showing the build-time one would hand out commands that address a
 * package which is not installed.
 */
private val PACKAGE: String get() = ShizukuApplication.appContext.packageName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntentsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var token by remember { mutableStateOf(ShizukuSettings.getAuthToken()) }
    var requireToken by remember { mutableStateOf(ShizukuSettings.getRequireIntentToken()) }
    var builderAction by rememberSaveable { mutableStateOf("START") }
    var extraKey by rememberSaveable { mutableStateOf("") }
    var extraValue by rememberSaveable { mutableStateOf("") }
    var builderExtras by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    val historyPrefs = remember(context) {
        context.getSharedPreferences("intent_builder", android.content.Context.MODE_PRIVATE)
    }
    var intentHistory by remember {
        mutableStateOf(runCatching {
            val saved = JSONArray(historyPrefs.getString("history", "[]") ?: "[]")
            List(saved.length()) { saved.getString(it) }
        }.getOrDefault(emptyList()))
    }

    fun copy(label: String, text: String) {
        if (ClipboardUtils.put(context, text)) {
            Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(R.string.intents_title), color = ToolboxPalette.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.intents_subtitle), style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary, maxLines = 1)
                }
            },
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
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
            item {
                Text(
                    text = stringResource(R.string.intents_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ToolboxPalette.TextSecondary
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = ToolboxPalette.PlugActiveLight, modifier = Modifier.size(18.dp))
                            Text("Intent builder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                        }
                        Text(
                            "Choose a supported action, add optional string extras, then copy its shell command.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            actions.forEach { (label, action) ->
                                FilterChip(
                                    selected = builderAction == action,
                                    onClick = { builderAction = action },
                                    label = { Text(stringResource(label)) },
                                    colors = intentsChipColors(),
                                    border = intentsChipBorder(builderAction == action)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = extraKey,
                            onValueChange = { extraKey = it },
                            label = { Text("Extra name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = intentsTextFieldColors()
                        )
                        OutlinedTextField(
                            value = extraValue,
                            onValueChange = { extraValue = it },
                            label = { Text("String value") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = intentsTextFieldColors()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PillButtonQuiet(
                                enabled = extraKey.isNotBlank(),
                                onClick = {
                                    val key = extraKey.trim()
                                    builderExtras = builderExtras.filterNot { it.first == key } + (key to extraValue)
                                    extraKey = ""
                                    extraValue = ""
                                }
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add extra")
                            }
                            if (builderExtras.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    builderExtras.joinToString { "${it.first}=${it.second}" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }
                        val auth = if (requireToken && builderAction in listOf("START", "STOP")) token else null
                        val command = buildBroadcast(builderAction, auth, builderExtras)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ToolboxPalette.SocketHoleDark,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    command,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    copy("Copied", command)
                                    intentHistory = (listOf(command) + intentHistory).distinct().take(10)
                                    historyPrefs.edit().putString("history", JSONArray(intentHistory).toString()).apply()
                                }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        PillButtonQuiet(onClick = {
                            copy("Copied", command)
                            intentHistory = (listOf(command) + intentHistory).distinct().take(10)
                            historyPrefs.edit().putString("history", JSONArray(intentHistory).toString()).apply()
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy command")
                        }
                        if (intentHistory.isNotEmpty()) {
                            Text("Recent commands", style = MaterialTheme.typography.titleSmall, color = ToolboxPalette.TextPrimary)
                            intentHistory.forEach { saved ->
                                Surface(
                                    onClick = { copy("Copied", saved) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = ToolboxPalette.SocketHoleDark
                                ) {
                                    Text(
                                        saved,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ToolboxPalette.TextPrimary,
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                                    )
                                }
                            }
                            PillButtonQuiet(onClick = {
                                intentHistory = emptyList()
                                historyPrefs.edit().remove("history").apply()
                            }) { Text("Clear history") }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Link, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    Text("Security & Authentication", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(stringResource(R.string.intents_require_token), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                                Text(stringResource(R.string.intents_require_token_summary), style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                            }
                            Switch(
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ToolboxPalette.ActivePillBg,
                                    checkedTrackColor = ToolboxPalette.SwitchOrange,
                                    checkedBorderColor = ToolboxPalette.SwitchOrange,
                                    uncheckedThumbColor = ToolboxPalette.TextMuted,
                                    uncheckedTrackColor = ToolboxPalette.SwitchOff,
                                    uncheckedBorderColor = ToolboxPalette.Divider
                                ),
                                checked = requireToken,
                                onCheckedChange = { checked ->
                                    requireToken = checked
                                    ShizukuSettings.setRequireIntentToken(checked)
                                }
                            )
                        }
                        HorizontalDivider(color = ToolboxPalette.Divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(stringResource(R.string.intents_token), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                                Text(token, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                            }
                            PillButtonQuiet(onClick = { copy("Copied", token) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.intents_copy))
                            }
                        }
                        HorizontalDivider(color = ToolboxPalette.Divider)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(stringResource(R.string.intents_regenerate), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                                Text("Generate a new authorization token", style = MaterialTheme.typography.bodySmall, color = ToolboxPalette.TextSecondary)
                            }
                            PillButtonQuiet(onClick = { token = ShizukuSettings.generateAuthToken() }) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.intents_regenerate))
                            }
                        }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Terminal, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    Text("Broadcast Commands", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                }
            }

            item {
                CopyRow(
                    label = stringResource(R.string.intents_status_broadcast),
                    value = "$PACKAGE.SHIZUKU_CHANGED",
                    extraNote = stringResource(R.string.intents_status_broadcast_extra),
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_adb_command),
                    value = Starter.adbCommand,
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_start),
                    value = broadcast("$PACKAGE.START", token.takeIf { requireToken }),
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_stop),
                    value = broadcast("$PACKAGE.STOP", token.takeIf { requireToken }),
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_watchdog_on),
                    value = broadcast("$PACKAGE.WATCHDOG_ON", null),
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_watchdog_off),
                    value = broadcast("$PACKAGE.WATCHDOG_OFF", null),
                    onCopy = { copy("Copied", it) }
                )
            }
            item {
                CopyRow(
                    label = stringResource(R.string.intents_watchdog_toggle),
                    value = broadcast("$PACKAGE.WATCHDOG_TOGGLE", null),
                    onCopy = { copy("Copied", it) }
                )
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.SettingsApplications, contentDescription = null, tint = ToolboxPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.intents_values), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                }
            }

            item {
                CopyRow(
                    label = stringResource(R.string.intents_package),
                    value = PACKAGE,
                    onCopy = { copy("Copied", it) }
                )
            }
            actions.forEach { (label, action) ->
                item {
                    CopyRow(
                        label = stringResource(R.string.intents_action_for, stringResource(label)),
                        value = "$PACKAGE.$action",
                        onCopy = { copy("Copied", it) }
                    )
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

@Composable
private fun CopyRow(
    label: String,
    value: String,
    extraNote: String? = null,
    onCopy: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ToolboxPalette.CardSurface,
        border = BorderStroke(1.dp, ToolboxPalette.Divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ToolboxPalette.TextPrimary)
                Text(value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = ToolboxPalette.TextSecondary)
                if (!extraNote.isNullOrBlank()) {
                    Text(extraNote, style = MaterialTheme.typography.labelSmall, color = ToolboxPalette.TextMuted)
                }
            }
            PillButtonQuiet(onClick = { onCopy(value) }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.intents_copy))
            }
        }
    }
}

/**
 * The five broadcasts, as the action suffixes an automation app wants.
 *
 * Kept beside the commands rather than derived from them: a command is a line to paste, and
 * the action inside it is one field of somebody else's form.
 */
private val actions = listOf(
    R.string.intents_start to "START",
    R.string.intents_stop to "STOP",
    R.string.intents_watchdog_on to "WATCHDOG_ON",
    R.string.intents_watchdog_off to "WATCHDOG_OFF",
    R.string.intents_watchdog_toggle to "WATCHDOG_TOGGLE"
)

/**
 * The command to paste, with the package named.
 *
 * `am broadcast` without `-p` delivers the action to every app that declares it, and the
 * broadcast is only addressed to this one: a hidden copy of the app answers to its own name, and
 * pointing at a package that is not installed is the same as not pointing at anything at all.
 */
private fun broadcast(action: String, token: String?): String = buildString {
    append("adb shell am broadcast -a ").append(action)
    append(" -p ").append(PACKAGE)
    if (token != null) {
        append(" --es auth ").append(token)
    }
}

private fun buildBroadcast(
    action: String,
    token: String?,
    extras: List<Pair<String, String>>
): String = buildString {
    append("adb shell am broadcast -a ")
        .append(shellQuote("$PACKAGE.$action"))
        .append(" -p ").append(shellQuote(PACKAGE))
    if (token != null) append(" --es auth ").append(shellQuote(token))
    extras.forEach { (key, value) ->
        append(" --es ").append(shellQuote(key)).append(' ').append(shellQuote(value))
    }
}

private fun shellQuote(value: String): String = "'${value.replace("'", "'\\''")}'"

@Composable
private fun intentsChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = ToolboxPalette.SocketHoleDark,
    labelColor = ToolboxPalette.TextSecondary,
    selectedContainerColor = ToolboxPalette.ActivePillBg,
    selectedLabelColor = ToolboxPalette.ActivePillText
)

@Composable
private fun intentsChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = ToolboxPalette.Divider,
    selectedBorderColor = ToolboxPalette.ActivePillBg
)

@Composable
private fun intentsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
    unfocusedBorderColor = ToolboxPalette.Divider,
    focusedTextColor = ToolboxPalette.TextPrimary,
    unfocusedTextColor = ToolboxPalette.TextPrimary,
    focusedLabelColor = ToolboxPalette.TextSecondary,
    unfocusedLabelColor = ToolboxPalette.TextMuted,
    cursorColor = ToolboxPalette.SwitchOrange,
    focusedContainerColor = ToolboxPalette.SocketHoleDark,
    unfocusedContainerColor = ToolboxPalette.SocketHoleDark
)
