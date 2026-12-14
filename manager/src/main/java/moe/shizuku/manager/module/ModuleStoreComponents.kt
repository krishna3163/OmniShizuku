package moe.shizuku.manager.module

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.WebView
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.authorization.AuthorizationManager
import moe.shizuku.manager.ui.component.rowKey
import moe.shizuku.manager.ui.component.AppIcon
import moe.shizuku.manager.utils.ShizukuStateMachine

@Composable
fun StoreCategoryView(
    slugs: List<String>,
    websiteUrl: String? = null,
    disclaimerText: String? = null,
    emptyMessage: String = "No items found.",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember(slugs) { mutableStateOf<List<StoreCategoryItem>>(emptyList()) }
    var loading by remember(slugs) { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var selectedItem by remember { mutableStateOf<StoreCategoryItem?>(null) }
    var disclaimerDismissed by remember(disclaimerText) {
        val prefs = context.getSharedPreferences("store_prefs", android.content.Context.MODE_PRIVATE)
        mutableStateOf(disclaimerText == null || prefs.getBoolean("ax_disclaimer_seen", false))
    }

    if (!disclaimerDismissed && !disclaimerText.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = {
                context.getSharedPreferences("store_prefs", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("ax_disclaimer_seen", true).apply()
                disclaimerDismissed = true
            },
            title = { Text("Disclaimer") },
            text = { Text(disclaimerText) },
            confirmButton = {
                Button(onClick = {
                    context.getSharedPreferences("store_prefs", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean("ax_disclaimer_seen", true).apply()
                    disclaimerDismissed = true
                }) {
                    Text("I Understand")
                }
            }
        )
    }

    fun load(force: Boolean = false) {
        scope.launch {
            loading = true
            val merged = slugs.flatMap { MagiskModuleStore.fetchCategory(it, forceRefresh = force, context = context) }
                .distinctBy { it.id }
            items = merged
            loading = false
        }
    }

    LaunchedEffect(slugs) { load() }

    selectedItem?.let { item ->
        StoreItemDetailDialog(
            item = item,
            onDismiss = { selectedItem = null },
            onOpenLink = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search store...") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp)
            )
            if (websiteUrl != null) {
                IconButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(websiteUrl)))
                    }
                }) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Open Website")
                }
            }
            IconButton(onClick = { load(force = true) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
            }
        }
        if (!disclaimerText.isNullOrBlank()) {
            Text(
                text = disclaimerText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val filtered = remember(items, query) {
                if (query.isBlank()) items
                else items.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.summary.contains(query, ignoreCase = true)
                }
            }
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(emptyMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedItem = item },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item.imageUrl) {
                                    val url = item.imageUrl ?: return@produceState
                                    value = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                            URL(url).openStream().use {
                                                BitmapFactory.decodeStream(it, null, bounds)
                                            }
                                            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                                                null
                                            } else {
                                                // Store artwork can be uploaded at poster-sized or
                                                // wallpaper-sized resolutions. Bound thumbnails
                                                // before Compose hands them to Canvas.
                                                var sample = 1
                                                while (
                                                    (bounds.outWidth / sample > 1024 ||
                                                        bounds.outHeight / sample > 1024) &&
                                                    sample < (1 shl 20)
                                                ) {
                                                    sample *= 2
                                                }
                                                val options = BitmapFactory.Options().apply {
                                                    inSampleSize = sample
                                                }
                                                URL(url).openStream().use {
                                                    BitmapFactory.decodeStream(it, null, options)?.asImageBitmap()
                                                }
                                            }
                                        }.getOrNull()
                                    }
                                }
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb!!,
                                        contentDescription = item.title,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.size(56.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Outlined.Extension,
                                            contentDescription = null,
                                            modifier = Modifier.size(32.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.summary.isNotBlank()) {
                                        Text(
                                            text = item.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Button(
                                    onClick = { selectedItem = item },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text("Get")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StoreItemDetailDialog(
    item: StoreCategoryItem,
    onDismiss: () -> Unit,
    onOpenLink: () -> Unit
) {
    var loadedHtml by remember(item.link) { mutableStateOf(item.contentHtml) }
    var loadingDetail by remember(item.link) { mutableStateOf(item.contentHtml.isBlank()) }

    LaunchedEffect(item.link) {
        if (loadedHtml.isBlank()) {
            loadingDetail = true
            loadedHtml = MagiskModuleStore.fetchPostHtml(item.link)
            loadingDetail = false
        }
    }

    val bgColor = String.format("#%06X", 0xFFFFFF and MaterialTheme.colorScheme.surface.toArgb())
    val textColor = String.format("#%06X", 0xFFFFFF and MaterialTheme.colorScheme.onSurface.toArgb())
    val htmlDoc = remember(loadedHtml, bgColor, textColor) {
        """
        <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
            body { background-color: $bgColor; color: $textColor; font-family: sans-serif; font-size: 14px; line-height: 1.5; margin: 0; padding: 4px; }
            img { max-width: 100%; height: auto; border-radius: 10px; margin: 8px 0; }
            a { color: #8AB4F8; }
            pre, code { background: rgba(128,128,128,0.15); padding: 4px 6px; border-radius: 6px; overflow-x: auto; }
        </style></head><body>$loadedHtml</body></html>
        """.trimIndent()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Box(modifier = Modifier.fillMaxWidth().height(380.dp), contentAlignment = Alignment.Center) {
                if (loadingDetail) {
                    CircularProgressIndicator()
                } else {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(item.link, htmlDoc, "text/html", "UTF-8", null)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpenLink) {
                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Install / Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ShizukuAuthorizedAppsView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pm = context.packageManager
    val scope = rememberCoroutineScope()
    var packages by remember { mutableStateOf<List<android.content.pm.PackageInfo>>(emptyList()) }
    var updatableByPkg by remember { mutableStateOf<Map<String, moe.shizuku.manager.feature.plugin.LabPlugin>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var checkingUpdates by remember { mutableStateOf(false) }

    suspend fun refreshAuthorizedAndUpdates(forceRemote: Boolean) {
        val pkgs = withContext(Dispatchers.IO) {
            if (!ShizukuStateMachine.isRunning()) {
                emptyList()
            } else {
                runCatching { AuthorizationManager.getPackages() }
                    .getOrDefault(emptyList())
                    .distinctBy { it.packageName to it.applicationInfo?.uid }
            }
        }
        val plugins = withContext(Dispatchers.IO) {
            moe.shizuku.manager.feature.plugin.LabPluginManager.loadPlugins(context)
        }
        if (forceRemote) {
            withContext(Dispatchers.IO) {
                runCatching {
                    moe.shizuku.manager.feature.plugin.PluginUpdateStore.checkForUpdates(context, plugins)
                }
            }
        }
        val updatesMap = plugins.mapNotNull { plugin ->
            val pkg = plugin.definition.packageName ?: return@mapNotNull null
            if (moe.shizuku.manager.feature.plugin.PluginUpdateStore.isUpdateAvailable(context, plugin.id)) {
                pkg to plugin
            } else null
        }.toMap()
        packages = pkgs
        updatableByPkg = updatesMap
    }

    LaunchedEffect(Unit) {
        loading = true
        refreshAuthorizedAndUpdates(forceRemote = false)
        loading = false
    }

    if (loading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (packages.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No Shizuku apps found (or Shizuku is not running).",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item(key = "auth_updates_header") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Authorized Apps & Updates",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (updatableByPkg.isEmpty()) {
                                    "${packages.size} authorized • Tap check for plugin/app updates"
                                } else {
                                    "${updatableByPkg.size} update(s) available"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (updatableByPkg.isNotEmpty()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = !checkingUpdates,
                            onClick = {
                                scope.launch {
                                    checkingUpdates = true
                                    refreshAuthorizedAndUpdates(forceRemote = true)
                                    checkingUpdates = false
                                }
                            }
                        ) {
                            Text(if (checkingUpdates) "Checking..." else "Check Updates")
                        }
                    }
                }
            }

            if (updatableByPkg.isNotEmpty()) {
                updatableByPkg.values.forEach { plugin ->
                    item(key = "update_${plugin.id}") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${plugin.name} update available",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = plugin.definition.packageName.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            val prep = moe.shizuku.manager.feature.plugin.LabPluginManager
                                                .prepareAndScanPlugin(context, plugin.definition) {}
                                            if (prep is moe.shizuku.manager.feature.plugin.PreparedPluginScan.Scanned) {
                                                moe.shizuku.manager.feature.plugin.LabPluginManager
                                                    .installScannedFile(context, prep, false) {}
                                                refreshAuthorizedAndUpdates(forceRemote = false)
                                            } else if (prep is moe.shizuku.manager.feature.plugin.PreparedPluginScan.FallbackBrowser) {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(prep.url)))
                                            }
                                        }
                                    }
                                ) {
                                    Text("Update")
                                }
                            }
                        }
                    }
                }
            }

            items(packages, key = { it.rowKey() }) { pi ->
                val appInfo = pi.applicationInfo
                val label = appInfo?.loadLabel(pm)?.toString() ?: pi.packageName
                var granted by remember(pi.rowKey()) {
                    mutableStateOf(
                        appInfo != null && AuthorizationManager.granted(pi.packageName, appInfo.uid)
                    )
                }
                ListItem(
                    leadingContent = {
                        if (appInfo != null) {
                            AppIcon(pi = pi, size = 40.dp)
                        }
                    },
                    headlineContent = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(pi.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingContent = {
                        Switch(
                            checked = granted,
                            onCheckedChange = { checked ->
                                if (appInfo != null) {
                                    scope.launch(Dispatchers.IO) {
                                        if (checked) AuthorizationManager.grant(pi.packageName, appInfo.uid)
                                        else AuthorizationManager.revoke(pi.packageName, appInfo.uid)
                                    }
                                    granted = checked
                                }
                            }
                        )
                    }
                )
            }
        }
    }
}
