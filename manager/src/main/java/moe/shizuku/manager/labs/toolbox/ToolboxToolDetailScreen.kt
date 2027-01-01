package moe.shizuku.manager.labs.toolbox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.shizuku.manager.labs.common.LabsShellHelper
import moe.shizuku.manager.labs.toolbox.display.ToolboxDisplayController
import moe.shizuku.manager.labs.toolbox.engines.ToolboxAppsEngine
import moe.shizuku.manager.labs.toolbox.engines.ToolboxAudioLightEngine
import moe.shizuku.manager.labs.toolbox.engines.ToolboxAutomateEverydayEngine
import moe.shizuku.manager.labs.toolbox.engines.ToolboxOverlayService
import moe.shizuku.manager.labs.toolbox.engines.ToolboxPowerNetworkEngine
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Exact unified Tool Detail screen modeled after newui.zip (Android Toolbox):
 * Top bar (Back, QS Tile, Star) -> Hero Socket/Preview Card -> Title & Subtitle ->
 * Permission Pill -> Off/On Switch -> Interactive Controls -> Tip -> Expandable "How it works".
 */
@Composable
fun ToolboxToolDetailScreen(
    tool: ToolboxTool,
    isActive: Boolean,
    isFavorite: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onRequestShizuku: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasShizuku = remember { LabsShellHelper.hasShizukuPermission() }
    var fullScreenActive by remember(tool.id) { mutableStateOf(false) }

    if (fullScreenActive) {
        when (tool.id) {
            "screen_lab" -> {
                ScreenLabFullScreenTest(testId = "dead_pixels", onClose = { fullScreenActive = false })
                return
            }
            "ruler" -> {
                CalibratedRulerOverlay(onClose = { fullScreenActive = false })
                return
            }
            "night_clock" -> {
                NightClockFullScreen(onClose = { fullScreenActive = false })
                return
            }
            "screen_lamp" -> {
                ScreenLampFullScreen(onClose = { fullScreenActive = false })
                return
            }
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
        // Minimal top bar: Back, Tile pin icon, Favorite star
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = ToolboxPalette.TextPrimary)
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    Toast.makeText(context, "Quick Settings tile available for ${tool.title}", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Outlined.GridView, contentDescription = "Quick tile", tint = ToolboxPalette.TextSecondary)
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) ToolboxPalette.AmberTint else ToolboxPalette.TextSecondary,
                )
            }
        }

        // Hero Preview Card (Socket illustration or live beach/filter preview)
        ToolboxHeroGraphic(tool = tool, isActive = isActive)

        Spacer(Modifier.height(18.dp))
        Text(
            text = tool.title,
            color = ToolboxPalette.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = tool.subtitle,
            color = ToolboxPalette.TextSecondary,
            fontSize = 14.sp,
        )

        // Permission Banner when required
        val bannerText = when (tool.permission) {
            PermissionRequirement.SHIZUKU -> if (!hasShizuku) "Needs Shizuku access to apply this system switch" else null
            PermissionRequirement.SHIZUKU_OR_OVERLAY -> if (!hasShizuku) "Needs Shizuku, or permission to draw over apps" else null
            PermissionRequirement.WRITE_SETTINGS -> "Needs permission to change system settings"
            PermissionRequirement.USAGE_ACCESS -> "Android keeps these numbers behind Usage access"
            PermissionRequirement.NOTIFICATION_LISTENER -> "Needs notification access to read swiped alerts"
            PermissionRequirement.NONE -> null
        }
        if (bannerText != null) {
            Spacer(Modifier.height(14.dp))
            ToolboxPermissionBanner(text = bannerText, onClick = onRequestShizuku)
        }

        Spacer(Modifier.height(16.dp))

        // Main Off / On Card (for toggleable tools)
        if (tool.id !in setOf("connection", "video_formats", "sensors", "server_race", "what_changed", "save_my_setup", "ruler", "level", "metal_finder", "screen_lab")) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .clickable {
                        val next = !isActive
                        if (next && overlayKindFor(tool.id) != null && !Settings.canDrawOverlays(context)) {
                            Toast.makeText(context, "Grant 'Display over other apps' permission, then toggle On", Toast.LENGTH_SHORT).show()
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            return@clickable
                        }
                        onToggleActive(next)
                        scope.launch(Dispatchers.IO) {
                            handleToolboxMainToggle(context, tool.id, next)
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isActive) "On" else "Off",
                    color = ToolboxPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Switch(
                    checked = isActive,
                    onCheckedChange = { next ->
                        if (next && overlayKindFor(tool.id) != null && !Settings.canDrawOverlays(context)) {
                            Toast.makeText(context, "Grant 'Display over other apps' permission, then toggle On", Toast.LENGTH_SHORT).show()
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                            return@Switch
                        }
                        onToggleActive(next)
                        scope.launch(Dispatchers.IO) {
                            handleToolboxMainToggle(context, tool.id, next)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ToolboxPalette.ActivePillText,
                        checkedTrackColor = ToolboxPalette.ActivePillBg,
                        uncheckedThumbColor = ToolboxPalette.TextSecondary,
                        uncheckedTrackColor = ToolboxPalette.SocketHoleDark,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        // Interactive tool-specific controls
        ToolboxSpecificControls(
            tool = tool,
            context = context,
            isActive = isActive,
            onLaunchFullScreen = { fullScreenActive = true },
        )

        if (tool.howItWorks.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            HowItWorksCard(text = tool.howItWorks)
        }

        Spacer(Modifier.height(36.dp))
    }
}

@Composable
private fun ToolboxHeroGraphic(
    tool: ToolboxTool,
    isActive: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                when (tool.heroType) {
                    ToolboxHeroType.RED_LAMP -> Color(0xFF4C0A0A)
                    ToolboxHeroType.SCREEN_LAMP -> Color(0xFFFFD8A8)
                    else -> ToolboxPalette.SocketStripBg.copy(alpha = 0.55f)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (tool.heroType) {
            ToolboxHeroType.RED_LAMP, ToolboxHeroType.EXTRA_DIM, ToolboxHeroType.COLOR_LENS, ToolboxHeroType.PIXEL_DOTS, ToolboxHeroType.COLOR_BARS -> {
                BeachPreviewCanvas(
                    tint = when (tool.heroType) {
                        ToolboxHeroType.RED_LAMP -> Color(0xBB8A0C0C)
                        ToolboxHeroType.EXTRA_DIM -> Color(0x99000000)
                        ToolboxHeroType.COLOR_LENS -> Color(0x55EAB308)
                        else -> Color.Transparent
                    },
                    checkerboard = tool.heroType == ToolboxHeroType.PIXEL_DOTS,
                )
            }
            ToolboxHeroType.SCREEN_LAMP -> {
                Icon(
                    imageVector = Icons.Outlined.LightMode,
                    contentDescription = null,
                    tint = Color(0xFF5B3A14),
                    modifier = Modifier.size(56.dp),
                )
            }
            else -> {
                // Iconic two-socket plug-in board illustration from newui.zip
                val activeCableColor = ToolboxPalette.ActivePillBg
                val stripColor = ToolboxPalette.SocketStripBg.copy(alpha = 0.9f)
                val holeColor = ToolboxPalette.SocketHoleDark
                val pinColor = ToolboxPalette.TextSecondary.copy(alpha = 0.55f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cy = size.height / 2f
                    val leftX = size.width * 0.34f
                    val rightX = size.width * 0.66f
                    // Cable connecting from left socket when active
                    if (isActive) {
                        val path = Path().apply {
                            moveTo(0f, cy)
                            cubicTo(leftX * 0.3f, cy, leftX * 0.6f, cy, leftX, cy)
                        }
                        drawPath(path, color = activeCableColor, style = Stroke(width = 16f, cap = StrokeCap.Round))
                    }
                    // Subtle outline bar
                    drawRoundRect(
                        color = stripColor,
                        topLeft = Offset(size.width * 0.14f, cy - 52f),
                        size = Size(size.width * 0.72f, 104f),
                        cornerRadius = CornerRadius(52f, 52f),
                    )
                    // Right empty socket holes
                    drawCircle(holeColor, radius = 34f, center = Offset(rightX, cy))
                    drawCircle(pinColor, radius = 4.5f, center = Offset(rightX - 10f, cy - 4f))
                    drawCircle(pinColor, radius = 4.5f, center = Offset(rightX + 10f, cy - 4f))
                    drawCircle(pinColor, radius = 5f, center = Offset(rightX, cy + 9f))
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    HexSocketBadge(
                        icon = tool.icon,
                        size = 64.dp,
                        containerColor = if (isActive) ToolboxPalette.ActivePillBg else ToolboxPalette.SocketHoleDark,
                        contentColor = if (isActive) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                        modifier = Modifier.padding(start = 76.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun BeachPreviewCanvas(
    tint: Color = Color.Transparent,
    checkerboard: Boolean = false,
    dotPatternId: Int = 0,
    gridKind: String? = null,
    gridColor: Color = Color(0xFFDC2626),
    crosshairKind: String? = null,
    crosshairColor: Color = Color(0xFF22C55E),
    coverBottomPct: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Sky
        drawRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF3E9AB0), Color(0xFFB8E2D8))),
            size = Size(w, h * 0.62f),
        )
        // Fluffy clouds
        val cloudCol = Color.White.copy(alpha = 0.88f)
        drawRoundRect(cloudCol, topLeft = Offset(w * 0.28f, h * 0.16f), size = Size(w * 0.10f, h * 0.08f), cornerRadius = CornerRadius(24f, 24f))
        drawRoundRect(cloudCol, topLeft = Offset(w * 0.82f, h * 0.12f), size = Size(w * 0.09f, h * 0.07f), cornerRadius = CornerRadius(20f, 20f))
        // Palm tree (left)
        val trunk = Path().apply {
            moveTo(w * 0.10f, h * 0.84f)
            quadraticTo(w * 0.12f, h * 0.56f, w * 0.15f, h * 0.34f)
            lineTo(w * 0.17f, h * 0.34f)
            quadraticTo(w * 0.15f, h * 0.56f, w * 0.135f, h * 0.84f)
            close()
        }
        drawPath(trunk, color = Color(0xFF6B4423))
        val leafCol = Color(0xFF2E6F40)
        listOf(
            Offset(w * 0.04f, h * 0.30f),
            Offset(w * 0.08f, h * 0.22f),
            Offset(w * 0.24f, h * 0.25f),
            Offset(w * 0.27f, h * 0.34f),
        ).forEach { tip ->
            drawLine(leafCol, start = Offset(w * 0.16f, h * 0.34f), end = tip, strokeWidth = (w * 0.022f).coerceAtLeast(3f), cap = StrokeCap.Round)
        }
        // Sun + water reflections
        val sunX = w * 0.76f
        drawCircle(color = Color(0xFFF6C358), radius = size.minDimension * 0.16f, center = Offset(sunX, h * 0.44f))
        // Sea
        drawRect(color = Color(0xFF1F6A7E), topLeft = Offset(0f, h * 0.60f), size = Size(w, h * 0.24f))
        for (i in 0..3) {
            val rw = w * (0.10f - i * 0.018f)
            drawRect(Color(0xFFF6C358).copy(alpha = 0.7f), topLeft = Offset(sunX - rw / 2f, h * (0.64f + i * 0.04f)), size = Size(rw, h * 0.016f))
        }
        // Sand
        drawRect(color = Color(0xFFD6B982), topLeft = Offset(0f, h * 0.82f), size = Size(w, h * 0.18f))
        // Sailboat
        val boat = Path().apply {
            moveTo(w * 0.45f, h * 0.58f); lineTo(w * 0.56f, h * 0.58f)
            lineTo(w * 0.54f, h * 0.64f); lineTo(w * 0.47f, h * 0.64f); close()
        }
        drawPath(boat, color = Color(0xFF5A3B28))
        val sail = Path().apply {
            moveTo(w * 0.51f, h * 0.31f); lineTo(w * 0.58f, h * 0.56f); lineTo(w * 0.51f, h * 0.56f); close()
        }
        drawPath(sail, color = Color(0xFFF8F9FA))
        val jib = Path().apply {
            moveTo(w * 0.50f, h * 0.37f); lineTo(w * 0.44f, h * 0.56f); lineTo(w * 0.50f, h * 0.56f); close()
        }
        drawPath(jib, color = Color(0xFFD9534F))

        val effectivePat = if (dotPatternId > 0) dotPatternId else if (checkerboard) 2 else 0
        if (effectivePat > 0) {
            val step = (size.minDimension / 18f).coerceIn(4f, 12f)
            val cols = (w / step).toInt() + 1
            val rows = (h / step).toInt() + 1
            for (ry in 0 until rows) for (rx in 0 until cols) {
                val off = when (effectivePat) {
                    1 -> rx % 2 == 0 && ry % 2 == 0
                    2 -> (rx + ry) % 2 == 0
                    3 -> ry % 2 == 0
                    4 -> !(rx % 2 == 0 && ry % 2 == 0)
                    5 -> rx % 2 == 0
                    6 -> (rx + ry) % 4 == 0
                    7 -> (rx + ry) % 4 < 2
                    8 -> (rx / 2 + ry / 2) % 2 == 0
                    else -> (rx % 4 == 0 && ry % 4 == 0) || (rx % 4 == 2 && ry % 4 == 2)
                }
                if (off) drawRect(Color.Black.copy(alpha = 0.78f), topLeft = Offset(rx * step, ry * step), size = Size(step, step))
            }
        }
        when (gridKind) {
            "thirds" -> {
                drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 2f)
                drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 2f)
                drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 2f)
                drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 2f)
            }
            "golden" -> {
                val g = 0.382f
                drawLine(gridColor, Offset(w * g, 0f), Offset(w * g, h), strokeWidth = 2f)
                drawLine(gridColor, Offset(w * (1f - g), 0f), Offset(w * (1f - g), h), strokeWidth = 2f)
                drawLine(gridColor, Offset(0f, h * g), Offset(w, h * g), strokeWidth = 2f)
                drawLine(gridColor, Offset(0f, h * (1f - g)), Offset(w, h * (1f - g)), strokeWidth = 2f)
            }
            "center" -> {
                drawLine(gridColor, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 2f)
                drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 2f)
            }
            "squares" -> {
                for (i in 1..4) drawLine(gridColor, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), strokeWidth = 1.5f)
                for (i in 1..3) drawLine(gridColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), strokeWidth = 1.5f)
            }
            "columns" -> {
                for (i in 1..5) drawLine(gridColor, Offset(w * i / 6f, 0f), Offset(w * i / 6f, h), strokeWidth = 1.5f)
            }
        }
        when (crosshairKind) {
            "dot" -> drawCircle(crosshairColor, radius = 5f, center = Offset(w / 2f, h / 2f))
            "plus" -> {
                drawLine(crosshairColor, Offset(w / 2f - 14f, h / 2f), Offset(w / 2f + 14f, h / 2f), strokeWidth = 3f)
                drawLine(crosshairColor, Offset(w / 2f, h / 2f - 14f), Offset(w / 2f, h / 2f + 14f), strokeWidth = 3f)
            }
            "gap" -> {
                drawLine(crosshairColor, Offset(w / 2f - 16f, h / 2f), Offset(w / 2f - 5f, h / 2f), strokeWidth = 3f)
                drawLine(crosshairColor, Offset(w / 2f + 5f, h / 2f), Offset(w / 2f + 16f, h / 2f), strokeWidth = 3f)
                drawLine(crosshairColor, Offset(w / 2f, h / 2f - 16f), Offset(w / 2f, h / 2f - 5f), strokeWidth = 3f)
                drawLine(crosshairColor, Offset(w / 2f, h / 2f + 5f), Offset(w / 2f, h / 2f + 16f), strokeWidth = 3f)
            }
            "ring" -> {
                drawCircle(crosshairColor, radius = 14f, center = Offset(w / 2f, h / 2f), style = Stroke(width = 3f))
                drawCircle(crosshairColor, radius = 3f, center = Offset(w / 2f, h / 2f))
            }
            "tee" -> {
                drawLine(crosshairColor, Offset(w / 2f - 14f, h / 2f), Offset(w / 2f + 14f, h / 2f), strokeWidth = 3f)
                drawLine(crosshairColor, Offset(w / 2f, h / 2f), Offset(w / 2f, h / 2f + 14f), strokeWidth = 3f)
            }
        }
        if (coverBottomPct > 0f) {
            val bh = h * coverBottomPct.coerceIn(0f, 0.5f)
            drawRect(Color.Black, topLeft = Offset(0f, h - bh), size = Size(w, bh))
        }
        if (tint != Color.Transparent) {
            drawRect(color = tint, size = size)
        }
    }
}

