package moe.shizuku.manager.wallyou

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.youapps.wallpaper_apis.RetrofitHelper
import okhttp3.Request

private data class IntervalPreset(val label: String, val minutes: Long)

private val INTERVAL_PRESETS = listOf(
    IntervalPreset("15 min", 15L),
    IntervalPreset("30 min", 30L),
    IntervalPreset("1 hr", 60L),
    IntervalPreset("2 hr", 120L),
    IntervalPreset("6 hr", 360L),
    IntervalPreset("12 hr", 720L),
    IntervalPreset("Daily", 1440L)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WallYouSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    var enabled by remember { mutableStateOf(WallYouChangerPrefs.isEnabled(context)) }
    var intervalMinutes by remember { mutableStateOf(WallYouChangerPrefs.getIntervalMinutes(context)) }
    var targetMode by remember { mutableStateOf(WallYouChangerPrefs.getTargetMode(context)) }
    var sourceType by remember { mutableStateOf(WallYouChangerPrefs.getSourceType(context)) }
    var folderUri by remember { mutableStateOf(WallYouChangerPrefs.getFolderUri(context)) }
    var shuffle by remember { mutableStateOf(WallYouChangerPrefs.isShuffle(context)) }
    var lastWallpaperUri by remember { mutableStateOf(WallYouChangerPrefs.getLastWallpaperUri(context)) }
    var lastChangedTime by remember { mutableStateOf(WallYouChangerPrefs.getLastChangedTime(context)) }
    var networkFilter by remember { mutableStateOf(WallYouChangerPrefs.getNetworkFilter(context)) }
    var enabledOnlineSources by remember { mutableStateOf(WallYouChangerPrefs.getEnabledOnlineSources(context)) }
    var history by remember { mutableStateOf(WallYouChangerPrefs.getHistory(context)) }
    val scope = rememberCoroutineScope()
    var showCacheViewer by remember { mutableStateOf(false) }
    var showClearHistoryConfirmation by remember { mutableStateOf(false) }
    var coilCacheBytes by remember {
        mutableStateOf(Coil.imageLoader(context).diskCache?.size ?: 0L)
    }

    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasStoragePermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStoragePermission = granted
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val uriStr = uri.toString()
            folderUri = uriStr
            WallYouChangerPrefs.setFolderUri(context, uriStr)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wallpaper Changer") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Current Wallpaper Preview Card
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Current Wallpaper",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (lastChangedTime > 0L) {
                            Text(
                                DateUtils.getRelativeTimeSpanString(lastChangedTime).toString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        if (lastWallpaperUri != null) {
                            AsyncImage(
                                model = lastWallpaperUri,
                                contentDescription = "Current wallpaper preview",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Wallpaper,
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "No wallpaper applied yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            WallYouAutoChanger.runNow(context)
                            lastWallpaperUri = WallYouChangerPrefs.getLastWallpaperUri(context)
                            lastChangedTime = WallYouChangerPrefs.getLastChangedTime(context)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Change Wallpaper Now")
                    }
                }
            }

            // Enable / Disable Toggle
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Auto-Change Wallpaper",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (enabled) "Scheduled rotation is active" else "Rotation is paused",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { isChecked ->
                            enabled = isChecked
                            WallYouChangerPrefs.setEnabled(context, isChecked)
                            if (isChecked) {
                                WallYouAutoChanger.schedule(context, intervalMinutes)
                            } else {
                                WallYouAutoChanger.cancel(context)
                            }
                        }
                    )
                }
            }

            // Interval Picker
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Change Interval",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        INTERVAL_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = intervalMinutes == preset.minutes,
                                onClick = {
                                    intervalMinutes = preset.minutes
                                    WallYouChangerPrefs.setIntervalMinutes(context, preset.minutes)
                                    if (enabled) {
                                        WallYouAutoChanger.schedule(context, preset.minutes)
                                    }
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                    var customHours by remember { mutableStateOf("") }
                    var customMins by remember { mutableStateOf("") }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customHours,
                            onValueChange = { customHours = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Hours") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customMins,
                            onValueChange = { customMins = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Minutes") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val h = customHours.toLongOrNull() ?: 0L
                            val m = customMins.toLongOrNull() ?: 0L
                            val total = (h * 60L + m).coerceAtLeast(15L)
                            intervalMinutes = total
                            WallYouChangerPrefs.setIntervalMinutes(context, total)
                            if (enabled) {
                                WallYouAutoChanger.schedule(context, total)
                            }
                            Toast.makeText(context, "Interval set to ${total}m", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Apply")
                        }
                    }
                }
            }

            // Favorites Export / Import & Cache Limit
            var cacheLimitMb by remember { mutableStateOf(WallYouChangerPrefs.getCacheLimitMb(context)) }
            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(WallYouChangerPrefs.exportFavoritesJson(context).toByteArray())
                        }
                        Toast.makeText(context, "Favorites exported", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: "[]"
                        val ok = WallYouChangerPrefs.importFavoritesJson(context, json)
                        Toast.makeText(context, if (ok) "Favorites imported" else "Invalid file", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Favorites & Cache",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("wallyou_favorites.json") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Export Favorites") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json")) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Import Favorites") }
                    }
                    Text("Image Cache Limit", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 200, 500).forEach { mb ->
                            FilterChip(
                                selected = cacheLimitMb == mb,
                                onClick = {
                                    cacheLimitMb = mb
                                    WallYouChangerPrefs.setCacheLimitMb(context, mb)
                                },
                                label = { Text("${mb} MB") }
                            )
                        }
                    }
                }
            }

            // Source Picker
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Wallpaper Source",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WallpaperSourceType.entries.forEach { type ->
                            FilterChip(
                                selected = sourceType == type,
                                onClick = {
                                    sourceType = type
                                    WallYouChangerPrefs.setSourceType(context, type)
                                    if (enabled) WallYouAutoChanger.schedule(context, intervalMinutes)
                                },
                                label = { Text(type.title) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (sourceType == WallpaperSourceType.GALLERY_FOLDER) {
                        val displayFolder = folderUri?.let { Uri.parse(it).lastPathSegment ?: it }
                            ?: "No folder selected"
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("Selected Folder", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        displayFolder,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(onClick = { folderPickerLauncher.launch(null) }) {
                                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick")
                                }
                            }
                        }
                    } else if (sourceType == WallpaperSourceType.ONLINE_SOURCES) {
                        Text(
                            "Network Filter",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            WallpaperNetworkFilter.entries.forEachIndexed { index, nf ->
                                SegmentedButton(
                                    selected = networkFilter == nf,
                                    onClick = {
                                        networkFilter = nf
                                        WallYouChangerPrefs.setNetworkFilter(context, nf)
                                        if (enabled) WallYouAutoChanger.schedule(context, intervalMinutes)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = WallpaperNetworkFilter.entries.size
                                    )
                                ) {
                                    Text(nf.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Text(
                            "Active Online Sources (${enabledOnlineSources.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Choose providers for rotation. With no source selected, online rotation is skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    enabledOnlineSources = WallYouChangerPrefs.ALL_ONLINE_SOURCES.toSet()
                                    WallYouChangerPrefs.setEnabledOnlineSources(context, enabledOnlineSources)
                                }
                            ) {
                                Text("Enable all")
                            }
                            TextButton(
                                onClick = {
                                    enabledOnlineSources = emptySet()
                                    WallYouChangerPrefs.setEnabledOnlineSources(context, enabledOnlineSources)
                                }
                            ) {
                                Text("Disable all")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WallYouChangerPrefs.ALL_ONLINE_SOURCES.forEach { src ->
                                val isOn = src in enabledOnlineSources
                                FilterChip(
                                    selected = isOn,
                                    onClick = {
                                        val next = if (isOn) enabledOnlineSources - src else enabledOnlineSources + src
                                        enabledOnlineSources = next
                                        WallYouChangerPrefs.setEnabledOnlineSources(context, next)
                                    },
                                    label = { Text(src) }
                                )
                            }
                        }
                    } else if (!hasStoragePermission) {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Storage permission required to read downloaded wallpapers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                FilledTonalButton(onClick = { permissionLauncher.launch(requiredPermission) }) {
                                    Text("Grant")
                                }
                            }
                        }
                    }
                }
            }

            // Apply To: Home / Lock / Both
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Apply To",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        WallpaperTargetMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = targetMode == mode,
                                onClick = {
                                    targetMode = mode
                                    WallYouChangerPrefs.setTargetMode(context, mode)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = WallpaperTargetMode.entries.size
                                )
                            ) {
                                Text(mode.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Shuffle Toggle
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Shuffle Wallpapers",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Pick a random image instead of sequential order",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = shuffle,
                        onCheckedChange = {
                            shuffle = it
                            WallYouChangerPrefs.setShuffle(context, it)
                        }
                    )
                }
            }

            // Wallpaper History
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Wallpaper History (${history.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (history.isNotEmpty()) {
                            TextButton(onClick = { showClearHistoryConfirmation = true }) {
                                Text("Clear")
                            }
                        }
                    }
                    if (history.isEmpty()) {
                        Text(
                            "Recently applied wallpapers will appear here for one-tap re-apply.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        history.forEach { entry ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = entry.url,
                                        contentDescription = null,
                                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(entry.source, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            DateUtils.getRelativeTimeSpanString(entry.timestamp).toString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                val applied = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val uri = Uri.parse(entry.url)
                                                        val bitmap = if (uri.scheme == "http" || uri.scheme == "https") {
                                                            val request = Request.Builder().url(entry.url).build()
                                                            RetrofitHelper.okHttpClient.newCall(request).execute().use { response ->
                                                                check(response.isSuccessful) { "Image download failed (${response.code})" }
                                                                val bytes = response.body?.bytes()
                                                                    ?: error("Wallpaper image is empty")
                                                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                                                    ?: error("Could not decode wallpaper")
                                                            }
                                                        } else {
                                                            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                                                                ?: error("Wallpaper is no longer available")
                                                        }
                                                        try {
                                                            WallpaperManagerHelper.applyWallpaper(context, bitmap, targetMode).getOrThrow()
                                                        } finally {
                                                            bitmap.recycle()
                                                        }
                                                    }
                                                }.isSuccess
                                                if (applied) {
                                                    val now = System.currentTimeMillis()
                                                    WallYouChangerPrefs.setLastWallpaperUri(context, entry.url)
                                                    WallYouChangerPrefs.setLastChangedTime(context, now)
                                                    WallYouChangerPrefs.recordHistory(context, entry.source, entry.url)
                                                    history = WallYouChangerPrefs.getHistory(context)
                                                    lastWallpaperUri = entry.url
                                                    lastChangedTime = now
                                                    android.widget.Toast.makeText(context, "Wallpaper applied", android.widget.Toast.LENGTH_SHORT).show()
                                                } else {
                                                    android.widget.Toast.makeText(context, "Could not apply this wallpaper", android.widget.Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    ) {
                                        Text("Re-apply")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Coil Image Cache
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Coil Image Cache",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val mb = coilCacheBytes / (1024.0 * 1024.0)
                        Text(
                            String.format("Disk cache: %.2f MB · applied wallpapers available to preview: %d", mb, history.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { showCacheViewer = true }) {
                            Text("View")
                        }
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val loader = Coil.imageLoader(context)
                                        loader.diskCache?.clear()
                                        loader.memoryCache?.clear()
                                    }
                                    coilCacheBytes = Coil.imageLoader(context).diskCache?.size ?: 0L
                                }
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showClearHistoryConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirmation = false },
            title = { Text("Clear wallpaper history?") },
            text = { Text("This removes the saved history entries. It does not change your current wallpaper.") },
            confirmButton = {
                TextButton(onClick = {
                    WallYouChangerPrefs.clearHistory(context)
                    history = emptyList()
                    showClearHistoryConfirmation = false
                }) { Text("Clear history") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    if (showCacheViewer) {
        AlertDialog(
            onDismissRequest = { showCacheViewer = false },
            title = { Text("Cached wallpapers") },
            text = {
                if (history.isEmpty()) {
                    Text("Apply wallpapers to see their cached previews here.")
                } else {
                    Column {
                        Text(
                            "Cache-only previews from wallpaper history. Items not in Coil's cache stay blank.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(96.dp),
                            modifier = Modifier.fillMaxWidth().height(300.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(history, key = { it.url }) { entry ->
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(entry.url)
                                        .memoryCachePolicy(CachePolicy.READ_ONLY)
                                        .diskCachePolicy(CachePolicy.READ_ONLY)
                                        .networkCachePolicy(CachePolicy.DISABLED)
                                        .build(),
                                    contentDescription = entry.source,
                                    modifier = Modifier.fillMaxWidth().height(104.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCacheViewer = false }) { Text("Close") }
            }
        )
    }
}
