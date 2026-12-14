@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.module

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import moe.shizuku.manager.ShizukuSettings
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StoreChannel(val label: String) {
    ALL("All Channels"),
    STABLE("Stable"),
    PRE_RELEASE("Pre-release"),
    BETA("Beta"),
    DEV("Dev")
}

enum class StoreSortOption(val label: String) {
    POPULAR("Popular / Featured"),
    NAME("Name A–Z"),
    RECENT("Recently Updated"),
    INSTALLED("Installed First")
}

data class UnifiedStoreItem(
    val id: String,
    val title: String,
    val developer: String,
    val summary: String,
    val category: String,
    val version: String? = null,
    val sizeLabel: String? = null,
    val updatedAt: String? = null,
    val compatibility: String? = null,
    val releaseNotes: String? = null,
    val bannerUrl: String? = null,
    val iconUrl: String? = null,
    val projectUrl: String? = null,
    val downloadUrl: String? = null,
    val channel: StoreChannel = StoreChannel.STABLE,
    val installed: Boolean = false,
    val installedVersion: String? = null,
    val hasUpdate: Boolean = false,
    val popularityScore: Int = 0
)

data class StoreInstallHistoryRecord(
    val id: String,
    val title: String,
    val targetId: String,
    val storeName: String,
    val version: String,
    val status: String,
    val backend: String,
    val timestampMs: Long
)

object StoreHistoryStore {
    private const val KEY_HISTORY = "unified_store_install_history_v1"
    private const val MAX_RECORDS = 100

