package moe.shizuku.manager.pip

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.audio.PipReceiver
import moe.shizuku.manager.audio.PipStarterActivity.Companion.handlePip
import moe.shizuku.manager.audio.SoundMasterService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalPiPScreen(
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var persistentNoti by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<PipAppState>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var loadingApps by remember { mutableStateOf(true) }
    var refreshApps by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        persistentNoti = withContext(Dispatchers.IO) {
            context.getSharedPreferences("universal_pip", Context.MODE_PRIVATE)
                .getBoolean("persistent_noti", false)
        }
    }

    LaunchedEffect(refreshApps) {
        loadingApps = true
        apps = UniversalPipManager.list(context)
        loadingApps = false
    }

    val filteredApps = remember(apps, search) {
        val query = search.trim()
        if (query.isEmpty()) apps else apps.filter {
            it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true)
        }
    }

    fun updatePipNotification(show: Boolean) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (show) {
            val intent = Intent(context, PipReceiver::class.java)
            SoundMasterService.uiIntent = intent
            val channelId = "notifications"
            val notificationBuilder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.outline_info_24)
                .setContentTitle("Tap to toggle " + context.getString(R.string.universalpip))
                .setOngoing(true)
                .setContentIntent(
                    PendingIntent.getBroadcast(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .setPriority(NotificationCompat.PRIORITY_LOW)

            if (ActivityCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                notificationManager.notify(4, notificationBuilder.build())
            }
        } else {
            notificationManager.cancel(4)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Column { Text(stringResource(R.string.universalpip)); Text("Enable supported Picture-in-Picture behavior. App support varies.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) } },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.universalpip),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.desc_universalpip),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                context.handlePip()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Outlined.PictureInPicture,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Toggle PIP Now")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Preferences",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Per-app PiP access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("An app must also declare PiP support. Changes use Android's picture-in-picture app-op.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { refreshApps++ }, enabled = !loadingApps) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh apps")
                    }
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search apps") }
                )
                if (loadingApps) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            items(filteredApps, key = { it.packageName }) { app ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = app.allowed == true,
                            enabled = app.allowed != null,
                            onCheckedChange = { allowed ->
                                scope.launch {
                                    val ok = UniversalPipManager.setAllowed(app.packageName, allowed)
                                    if (ok) refreshApps++
                                    else Toast.makeText(context, "Could not update PiP access", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show Toggle Notification",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = "Keep a persistent notification to toggle PIP anywhere",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = persistentNoti,
                                onCheckedChange = { checked ->
                                    persistentNoti = checked
                                    context.getSharedPreferences("universal_pip", Context.MODE_PRIVATE)
                                        .edit().putBoolean("persistent_noti", checked).apply()
                                    updatePipNotification(checked)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
