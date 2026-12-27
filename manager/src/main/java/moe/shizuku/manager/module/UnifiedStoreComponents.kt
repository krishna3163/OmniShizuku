@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package moe.shizuku.manager.module

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import moe.shizuku.manager.ui.component.cardOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton
import moe.shizuku.manager.ui.components.communication.OmniLinearProgress
import moe.shizuku.manager.module.ui.FullScreenImageViewer
import moe.shizuku.manager.module.ui.ImageViewerState
import moe.shizuku.manager.module.ui.ScreenshotGallery
import moe.shizuku.manager.ui.compose.BounceDefaults
import moe.shizuku.manager.ui.compose.BouncyAssistChip
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillFilterChipRow
import moe.shizuku.manager.ui.compose.SlidingPillMotion
import moe.shizuku.manager.ui.compose.bounceScale
import moe.shizuku.manager.ui.compose.rememberReducedMotionEnabled
import moe.shizuku.manager.ui.theme.OmniDesignTokens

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
    val screenshotUrls: List<String> = emptyList(),
    val projectUrl: String? = null,
    val downloadUrl: String? = null,
    val channel: StoreChannel = StoreChannel.STABLE,
    val installed: Boolean = false,
    val installedVersion: String? = null,
    val hasUpdate: Boolean = false,
    val popularityScore: Int = 0
)

