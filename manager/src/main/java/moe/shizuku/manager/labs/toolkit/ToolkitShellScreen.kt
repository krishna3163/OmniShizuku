package moe.shizuku.manager.labs.toolkit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.shizuku.manager.ui.compose.GlassPillDefaults
import moe.shizuku.manager.ui.compose.GlassPillSurface
import moe.shizuku.manager.ui.compose.SlidingPillTabBar

/**
 * Clean-room Phase 1 shell for the OmniShizuku Labs Toolkit.
 * Uses Material 3 Expressive surfaces, [GlassPillSurface], [SlidingPillTabBar],
 * and [ModalBottomSheet] details/consent matching existing Labs modules.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolkitShellScreen(
    onBack: () -> Unit,
    initialCategory: ToolkitCategory = ToolkitCategory.ALL,
    onOpenLabsStore: (() -> Unit)? = null,
    onLaunchTool: (ToolkitToolSpec) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember(context) { ToolkitPreferences(context) }
    val initState by ToolkitHostInitializer.state.collectAsState()

    val categories = remember { ToolkitCategory.entries }
    val initialTabIndex = remember(initialCategory) {
        categories.indexOf(initialCategory).takeIf { it >= 0 } ?: 0
    }

    var consentAccepted by remember { mutableStateOf(preferences.hasAcceptedCurrentConsent()) }
    var showConsentSheet by rememberSaveable { mutableStateOf(false) }
    var selectedTabIndex by rememberSaveable(initialTabIndex) { mutableIntStateOf(initialTabIndex) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pinnedIds by remember { mutableStateOf(preferences.pinnedToolIds()) }
    var selectedTool by remember { mutableStateOf<ToolkitToolSpec?>(null) }
    var pendingLaunchTool by remember { mutableStateOf<ToolkitToolSpec?>(null) }

    val activeCategory = categories.getOrElse(selectedTabIndex) { ToolkitCategory.ALL }
    val visibleTools = remember(activeCategory, searchQuery, pinnedIds) {
        ToolkitCatalog.filter(activeCategory, searchQuery)
            .sortedByDescending { it.id in pinnedIds }
    }

    LaunchedEffect(Unit) {
        ToolkitHostInitializer.ensureInitialized()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Labs Toolkit",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Clean-room hardware & network suite",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (onOpenLabsStore != null) {
                        IconButton(onClick = onOpenLabsStore) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = "Open Labs Store"
                            )
                        }
                    }
                    IconButton(onClick = { showConsentSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Responsible-use notice"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "status_banner") {
                ToolkitStatusBanner(
                    initState = initState,
                    consentAccepted = consentAccepted,
                    onReviewConsent = { showConsentSheet = true }
                )
            }

            item(key = "search_field") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    placeholder = { Text("Search toolkit modules") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    }
                )
            }

            item(key = "category_tabs") {
                SlidingPillTabBar(
                    tabs = categories.map { it.label },
                    selectedIndex = selectedTabIndex,
                    onTabSelected = { selectedTabIndex = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }

            if (visibleTools.isEmpty()) {
                item(key = "empty_state") {
                    GlassPillSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        containerColor = GlassPillDefaults.containerColor()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No matching modules",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Try clearing the search query or switching category tabs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(items = visibleTools, key = { it.id }) { tool ->
                    ToolkitModuleCard(
                        tool = tool,
                        isPinned = tool.id in pinnedIds,
                        onPinToggle = { pinnedIds = preferences.togglePinnedTool(tool.id) },
                        onClick = { selectedTool = tool }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    selectedTool?.let { tool ->
        ToolkitDetailSheet(
            tool = tool,
            isPinned = tool.id in pinnedIds,
            onTogglePin = { pinnedIds = preferences.togglePinnedTool(tool.id) },
            onLaunch = {
                selectedTool = null
                if (tool.requiresConsent && !consentAccepted) {
                    pendingLaunchTool = tool
                    showConsentSheet = true
                } else {
                    onLaunchTool(tool)
                }
            },
            onDismiss = { selectedTool = null }
        )
    }

    if (showConsentSheet) {
        ToolkitConsentSheet(
            onAccept = {
                preferences.recordConsentAccepted()
                consentAccepted = true
                showConsentSheet = false
                pendingLaunchTool?.let { tool ->
                    pendingLaunchTool = null
                    if (tool.isLaunchable) {
                        onLaunchTool(tool)
                    }
                }
            },
            onDecline = {
                pendingLaunchTool = null
                showConsentSheet = false
            },
            onDismiss = {
                pendingLaunchTool = null
                showConsentSheet = false
            }
        )
    }
}

@Composable
private fun ToolkitStatusBanner(
    initState: ToolkitInitState,
    consentAccepted: Boolean,
    onReviewConsent: () -> Unit
) {
    val isFailed = initState is ToolkitInitState.Failed
    val headline = when (initState) {
        is ToolkitInitState.Ready -> "${initState.registeredToolCount} modules indexed"
        is ToolkitInitState.Failed -> "Host init issue"
        ToolkitInitState.Initializing -> "Initializing host shell..."
        ToolkitInitState.Uninitialized -> "Preparing Labs Toolkit..."
    }
    val subtitle = when (initState) {
        is ToolkitInitState.Ready ->
            if (consentAccepted) "Consent active · Clean-room Phase 1 shell ready"
            else "Review responsible-use notice before running tools"
        is ToolkitInitState.Failed -> initState.reason
        else -> "Checking local module catalog"
    }

    GlassPillSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onReviewConsent),
        shape = RoundedCornerShape(22.dp),
        containerColor = if (isFailed) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            GlassPillDefaults.containerColor()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isFailed) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isFailed) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ToolkitModuleCard(
    tool: ToolkitToolSpec,
    isPinned: Boolean,
    onPinToggle: () -> Unit,
    onClick: () -> Unit
) {
    GlassPillSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        containerColor = GlassPillDefaults.containerColor()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassPillSurface(
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tool.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = tool.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onPinToggle) {
                Icon(
                    imageVector = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isPinned) "Unpin module" else "Pin module",
                    tint = if (isPinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolkitDetailSheet(
    tool: ToolkitToolSpec,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onLaunch: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassPillSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tool.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = tool.category.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (isPinned) "Unpin" else "Pin"
                    )
                }
            }

            Text(
                text = tool.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip(
                    onClick = {},
                    label = { Text(tool.status.label) }
                )
                SuggestionChip(
                    onClick = {},
                    label = { Text(tool.privilege.badgeLabel) }
                )
                SuggestionChip(
                    onClick = {},
                    label = { Text(tool.hardware.label) }
                )
            }

            tool.safetyNote?.let { note ->
                GlassPillSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = GlassPillDefaults.containerColor()
                ) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onLaunch,
                enabled = tool.isLaunchable,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = if (tool.isLaunchable) {
                        "Open module"
                    } else {
                        "Scheduled for ${tool.status.label}"
                    }
                )
            }
        }
    }
}