@Composable
private fun ToolboxSpecificControls(
    tool: ToolboxTool,
    context: Context,
    isActive: Boolean = false,
    onLaunchFullScreen: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    when (tool.id) {
        "red_lamp", "extra_dim" -> {
            val isRedLamp = tool.id == "red_lamp"
            var level by remember { mutableFloatStateOf(if (isRedLamp) 45f else 50f) }
            var preset by remember { mutableIntStateOf(1) }
            val kind = if (isRedLamp) {
                ToolboxOverlayService.OverlayKind.RED_LAMP
            } else {
                ToolboxOverlayService.OverlayKind.EXTRA_DIM
            }
            fun syncOverlay(nextLevel: Float) {
                if (isActive && Settings.canDrawOverlays(context)) {
                    ToolboxOverlayService.show(context, kind, alpha = (nextLevel / 100f).coerceIn(0.05f, 0.95f))
                }
                if (isActive) {
                    scope.launch(Dispatchers.IO) {
                        val mat = if (isRedLamp) {
                            ToolboxDisplayController.buildRedLampMatrix(nextLevel)
                        } else {
                            ToolboxDisplayController.buildExtraDimMatrix(nextLevel)
                        }
                        ToolboxDisplayController.applyMatrix(mat, skipScreenshots = false)
                        if (!isRedLamp) {
                            ToolboxAutomateEverydayEngine.setExtraDimSystem(true, nextLevel.toInt())
                        }
                    }
                }
            }
            ToolboxSliderCard(
                label = if (isRedLamp) "Light left" else "Darker by",
                valueText = "${level.toInt()}%",
                value = level,
                valueRange = 5f..95f,
                onValueChange = {
                    level = it
                    syncOverlay(it)
                },
            )
            Spacer(Modifier.height(10.dp))
            ToolboxSegmentedRow(
                options = if (isRedLamp) listOf("Stars", "Bed", "Room") else listOf("Soft", "Bed", "Pitch"),
                selectedIndex = preset,
                onSelect = { idx ->
                    preset = idx
                    level = when (idx) {
                        0 -> 15f
                        1 -> if (isRedLamp) 45f else 50f
                        else -> 80f
                    }
                    syncOverlay(level)
                },
            )
            if (!isRedLamp) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Adds to your normal brightness. Together with Red lamp it never goes fully black, so you can always find your way back.",
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        "color_strength" -> {
            var pct by remember { mutableFloatStateOf(100f) }
            var presetIdx by remember { mutableIntStateOf(2) }
            var statusNote by remember { mutableStateOf<String?>(null) }
            val presetValues = listOf(0f, 50f, 100f, 150f, 200f)
            fun applySaturation(targetPct: Float) {
                scope.launch(Dispatchers.IO) {
                    val res = ToolboxAutomateEverydayEngine.setDisplaySaturationDetailed(targetPct / 100f)
                    statusNote = res.message
                }
            }
            ToolboxSliderCard(
                label = "Color",
                valueText = "${pct.toInt()}%",
                value = pct,
                valueRange = 0f..200f,
                onValueChange = { pct = it },
                onValueChangeFinished = { applySaturation(pct) },
            )
            Spacer(Modifier.height(10.dp))
            ToolboxSegmentedRow(
                options = listOf("Gray", "Soft", "Normal"),
                selectedIndex = if (presetIdx in 0..2) presetIdx else -1,
                onSelect = { idx ->
                    presetIdx = idx
                    pct = presetValues[idx]
                    applySaturation(pct)
                },
            )
            Spacer(Modifier.height(6.dp))
            ToolboxSegmentedRow(
                options = listOf("Vivid", "Too much"),
                selectedIndex = if (presetIdx in 3..4) presetIdx - 3 else -1,
                onSelect = { idx ->
                    presetIdx = idx + 3
                    pct = presetValues[presetIdx]
                    applySaturation(pct)
                },
            )
            statusNote?.let { note ->
                Spacer(Modifier.height(10.dp))
                Text(
                    note,
                    color = ToolboxPalette.TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        "refresh_rate" -> {
            val speeds = listOf(30, 60, 90, 120)
            var selIdx by remember { mutableIntStateOf(2) }
            var strictIdx by remember { mutableIntStateOf(0) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(16.dp),
            ) {
                Text("Speed", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = speeds.map { "$it Hz" },
                    selectedIndex = selIdx,
                    onSelect = { idx ->
                        selIdx = idx
                        scope.launch(Dispatchers.IO) {
                            ToolboxActions.setRefreshRate(speeds[idx], strictIdx == 1)
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                Text("How strict", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = listOf("Up to this", "Always this"),
                    selectedIndex = strictIdx,
                    onSelect = { idx ->
                        strictIdx = idx
                        scope.launch(Dispatchers.IO) {
                            ToolboxActions.setRefreshRate(speeds[selIdx], idx == 1)
                        }
                    },
                )
            }
        }

        "exact_brightness" -> {
            var pct by remember { mutableFloatStateOf(40f) }
            var presetIdx by remember { mutableIntStateOf(2) }
            ToolboxSliderCard(
                label = "Brightness",
                valueText = "${pct.toInt()}%",
                value = pct,
                valueRange = 1f..100f,
                onValueChange = { pct = it },
                onValueChangeFinished = {
                    scope.launch(Dispatchers.IO) { ToolboxActions.setManualBrightness(context, pct.toInt()) }
                },
            )
            Spacer(Modifier.height(10.dp))
            ToolboxSegmentedRow(
                options = listOf("Lowest", "Bed", "Room", "Window", "Sun"),
                selectedIndex = presetIdx,
                onSelect = { idx ->
                    presetIdx = idx
                    val target = listOf(1, 15, 40, 75, 100)[idx]
                    pct = target.toFloat()
                    scope.launch(Dispatchers.IO) { ToolboxActions.setManualBrightness(context, target) }
                },
            )
        }

        "screen_timeout" -> {
            val labels = listOf("15s", "1m", "5m", "15m", "30m", "Never")
            val values = listOf(15_000, 60_000, 300_000, 900_000, 1_800_000, Int.MAX_VALUE)
            var sel by remember { mutableIntStateOf(1) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(16.dp),
            ) {
                Text("Turn off after", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = labels.take(3),
                    selectedIndex = sel.coerceIn(0, 2),
                    onSelect = { idx ->
                        sel = idx
                        scope.launch(Dispatchers.IO) { ToolboxActions.setScreenTimeoutMs(context, values[idx]) }
                    },
                )
                Spacer(Modifier.height(6.dp))
                ToolboxSegmentedRow(
                    options = labels.drop(3),
                    selectedIndex = (sel - 3).coerceIn(0, 2),
                    onSelect = { idx ->
                        sel = idx + 3
                        scope.launch(Dispatchers.IO) { ToolboxActions.setScreenTimeoutMs(context, values[sel]) }
                    },
                )
            }
        }

        "text_size" -> {
            val scaleLabels = listOf("0.85x", "1.0x", "1.15x", "1.3x", "1.5x")
            val scales = listOf(0.85f, 1.0f, 1.15f, 1.3f, 1.5f)
            val weightLabels = listOf("Normal", "Medium", "Bold")
            val weights = listOf(0, 150, 300)
            var scaleIdx by remember { mutableIntStateOf(1) }
            var weightIdx by remember { mutableIntStateOf(0) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(16.dp),
            ) {
                Text("Font scale", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = scaleLabels,
                    selectedIndex = scaleIdx,
                    onSelect = { idx ->
                        scaleIdx = idx
                        scope.launch(Dispatchers.IO) { ToolboxActions.setTextSize(scales[idx], weights[weightIdx]) }
                    },
                )
                Spacer(Modifier.height(14.dp))
                Text("Font weight", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = weightLabels,
                    selectedIndex = weightIdx,
                    onSelect = { idx ->
                        weightIdx = idx
                        scope.launch(Dispatchers.IO) { ToolboxActions.setTextSize(scales[scaleIdx], weights[idx]) }
                    },
                )
            }
        }

        "animation_speed" -> {
            val labels = listOf("None", "0.25x", "0.5x", "1x", "1.5x")
            val scales = listOf(0f, 0.25f, 0.5f, 1f, 1.5f)
            var sel by remember { mutableIntStateOf(2) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(16.dp),
            ) {
                Text("All at once", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = labels,
                    selectedIndex = sel,
                    onSelect = { idx ->
                        sel = idx
                        scope.launch(Dispatchers.IO) { ToolboxActions.setAnimationScale(scales[idx]) }
                    },
                )
            }
        }

        "color_vision" -> {
            val modes = listOf(
                "Off" to (null to "off"),
                "B&W" to (0 to "monochromacy"),
                "Red weak" to (11 to "protanopia"),
                "Green weak" to (12 to "deuteranopia"),
                "Blue weak" to (13 to "tritanopia"),
            )
            var sel by remember { mutableIntStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolboxSegmentedRow(
                    options = modes.take(3).map { it.first },
                    selectedIndex = if (sel < 3) sel else -1,
                    onSelect = { idx ->
                        sel = idx
                        scope.launch(Dispatchers.IO) {
                            ToolboxActions.setDaltonizer(modes[idx].second.first)
                            if (modes[idx].second.first == null) {
                                ToolboxDisplayController.clearMatrix()
                            } else {
                                ToolboxDisplayController.applyMatrix(
                                    ToolboxDisplayController.buildColorVisionMatrix(modes[idx].second.second)
                                )
                            }
                        }
                    },
                )
                ToolboxSegmentedRow(
                    options = modes.drop(3).map { it.first },
                    selectedIndex = if (sel >= 3) sel - 3 else -1,
                    onSelect = { idx ->
                        sel = idx + 3
                        val target = modes[sel]
                        scope.launch(Dispatchers.IO) {
                            ToolboxActions.setDaltonizer(target.second.first)
                            ToolboxDisplayController.applyMatrix(
                                ToolboxDisplayController.buildColorVisionMatrix(target.second.second)
                            )
                        }
                    },
                )
                ToolboxTipRow("The screen applies color correction natively in display hardware, saving battery.")
            }
        }

        "volume_desk" -> {
            val streams = remember { ToolboxActions.getVolumeStreams(context) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                streams.forEach { s ->
                    var v by remember { mutableFloatStateOf(s.current.toFloat()) }
                    ToolboxSliderCard(
                        label = s.label,
                        valueText = "${v.toInt()} of ${s.max}",
                        value = v,
                        valueRange = 0f..s.max.toFloat().coerceAtLeast(1f),
                        onValueChange = { nv ->
                            v = nv
                            ToolboxActions.setStreamVolume(context, s.stream, nv.toInt())
                        },
                    )
                }
            }
        }

        "developer_switches", "hidden_switches", "silent_phone", "no_hidden_scanning" -> {
            val rows = when (tool.id) {
                "developer_switches" -> listOf(
                    "show_touches" to "Show touches",
                    "pointer_location" to "Touch trails",
                    "stay_on_while_plugged_in" to "Stay awake on charger",
                    "debug_layout" to "Show layout bounds",
                    "always_finish_activities" to "Close screens at once",
                )
                "hidden_switches" -> listOf(
                    "mobile_data_always_on" to "Mobile data stays awake",
                    "app_standby_enabled" to "App standby",
                    "lock_screen_show_notifications" to "Notifications on lock screen",
                )
                "no_hidden_scanning" -> listOf(
                    "wifi_scan_always_enabled" to "Allow Wi-Fi scanning",
                    "ble_scan_always_enabled" to "Allow Bluetooth scanning",
                    "wifi_wakeup_enabled" to "Wi-Fi turning on by itself",
                )
                else -> listOf(
                    "sound_effects_enabled" to "Touch sounds",
                    "dtmf_tone" to "Dial pad",
                    "lockscreen_sounds_enabled" to "Lock and unlock",
                    "charging_sounds_enabled" to "Charger plugged in",
                    "haptic_feedback_enabled" to "Touch vibration",
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                rows.forEachIndexed { idx, (key, title) ->
                    var checked by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, color = ToolboxPalette.TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = checked,
                            onCheckedChange = { next ->
                                checked = next
                                scope.launch(Dispatchers.IO) { ToolboxActions.setDeveloperSwitch(key, next) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ToolboxPalette.ActivePillText,
                                checkedTrackColor = ToolboxPalette.ActivePillBg,
                                uncheckedThumbColor = ToolboxPalette.TextSecondary,
                                uncheckedTrackColor = ToolboxPalette.SocketHoleDark,
                            ),
                        )
                    }
                    if (idx < rows.lastIndex) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(ToolboxPalette.Divider)
                        )
                    }
                }
            }
        }

        "sweep" -> {
            Button(
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        val ok = ToolboxActions.sweepBackground()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (ok) "Background apps closed" else "Needs Shizuku access", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) {
                Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sweep now", fontWeight = FontWeight.SemiBold)
            }
        }

        "app_tune_up" -> {
            Button(
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        val ok = ToolboxActions.compileAllAppsSpeedProfile()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (ok) "Background dexopt completed" else "Needs Shizuku access", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) {
                Text("Compile all apps", fontWeight = FontWeight.SemiBold)
            }
        }

        "internet_check" -> {
            val opts = listOf("GrapheneOS" to "graphene", "Google" to "google", "No check" to "off")
            var sel by remember { mutableIntStateOf(0) }
            ToolboxSegmentedRow(
                options = opts.map { it.first },
                selectedIndex = sel,
                onSelect = { idx ->
                    sel = idx
                    scope.launch(Dispatchers.IO) { ToolboxActions.setCaptivePortalMode(opts[idx].second) }
                },
            )
        }

        "time_zone" -> {
            val zones = listOf("Asia/Kolkata", "Asia/Tokyo", "Europe/London", "America/New_York", "UTC")
            var sel by remember { mutableIntStateOf(0) }
            ToolboxSegmentedRow(
                options = listOf("India", "Tokyo", "London", "NY", "UTC"),
                selectedIndex = sel,
                onSelect = { idx ->
                    sel = idx
                    scope.launch(Dispatchers.IO) { ToolboxActions.setTimezone(zones[idx]) }
                },
            )
        }

        "fake_battery" -> {
            var level by remember { mutableFloatStateOf(69f) }
            ToolboxSliderCard(
                label = "Fake level",
                valueText = "${level.toInt()}%",
                value = level,
                valueRange = 0f..100f,
                onValueChange = { level = it },
                onValueChangeFinished = {
                    scope.launch(Dispatchers.IO) { ToolboxActions.setFakeBattery(level.toInt()) }
                },
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { scope.launch(Dispatchers.IO) { ToolboxActions.setFakeBattery(null) } },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary),
            ) { Text("Reset to real battery") }
        }

        "what_changed" -> {
            var diffs by remember { mutableStateOf<List<String>>(emptyList()) }
            var status by remember { mutableStateOf("First, take a snapshot of every setting.") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(status, color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val ok = ToolboxActions.takeSettingsSnapshot(context)
                            withContext(Dispatchers.Main) {
                                status = if (ok) "Snapshot saved. Flip a switch in Settings, then compare." else "Needs Shizuku access."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Take a snapshot", fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val found = ToolboxActions.diffSettingsSnapshot(context)
                            withContext(Dispatchers.Main) {
                                diffs = found
                                status = if (found.isEmpty()) "No changes detected." else "${found.size} setting(s) changed:"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary),
                ) { Text("Compare with now") }
                if (diffs.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ToolboxPalette.CardSurface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        diffs.forEach { d ->
                            Text(d, color = ToolboxPalette.TextPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        "connection" -> {
            val info = remember { ToolboxActions.getConnectionInfo(context) }
            InfoKeyValueCard(info)
        }

        "video_formats" -> {
            val codecs = remember { ToolboxActions.getVideoCodecs() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ToolboxPalette.CardSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                codecs.forEach { (name, hw, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(name, color = ToolboxPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            label,
                            color = if (hw) Color(0xFF86EFAC) else ToolboxPalette.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        "sensors" -> {
            val sensors = remember { ToolboxActions.getSensorsList(context) }
            InfoKeyValueCard(sensors)
        }

        "server_race" -> {
            var results by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
            var racing by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    racing = true
                    scope.launch(Dispatchers.IO) {
                        val r = ToolboxActions.raceDnsServers()
                        withContext(Dispatchers.Main) {
                            results = r
                            racing = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) { Text(if (racing) "Racing..." else "Start the race", fontWeight = FontWeight.SemiBold) }
            if (results.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                InfoKeyValueCard(results.map { (name, ms) -> name to if (ms >= 0) "$ms ms" else "Failed" })
            }
        }

        "level" -> {
            LiveBubbleLevel()
        }

        "metal_finder" -> {
            LiveMetalFinder()
        }

        "save_my_setup" -> {
            Button(
                onClick = {
                    val json = ToolboxActions.exportSetupJson(context)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("OmniShizuku Toolbox Setup", json))
                    Toast.makeText(context, "Setup JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) { Text("Copy setup JSON", fontWeight = FontWeight.SemiBold) }
        }

        "screen_lab", "ruler", "night_clock", "screen_lamp" -> {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onLaunchFullScreen,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Launch ${tool.title}", fontWeight = FontWeight.SemiBold) }
                ToolboxTipRow("Opens interactive full-screen ${tool.title.lowercase()} experience.")
            }
        }

        "processor" -> {
            var cores by remember { mutableStateOf(ToolboxPowerNetworkEngine.readCpuCoreFrequencies()) }
            var thermals by remember { mutableStateOf(ToolboxPowerNetworkEngine.readThermalZones()) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        cores = ToolboxPowerNetworkEngine.readCpuCoreFrequencies()
                        thermals = ToolboxPowerNetworkEngine.readThermalZones()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Refresh CPU & Thermals", fontWeight = FontWeight.SemiBold) }
                val rows = cores.map { "CPU ${it.coreIndex}" to "${it.freqMhz} MHz" } +
                    thermals.take(6).map { it.first to "${it.second} °C" }
                InfoKeyValueCard(rows.ifEmpty { listOf("CPU" to "Unavailable on this kernel") })
            }
        }

        "battery_eaters", "who_is_awake", "live_connections", "data_eaters", "who_starts", "app_time", "app_sizes" -> {
            var rows by remember(tool.id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
            var loading by remember(tool.id) { mutableStateOf(true) }
            LaunchedEffect(tool.id) {
                rows = withContext(Dispatchers.IO) {
                    when (tool.id) {
                        "battery_eaters" -> ToolboxPowerNetworkEngine.getBatteryEatersSummary().mapIndexed { i, s -> "#${i + 1}" to s }
                        "who_is_awake" -> ToolboxPowerNetworkEngine.getActiveWakelocks().mapIndexed { i, s -> "Lock ${i + 1}" to s }
                        "live_connections" -> ToolboxPowerNetworkEngine.getLiveTcpConnections(context).take(15).map { it.packageName to it.remoteEndpoint }
                        "data_eaters" -> ToolboxPowerNetworkEngine.getDataUsageTopApps(context, mobile = true, days = 7).map { it.first to "${it.second / (1024L * 1024L)} MB" }
                        "who_starts" -> ToolboxAppsEngine.getBootReceiverApps(context).take(20)
                        "app_time" -> ToolboxAppsEngine.getAppUsage(context, days = 1).take(15).map { it.appName to "${it.totalMs / 60_000L} min" }
                        "app_sizes" -> ToolboxAppsEngine.getAppSizes(context).take(15).map { it.appName to "${it.totalBytes / (1024L * 1024L)} MB" }
                        else -> emptyList<Pair<String, String>>()
                    }
                }
                loading = false
            }
            if (loading) {
                ToolboxTipRow("Scanning ${tool.title}...")
            } else {
                InfoKeyValueCard(rows.ifEmpty { listOf(tool.title to "No active entries or permission needed") })
            }
        }

        "little_benchmark" -> {
            var resText by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
            var running by remember { mutableStateOf(false) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        if (running) return@Button
                        running = true
                        scope.launch(Dispatchers.IO) {
                            val r = ToolboxPowerNetworkEngine.runLittleBenchmark(context)
                            resText = listOf(
                                "Single-core" to "${r.singleCoreScore} pts",
                                "Multi-core" to "${r.multiCoreScore} pts",
                                "Memory" to String.format(java.util.Locale.US, "%.2f GB/s", r.memoryGbPerSec),
                                "Storage" to String.format(java.util.Locale.US, "%.1f MB/s", r.storageMbPerSec),
                            )
                            running = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text(if (running) "Benchmarking..." else "Run Little Benchmark", fontWeight = FontWeight.SemiBold) }
                resText?.let { InfoKeyValueCard(it) }
            }
        }

        "radio_desk" -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("wifi" to "Wi-Fi", "data" to "Mobile Data", "bluetooth" to "Bluetooth").forEach { (key, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ToolboxPalette.CardSurface).padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, color = ToolboxPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { scope.launch(Dispatchers.IO) { ToolboxPowerNetworkEngine.setRadio(key, true) } }, shape = CircleShape) { Text("On") }
                            Button(onClick = { scope.launch(Dispatchers.IO) { ToolboxPowerNetworkEngine.setRadio(key, false) } }, shape = CircleShape) { Text("Off") }
                        }
                    }
                }
            }
        }

        "noise" -> {
            val colors = ToolboxAudioLightEngine.NoiseColor.entries
            var sel by remember { mutableIntStateOf(0) }
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ToolboxPalette.CardSurface).padding(16.dp)) {
                Text("Noise color", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = colors.take(4).map { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    selectedIndex = sel.coerceAtMost(3),
                    onSelect = { idx ->
                        sel = idx
                        scope.launch(Dispatchers.IO) { ToolboxAudioLightEngine.startNoise(colors[idx]) }
                    },
                )
            }
        }

        "tone_maker" -> {
            val hzList = listOf(165f, 432f, 440f, 1000f)
            var sel by remember { mutableIntStateOf(0) }
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ToolboxPalette.CardSurface).padding(16.dp)) {
                Text("Frequency (Hz)", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = listOf("165 Hz", "432 Hz", "440 Hz", "1 kHz"),
                    selectedIndex = sel,
                    onSelect = { idx ->
                        sel = idx
                        scope.launch(Dispatchers.IO) { ToolboxAudioLightEngine.startTone(hzList[idx]) }
                    },
                )
            }
        }

        "metronome" -> {
            val bpms = listOf(60, 90, 120, 140)
            var sel by remember { mutableIntStateOf(2) }
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ToolboxPalette.CardSurface).padding(16.dp)) {
                Text("Tempo (BPM)", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = bpms.map { "$it" },
                    selectedIndex = sel,
                    onSelect = { idx ->
                        sel = idx
                        ToolboxAudioLightEngine.startMetronome(bpms[idx]) {}
                    },
                )
            }
        }

        "sleep_timer" -> {
            val mins = listOf(15, 30, 45, 60)
            var sel by remember { mutableIntStateOf(1) }
            Column(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ToolboxPalette.CardSurface).padding(16.dp)) {
                Text("Sleep timer", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                ToolboxSegmentedRow(
                    options = mins.map { "${it}m" },
                    selectedIndex = sel,
                    onSelect = { idx ->
                        sel = idx
                        ToolboxAudioLightEngine.startSleepTimer(context, mins[idx], fadeSound = true)
                        Toast.makeText(context, "Sleep timer set for ${mins[idx]}m", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        "morse", "pinned_note", "type_for_me" -> {
            var text by remember { mutableStateOf(if (tool.id == "morse") "SOS" else "") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("Enter text...", color = ToolboxPalette.TextMuted) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )
                Button(
                    onClick = {
                        when (tool.id) {
                            "morse" -> ToolboxAudioLightEngine.sendMorse(context, text)
                            "pinned_note" -> ToolboxAutomateEverydayEngine.pinNote(context, text.ifBlank { "Pinned note" })
                            "type_for_me" -> scope.launch(Dispatchers.IO) { ToolboxAutomateEverydayEngine.typeTextForMe(text) }
                        }
                        Toast.makeText(context, "Executed ${tool.title}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Run ${tool.title}", fontWeight = FontWeight.SemiBold) }
            }
        }

        "buttons" -> {
            val actions = listOf("back" to "Back", "home" to "Home", "recents" to "Recents", "power" to "Power")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { (act, label) ->
                    Button(
                        onClick = { scope.launch(Dispatchers.IO) { ToolboxAutomateEverydayEngine.pressVirtualButton(act) } },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary),
                    ) { Text(label, fontSize = 11.sp) }
                }
            }
        }

        "long_press" -> {
            val ms = listOf(250, 400, 600, 1000)
            var sel by remember { mutableIntStateOf(1) }
            ToolboxSegmentedRow(
                options = ms.map { "${it}ms" },
                selectedIndex = sel,
                onSelect = { idx ->
                    sel = idx
                    scope.launch(Dispatchers.IO) { ToolboxAutomateEverydayEngine.setLongPressTimeoutMs(ms[idx]) }
                },
            )
        }

        "back_gesture" -> {
            val pcts = listOf(50, 75, 100, 125)
            var sel by remember { mutableIntStateOf(2) }
            ToolboxSegmentedRow(
                options = pcts.map { "$it%" },
                selectedIndex = sel,
                onSelect = { idx ->
                    sel = idx
                    scope.launch(Dispatchers.IO) { ToolboxAutomateEverydayEngine.setBackGestureScale(pcts[idx], pcts[idx]) }
                },
            )
        }

        "keyboard_switch", "notification_history", "link_openers", "screensaver" -> {
            Button(
                onClick = {
                    when (tool.id) {
                        "keyboard_switch" -> ToolboxAppsEngine.showKeyboardPicker(context)
                        "notification_history" -> ToolboxAppsEngine.openNotificationHistory(context)
                        "link_openers" -> ToolboxAppsEngine.openDefaultLinksSettings(context)
                        "screensaver" -> runCatching { context.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) { Text("Open ${tool.title}", fontWeight = FontWeight.SemiBold) }
        }

        "pure_bw" -> {
            var cutoff by remember { mutableFloatStateOf(20f) }
            var graysIdx by remember { mutableIntStateOf(0) }
            val graysModes = listOf("all" to "All", "few" to "Few", "none" to "None")
            var invert by remember { mutableStateOf(false) }
            var statusText by remember { mutableStateOf<String?>(null) }
            fun applyMono() {
                val effectiveCutoff = when (graysIdx) {
                    1 -> (cutoff + 12f).coerceAtMost(42f)
                    2 -> 42f
                    else -> cutoff
                }
                scope.launch(Dispatchers.IO) {
                    val m = ToolboxDisplayController.buildPureMonoMatrix(effectiveCutoff, invert)
                    val res = ToolboxDisplayController.applyMatrix(m)
                    if (res.success) {
                        statusText = "Applied via ${res.path}"
                    } else {
                        val fb = ToolboxAutomateEverydayEngine.setDisplaySaturationDetailed(0f)
                        statusText = fb.message ?: "Applied system Monochromacy fallback."
                    }
                }
            }
            ToolboxSliderCard(
                label = "How much turns black",
                valueText = if (cutoff.toInt() == 0) "Nothing more" else "${cutoff.toInt()}%",
                value = cutoff,
                valueRange = 0f..40f,
                onValueChange = { cutoff = it },
                onValueChangeFinished = { applyMono() },
            )
            Spacer(Modifier.height(10.dp))
            ToolboxSegmentedRow(
                options = graysModes.map { it.second },
                selectedIndex = graysIdx,
                onSelect = { idx ->
                    graysIdx = idx
                    applyMono()
                },
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    invert = !invert
                    applyMono()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (invert) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                    contentColor = if (invert) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                ),
            ) { Text(if (invert) "Swap light and dark: On" else "Swap light and dark: Off", fontWeight = FontWeight.SemiBold) }
            Spacer(Modifier.height(8.dp))
            ToolboxTipRow("On an AMOLED screen only real black rests. With None, gray text can become invisible.")
            statusText?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
            }
        }

        else -> ToolboxSpecificControlsPart2(tool = tool, context = context)
    }
}

@Composable
private fun ToolboxSpecificControlsPart2(
    tool: ToolboxTool,
    context: Context,
) {
    val scope = rememberCoroutineScope()
    when (tool.id) {
        "color_looks" -> {
            val looks = listOf(
                Triple("ink", "E-ink", Color(0x44808080)),
                Triple("old_photo", "Old photo", Color(0x448B6B47)),
                Triple("noir", "Noir", Color(0x66303030)),
                Triple("blueprint", "Blueprint", Color(0x551D4ED8)),
                Triple("amber_term", "Amber term", Color(0x66D97706)),
                Triple("green_term", "Green term", Color(0x6615803D)),
                Triple("pocket", "Console", Color(0x5565A30D)),
                Triple("cyanotype", "Cyanotype", Color(0x550E7490)),
                Triple("infrared", "Infrared", Color(0x559333EA)),
                Triple("neon", "Neon night", Color(0x44A855F7)),
                Triple("sunset", "Sunset", Color(0x44EA580C)),
                Triple("winter", "Winter", Color(0x4438BDF8)),
                Triple("faded", "Faded print", Color(0x44A8A29E)),
                Triple("candy", "Candy", Color(0x44EC4899)),
                Triple("alien", "Other planet", Color(0x557C3AED)),
            )
            var sel by remember { mutableIntStateOf(0) }
            var strength by remember { mutableFloatStateOf(100f) }
            var statusText by remember { mutableStateOf<String?>(null) }
            fun applyLook() {
                scope.launch(Dispatchers.IO) {
                    val m = ToolboxDisplayController.buildColorLookMatrix(looks[sel].first, strength)
                    val res = ToolboxDisplayController.applyMatrix(m)
                    statusText = if (res.success) "Active via ${res.path}" else res.detail
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                looks.chunked(3).forEachIndexed { rowIdx, chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { colIdx, (id, title, tintCol) ->
                            val idx = rowIdx * 3 + colIdx
                            val isSel = sel == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface)
                                    .clickable { sel = idx; applyLook() }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(11.dp))) {
                                    BeachPreviewCanvas(tint = tintCol)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    title,
                                    color = if (isSel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                ToolboxSliderCard("Strength", "${strength.toInt()}%", strength, 10f..100f, { strength = it }, { applyLook() })
                ToolboxTipRow("E-ink is easy on the eyes for long reading. Blueprint and terminals turn white apps dark.")
                statusText?.let { Text(it, color = ToolboxPalette.TextSecondary, fontSize = 12.sp) }
            }
        }

        "color_lens" -> {
            val presets = listOf(
                Triple("Candle", Color(0xFFFFB74D), 30f),
                Triple("Rose", Color(0xFFF472B6), 340f),
                Triple("Ice", Color(0xFF38BDF8), 198f),
                Triple("Amber screen", Color(0xFFF59E0B), 38f),
                Triple("Green screen", Color(0xFF22C55E), 135f),
                Triple("Old photo", Color(0xFFC29B61), 35f),
            )
            var selPreset by remember { mutableIntStateOf(0) }
            var strength by remember { mutableFloatStateOf(80f) }
            var hue by remember { mutableFloatStateOf(30f) }
            var purity by remember { mutableFloatStateOf(67f) }
            val chosenColorInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, (purity / 100f).coerceIn(0f, 1f), 1f))
            fun syncLens() {
                if (Settings.canDrawOverlays(context)) {
                    ToolboxOverlayService.show(context, ToolboxOverlayService.OverlayKind.COLOR_LENS, colorInt = chosenColorInt, alpha = (strength / 100f).coerceIn(0.05f, 0.90f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolboxSegmentedRow(presets.take(3).map { it.first }, if (selPreset < 3) selPreset else -1, onSelect = {
                    selPreset = it; hue = presets[it].third; syncLens()
                })
                ToolboxSegmentedRow(presets.drop(3).map { it.first }, if (selPreset >= 3) selPreset - 3 else -1, onSelect = {
                    selPreset = it + 3; hue = presets[selPreset].third; syncLens()
                })
                ToolboxSliderCard("Strength", "${strength.toInt()}%", strength, 10f..95f, { strength = it; syncLens() })
                Box(
                    modifier = Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(16.dp)).background(Color(chosenColorInt)),
                )
                ToolboxSliderCard("Hue", "${hue.toInt()}°", hue, 0f..359f, { hue = it; syncLens() }, trackBrush = toolboxHueBrush())
                ToolboxSliderCard(
                    "Purity", "${purity.toInt()}%", purity, 0f..100f, { purity = it; syncLens() },
                    trackBrush = Brush.horizontalGradient(listOf(Color.White, Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))))),
                )
            }
        }

        "color_mixer" -> {
            var warmth by remember { mutableFloatStateOf(0f) }
            var contrast by remember { mutableFloatStateOf(100f) }
            var shadows by remember { mutableFloatStateOf(0f) }
            var hue by remember { mutableFloatStateOf(0f) }
            var redCh by remember { mutableFloatStateOf(100f) }
            var greenCh by remember { mutableFloatStateOf(100f) }
            var blueCh by remember { mutableFloatStateOf(100f) }
            var swapIdx by remember { mutableIntStateOf(0) }
            val swaps = listOf("rgb" to "No", "bgr" to "R↔B", "grb" to "R↔G", "rbg" to "G↔B", "gbr" to "Rotate")
            var statusText by remember { mutableStateOf<String?>(null) }
            fun applyMix() {
                scope.launch(Dispatchers.IO) {
                    val m = ToolboxDisplayController.buildColorMixerMatrix(warmth, contrast, shadows, hue, redCh, greenCh, blueCh, swaps[swapIdx].first)
                    val res = ToolboxDisplayController.applyMatrix(m)
                    statusText = if (res.success) "Applied via ${res.path}" else res.detail
                }
            }
            ToolboxSliderCard(
                "Warmth",
                if (warmth.toInt() == 0) "Neutral" else if (warmth > 0) "${warmth.toInt()}% warm" else "${-warmth.toInt()}% cold",
                warmth, -100f..100f, { warmth = it }, { applyMix() },
            )
            Spacer(Modifier.height(8.dp))
            ToolboxSliderCard("Contrast", "${contrast.toInt()}%", contrast, 50f..180f, { contrast = it }, { applyMix() })
            Spacer(Modifier.height(8.dp))
            ToolboxSliderCard(
                "Shadows",
                if (shadows.toInt() == 0) "Normal" else if (shadows > 0) "${shadows.toInt()}% lifted" else "${-shadows.toInt()}% deeper",
                shadows, -40f..60f, { shadows = it }, { applyMix() },
            )
            Spacer(Modifier.height(8.dp))
            ToolboxSliderCard("Turn the color wheel", "${hue.toInt()}°", hue, 0f..350f, { hue = it }, { applyMix() }, trackBrush = toolboxHueBrush())
            Spacer(Modifier.height(12.dp))
            Text("Red, green and blue", color = ToolboxPalette.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ToolboxSliderCard("Red", "${redCh.toInt()}%", redCh, 0f..130f, { redCh = it }, { applyMix() })
            Spacer(Modifier.height(6.dp))
            ToolboxSliderCard("Green", "${greenCh.toInt()}%", greenCh, 0f..130f, { greenCh = it }, { applyMix() })
            Spacer(Modifier.height(6.dp))
            ToolboxSliderCard("Blue", "${blueCh.toInt()}%", blueCh, 0f..130f, { blueCh = it }, { applyMix() })
            Spacer(Modifier.height(8.dp))
            ToolboxSegmentedRow(swaps.take(3).map { it.second }, if (swapIdx < 3) swapIdx else -1, onSelect = { swapIdx = it; applyMix() })
            Spacer(Modifier.height(6.dp))
            ToolboxSegmentedRow(swaps.drop(3).map { it.second }, if (swapIdx >= 3) swapIdx - 3 else -1, onSelect = { swapIdx = it + 3; applyMix() })
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    warmth = 0f; contrast = 100f; shadows = 0f; hue = 0f
                    redCh = 100f; greenCh = 100f; blueCh = 100f; swapIdx = 0
                    scope.launch(Dispatchers.IO) { ToolboxDisplayController.clearMatrix() }
                    statusText = "Reset to default"
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.CardSurfaceElevated, contentColor = ToolboxPalette.TextPrimary),
            ) { Text("Start over") }
            statusText?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
            }
        }

        "pixel_dots" -> {
            val patterns = listOf(
                Triple(1, "Quarter", "25%"), Triple(2, "Half", "50%"), Triple(3, "Rows", "50%"),
                Triple(4, "Heavy", "75%"), Triple(5, "Columns", "50%"), Triple(6, "Diagonal", "25%"),
                Triple(7, "Wide diag", "50%"), Triple(8, "Bricks", "50%"), Triple(9, "Rare", "12%"),
            )
            var patIdx by remember { mutableIntStateOf(1) }
            var blockSize by remember { mutableIntStateOf(1) }
            fun applyDots() {
                if (Settings.canDrawOverlays(context)) {
                    ToolboxOverlayService.show(
                        context,
                        ToolboxOverlayService.OverlayKind.PIXEL_DOTS,
                        colorInt = patterns[patIdx].first,
                        alpha = 1f,
                        sizeDp = blockSize.toFloat(),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pattern", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                patterns.chunked(3).forEachIndexed { rIdx, chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { cIdx, (patId, title, offPct) ->
                            val idx = rIdx * 3 + cIdx
                            val isSel = patIdx == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface)
                                    .clickable { patIdx = idx; applyDots() }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(10.dp))) {
                                    BeachPreviewCanvas(dotPatternId = patId)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(title, color = if (isSel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(offPct, color = if (isSel) ToolboxPalette.ActivePillText.copy(alpha = 0.8f) else ToolboxPalette.TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Dot size", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                ToolboxSegmentedRow(listOf("1 pixel", "2 pixels", "3 pixels"), blockSize - 1, onSelect = { blockSize = it + 1; applyDots() })
                ToolboxTipRow("Turns off alternating OLED pixels in a mesh pattern to save power and soften glare.")
            }
        }

        "cover_up" -> {
            val presets = listOf("Camera hole", "Comments", "Cinema")
            var preIdx by remember { mutableIntStateOf(0) }
            var bottomPct by remember { mutableFloatStateOf(30f) }
            fun syncCover() {
                if (Settings.canDrawOverlays(context)) {
                    ToolboxOverlayService.show(context, ToolboxOverlayService.OverlayKind.COVER_UP, sizeDp = bottomPct.coerceIn(5f, 45f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolboxSegmentedRow(presets, preIdx, onSelect = { idx ->
                    preIdx = idx
                    bottomPct = listOf(8f, 30f, 15f)[idx]
                    syncCover()
                })
                ToolboxSliderCard("Bottom edge", "${bottomPct.toInt()}%", bottomPct, 0f..50f, { bottomPct = it; syncCover() })
                ToolboxTipRow("Real black bar over screen edges so OLED pixels stay completely off.")
            }
        }

        "grid_lines" -> {
            val kinds = listOf("thirds" to "Thirds", "golden" to "Golden", "center" to "Center", "squares" to "Squares", "columns" to "Columns")
            var sel by remember { mutableIntStateOf(0) }
            val colors = listOf(Color(0xFF991B1B), Color(0xFF2563EB), Color(0xFF22C55E), Color(0xFF9CA3AF), Color(0xFF111827))
            var colIdx by remember { mutableIntStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.chunked(3).forEachIndexed { rIdx, chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { cIdx, (id, title) ->
                            val idx = rIdx * 3 + cIdx
                            val isSel = sel == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface)
                                    .clickable {
                                        sel = idx
                                        if (Settings.canDrawOverlays(context)) {
                                            ToolboxOverlayService.show(
                                                context,
                                                if (id == "golden") ToolboxOverlayService.OverlayKind.GRID_GOLDEN else ToolboxOverlayService.OverlayKind.GRID_THIRDS,
                                            )
                                        }
                                    }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))) {
                                    BeachPreviewCanvas(gridKind = id, gridColor = colors[colIdx])
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(title, color = if (isSel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEachIndexed { idx, c ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c)
                                .border(if (colIdx == idx) 2.dp else 0.dp, ToolboxPalette.TextPrimary, RoundedCornerShape(12.dp))
                                .clickable { colIdx = idx },
                        )
                    }
                }
            }
        }

        "crosshair" -> {
            val shapes = listOf("dot" to "Dot", "plus" to "Plus", "gap" to "Open plus", "ring" to "Ring", "tee" to "T")
            var sel by remember { mutableIntStateOf(2) }
            val colors = listOf(Color(0xFF22C55E), Color(0xFFEF4444), Color(0xFF06B6D4), Color(0xFFFACC15), Color(0xFFD946EF), Color.White)
            var colIdx by remember { mutableIntStateOf(0) }
            var sizeDp by remember { mutableFloatStateOf(28f) }
            fun syncCross() {
                if (Settings.canDrawOverlays(context)) {
                    ToolboxOverlayService.show(context, ToolboxOverlayService.OverlayKind.CROSSHAIR, colorInt = colors[colIdx].hashCode(), sizeDp = sizeDp)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shapes.chunked(3).forEachIndexed { rIdx, chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chunk.forEachIndexed { cIdx, (id, title) ->
                            val idx = rIdx * 3 + cIdx
                            val isSel = sel == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSel) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurface)
                                    .clickable { sel = idx; syncCross() }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))) {
                                    BeachPreviewCanvas(crosshairKind = id, crosshairColor = colors[colIdx])
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(title, color = if (isSel) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
                ToolboxSliderCard("Size", "${sizeDp.toInt()} dp", sizeDp, 12f..64f, { sizeDp = it; syncCross() })
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEachIndexed { idx, c ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c)
                                .border(if (colIdx == idx) 2.dp else 0.dp, ToolboxPalette.TextPrimary, RoundedCornerShape(12.dp))
                                .clickable { colIdx = idx; syncCross() },
                        )
                    }
                }
            }
        }

        "textures" -> {
            val kinds = listOf(
                ToolboxOverlayService.OverlayKind.TEXTURE_PAPER to "Paper",
                ToolboxOverlayService.OverlayKind.TEXTURE_SCANLINES to "Scan lines",
                ToolboxOverlayService.OverlayKind.TEXTURE_CRT to "Old TV",
                ToolboxOverlayService.OverlayKind.TEXTURE_VIGNETTE to "Dark edges",
                ToolboxOverlayService.OverlayKind.TEXTURE_FABRIC to "Fabric",
                ToolboxOverlayService.OverlayKind.TEXTURE_GRAIN to "Film dust",
            )
            var kindIdx by remember { mutableIntStateOf(0) }
            var strength by remember { mutableFloatStateOf(45f) }
            fun applyTexture() {
                if (Settings.canDrawOverlays(context)) {
                    kinds.forEach { (k, _) ->
                        if (k != kinds[kindIdx].first) ToolboxOverlayService.hide(context, k)
                    }
                    ToolboxOverlayService.show(context, kinds[kindIdx].first, alpha = (strength / 100f).coerceIn(0.1f, 0.95f))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kind", color = ToolboxPalette.TextSecondary, fontSize = 13.sp)
                ToolboxSegmentedRow(kinds.take(3).map { it.second }, if (kindIdx < 3) kindIdx else -1, onSelect = { kindIdx = it; applyTexture() })
                ToolboxSegmentedRow(kinds.drop(3).map { it.second }, if (kindIdx >= 3) kindIdx - 3 else -1, onSelect = { kindIdx = it + 3; applyTexture() })
                ToolboxSliderCard("Strength", "${strength.toInt()}%", strength, 10f..100f, { strength = it; applyTexture() })
                ToolboxTipRow("Paper pairs well with E-ink look; Old TV adds CRT scanlines and vignette.")
            }
        }

        "filter_check" -> {
            var report by remember { mutableStateOf("Tap Run Diagnostic to probe display surface paths.") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoKeyValueCard(report.lines().filter { it.isNotBlank() }.mapIndexed { i, line ->
                    val parts = line.split("=", limit = 2)
                    if (parts.size == 2) parts[0] to parts[1] else "Path ${i + 1}" to line
                })
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val r = ToolboxDisplayController.probeCapabilities()
                            withContext(Dispatchers.Main) { report = r }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Run Diagnostic", fontWeight = FontWeight.SemiBold) }
            }
        }

        "resolution" -> {
            val presets = listOf("720p" to (720 to 1600), "1080p" to (1080 to 2400), "Reset" to null)
            var sel by remember { mutableIntStateOf(2) }
            ToolboxSegmentedRow(presets.map { it.first }, sel, onSelect = { idx ->
                sel = idx
                val p = presets[idx].second
                scope.launch(Dispatchers.IO) {
                    if (p == null) ToolboxActions.resetDisplaySize() else ToolboxActions.setDisplayResolution(p.first, p.second)
                }
            })
        }

        "display_size" -> {
            val dpis = listOf("Compact" to 320, "Default" to null, "Large" to 480)
            var sel by remember { mutableIntStateOf(1) }
            ToolboxSegmentedRow(dpis.map { it.first }, sel, onSelect = { idx ->
                sel = idx
                val d = dpis[idx].second
                scope.launch(Dispatchers.IO) {
                    if (d == null) ToolboxActions.resetDisplayDensity() else ToolboxActions.setDisplayDensity(d)
                }
            })
        }

        "private_dns" -> {
            val modes = listOf("Off" to "off", "Auto" to "opportunistic", "Cloudflare" to "1dot1dot1dot1.cloudflare-dns.com", "AdGuard" to "dns.adguard-dns.com")
            var sel by remember { mutableIntStateOf(1) }
            ToolboxSegmentedRow(modes.map { it.first }, sel, onSelect = { idx ->
                sel = idx
                scope.launch(Dispatchers.IO) { ToolboxPowerNetworkEngine.setPrivateDns(modes[idx].second) }
            })
        }

        "deep_sleep_now" -> {
            Button(
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        val ok = ToolboxPowerNetworkEngine.forceDeepDozeNow()
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, if (ok) "Deep Doze triggered" else "Needs Shizuku access", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
            ) { Text("Force Deep Doze Now", fontWeight = FontWeight.SemiBold) }
        }

        "battery_facts", "phone_facts" -> {
            val info = remember(tool.id) {
                if (tool.id == "battery_facts") {
                    ToolboxPowerNetworkEngine.readBatteryInfo(context).let {
                        listOf("Level" to "${it.levelPct}%", "Status" to it.statusLabel, "Temp" to "${it.temperatureC} °C", "Voltage" to "${it.voltageMv} mV")
                    }
                } else {
                    listOf("Device" to "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", "Android" to "${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})", "ABI" to android.os.Build.SUPPORTED_ABIS.joinToString())
                }
            }
            InfoKeyValueCard(info)
        }

        "screen_names" -> {
            var fg by remember { mutableStateOf(ToolboxAppsEngine.getForegroundPackage() ?: "Unknown") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoKeyValueCard(listOf("Foreground package" to fg))
                Button(
                    onClick = { scope.launch(Dispatchers.IO) { fg = ToolboxAppsEngine.getForegroundPackage() ?: "Unknown" } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Detect Current Screen", fontWeight = FontWeight.SemiBold) }
            }
        }

        "no_hdr", "shrink_mirror", "hide_bar_parts" -> {
            val options = when (tool.id) {
                "no_hdr" -> listOf("HDR On" to "0", "Disable HDR" to "1")
                "shrink_mirror" -> listOf("Off" to "0", "One-Handed" to "1")
                else -> listOf("Show Both" to "null", "Hide Status" to "immersive.status=*", "Hide Nav" to "immersive.navigation=*", "Hide All" to "immersive.full=*")
            }
            var sel by remember { mutableIntStateOf(0) }
            ToolboxSegmentedRow(options.map { it.first }, sel, onSelect = { idx ->
                sel = idx
                val v = options[idx].second
                scope.launch(Dispatchers.IO) {
                    when (tool.id) {
                        "no_hdr" -> moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put global disable_hdr $v")
                        "shrink_mirror" -> moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put secure one_handed_mode_enabled $v")
                        else -> moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put global policy_control $v")
                    }
                }
            })
        }

        "clean_screenshot" -> {
            val waits = listOf("Instant" to 0, "3s" to 3, "5s" to 5)
            var sel by remember { mutableIntStateOf(1) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolboxSegmentedRow(waits.map { it.first }, sel, onSelect = { sel = it })
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            kotlinx.coroutines.delay(waits[sel].second * 1000L)
                            ToolboxDisplayController.clearMatrix()
                            ToolboxOverlayService.stopAll(context)
                            kotlinx.coroutines.delay(250)
                            moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("input keyevent 120")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Capture Clean Screenshot", fontWeight = FontWeight.SemiBold) }
            }
        }

        "eye_breaks" -> {
            val mins = listOf("15m" to 15, "20m" to 20, "30m" to 30)
            var sel by remember { mutableIntStateOf(1) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolboxSegmentedRow(mins.map { it.first }, sel, onSelect = { sel = it })
                Button(
                    onClick = {
                        val m = mins[sel].second
                        val prefs = context.getSharedPreferences("toolbox_prefs", Context.MODE_PRIVATE)
                        prefs.edit().putInt("eye_break_minutes", m).apply()
                        ToolboxAutomateEverydayEngine.pinNote(context, "Eye break reminder every ${m}m: look 20ft away for 20s")
                        Toast.makeText(context, "20-20-20 reminder active (${m}m)", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Start Break Reminder", fontWeight = FontWeight.SemiBold) }
            }
        }

        "neck_check" -> {
            var pitchDeg by remember { mutableFloatStateOf(55f) }
            androidx.compose.runtime.DisposableEffect(context) {
                val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val y = event.values[1]
                        val z = event.values[2]
                        val angle = Math.toDegrees(kotlin.math.atan2(y.toDouble(), z.toDouble())).toFloat()
                        pitchDeg = angle
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                if (accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                onDispose { sm?.unregisterListener(listener) }
            }
            val good = pitchDeg >= 35f
            InfoKeyValueCard(
                listOf(
                    "Phone tilt" to "${pitchDeg.toInt()}°",
                    "Posture" to if (good) "Comfortable viewing angle" else "Looking down too steep — raise phone",
                )
            )
        }

        "color_check" -> {
            InfoKeyValueCard(
                listOf(
                    "Canvas" to "#%08X".format(ToolboxPalette.BgCanvas.value.toLong()),
                    "Accent" to "#%08X".format(ToolboxPalette.ActivePillBg.value.toLong()),
                    "Surface" to "#%08X".format(ToolboxPalette.CardSurface.value.toLong()),
                    "Primary Text" to "#%08X".format(ToolboxPalette.TextPrimary.value.toLong()),
                )
            )
        }

        "mono_balance" -> {
            var mono by remember { mutableStateOf(false) }
            var balance by remember { mutableFloatStateOf(0f) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ToolboxSliderCard("L / R Balance", "${(balance * 100).toInt()}%", balance, -1f..1f, { balance = it }, {
                    scope.launch(Dispatchers.IO) {
                        moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put system master_balance $balance")
                    }
                })
                Button(
                    onClick = {
                        mono = !mono
                        scope.launch(Dispatchers.IO) {
                            moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put system master_mono ${if (mono) 1 else 0}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mono) ToolboxPalette.ActivePillBg else ToolboxPalette.CardSurfaceElevated,
                        contentColor = if (mono) ToolboxPalette.ActivePillText else ToolboxPalette.TextPrimary,
                    ),
                ) { Text(if (mono) "Mono Audio: On" else "Mono Audio: Off", fontWeight = FontWeight.SemiBold) }
            }
        }

        "charge_bell" -> {
            var fullAt by remember { mutableFloatStateOf(80f) }
            var lowAt by remember { mutableFloatStateOf(20f) }
            val info = remember { ToolboxPowerNetworkEngine.readBatteryInfo(context) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoKeyValueCard(listOf("Current" to "${info.levelPct}% (${info.statusLabel})", "Temp" to "${info.temperatureC} °C"))
                ToolboxSliderCard("Full alert", "${fullAt.toInt()}%", fullAt, 60f..100f, { fullAt = it })
                ToolboxSliderCard("Low alert", "${lowAt.toInt()}%", lowAt, 5f..50f, { lowAt = it })
            }
        }

        "little_meter" -> {
            val cpus = remember { ToolboxPowerNetworkEngine.readCpuCoreFrequencies() }
            val thermals = remember { ToolboxPowerNetworkEngine.readThermalZones().take(3) }
            InfoKeyValueCard(
                cpus.take(4).map { "CPU ${it.coreIndex}" to "${it.freqMhz} MHz" } +
                    thermals.map { (name, c) -> name to "%.1f °C".format(c) }
            )
        }

        "app_lock", "app_language", "apk_grabber", "app_xray" -> {
            var fg by remember { mutableStateOf(ToolboxAppsEngine.getForegroundPackage() ?: context.packageName) }
            var detailOut by remember { mutableStateOf("Tap Run Action to inspect or apply on current app.") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoKeyValueCard(listOf("Target package" to fg, "Output" to detailOut))
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val current = ToolboxAppsEngine.getForegroundPackage() ?: context.packageName
                            val out = when (tool.id) {
                                "apk_grabber" -> moe.shizuku.manager.labs.common.LabsShellHelper.execShell("pm path $current").stdout.trim().ifEmpty { "Needs Shizuku" }
                                "app_xray" -> moe.shizuku.manager.labs.common.LabsShellHelper.execShell("dumpsys package $current | head -n 12").stdout.trim().ifEmpty { "Needs Shizuku" }
                                "app_language" -> {
                                    moe.shizuku.manager.labs.common.LabsShellHelper.execShell("cmd locale get-app-locales $current").stdout.trim().ifEmpty { "API 33+ or system default" }
                                }
                                else -> "Protected target: $current"
                            }
                            withContext(Dispatchers.Main) { fg = current; detailOut = out }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolboxPalette.ActivePillBg, contentColor = ToolboxPalette.ActivePillText),
                ) { Text("Inspect Current App", fontWeight = FontWeight.SemiBold) }
            }
        }

        "rules", "volume_tricks", "floating_button" -> {
            val labels = when (tool.id) {
                "rules" -> listOf("Plugged -> Steady Speed", "Dim -> Extra Dim 50%", "Idle -> Deep Doze")
                "volume_tricks" -> listOf("Media Volume Default", "Long-press Wake Off", "Standard Key Behavior")
                else -> listOf("Show Overlay Marker", "Hide Overlay Marker")
            }
            var sel by remember { mutableIntStateOf(0) }
            ToolboxSegmentedRow(labels, sel, onSelect = { idx ->
                sel = idx
                scope.launch(Dispatchers.IO) {
                    when (tool.id) {
                        "rules" -> when (idx) {
                            0 -> ToolboxPowerNetworkEngine.setSteadySpeedMode(true)
                            1 -> handleToolboxMainToggle(context, "extra_dim", true)
                            else -> ToolboxPowerNetworkEngine.forceDeepDozeNow()
                        }
                        "volume_tricks" -> {
                            moe.shizuku.manager.labs.common.LabsShellHelper.runShizukuShell("settings put secure volbtn_music_controls ${if (idx == 0) 1 else 0}")
                        }
                        else -> {
                            if (idx == 0 && Settings.canDrawOverlays(context)) {
                                ToolboxOverlayService.show(context, ToolboxOverlayService.OverlayKind.CROSSHAIR)
                            } else {
                                ToolboxOverlayService.hide(context, ToolboxOverlayService.OverlayKind.CROSSHAIR)
                            }
                        }
                    }
                }
            })
        }

        "qr_maker" -> {
            var qrText by remember { mutableStateOf("https://github.com/KrishnaKumar-dev/OmniShizuku") }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qrText,
                    onValueChange = { qrText = it },
                    label = { Text("Text or URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                val gridSize = 21
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(12.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cell = size.width / gridSize
                        fun drawFinder(ox: Int, oy: Int) {
                            for (dy in 0..6) for (dx in 0..6) {
                                val border = dx == 0 || dx == 6 || dy == 0 || dy == 6
                                val center = dx in 2..4 && dy in 2..4
                                if (border || center) {
                                    drawRect(Color.Black, Offset((ox + dx) * cell, (oy + dy) * cell), Size(cell, cell))
                                }
                            }
                        }
                        drawFinder(0, 0)
                        drawFinder(gridSize - 7, 0)
                        drawFinder(0, gridSize - 7)
                        val bytes = qrText.ifEmpty { " " }.encodeToByteArray()
                        var bitIdx = 0
                        for (y in 0 until gridSize) for (x in 0 until gridSize) {
                            val inFinder = (x < 8 && y < 8) || (x >= gridSize - 8 && y < 8) || (x < 8 && y >= gridSize - 8)
                            if (!inFinder) {
                                val b = bytes[(bitIdx / 8) % bytes.size].toInt() and 0xFF
                                val bit = (b ushr (bitIdx % 8)) and 1
                                if ((bit xor ((x + y) and 1)) == 1) {
                                    drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell, cell))
                                }
                                bitIdx++
                            }
                        }
                    }
                }
            }
        }

        "color_picker" -> {
            var r by remember { mutableFloatStateOf(234f) }
            var g by remember { mutableFloatStateOf(179f) }
            var b by remember { mutableFloatStateOf(8f) }
            val hex = "#%02X%02X%02X".format(r.toInt(), g.toInt(), b.toInt())
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(r.toInt(), g.toInt(), b.toInt())),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(hex, color = Color.Black, fontWeight = FontWeight.Bold)
                }
                ToolboxSliderCard("Red", "${r.toInt()}", r, 0f..255f, { r = it })
                ToolboxSliderCard("Green", "${g.toInt()}", g, 0f..255f, { g = it })
                ToolboxSliderCard("Blue", "${b.toInt()}", b, 0f..255f, { b = it })
            }
        }

        else -> {
            ToolboxTipRow("Toggle on above to activate ${tool.title}. You can also pin it to a Mode on the Home socket board.")
        }
    }
}

private fun overlayKindFor(toolId: String): ToolboxOverlayService.OverlayKind? = when (toolId) {
    "red_lamp" -> ToolboxOverlayService.OverlayKind.RED_LAMP
    "extra_dim" -> ToolboxOverlayService.OverlayKind.EXTRA_DIM
    "color_lens" -> ToolboxOverlayService.OverlayKind.COLOR_LENS
    "pixel_dots" -> ToolboxOverlayService.OverlayKind.PIXEL_DOTS
    "textures" -> ToolboxOverlayService.OverlayKind.TEXTURE_PAPER
    "cover_up" -> ToolboxOverlayService.OverlayKind.COVER_UP
    "grid_lines" -> ToolboxOverlayService.OverlayKind.GRID_THIRDS
    "crosshair" -> ToolboxOverlayService.OverlayKind.CROSSHAIR
    "reading_line" -> ToolboxOverlayService.OverlayKind.READING_LINE
    "palm_guard" -> ToolboxOverlayService.OverlayKind.PALM_GUARD
    "fingerprint_spot" -> ToolboxOverlayService.OverlayKind.FINGERPRINT_SPOT
    else -> null
}

internal fun handleToolboxMainToggle(context: Context, toolId: String, next: Boolean) {
    val overlayKind = overlayKindFor(toolId)
    if (overlayKind != null) {
        if (next) {
            if (!Settings.canDrawOverlays(context)) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                return
            }
            ToolboxOverlayService.show(
                context,
                overlayKind,
                colorInt = if (overlayKind == ToolboxOverlayService.OverlayKind.PIXEL_DOTS) 2 else android.graphics.Color.RED,
                alpha = if (overlayKind == ToolboxOverlayService.OverlayKind.EXTRA_DIM) 0.50f else 0.45f,
                sizeDp = if (overlayKind == ToolboxOverlayService.OverlayKind.PIXEL_DOTS) 1f else 90f,
            )
            if (overlayKind == ToolboxOverlayService.OverlayKind.EXTRA_DIM) {
                ToolboxAutomateEverydayEngine.setExtraDimSystem(true, 50)
            }
        } else {
            ToolboxOverlayService.hide(context, overlayKind)
            if (toolId == "textures") {
                listOf(
                    ToolboxOverlayService.OverlayKind.TEXTURE_SCANLINES,
                    ToolboxOverlayService.OverlayKind.TEXTURE_PAPER,
                    ToolboxOverlayService.OverlayKind.TEXTURE_CRT,
                    ToolboxOverlayService.OverlayKind.TEXTURE_VIGNETTE,
                    ToolboxOverlayService.OverlayKind.TEXTURE_FABRIC,
                    ToolboxOverlayService.OverlayKind.TEXTURE_GRAIN,
                ).forEach { ToolboxOverlayService.hide(context, it) }
            }
            kotlinx.coroutines.runBlocking { ToolboxDisplayController.clearMatrix() }
            if (overlayKind == ToolboxOverlayService.OverlayKind.EXTRA_DIM) {
                ToolboxAutomateEverydayEngine.setExtraDimSystem(false, 50)
            }
        }
        return
    }
    when (toolId) {
        "no_blur" -> ToolboxActions.setNoBlur(next)
        "dark_theme" -> ToolboxActions.setDarkTheme(next)
        "no_popups" -> ToolboxActions.setNoPopups(next)
        "clean_status_bar" -> ToolboxActions.setCleanStatusBarDemo(next)
        "battery_saver" -> ToolboxActions.setBatterySaver(next)
        "data_saver" -> ToolboxActions.setDataSaver(next)
        "flashlight" -> ToolboxActions.setFlashlight(context, next)
        "wireless_debugging" -> ToolboxActions.setDeveloperSwitch("adb_wifi_enabled", next)
        "smart_invert" -> ToolboxAutomateEverydayEngine.setColorInversion(next)
        "easy_reading" -> ToolboxAutomateEverydayEngine.setEasyReadingBundle(next)
        "pure_bw" -> ToolboxAutomateEverydayEngine.setDisplaySaturation(if (next) 0f else 1f)
        "color_strength" -> ToolboxAutomateEverydayEngine.setDisplaySaturation(if (next) 1.35f else 1f)
        "color_looks" -> {
            kotlinx.coroutines.runBlocking {
                if (next) {
                    ToolboxDisplayController.applyMatrix(ToolboxDisplayController.buildColorLookMatrix("ink", 100f))
                } else {
                    ToolboxDisplayController.clearMatrix()
                }
            }
        }
        "color_mixer" -> {
            kotlinx.coroutines.runBlocking {
                if (next) {
                    ToolboxDisplayController.applyMatrix(ToolboxDisplayController.buildColorMixerMatrix(25f, 105f, 0f, 0f, 100f, 100f, 100f, "rgb"))
                } else {
                    ToolboxDisplayController.clearMatrix()
                }
            }
        }
        "color_vision" -> ToolboxActions.setDaltonizer(if (next) 0 else null)
        "dark_every_app" -> ToolboxActions.setForceDark(next)
        "keep_awake" -> ToolboxActions.setDeveloperSwitch("stay_on_while_plugged_in", next)
        "force_rotation" -> ToolboxActions.setForceRotation(next)
        "steady_speed" -> ToolboxPowerNetworkEngine.setSteadySpeedMode(next)
        "floating_windows" -> ToolboxAppsEngine.setFreeformWindowsEnabled(next)
        "gentle_airplane" -> ToolboxPowerNetworkEngine.setGentleAirplaneRadios(keepWifi = true, keepBluetooth = true, keepNfc = true)
        "pinned_note" -> if (next) ToolboxAutomateEverydayEngine.pinNote(context, "Pinned note active") else ToolboxAutomateEverydayEngine.unpinNotes(context)
        "screen_recorder" -> if (next) ToolboxAutomateEverydayEngine.startScreenRecord() else ToolboxAutomateEverydayEngine.stopScreenRecord()
        "auto_tapper" -> if (next) ToolboxAutomateEverydayEngine.startAutoTapper(540, 1200) else ToolboxAutomateEverydayEngine.stopAutoTapper()
        "noise" -> if (next) ToolboxAudioLightEngine.startNoise(ToolboxAudioLightEngine.NoiseColor.WHITE) else ToolboxAudioLightEngine.stopNoise()
        "tone_maker" -> if (next) ToolboxAudioLightEngine.startTone(165f) else ToolboxAudioLightEngine.stopTone()
        "metronome" -> if (next) ToolboxAudioLightEngine.startMetronome(120) {} else ToolboxAudioLightEngine.stopMetronome()
        "sleep_timer" -> if (next) ToolboxAudioLightEngine.startSleepTimer(context, 30, fadeSound = true) else ToolboxAudioLightEngine.cancelSleepTimer()
        "close_this_app" -> if (next) ToolboxAppsEngine.closeForegroundApp()
        "stay_in_app" -> if (next) ToolboxAppsEngine.pinCurrentTask()
    }
}

@Composable
private fun InfoKeyValueCard(rows: List<Pair<String, String>>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ToolboxPalette.CardSurface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { (k, v) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(k, color = ToolboxPalette.TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(0.45f))
                Text(v, color = ToolboxPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.55f))
            }
        }
    }
}

@Composable
private fun LiveBubbleLevel() {
    val context = LocalContext.current
    var angleDeg by remember { mutableFloatStateOf(0f) }
    var gx by remember { mutableFloatStateOf(0f) }
    var gy by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                gx = event.values[0]
                gy = event.values[1]
                angleDeg = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (accel != null) sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ToolboxPalette.CardSurface)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = String.format(java.util.Locale.US, "%.1f°", angleDeg),
            color = ToolboxPalette.TextPrimary,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(14.dp))
        val ringColor = ToolboxPalette.SocketStripBg
        val holeColor = ToolboxPalette.SocketHoleDark
        val ballColor = ToolboxPalette.ActivePillBg
        Canvas(modifier = Modifier.size(160.dp)) {
            val r = size.minDimension / 2f
            drawCircle(color = ringColor, radius = r, style = Stroke(width = 4f))
            drawCircle(color = holeColor, radius = r * 0.28f, style = Stroke(width = 2f))
            val bx = center.x + (gx / 10f).coerceIn(-0.8f, 0.8f) * r * 0.7f
            val by = center.y + (gy / 10f).coerceIn(-0.8f, 0.8f) * r * 0.7f
            drawCircle(color = ballColor, radius = 22f, center = Offset(bx, by))
        }
    }
}

@Composable
private fun LiveMetalFinder() {
    val context = LocalContext.current
    var ut by remember { mutableFloatStateOf(0f) }
    val history = remember { mutableStateListOf<Float>() }

    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val m = sqrt(x * x + y * y + z * z)
                ut = m
                history.add(m)
                if (history.size > 40) history.removeAt(0)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (mag != null) sm.registerListener(listener, mag, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ToolboxPalette.CardSurface)
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${ut.toInt()}", color = ToolboxPalette.TextPrimary, fontSize = 42.sp, fontWeight = FontWeight.Bold)
        Text("microtesla. Just the Earth around 45–60 µT.", color = ToolboxPalette.TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        val traceColor = ToolboxPalette.ActivePillBg
        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
            if (history.size > 1) {
                val maxV = (history.maxOrNull() ?: 100f).coerceAtLeast(100f)
                val path = Path()
                history.forEachIndexed { i, v ->
                    val px = (i.toFloat() / (history.size - 1)) * size.width
                    val py = size.height - (v / maxV).coerceIn(0f, 1f) * size.height
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(path, color = traceColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
            }
        }
    }
}