private val SCRIPT_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
}
private val STYLE_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
}
private val BR_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE) }
private val BLOCK_CLOSE_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""</(?:p|div|h[1-6]|li|tr|blockquote)>""", RegexOption.IGNORE_CASE)
}
private val HTML_TAG_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""<[^>]+>""") }
private val MD_LINKED_BADGE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""\[!\[[^\]]*]\([^)]*\)]\([^)]*\)""")
}
private val MD_IMAGE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""!\[[^\]]*]\([^)]*\)""") }
private val MD_LINK_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""\[([^\]]+)]\([^)]+\)""") }
private val MD_HEADING_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""^#{1,6}\s*""", RegexOption.MULTILINE)
}
private val MD_BOLD_STAR_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""\*\*([^*]+)\*\*""") }
private val MD_BOLD_UNDER_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""__([^_]+)__""") }
private val MD_CODE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""`([^`]+)`""") }
private val MD_TABLE_SEP_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""^[-:| ]{3,}$""") }
private val MD_FILENAME_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) {
    Regex("""^[\w.-]+\.md$""", RegexOption.IGNORE_CASE)
}
private val MULTI_SPACE_REGEX by lazy(LazyThreadSafetyMode.PUBLICATION) { Regex("""[ \t]{2,}""") }

/**
 * Cleans HTML tags, markdown badge clutter, breadcrumb trails ("Home > ..."), and ad labels
 * from store descriptions and README snippets so store cards render clean readable text.
 */
fun sanitizeStoreDescription(raw: String): String {
    if (raw.isBlank()) return ""
    val text = raw
        .replace(SCRIPT_TAG_REGEX, " ")
        .replace(STYLE_TAG_REGEX, " ")
        .replace(BR_TAG_REGEX, "\n")
        .replace(BLOCK_CLOSE_TAG_REGEX, "\n")
        .replace(HTML_TAG_REGEX, " ")
        .replace(MD_LINKED_BADGE_REGEX, "")
        .replace(MD_IMAGE_REGEX, "")
        .replace(MD_LINK_REGEX, "$1")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace(MD_HEADING_REGEX, "")
        .replace(MD_BOLD_STAR_REGEX, "$1")
        .replace(MD_BOLD_UNDER_REGEX, "$1")
        .replace(MD_CODE_REGEX, "$1")

    val filteredLines = text.lineSequence()
        .map { it.trim() }
        .filterNot { line ->
            line.isBlank() ||
                line.equals("Advertisement", ignoreCase = true) ||
                line.startsWith("Home >", ignoreCase = true) ||
                line.startsWith("|") ||
                MD_TABLE_SEP_REGEX.matches(line) ||
                MD_FILENAME_REGEX.matches(line)
        }
        .toList()
    return filteredLines.joinToString("\n\n").replace(MULTI_SPACE_REGEX, " ").trim()
}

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

data class StorePillPalette(
    val categoryBg: Color,
    val categoryFg: Color,
    val langBg: Color,
    val langFg: Color,
    val starBg: Color,
    val starFg: Color,
    val dateBg: Color,
    val dateFg: Color
)

@Composable
fun rememberStorePillPalette(): StorePillPalette {
    val scheme = MaterialTheme.colorScheme
    val semantic = OmniDesignTokens.colors
    return StorePillPalette(
        categoryBg = scheme.surfaceContainerHigh,
        categoryFg = scheme.onSurfaceVariant,
        langBg = scheme.secondaryContainer,
        langFg = scheme.onSecondaryContainer,
        starBg = semantic.warningContainer,
        starFg = semantic.onWarningContainer,
        dateBg = scheme.tertiaryContainer,
        dateFg = scheme.onTertiaryContainer
    )
}

@Composable
fun StoreMetadataPill(
    text: String,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val animatedContainer by animateColorAsState(
        targetValue = containerColor.copy(alpha = 0.72f),
        animationSpec = tween(SlidingPillMotion.STANDARD_DURATION_MS),
        label = "storePillContainer"
    )
    val animatedContent by animateColorAsState(
        targetValue = contentColor,
        animationSpec = tween(SlidingPillMotion.STANDARD_DURATION_MS),
        label = "storePillContent"
    )
    val sheenBrush = GlassPillDefaults.glassSheenBrush()
    val reducedMotion = rememberReducedMotionEnabled()
    val pillModifier = modifier.animateContentSize(
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = SlidingPillMotion.SPRING_DAMPING,
                stiffness = SlidingPillMotion.SPRING_STIFFNESS
            )
        }
    )
    val pillContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .background(sheenBrush)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedContent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = animatedContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = pillModifier.bounceScale(interactionSource, pressedScale = BounceDefaults.PillPressedScale),
            shape = CircleShape,
            color = animatedContainer,
            border = BorderStroke(1.dp, animatedContent.copy(alpha = 0.25f)),
            content = pillContent
        )
    } else {
        Surface(
            modifier = pillModifier,
            shape = CircleShape,
            color = animatedContainer,
            border = BorderStroke(1.dp, animatedContent.copy(alpha = 0.25f)),
            content = pillContent
        )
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (updatableCount > 0 && onUpdateAll != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "$updatableCount update(s) ready",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                    val updateAllInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onUpdateAll,
                        interactionSource = updateAllInteraction,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .bounceScale(updateAllInteraction, pressedScale = BounceDefaults.PillPressedScale)
                    ) {
                        Text("Update All")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = {
                    Text(
                        "Search $storeTitle...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                IconButton(
                    onClick = onShowHistory,
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = "Installation History")
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                IconButton(
                    enabled = !checkingUpdates,
                    onClick = onCheckUpdates,
                    modifier = Modifier.size(46.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Check for Updates")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                BouncyAssistChip(
                    onClick = { sortMenuExpanded = true },
                    shape = CircleShape,
                    label = { Text(sortOption.label, maxLines = 1) }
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

            val channels = StoreChannel.entries
            SlidingPillFilterChipRow(
                chips = channels.map { it.label },
                selectedIndex = channels.indexOf(selectedChannel).coerceAtLeast(0),
                onChipSelected = { idx -> onSelectChannel(channels[idx]) },
                scrollable = true,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f)
            )
        }

        if (categories.size > 1) {
            SlidingPillFilterChipRow(
                chips = categories,
                selectedIndex = categories.indexOf(selectedCategory).coerceAtLeast(0),
                onChipSelected = { idx -> onSelectCategory(categories[idx]) },
                scrollable = true,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.fillMaxWidth()
            )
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
    val palette = rememberStorePillPalette()
    var isFavorite by remember(item.id) { mutableStateOf(false) }

    Card(
        onClick = onOpenDetails,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .cardOutline()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = item.title.trim().firstOrNull()?.uppercase() ?: "M",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.titleMedium,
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
                    Text(
                        item.developer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { isFavorite = !isFavorite }) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = null,
                        tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (item.summary.isNotBlank()) {
                Text(
                    item.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StoreMetadataPill(
                    text = item.category.ifBlank { "Module" },
                    icon = Icons.Rounded.Category,
                    containerColor = palette.categoryBg,
                    contentColor = palette.categoryFg,
                    modifier = Modifier.weight(1f)
                )
                StoreMetadataPill(
                    text = item.compatibility?.takeIf { it.isNotBlank() } ?: item.channel.label,
                    icon = Icons.Rounded.Code,
                    containerColor = palette.langBg,
                    contentColor = palette.langFg,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val versionOrScore = item.version?.takeIf { it.isNotBlank() }?.let { "v$it" }
                    ?: "${item.popularityScore} score"
                StoreMetadataPill(
                    text = versionOrScore,
                    icon = Icons.Rounded.Star,
                    containerColor = palette.starBg,
                    contentColor = palette.starFg,
                    modifier = Modifier.weight(1f)
                )
                val dateOrSize = item.updatedAt?.take(10)?.takeIf { it.isNotBlank() }?.let { "Updated $it" }
                    ?: item.sizeLabel?.takeIf { it.isNotBlank() }
                    ?: "Verified"
                StoreMetadataPill(
                    text = dateOrSize,
                    icon = Icons.Rounded.DateRange,
                    containerColor = palette.dateBg,
                    contentColor = palette.dateFg,
                    modifier = Modifier.weight(1f)
                )
            }

            val releaseLine = buildList {
                item.version?.takeIf { it.isNotBlank() }?.let { add("Release v$it") }
                item.downloadUrl?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.let { add(it) }
                    ?: item.sizeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (releaseLine.isNotBlank()) {
                Text(
                    text = releaseLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
                        OmniLinearProgress(progress = progress.coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OmniLinearProgress(progress = null, modifier = Modifier.fillMaxWidth())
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
                            OmniTextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.installed || item.hasUpdate) {
                    val installInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onInstallOrUpdate,
                        interactionSource = installInteraction,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .bounceScale(installInteraction, pressedScale = BounceDefaults.ButtonPressedScale)
                    ) {
                        Icon(
                            if (item.hasUpdate) Icons.Filled.SystemUpdate else Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (item.hasUpdate) "Update" else "Install",
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else if (onUninstall != null) {
                    OmniOutlinedButton(
                        onClick = onUninstall,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Uninstall",
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OmniTonalButton(
                    onClick = onOpenDetails,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Details",
                        modifier = Modifier.padding(start = 6.dp),
                        maxLines = 1,
                        style = MaterialTheme.typography.labelLarge
                    )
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
    var expandSummary by remember { mutableStateOf(false) }
    var imageViewerState by remember { mutableStateOf<ImageViewerState?>(null) }
    val cleanSummary = remember(item.summary) { sanitizeStoreDescription(item.summary) }
    val photos = remember(item.screenshotUrls, item.bannerUrl) {
        (item.screenshotUrls + listOfNotNull(item.bannerUrl))
            .map { it.trim() }
            .filter { it.startsWith("http", ignoreCase = true) && !it.contains("shields.io", ignoreCase = true) }
            .distinct()
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // App / Module Header (skip icon box when no photo exists)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!item.iconUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.iconUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull(item.developer.takeIf { it.isNotBlank() }, item.version?.let { "v$it" })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Full-width Primary CTA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ctaInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onInstallOrUpdate,
                    interactionSource = ctaInteraction,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .bounceScale(ctaInteraction, pressedScale = BounceDefaults.ButtonPressedScale)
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
                        OmniTonalButton(
                            onClick = onReinstall,
                        ) { Text("Reinstall") }
                    }
                    OmniOutlinedButton(
                        onClick = { confirmUninstall = true },
                    ) { Text("Uninstall") }
                }
            }

            // Metadata chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOfNotNull(
                    item.category.takeIf { it.isNotBlank() },
                    item.channel.label,
                    item.updatedAt?.take(10)?.takeIf { it.isNotBlank() }
                ).forEach { badge ->
                    GlassPillSurface {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 3/4 Column Stats Bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    @Composable
                    fun StatCol(value: String, label: String) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    StatCol(item.version?.takeIf { it.isNotBlank() }?.let { "v$it" } ?: "Latest", "Version")
                    StatCol(item.sizeLabel?.takeIf { it.isNotBlank() } ?: "—", "Size")
                    StatCol(if (item.installed) "Installed" else "Available", "Status")
                }
            }

            if (cleanSummary.isNotBlank()) {
                Surface(
                    onClick = { expandSummary = !expandSummary },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("About this app", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            cleanSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expandSummary) Int.MAX_VALUE else 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item.compatibility?.takeIf { it.isNotBlank() }?.let {
                Text("Compatibility: $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }

            item.releaseNotes?.let { notesRaw -> remember(notesRaw) { sanitizeStoreDescription(notesRaw) } }?.takeIf { it.isNotBlank() }?.let { notes ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Changelog", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Skip screenshots completely if no photos exist
            if (photos.isNotEmpty()) {
                ScreenshotGallery(
                    images = photos,
                    itemWidth = 156.dp,
                    itemHeight = 260.dp,
                    onImageClick = { idx ->
                        imageViewerState = ImageViewerState(images = photos, initialIndex = idx)
                    }
                )
            }
            imageViewerState?.let { viewerState ->
                FullScreenImageViewer(
                    state = viewerState,
                    onDismiss = { imageViewerState = null }
                )
            }

            if (!item.projectUrl.isNullOrBlank()) {
                OmniOutlinedButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.outlinedOpenInNewOrFallback(), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View source & release page")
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
                OmniTextButton(onClick = { confirmUninstall = false }) { Text("Cancel") }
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
                    OmniTextButton(onClick = {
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
