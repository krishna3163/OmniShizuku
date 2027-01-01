package moe.shizuku.manager.labs.toolbox

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Iconic Home Socket Board / Power Strip UI from newui.zip (Android Toolbox #168-#178).
 * Features the physical orange/dark I/O toggle switch, 4+ hexagonal sockets, curved
 * animated plug-in cords down to Mode cards, "+ New mode" creator, and "Good to start with".
 */
@Composable
fun ToolboxHomeDashboard(
    shizukuAlive: Boolean,
    modes: List<ToolboxMode>,
    activeModeId: String?,
    activeToolIds: Set<String>,
    onToggleMasterSwitch: () -> Unit,
    onSelectMode: (ToolboxMode) -> Unit,
    onOpenNewMode: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTool: (ToolboxTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeMode = modes.firstOrNull { it.id == activeModeId }
    val pluggedTools = remember(activeMode, activeToolIds) {
        val ids = activeMode?.toolIds ?: activeToolIds.toList()
        ids.mapNotNull { id -> ToolboxCatalog.allTools.firstOrNull { it.id == id } }.take(4)
    }
    val hasActivePlugs = pluggedTools.isNotEmpty()
    val cordProgress by animateFloatAsState(
        targetValue = if (hasActivePlugs) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "cordProgress",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        // Header: Title + Shizuku pill + Search button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OmniShizuku",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 28.sp,
                )
                Text(
                    text = "Labs Toolbox",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 28.sp,
                )
            }
            Surface(
                color = ToolboxPalette.CardSurfaceElevated,
                shape = CircleShape,
            ) {
                Text(
                    text = if (shizukuAlive) "Shizuku on" else "Shizuku off",
                    color = if (shizukuAlive) Color(0xFFD9F99D) else ToolboxPalette.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(ToolboxPalette.CardSurfaceElevated)
                    .clickable(onClick = onOpenSearch),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = "Search tools", tint = ToolboxPalette.TextPrimary, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        // Socket labels above strip when plugged in
        if (hasActivePlugs) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 58.dp, end = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                pluggedTools.forEach { t ->
                    Text(
                        text = t.title.split(" ").take(2).joinToString(" "),
                        color = ToolboxPalette.TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Physical Power Strip / Socket Board
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(36.dp))
                    .background(ToolboxPalette.SocketStripBg)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Iconic Orange / Charcoal rocker power switch
                Column(
                    modifier = Modifier
                        .width(34.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (hasActivePlugs) ToolboxPalette.SwitchOrange else ToolboxPalette.SwitchOff)
                        .clickable(onClick = onToggleMasterSwitch)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("I", color = Color.White.copy(alpha = if (hasActivePlugs) 1f else 0.5f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("O", color = Color.White.copy(alpha = if (hasActivePlugs) 0.8f else 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // 4 Hexagonal sockets
                for (i in 0 until 4) {
                    val tool = pluggedTools.getOrNull(i)
                    HexSocketBadge(
                        icon = tool?.icon,
                        size = 54.dp,
                        containerColor = when {
                            tool == null -> ToolboxPalette.SocketHoleDark
                            i % 3 == 2 -> ToolboxPalette.PlugActiveBlueGrey
                            else -> ToolboxPalette.PlugActiveLight
                        },
                        contentColor = when {
                            tool == null -> ToolboxPalette.TextMuted
                            i % 3 == 2 -> Color.White
                            else -> ToolboxPalette.ActivePillText
                        },
                        showSocketPins = tool == null,
                        modifier = Modifier.clickable {
                            if (tool != null) onOpenTool(tool) else onOpenNewMode()
                        },
                    )
                }
            }
        }

        // Curved animated plug-in cords connecting sockets down to Mode row
        if (cordProgress > 0.02f) {
            val cordColor = ToolboxPalette.CordColor
            val cordDimColor = ToolboxPalette.CordDimColor
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((34f * cordProgress).dp),
            ) {
                val startBaseX = size.width * 0.25f
                val step = size.width * 0.20f
                val targetX = size.width * 0.44f
                pluggedTools.forEachIndexed { idx, _ ->
                    val sx = startBaseX + idx * step
                    val path = Path().apply {
                        moveTo(sx, 0f)
                        cubicTo(sx, size.height * 0.55f, targetX + (idx - 1) * 18f, size.height * 0.45f, targetX + (idx - 1) * 24f, size.height)
                    }
                    drawPath(
                        path = path,
                        color = if (idx % 3 == 2) cordDimColor else cordColor,
                        style = Stroke(width = 7f, cap = StrokeCap.Round),
                    )
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tap a socket to plug something in",
                color = ToolboxPalette.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(12.dp))
        }

        // Horizontal Mode Cards Row (+ New mode)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            modes.forEach { mode ->
                val isSelected = mode.id == activeModeId
                Column(
                    modifier = Modifier
                        .width(126.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface)
                        .clickable { onSelectMode(mode) }
                        .padding(14.dp),
                ) {
                    Icon(
                        imageVector = mode.icon,
                        contentDescription = null,
                        tint = if (isSelected) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = mode.name,
                        color = if (isSelected) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isSelected) "On" else "${mode.toolIds.size} tools",
                        color = if (isSelected) ToolboxPalette.ActivePillText.copy(alpha = 0.72f) else ToolboxPalette.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .width(114.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable(onClick = onOpenNewMode)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.height(6.dp))
                Icon(Icons.Outlined.Add, contentDescription = "New mode", tint = ToolboxPalette.TextPrimary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(6.dp))
                Text("New mode", color = ToolboxPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "Good to start with",
            color = ToolboxPalette.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))

        // Full-width hero starter card: Red lamp
        val redLamp = ToolboxCatalog.allTools.first { it.id == "red_lamp" }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(ToolboxPalette.CardSurface)
                .clickable { onOpenTool(redLamp) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
            ) {
                BeachPreviewCanvas(tint = Color(0xBB8A0C0C))
            }
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HexSocketBadge(icon = Icons.Outlined.Bedtime, size = 40.dp, containerColor = ToolboxPalette.SocketStripBg)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Red lamp", color = ToolboxPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Only red light, for eyes used to the dark", color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 2-column starter cards: Pixel dots + Refresh rate
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val pixelDots = ToolboxCatalog.allTools.first { it.id == "pixel_dots" }
            val refreshRate = ToolboxCatalog.allTools.first { it.id == "refresh_rate" }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable { onOpenTool(pixelDots) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                ) {
                    BeachPreviewCanvas(checkerboard = true)
                    HexSocketBadge(
                        icon = Icons.Outlined.GridOn,
                        size = 38.dp,
                        containerColor = ToolboxPalette.SocketStripBg,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                    )
                }
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Pixel dots", color = ToolboxPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Rests part of an OLED screen", color = ToolboxPalette.TextSecondary, fontSize = 11.sp, maxLines = 2)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable { onOpenTool(refreshRate) }
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    HexSocketBadge(icon = Icons.Outlined.Speed, size = 38.dp, containerColor = ToolboxPalette.SocketStripBg)
                    Text("90", color = ToolboxPalette.ActivePillBg, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                }
                Text("Refresh rate", color = ToolboxPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Cap it, lock it, or watch it move", color = ToolboxPalette.TextSecondary, fontSize = 11.sp, maxLines = 2)
            }
        }

        Spacer(Modifier.height(100.dp))
    }
}

/**
 * "New mode" editor screen modeled directly after newui.zip #178.
 */
@Composable
fun ToolboxNewModeScreen(
    modes: List<ToolboxMode>,
    currentActiveToolIds: Set<String>,
    onSaveMode: (name: String, iconName: String, toolIds: List<String>) -> Unit,
    onDeleteMode: (String) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var selectedIcon by remember { mutableStateOf("star") }
    val picked = remember {
        mutableStateListOf<String>().apply {
            addAll(currentActiveToolIds.ifEmpty { listOf("red_lamp", "no_popups") })
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ToolboxPalette.BgCanvas)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = ToolboxPalette.TextPrimary)
        }
        Text("New mode", color = ToolboxPalette.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text("It will remember these tools and how they're set now.", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))

        // Active tool chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            picked.forEach { tid ->
                val title = ToolboxCatalog.allTools.firstOrNull { it.id == tid }?.title ?: tid
                Surface(
                    color = ToolboxPalette.CardSurfaceElevated,
                    shape = CircleShape,
                    modifier = Modifier.clickable { picked.remove(tid) },
                ) {
                    Text(title, color = ToolboxPalette.TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text("Name", color = ToolboxPalette.TextMuted) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ToolboxPalette.CardSurface,
                unfocusedContainerColor = ToolboxPalette.CardSurface,
                focusedBorderColor = ToolboxPalette.ActivePillBg,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = ToolboxPalette.TextPrimary,
                unfocusedTextColor = ToolboxPalette.TextPrimary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        // Icon chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolboxModeIcons.forEach { (key, icon) ->
                val sel = key == selectedIcon
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (sel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated)
                        .clickable { selectedIcon = key },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = key, tint = if (sel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (name.isNotBlank() && picked.isNotEmpty()) {
                    onSaveMode(name, selectedIcon, picked.toList())
                    name = ""
                    onBack()
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
        ) {
            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Save mode", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(22.dp))
        Text("Your modes", color = ToolboxPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        modes.forEach { mode ->
            val desc = mode.toolIds.mapNotNull { id -> ToolboxCatalog.allTools.firstOrNull { it.id == id }?.title }.joinToString(", ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(mode.icon, contentDescription = null, tint = ToolboxPalette.TextPrimary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.name, color = ToolboxPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(desc, color = ToolboxPalette.TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (!mode.isBuiltIn) {
                    IconButton(onClick = { onDeleteMode(mode.id) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete mode", tint = ToolboxPalette.TextSecondary)
                    }
                }
            }
        }
        Spacer(Modifier.height(36.dp))
    }
}