    fun record(
        context: Context?,
        title: String,
        targetId: String,
        storeName: String,
        version: String,
        status: String,
        backend: String
    ) {
        val list = load().toMutableList()
        list.add(
            0,
            StoreInstallHistoryRecord(
                id = "${System.currentTimeMillis()}_${targetId.hashCode()}",
                title = title,
                targetId = targetId,
                storeName = storeName,
                version = version.ifBlank { "1.0" },
                status = status,
                backend = backend,
                timestampMs = System.currentTimeMillis()
            )
        )
        val trimmed = list.take(MAX_RECORDS)
        val arr = JSONArray()
        trimmed.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("targetId", r.targetId)
                    put("storeName", r.storeName)
                    put("version", r.version)
                    put("status", r.status)
                    put("backend", r.backend)
                    put("timestampMs", r.timestampMs)
                }
            )
        }
        ShizukuSettings.getPreferences().edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun load(): List<StoreInstallHistoryRecord> = runCatching {
        val raw = ShizukuSettings.getPreferences().getString(KEY_HISTORY, null) ?: return emptyList()
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    StoreInstallHistoryRecord(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        targetId = o.optString("targetId"),
                        storeName = o.optString("storeName"),
                        version = o.optString("version"),
                        status = o.optString("status"),
                        backend = o.optString("backend"),
                        timestampMs = o.optLong("timestampMs", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun clear() {
        ShizukuSettings.getPreferences().edit().remove(KEY_HISTORY).apply()
    }
}

@Composable
fun UnifiedStoreControlsHeader(
    storeTitle: String,
    subtitle: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    selectedChannel: StoreChannel,
    onSelectChannel: (StoreChannel) -> Unit,
    sortOption: StoreSortOption,
    onSelectSort: (StoreSortOption) -> Unit,
    updatableCount: Int,
    checkingUpdates: Boolean,
    onCheckUpdates: () -> Unit,
    onUpdateAll: (() -> Unit)? = null,
    onShowHistory: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(storeTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onShowHistory) {
                Icon(Icons.Outlined.History, contentDescription = "Installation History")
            }
            IconButton(enabled = !checkingUpdates, onClick = onCheckUpdates) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Check for Updates")
            }
        }

        if (updatableCount > 0 && onUpdateAll != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "$updatableCount update(s) ready",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = onUpdateAll,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("Update All")
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = { Text("Search $storeTitle...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                AssistChip(
                    onClick = { sortMenuExpanded = true },
                    label = { Text("Sort: ${sortOption.label}") }
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    StoreSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                onSelectSort(option)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }

            StoreChannel.entries.forEach { ch ->
                FilterChip(
                    selected = selectedChannel == ch,
                    onClick = { onSelectChannel(ch) },
                    label = { Text(ch.label) }
                )
            }
        }

        if (categories.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedStoreItemCard(
    item: UnifiedStoreItem,
    progress: Float? = null,
    statusMessage: String? = null,
    errorMessage: String? = null,
    onOpenDetails: () -> Unit,
    onInstallOrUpdate: () -> Unit,
    onUninstall: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        onClick = onOpenDetails,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!item.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (item.installed) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = "Installed",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    val meta = buildList {
                        add(item.developer)
                        item.version?.takeIf { it.isNotBlank() }?.let { add("v$it") }
                        item.sizeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                        if (item.channel != StoreChannel.STABLE && item.channel != StoreChannel.ALL) {
                            add(item.channel.label)
                        }
                    }.joinToString(" · ")
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        item.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1
                    )
                }
            }

            if (item.summary.isNotBlank()) {
                Text(
                    item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val badges = buildList {
                item.compatibility?.takeIf { it.isNotBlank() }?.let { add(it) }
                item.updatedAt?.takeIf { it.isNotBlank() }?.let { add("Updated ${it.take(10)}") }
            }
            if (badges.isNotEmpty()) {
                Text(
                    badges.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(visible = progress != null || !statusMessage.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (onRetry != null) {
                            TextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenDetails,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Details")
                }

                if (item.installed && onUninstall != null) {
                    OutlinedButton(
                        onClick = onUninstall,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Uninstall")
                    }
                }

                if (!item.installed || item.hasUpdate) {
                    FilledTonalButton(
                        onClick = onInstallOrUpdate,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            if (item.hasUpdate) Icons.Outlined.SystemUpdate else Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (item.hasUpdate) "Update" else "Install")
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedStoreDetailSheet(
    item: UnifiedStoreItem,
    onDismiss: () -> Unit,
    onInstallOrUpdate: () -> Unit,
    onReinstall: () -> Unit,
    onUninstallConfirmed: () -> Unit,
    onOpenExternal: () -> Unit
) {
    var confirmUninstall by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!item.bannerUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.bannerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(
                    item.developer,
                    item.version?.let { "v$it" },
                    item.sizeLabel,
                    item.channel.label
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            if (item.summary.isNotBlank()) {
                Text(item.summary, style = MaterialTheme.typography.bodyMedium)
            }
            item.compatibility?.takeIf { it.isNotBlank() }?.let {
                Text("Compatibility: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            item.releaseNotes?.takeIf { it.isNotBlank() }?.let { notes ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Release Notes", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onInstallOrUpdate,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            item.hasUpdate -> "Update Now"
                            item.installed -> "Reinstall"
                            else -> "Install"
                        }
                    )
                }
                if (item.installed) {
                    if (!item.hasUpdate) {
                        OutlinedButton(onClick = onReinstall) { Text("Reinstall") }
                    }
                    OutlinedButton(
                        onClick = { confirmUninstall = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text("Uninstall") }
                }
            }

            if (!item.projectUrl.isNullOrBlank()) {
                TextButton(onClick = onOpenExternal, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.AutoMirrored.outlinedOpenInNewOrFallback(), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open Project Page")
                }
            }
        }
    }

    if (confirmUninstall) {
        AlertDialog(
            onDismissRequest = { confirmUninstall = false },
            title = { Text("Uninstall ${item.title}?") },
            text = { Text("This removes ${item.title} from your device via the selected management backend.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmUninstall = false
                        onUninstallConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Uninstall") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUninstall = false }) { Text("Cancel") }
            }
        )
    }
}

private fun Icons.AutoMirrored.outlinedOpenInNewOrFallback() = Icons.AutoMirrored.Outlined.OpenInNew

@Composable
fun StoreInstallHistorySheet(onDismiss: () -> Unit) {
    var history by remember { mutableStateOf(StoreHistoryStore.load()) }
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Installation History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (history.isNotEmpty()) {
                    TextButton(onClick = {
                        StoreHistoryStore.clear()
                        history = emptyList()
                    }) { Text("Clear") }
                }
            }
            if (history.isEmpty()) {
                Text(
                    "No installations recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        item.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.status.contains("Fail", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    "${item.storeName} · v${item.version} · ${item.backend} · ${fmt.format(Date(item.timestampMs))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
