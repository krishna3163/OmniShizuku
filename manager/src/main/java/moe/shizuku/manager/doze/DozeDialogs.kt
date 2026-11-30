package moe.shizuku.manager.doze

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.manage.InstalledPackages
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ui.component.appLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DozeBlocklistDialog(
    onDismiss: () -> Unit,
    context: Context
) {
    val apps = EnforceDozeManager.getDozeAppBlocklist(context).toList()
    var selected by remember { mutableStateOf(apps.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Doze App Blocklist") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Apps to suspend during Doze:")
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    items(apps, key = { it }) { pkg ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { 
                                selected = if (pkg in selected) selected - pkg else selected + pkg 
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = pkg in selected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + pkg else selected - pkg
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = pkg, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                EnforceDozeManager.setDozeAppBlocklist(context, selected)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DozeWhitelistDialog(onDismiss: () -> Unit, context: Context) {
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var allowed by remember { mutableStateOf<Set<String>?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    suspend fun refresh() {
        loading = true
        val result = withContext(Dispatchers.IO) {
            val packages = InstalledPackages.all(context, 0)
                .filter { (it.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM == 0 }
                .map { info ->
                    val label = runCatching { appLabel(context.packageManager, info) }
                        .getOrDefault(info.packageName)
                    info.packageName to label
                }
                .sortedBy { it.second.lowercase() }
            packages to EnforceDozeManager.getSystemIdleWhitelist()
        }
        installed = result.first
        allowed = result.second
        loading = false
    }

    LaunchedEffect(Unit) { refresh() }
    val filtered = remember(installed, query) {
        if (query.isBlank()) installed else installed.filter {
            it.first.contains(query, true) || it.second.contains(query, true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("System Doze Whitelist") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
        Text("Whitelisted apps are exempt from Doze restrictions. System-managed entries are not listed here.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search apps") }
                )
                if (loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (allowed == null) {
                    Text("Could not read the system Doze whitelist. Start Shizuku and refresh the screen to try again.", color = MaterialTheme.colorScheme.error)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                        items(filtered, key = { it.first }) { (packageName, label) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val enable = packageName !in allowed.orEmpty()
                                    scope.launch {
                                        if (EnforceDozeManager.setSystemIdleWhitelist(packageName, enable)) refresh()
                                    }
                                }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    Text(packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Checkbox(checked = packageName in allowed.orEmpty(), enabled = allowed != null, onCheckedChange = { enable ->
                                    scope.launch {
                                        if (EnforceDozeManager.setSystemIdleWhitelist(packageName, enable)) refresh()
                                    }
                                })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DozeTunablesDialog(
    onDismiss: () -> Unit,
    context: Context
) {
    val tunables = EnforceDozeManager.getDozeTunables(context)
    val edited by remember { mutableStateOf(tunables.toMutableList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("device_config Tunables") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    contentPadding = PaddingValues(4.dp)
                ) {
                    items(edited, key = { it.key }) { tunable ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = tunable.key, style = MaterialTheme.typography.bodyMedium)
                                Text(text = "default: ${tunable.default}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextField(
                                value = tunable.value,
                                onValueChange = {
                                    tunable.value = it
                                },
                                singleLine = true
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                for (t in edited) {
                    EnforceDozeManager.setDozeTunable(context, t.key, t.value)
                }
                onDismiss()
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
