package moe.shizuku.manager.labs.toolbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.ui.Detail

/**
 * Drop-in Labs host matching newui.zip (Android Toolbox):
 * - "Home" tab: iconic power-strip socket board + Mode cards + Good to start with
 * - "Tools" tab: pill search bar + horizontal category chips + 2-column hex-badge cards
 * - Seamlessly opens OmniShizuku's existing Detail screens when mapped, or the new
 *   unified ToolboxToolDetailScreen for every newly added feature!
 */
@Composable
fun ToolboxLabsHost(
    bottomPadding: Dp,
    onOpenDetail: (Detail) -> Unit,
    onSwitchToClassicLabs: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val shizukuAlive = remember { LabsShellHelper.isShizukuAlive() }

    var subTab by rememberSaveable { mutableStateOf("home") } // "home" | "tools"
    var openedToolId by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewMode by rememberSaveable { mutableStateOf(false) }

    var favorites by remember { mutableStateOf(ToolboxActions.loadFavorites(context)) }
    var activeTools by remember { mutableStateOf(ToolboxActions.loadActiveTools(context)) }
    var modes by remember { mutableStateOf(ToolboxActions.loadModes(context)) }
    var activeModeId by rememberSaveable { mutableStateOf<String?>(null) }

    val openedTool = openedToolId?.let { id -> ToolboxCatalog.allTools.firstOrNull { it.id == id } }

    BackHandler(enabled = showNewMode || openedTool != null || subTab != "home") {
        when {
            showNewMode -> showNewMode = false
            openedTool != null -> openedToolId = null
            subTab != "home" -> subTab = "home"
        }
    }

    fun launchTool(tool: ToolboxTool) {
        if (tool.existingDetail != null) {
            onOpenDetail(tool.existingDetail)
        } else {
            openedToolId = tool.id
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
            .statusBarsPadding(),
    ) {
    when {
        showNewMode -> {
            ToolboxNewModeScreen(
                modes = modes,
                currentActiveToolIds = activeTools,
                onSaveMode = { name, iconName, toolIds ->
                    ToolboxActions.saveCustomMode(context, name, iconName, toolIds)
                    modes = ToolboxActions.loadModes(context)
                },
                onDeleteMode = { modeId ->
                    ToolboxActions.deleteCustomMode(context, modeId)
                    modes = ToolboxActions.loadModes(context)
                    if (activeModeId == modeId) activeModeId = null
                },
                onBack = { showNewMode = false },
            )
        }

        openedTool != null -> {
            ToolboxToolDetailScreen(
                tool = openedTool,
                isActive = openedTool.id in activeTools,
                isFavorite = openedTool.id in favorites,
                onToggleActive = { next ->
                    activeTools = ToolboxActions.setToolActive(context, openedTool.id, next)
                },
                onToggleFavorite = {
                    favorites = ToolboxActions.toggleFavorite(context, openedTool.id)
                },
                onBack = { openedToolId = null },
            )
        }

        else -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ToolboxPalette.BgCanvas),
            ) {
                if (subTab == "home") {
                    ToolboxHomeDashboard(
                        shizukuAlive = shizukuAlive,
                        modes = modes,
                        activeModeId = activeModeId,
                        activeToolIds = activeTools,
                        onToggleMasterSwitch = {
                            if (activeModeId != null || activeTools.isNotEmpty()) {
                                val prev = activeTools.toList()
                                activeModeId = null
                                activeTools = emptySet()
                                moe.shizuku.manager.labs.toolbox.engines.ToolboxOverlayService.stopAll(context)
                                prev.forEach { id ->
                                    ToolboxActions.setToolActive(context, id, false)
                                    Thread { handleToolboxMainToggle(context, id, false) }.start()
                                }
                            } else {
                                val firstMode = modes.firstOrNull()
                                if (firstMode != null) {
                                    activeModeId = firstMode.id
                                    firstMode.toolIds.forEach { id ->
                                        activeTools = ToolboxActions.setToolActive(context, id, true)
                                        Thread { handleToolboxMainToggle(context, id, true) }.start()
                                    }
                                }
                            }
                        },
                        onSelectMode = { mode ->
                            val enabling = activeModeId != mode.id
                            val oldMode = modes.firstOrNull { it.id == activeModeId }
                            oldMode?.toolIds?.forEach { id ->
                                activeTools = ToolboxActions.setToolActive(context, id, false)
                                Thread { handleToolboxMainToggle(context, id, false) }.start()
                            }
                            if (enabling) {
                                activeModeId = mode.id
                                mode.toolIds.forEach { id ->
                                    activeTools = ToolboxActions.setToolActive(context, id, true)
                                    Thread { handleToolboxMainToggle(context, id, true) }.start()
                                }
                            } else {
                                activeModeId = null
                            }
                        },
                        onOpenNewMode = { showNewMode = true },
                        onOpenSearch = { subTab = "tools" },
                        onOpenTool = ::launchTool,
                    )
                } else {
                    ToolboxToolsCatalogView(
                        bottomPadding = bottomPadding,
                        shizukuAlive = shizukuAlive,
                        activeToolIds = activeTools,
                        favoriteIds = favorites,
                        onOpenTool = ::launchTool,
                        onSwitchToClassicLabs = onSwitchToClassicLabs,
                    )
                }

                // Compact floating pill switcher (Home | Tools | Classic) matching newui.zip
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomPadding + 12.dp)
                        .clip(CircleShape)
                        .background(ToolboxPalette.CardSurfaceElevated.copy(alpha = 0.96f))
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolboxNavPill(
                        label = "Home",
                        icon = Icons.Outlined.Home,
                        selected = subTab == "home",
                        onClick = { subTab = "home" },
                    )
                    ToolboxNavPill(
                        label = "Tools",
                        icon = Icons.Outlined.WorkOutline,
                        selected = subTab == "tools",
                        onClick = { subTab = "tools" },
                    )
                    if (onSwitchToClassicLabs != null) {
                        ToolboxNavPill(
                            label = "Classic",
                            icon = Icons.Outlined.Extension,
                            selected = false,
                            onClick = onSwitchToClassicLabs,
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ToolboxNavPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) ToolboxPalette.ActivePillBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/**
 * Exact 2-column Tools Catalog UI from newui.zip (#038, #085, #098).
 */
@Composable
fun ToolboxToolsCatalogView(
    bottomPadding: Dp,
    shizukuAlive: Boolean,
    activeToolIds: Set<String>,
    favoriteIds: Set<String>,
    onOpenTool: (ToolboxTool) -> Unit,
    onSwitchToClassicLabs: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(ToolboxCategory.SCREEN) }

    val totalTools = ToolboxCatalog.allTools.size
    val filteredTools = remember(query, selectedCategory) {
        val q = query.trim().lowercase()
        ToolboxCatalog.allTools.filter { tool ->
            val catOk = q.isNotBlank() || selectedCategory == ToolboxCategory.ALL || tool.category == selectedCategory
            val qOk = q.isBlank() ||
                tool.title.lowercase().contains(q) ||
                tool.subtitle.lowercase().contains(q) ||
                tool.section.lowercase().contains(q)
            catOk && qOk
        }
    }
    val grouped = remember(filteredTools) {
        filteredTools.groupBy { it.section }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 88.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Search Pill
        item(span = { GridItemSpan(2) }) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search $totalTools tools",
                        color = ToolboxPalette.TextMuted,
                        fontSize = 14.sp,
                    )
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = ToolboxPalette.TextSecondary)
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ToolboxPalette.CardSurfaceElevated,
                    unfocusedContainerColor = ToolboxPalette.CardSurface,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = ToolboxPalette.TextPrimary,
                    unfocusedTextColor = ToolboxPalette.TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Horizontal Category Chips
        item(span = { GridItemSpan(2) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolboxCategory.entries.forEach { cat ->
                    val selected = cat == selectedCategory && query.isBlank()
                    Surface(
                        color = if (selected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface,
                        shape = CircleShape,
                        modifier = Modifier.clickable {
                            query = ""
                            selectedCategory = cat
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                tint = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = cat.label,
                                color = if (selected) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Grouped Sections with 2-column Hex-Badge Cards
        grouped.forEach { (sectionTitle, tools) ->
            item(span = { GridItemSpan(2) }) {
                Text(
                    text = sectionTitle,
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(tools, key = { it.id }) { tool ->
                val isActive = tool.id in activeToolIds
                val isFav = tool.id in favoriteIds
                val needsLock = (tool.permission == PermissionRequirement.SHIZUKU ||
                    tool.permission == PermissionRequirement.SHIZUKU_OR_OVERLAY) && !shizukuAlive
                ToolboxToolGridCard(
                    tool = tool,
                    isActive = isActive,
                    isFavorite = isFav,
                    showLock = needsLock,
                    onClick = { onOpenTool(tool) },
                )
            }
        }
    }
}

@Composable
private fun ToolboxToolGridCard(
    tool: ToolboxTool,
    isActive: Boolean,
    isFavorite: Boolean,
    showLock: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(if (isActive) ToolboxPalette.CardSurfaceElevated else ToolboxPalette.CardSurface)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            HexSocketBadge(
                icon = tool.icon,
                size = 42.dp,
                containerColor = if (isActive) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketStripBg.copy(alpha = 0.6f),
                contentColor = if (isActive) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
            )
            if (showLock) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "Needs permission",
                    tint = ToolboxPalette.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
            } else if (isFavorite) {
                Icon(
                    imageVector = Icons.Outlined.Star,
                    contentDescription = "Favorite",
                    tint = ToolboxPalette.AmberTint,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = tool.title,
            color = ToolboxPalette.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = tool.subtitle,
            color = ToolboxPalette.TextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
