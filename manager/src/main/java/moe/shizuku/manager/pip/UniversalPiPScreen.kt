package moe.shizuku.manager.pip

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.R
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.HowItWorksCard
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.labs.toolbox.ToolboxTipRow
import moe.shizuku.manager.pip.PipStarterActivity.Companion.handlePip
import moe.shizuku.manager.ui.component.AppIcon
import rikka.shizuku.Shizuku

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

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = ToolboxPalette.TextPrimary,
        checkedTrackColor = ToolboxPalette.SwitchOrange,
        uncheckedThumbColor = ToolboxPalette.TextSecondary,
        uncheckedTrackColor = ToolboxPalette.SwitchOff
    )

    fun updatePipNotification(show: Boolean) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (show) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm?.getNotificationChannel("universal_pip_channel") == null) {
                    val ch = NotificationChannel(
                        "universal_pip_channel",
                        "UniversalPiP Quick Toggle",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Persistent notification to toggle Picture-in-Picture"
                        setShowBadge(false)
                    }
                    nm?.createNotificationChannel(ch)
                }
            }
            val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ActivityCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (!canNotify) {
                Toast.makeText(context, "Grant notification permission to show PiP toggle", Toast.LENGTH_SHORT).show()
                return
            }
            val intent = Intent(context, PipReceiver::class.java)
            val notificationBuilder = NotificationCompat.Builder(context, "universal_pip_channel")
                .setSmallIcon(R.drawable.outline_info_24)
                .setContentTitle("Tap to toggle " + context.getString(R.string.universalpip))
                .setContentText("Switch to your video/app, then tap to enter PiP")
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
            notificationManager.notify(4, notificationBuilder.build())
        } else {
            notificationManager.cancel(4)
        }
    }

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                ),
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.universalpip),
                                fontWeight = FontWeight.SemiBold,
                                color = ToolboxPalette.TextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ToolboxPalette.SwitchOrange.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    "BETA",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ToolboxPalette.SwitchOrange,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            "Enable supported Picture-in-Picture behavior. App support varies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshApps++ }, enabled = !loadingApps) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh apps")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HexSocketBadge(
                                icon = Icons.Outlined.PictureInPicture,
                                size = 44.dp,
                                containerColor = ToolboxPalette.PlugActiveBlueGrey,
                                contentColor = ToolboxPalette.TextPrimary,
                                showSocketPins = true
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "UniversalPip Beta",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ToolboxPalette.TextPrimary
                                )
                                Text(
                                    text = "Force supported apps into Picture-in-Picture",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.desc_universalpip),
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                        Button(
                            onClick = {
                                if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                                    Toast.makeText(
                                        context,
                                        "Start Shizuku first to toggle UniversalPip",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Switch to your target app within 3s…",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    context.handlePip(delayMs = 3000L)
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ToolboxPalette.ActivePillBg,
                                contentColor = ToolboxPalette.ActivePillText
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PictureInPicture,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Toggle PIP Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = null,
                        tint = ToolboxPalette.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Preferences",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ToolboxPalette.TextPrimary
                    )
                }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show Toggle Notification",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = ToolboxPalette.TextPrimary
                            )
                            Text(
                                text = "Keep a persistent notification to toggle PIP anywhere",
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
                        }
                        Switch(
                            checked = persistentNoti,
                            onCheckedChange = { checked ->
                                persistentNoti = checked
                                context.getSharedPreferences("universal_pip", Context.MODE_PRIVATE)
                                    .edit().putBoolean("persistent_noti", checked).apply()
                                updatePipNotification(checked)
                            },
                            colors = switchColors
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            "Per-app PiP access",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ToolboxPalette.TextPrimary
                        )
                        Text(
                            "An app must also declare PiP support. Changes use Android's picture-in-picture app-op.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxPalette.TextSecondary
                        )
                    }
                    Surface(
                        onClick = { if (!loadingApps) refreshApps++ },
                        shape = RoundedCornerShape(10.dp),
                        color = ToolboxPalette.CardSurfaceElevated,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = "Refresh apps",
                                tint = ToolboxPalette.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ToolboxPalette.TextPrimary,
                        unfocusedTextColor = ToolboxPalette.TextPrimary,
                        focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                        unfocusedBorderColor = ToolboxPalette.Divider,
                        focusedPlaceholderColor = ToolboxPalette.TextMuted,
                        unfocusedPlaceholderColor = ToolboxPalette.TextMuted,
                        focusedLeadingIconColor = ToolboxPalette.BannerText,
                        unfocusedLeadingIconColor = ToolboxPalette.TextSecondary,
                        focusedTrailingIconColor = ToolboxPalette.TextPrimary,
                        unfocusedTrailingIconColor = ToolboxPalette.TextSecondary,
                        cursorColor = ToolboxPalette.SwitchOrange,
                        focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                        unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                    ),
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    placeholder = { Text("Search apps...") }
                )
                if (loadingApps) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        color = ToolboxPalette.SwitchOrange,
                        trackColor = ToolboxPalette.Divider,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            items(filteredApps, key = { "${it.packageName}#${it.uid}" }) { app ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = ToolboxPalette.CardSurface,
                    border = BorderStroke(
                        1.dp,
                        if (app.allowed == true) ToolboxPalette.PlugActiveBlueGrey else ToolboxPalette.Divider
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIcon(packageName = app.packageName, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = ToolboxPalette.TextPrimary
                            )
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = ToolboxPalette.TextSecondary
                            )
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
                            },
                            colors = switchColors
                        )
                    }
                }
            }

            item {
                HowItWorksCard(
                    text = "Uses Shizuku to manage Android's PICTURE_IN_PICTURE app-op and trigger PiP transition on the active foreground task after a 3-second countdown."
                )
            }

            item {
                ToolboxTipRow(
                    text = "Enable the persistent toggle notification so you can enter PiP directly while watching videos in another app."
                )
            }
        }
    }
}
