package moe.shizuku.manager.plusfeatures

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.shizuku.manager.BuildConfig
import moe.shizuku.manager.module.update.GitHubRelease
import moe.shizuku.manager.module.update.SheveryUpdateChecker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)\]\([^)]+\)""")
private val BULLET_PREFIX_REGEX = Regex("""^\s*(?:[-*+•]|\d+[.)])\s+""")
private val HEADING_PREFIX_REGEX = Regex("""^\s*#{1,6}\s+""")
private val FULL_CHANGELOG_LINE_REGEX = Regex("""^\*\*Full Changelog\*\*:""", RegexOption.IGNORE_CASE)

/**
 * Parses a real GitHub Release body (Markdown) into categorized [ChangelogItem] rows
 * without dropping release lines.
 */
internal fun parseReleaseNotesToItems(body: String?): List<ChangelogItem> {
    if (body.isNullOrBlank()) {
        return listOf(ChangelogItem(ChangelogCategory.FEATURES, "No release notes provided on GitHub."))
    }
    val items = mutableListOf<ChangelogItem>()
    var activeSectionCategory: ChangelogCategory? = null

    body.lineSequence().forEach { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || trimmed == "---" || trimmed == "***") return@forEach
        if (FULL_CHANGELOG_LINE_REGEX.containsMatchIn(trimmed)) return@forEach

        if (HEADING_PREFIX_REGEX.containsMatchIn(trimmed)) {
            val headingText = trimmed.replace(HEADING_PREFIX_REGEX, "").trim()
            activeSectionCategory = classifyCategory(headingText)
            return@forEach
        }

        val cleaned = trimmed
            .replace(BULLET_PREFIX_REGEX, "")
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .trim()
        if (cleaned.isEmpty()) return@forEach

        val inferredCategory = classifyLineCategory(cleaned) ?: activeSectionCategory ?: ChangelogCategory.FEATURES
        items += ChangelogItem(category = inferredCategory, text = cleaned)
    }

    return if (items.isNotEmpty()) items else listOf(
        ChangelogItem(ChangelogCategory.FEATURES, "See full release notes on GitHub.")
    )
}

private fun classifyCategory(heading: String): ChangelogCategory {
    val lower = heading.lowercase(Locale.US)
    return when {
        lower.contains("fix") || lower.contains("bug") || lower.contains("patch") || lower.contains("hotfix") ->
            ChangelogCategory.FIXES
        lower.contains("ui") || lower.contains("ux") || lower.contains("design") ||
            lower.contains("polish") || lower.contains("theme") || lower.contains("style") ->
            ChangelogCategory.UI
        lower.contains("doc") || lower.contains("readme") || lower.contains("changelog") ||
            lower.contains("wiki") || lower.contains("translation") || lower.contains("l10n") ->
            ChangelogCategory.DOCS
        else -> ChangelogCategory.FEATURES
    }
}

private fun classifyLineCategory(line: String): ChangelogCategory? {
    val lower = line.lowercase(Locale.US)
    return when {
        lower.startsWith("fix") || lower.contains("bug fix") || lower.contains("crash") ||
            lower.contains("resolved") || lower.startsWith("hotfix") -> ChangelogCategory.FIXES
        lower.startsWith("ui") || lower.startsWith("ux") || lower.startsWith("style") ||
            lower.startsWith("design") || lower.contains("material 3") || lower.contains("layout") ->
            ChangelogCategory.UI
        lower.startsWith("docs") || lower.startsWith("doc:") || lower.contains("readme") ||
            lower.contains("documentation") -> ChangelogCategory.DOCS
        lower.startsWith("feat") || lower.startsWith("add") || lower.startsWith("new ") ->
            ChangelogCategory.FEATURES
        else -> null
    }
}

