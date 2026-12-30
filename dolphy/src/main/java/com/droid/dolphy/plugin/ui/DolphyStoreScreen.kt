package com.droid.dolphy.plugin.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val STORE_INDEX_HEAD =
    "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/HEAD/index.json"
private const val STORE_INDEX_MAIN =
    "https://raw.githubusercontent.com/krishna3163/Dolphy-app-Plugins/main/index.json"
private const val STORE_CACHE_FILE = "dolphy_store_catalog_cache.json"

private data class StorePluginItem(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val category: String,
    val author: String,
    val version: String
)

private suspend fun fetchStoreCatalog(context: Context, forceRefresh: Boolean): Pair<List<StorePluginItem>, String?> =
    withContext(Dispatchers.IO) {
        val cacheFile = File(context.cacheDir, STORE_CACHE_FILE)
        var rawJson: String? = null
        var warning: String? = null

        if (!forceRefresh && cacheFile.exists()) {
            rawJson = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
        }

        if (rawJson.isNullOrBlank() || forceRefresh) {
            for (endpoint in listOf(STORE_INDEX_HEAD, STORE_INDEX_MAIN)) {
                val fetched = runCatching {
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 10000
                        requestMethod = "GET"
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        } else null
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
                if (!fetched.isNullOrBlank()) {
                    rawJson = fetched
                    runCatching { cacheFile.writeText(fetched, Charsets.UTF_8) }
                    break
                }
            }
            if (rawJson.isNullOrBlank() && cacheFile.exists()) {
                rawJson = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
                warning = "Showing cached catalog (offline)."
            }
        }

        if (rawJson.isNullOrBlank()) {
            return@withContext emptyList<StorePluginItem>() to "Could not reach Dolphy Store catalog."
        }

        val items = parseCatalogJson(rawJson!!)
        items to warning
    }

private fun parseCatalogJson(raw: String): List<StorePluginItem> {
    val result = mutableListOf<StorePluginItem>()
    val array = runCatching {
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("plugins") ?: root.optJSONArray("items") ?: JSONArray()
        }
    }.getOrNull() ?: return emptyList()

    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val url = obj.optString("downloadUrl").ifBlank {
            obj.optString("download_url").ifBlank { obj.optString("url") }
        }
        if (url.isBlank()) continue
        result.add(
            StorePluginItem(
                id = obj.optString("id").ifBlank { "plugin_$i" },
                name = obj.optString("name").ifBlank { obj.optString("id").ifBlank { "Plugin" } },
                description = obj.optString("description").ifBlank { "Dolphy plugin package" },
                downloadUrl = url,
                category = obj.optString("category").ifBlank { "General" },
                author = obj.optString("author").ifBlank { "Dolphy Community" },
                version = obj.optString("version").ifBlank { "1.0.0" }
            )
        )
    }
    return result
}

private suspend fun downloadAndOpenPlugin(context: Context, item: StorePluginItem): Result<Unit> =
    withContext(Dispatchers.IO) {
        runCatching {
            val safeName = item.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val fileName = if (safeName.endsWith(".dolphyplugin")) safeName else "$safeName.dolphyplugin"
            val destDir = File(context.cacheDir, "dolphy_store_downloads").apply { mkdirs() }
            val destFile = File(destDir, fileName)

            val conn = (URL(item.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 20000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode}")
                }
                conn.inputStream.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                conn.disconnect()
            }

            withContext(Dispatchers.Main) {
                val uri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.provider",
                    destFile
                )
                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/x-dolphy-plugin")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setPackage(context.packageName)
                }
                runCatching { context.startActivity(openIntent) }.onFailure {
                    Toast.makeText(
                        context,
                        "Downloaded to ${destFile.name}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                Unit
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DolphyStoreScreen(
    onOpenPluginManager: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var items by remember { mutableStateOf<List<StorePluginItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var downloadingId by remember { mutableStateOf<String?>(null) }

    fun load(force: Boolean) {
        scope.launch {
            isLoading = true
            val (loaded, warning) = fetchStoreCatalog(context, forceRefresh = force)
            items = loaded
            statusMessage = warning
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load(force = false) }

    val categories = remember(items) {
        listOf("All") + items.map { it.category }.distinct().sorted()
    }
    val filtered = remember(items, query, selectedCategory) {
        val q = query.trim().lowercase()
        items.filter { item ->
            val matchesCat = selectedCategory == "All" || item.category == selectedCategory
            val matchesQuery = q.isBlank() ||
                item.name.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                item.author.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null)
                        Text("Dolphy Store", fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    IconButton(onClick = { load(force = true) }, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh catalog")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(bottom = 88.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = { Text("Search plugins...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category) }
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                filtered.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "No plugins found",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { load(force = true) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "v${item.version} · ${item.author}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = item.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        val isBusy = downloadingId == item.id
                                        Button(
                                            enabled = downloadingId == null,
                                            onClick = {
                                                scope.launch {
                                                    downloadingId = item.id
                                                    downloadAndOpenPlugin(context, item)
                                                        .onFailure { err ->
                                                            Toast.makeText(
                                                                context,
                                                                "Download failed: ${err.message}",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    downloadingId = null
                                                }
                                            }
                                        ) {
                                            if (isBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Default.Download,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(Modifier.size(6.dp))
                                            Text(if (isBusy) "Downloading..." else "Install")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
