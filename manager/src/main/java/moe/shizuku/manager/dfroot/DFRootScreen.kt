package moe.shizuku.manager.dfroot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.utils.ShizukuStateMachine
import rikka.shizuku.Shizuku
import java.io.File

/**
 * Root & Privilege Environment Inspector (clean-room GPL-3.0 implementation).
 * Note: Upstream DFRoot (GPL-2.0-only) exploit code was completely removed for GPL-3.0 compliance.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DFRootScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf("Tap Check Environment to inspect su / Shizuku status.") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Root & Privilege Check") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Environment Status", style = MaterialTheme.typography.titleMedium)
                    Text(statusText, style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = {
                            scope.launch {
                                statusText = withContext(Dispatchers.IO) {
                                    val shizukuRunning = ShizukuStateMachine.isRunning()
                                    val uid = if (shizukuRunning) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1
                                    val suPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
                                        .filter { File(it).exists() }
                                    buildString {
                                        appendLine("Shizuku Running: $shizukuRunning")
                                        if (uid >= 0) appendLine("Shizuku UID: $uid (${if (uid == 0) "Root" else "ADB Shell"})")
                                        appendLine("su binaries found: ${if (suPaths.isEmpty()) "None" else suPaths.joinToString()}")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Check Environment")
                    }
                }
            }
        }
    }
}