internal fun mapGitHubReleasesToChangelog(
    releases: List<GitHubRelease>,
    installedVersionName: String = BuildConfig.VERSION_NAME
): List<ChangelogRelease> {
    val normalizedInstalled = installedVersionName.trim().removePrefix("v")
    val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val ordered = releases
        .filter { !it.draft }
        .sortedByDescending {
            SheveryUpdateChecker.parseIsoTimestamp(it.publishedAt) ?: 0L
        }

    return ordered.mapIndexed { idx, rel ->
        val publishedMs = SheveryUpdateChecker.parseIsoTimestamp(rel.publishedAt) ?: 0L
        val normalizedTag = rel.tagName.trim().removePrefix("v")
        val isInstalled = normalizedInstalled.isNotEmpty() &&
            (normalizedTag.equals(normalizedInstalled, ignoreCase = true) ||
                rel.tagName.equals(installedVersionName, ignoreCase = true))
        val displayTitle = rel.name?.takeIf { it.isNotBlank() && !it.equals(rel.tagName, ignoreCase = true) }
            ?: if (isInstalled) "Installed version" else rel.tagName

        ChangelogRelease(
            version = rel.tagName,
            title = displayTitle,
            installed = isInstalled,
            preRelease = rel.prerelease,
            timestampOrder = ordered.size - idx,
            items = parseReleaseNotesToItems(rel.body),
            publishedAtMs = publishedMs,
            publishedDateLabel = if (publishedMs > 0L) dateFormatter.format(Date(publishedMs)) else null,
            htmlUrl = rel.htmlUrl,
            isLatest = idx == 0
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WhatsNewSheet(
    releases: List<ChangelogRelease>? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var loadedReleases by remember { mutableStateOf(releases.orEmpty()) }
    var isLoading by remember { mutableStateOf(releases == null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var style by remember { mutableStateOf(OmniPlusPreferences.getChangelogStyle(context)) }
    var sort by remember { mutableStateOf(ChangelogSort.NEWEST_FIRST) }
    var category by remember { mutableStateOf(ChangelogCategory.ALL) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var selectedClassicIndex by remember { mutableIntStateOf(0) }
    var showTour by remember { mutableStateOf(false) }

    fun loadFromGitHub() {
        isLoading = true
        errorMessage = null
        scope.launch {
            val result = SheveryUpdateChecker.getInstance().fetchAllReleases(context, perPage = 30)
            result.fold(
                onSuccess = { ghReleases ->
                    loadedReleases = mapGitHubReleasesToChangelog(ghReleases)
                    selectedClassicIndex = 0
                    isLoading = false
                },
                onFailure = { err ->
                    errorMessage = err.message ?: "Failed to load releases from GitHub"
                    isLoading = false
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        if (releases == null) {
            loadFromGitHub()
        }
    }

    val filtered = remember(loadedReleases, category, sort) {
        OmniPlusValidators.filterAndSortReleases(loadedReleases, category, sort)
    }

    val safeClassicIndex = selectedClassicIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))

    fun openUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.padding(8.dp).size(20.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Column {
                        Text("What's New", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (loadedReleases.isNotEmpty()) "${loadedReleases.size} GitHub releases • v${BuildConfig.VERSION_NAME.removePrefix("v")}" else "Live OmniShizuku changelog",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (releases == null) {
                        IconButton(onClick = { if (!isLoading) loadFromGitHub() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh releases")
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { sortMenuExpanded = true }) {
                            Text(sort.label, maxLines = 1)
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            ChangelogSort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        sort = option
                                        selectedClassicIndex = 0
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChangelogStyle.entries.forEach { option ->
                    val selected = style == option
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                style = option
                                OmniPlusPreferences.setChangelogStyle(context, option)
                            },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(option.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChangelogCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            category = cat
                            selectedClassicIndex = 0
                        },
                        label = { Text(cat.label, maxLines = 1) }
                    )
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                "Loading real releases from GitHub...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                errorMessage != null && loadedReleases.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                errorMessage ?: "Unable to fetch releases",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(onClick = { loadFromGitHub() }) {
                                Text("Retry")
                            }
                        }
                    }
                }

                filtered.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No releases match \"${category.label}\". Try switching to All.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                style == ChangelogStyle.CLASSIC -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filtered.forEachIndexed { idx, rel ->
                            FilterChip(
                                selected = idx == safeClassicIndex,
                                onClick = { selectedClassicIndex = idx },
                                label = { Text(rel.version, maxLines = 1) }
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 480.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        ReleaseCard(
                            rel = filtered[safeClassicIndex],
                            onOpenGitHub = { url -> openUrl(url) }
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 520.dp)
                    ) {
                        itemsIndexed(filtered, key = { idx, it -> "${it.version}_$idx" }) { idx, rel ->
                            val isFirst = idx == 0
                            val isLast = idx == filtered.lastIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                // Continuous vertical rail matching exact card height
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    if (!isFirst) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .height(18.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant)
                                        )
                                    }
                                    if (!isLast) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 18.dp)
                                                .width(2.dp)
                                                .fillMaxHeight()
                                                .background(MaterialTheme.colorScheme.outlineVariant)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 14.dp)
                                            .size(if (rel.installed || rel.isLatest) 12.dp else 9.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    rel.installed -> MaterialTheme.colorScheme.primary
                                                    rel.isLatest -> MaterialTheme.colorScheme.tertiary
                                                    else -> MaterialTheme.colorScheme.outline
                                                }
                                            )
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(bottom = if (isLast) 0.dp else 12.dp)
                                ) {
                                    ReleaseCard(
                                        rel = rel,
                                        onOpenGitHub = { url -> openUrl(url) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(modifier = Modifier.weight(1f), onClick = { showTour = true }) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Feature Tour", maxLines = 1)
                }
                Button(modifier = Modifier.weight(1f), onClick = onDismiss) {
                    Text("Close", maxLines = 1)
                }
            }
        }
    }

    if (showTour) {
        AlertDialog(
            onDismissRequest = { showTour = false },
            title = { Text("Feature Tour") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Startup & behavior: Watchdog, wireless ADB fallback, Binder Shield & local ADB proxy.", style = MaterialTheme.typography.bodySmall)
                    Text("2. Root & compatibility: Crash Fallback (3 crashes), SU Bridge, mocking, cloaking & Device Owner lockdown.", style = MaterialTheme.typography.bodySmall)
                    Text("3. Experimental: Dock styles, Expressive controls, Display/Window tuner & RRO theming bridge.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showTour = false }) { Text("Got it") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReleaseCard(
    rel: ChangelogRelease,
    onOpenGitHub: (String) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = when {
            rel.installed -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            rel.isLatest -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.30f)
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                rel.installed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                    Text(
                        text = rel.version,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (rel.installed) {
                    BadgePill("Installed", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                }
                if (rel.isLatest && !rel.installed) {
                    BadgePill("Latest", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                }
                if (rel.preRelease) {
                    BadgePill("Pre-release", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                }
                rel.publishedDateLabel?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }

            Text(rel.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                rel.items.forEach { item ->
                    val badgeColor = when (item.category) {
                        ChangelogCategory.FEATURES -> MaterialTheme.colorScheme.primaryContainer
                        ChangelogCategory.FIXES -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        ChangelogCategory.UI -> MaterialTheme.colorScheme.tertiaryContainer
                        ChangelogCategory.DOCS -> MaterialTheme.colorScheme.secondaryContainer
                        ChangelogCategory.ALL -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor,
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            Text(
                                text = when (item.category) {
                                    ChangelogCategory.FEATURES -> "NEW"
                                    ChangelogCategory.FIXES -> "FIX"
                                    ChangelogCategory.UI -> "UI"
                                    ChangelogCategory.DOCS -> "DOC"
                                    ChangelogCategory.ALL -> "•"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            rel.htmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                TextButton(
                    onClick = { onOpenGitHub(url) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("View on GitHub", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(shape = CircleShape, color = containerColor) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
