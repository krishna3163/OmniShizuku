package moe.shizuku.manager.ui.screen

import android.content.Context
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.Json
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.labs.toolbox.HexSocketBadge
import moe.shizuku.manager.labs.toolbox.ToolboxPalette
import moe.shizuku.manager.ui.theme.ThemeConfig
import moe.shizuku.manager.ui.theme.ThemeStore
import kotlin.math.roundToInt
import moe.shizuku.manager.ui.components.actions.OmniOutlinedButton
import moe.shizuku.manager.ui.components.actions.OmniPrimaryButton
import moe.shizuku.manager.ui.components.actions.OmniTextButton
import moe.shizuku.manager.ui.components.actions.OmniTonalButton

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ThemeSettingsScreen(
    onBackPress: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var config by remember(moe.shizuku.manager.ui.theme.ThemeState.version) { mutableStateOf(ThemeStore.load(context)) }
    var nightMode by remember { mutableIntStateOf(ShizukuSettings.getNightMode()) }
    var activeColorTarget by remember { mutableStateOf<String?>(null) }

    val updateConfig: (ThemeConfig) -> Unit = { next ->
        config = next
        ThemeStore.save(context, next)
    }

    val importThemeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty theme file")
                val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
                val imported = json.decodeFromString(ThemeConfig.serializer(), raw)
                updateConfig(imported)
                Toast.makeText(context, "Theme imported", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val previewCornerDp = getCornerDp(config.cornerRadius).coerceAtMost(28).dp
    val previewElevationDp = getElevationDp(config.elevationLevel).dp

    Scaffold(
        containerColor = ToolboxPalette.BgCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Theme Settings",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val randomArgb = (0xFF000000.toInt() or (Math.random() * 0xFFFFFF).toInt())
                        updateConfig(config.copy(seedColor = randomArgb, useSystemColor = false))
                    }) {
                        Icon(Icons.Outlined.Casino, contentDescription = "Random seed color")
                    }
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        updateConfig(ThemeConfig())
                    }) {
                        Icon(Icons.Outlined.Restore, contentDescription = "Reset to defaults")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ToolboxPalette.BgCanvas,
                    titleContentColor = ToolboxPalette.TextPrimary,
                    navigationIconContentColor = ToolboxPalette.TextPrimary,
                    actionIconContentColor = ToolboxPalette.TextPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Preview Hero Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(previewCornerDp),
                color = ToolboxPalette.CardSurfaceElevated,
                tonalElevation = previewElevationDp,
                border = BorderStroke(1.dp, ToolboxPalette.Divider)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Preview",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = (16f * config.fontScale).sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = ToolboxPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${config.paletteStyle} · ${config.cornerRadius} (${getCornerDp(config.cornerRadius)}dp) · ${config.elevationLevel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ToolboxPalette.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ColorDot(MaterialTheme.colorScheme.primary)
                            ColorDot(MaterialTheme.colorScheme.secondary)
                            ColorDot(MaterialTheme.colorScheme.tertiary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {},
                            shape = RoundedCornerShape(previewCornerDp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Primary", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = {},
                            shape = RoundedCornerShape(previewCornerDp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Tonal", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape((previewCornerDp.value * 0.75f).dp),
                        color = ToolboxPalette.SocketHoleDark,
                        border = BorderStroke(1.dp, ToolboxPalette.Divider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                FilterChip(
                                    selected = true,
                                    onClick = {},
                                    label = {
                                        Text(
                                            text = "Active",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = toolboxThemeChipColors(),
                                    border = toolboxThemeChipBorder(true)
                                )
                                Text(
                                    text = "Aa ${(config.fontScale * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = (14f * config.fontScale).sp
                                    ),
                                    color = ToolboxPalette.TextSecondary,
                                    maxLines = 1
                                )
                            }
                            Switch(
                                checked = true,
                                onCheckedChange = null,
                                colors = toolboxThemeSwitchColors()
                            )
                        }
                    }
                }
            }

            // Colors & Dynamic Theme
            val supportsDynamicColor = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            ThemeSettingsSection(title = "Colors", icon = Icons.Outlined.Palette) {
                ThemeToggleRow(
                    title = "Use System Colors",
                    subtitle = if (supportsDynamicColor) {
                        "Follow wallpaper palette (Material You, Android 12+)"
                    } else {
                        "Requires Android 12+ (Material You not available on this device)"
                    },
                    checked = supportsDynamicColor && config.useSystemColor,
                    enabled = supportsDynamicColor,
                    onCheckedChange = { checked ->
                        if (supportsDynamicColor) {
                            updateConfig(config.copy(useSystemColor = checked))
                        }
                    }
                )

                HorizontalDivider(color = ToolboxPalette.Divider)

                ThemeToggleRow(
                    title = "AMOLED Black",
                    subtitle = "Pure black backgrounds for OLED displays",
                    checked = config.amoled,
                    onCheckedChange = { checked ->
                        updateConfig(config.copy(amoled = checked))
                    }
                )

                AnimatedVisibility(visible = !config.useSystemColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = ToolboxPalette.Divider)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    activeColorTarget = "seed"
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(config.seedColor))
                                    .border(2.dp, ToolboxPalette.Divider, CircleShape)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Seed Color",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = ToolboxPalette.TextPrimary
                                )
                                Text(
                                    text = "#${"%06X".format(config.seedColor and 0xFFFFFF)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ToolboxPalette.TextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OmniOutlinedButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    activeColorTarget = "seed"
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Color", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OmniTonalButton(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    val randomArgb = (0xFF000000.toInt() or (Math.random() * 0xFFFFFF).toInt())
                                    updateConfig(config.copy(seedColor = randomArgb, customPrimary = null, useSystemColor = false))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Random", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        HorizontalDivider(color = ToolboxPalette.Divider)

                        Text(
                            text = "Custom Color Roles (Optional)",
                            style = MaterialTheme.typography.labelLarge,
                            color = ToolboxPalette.PlugActiveLight
                        )

                        ColorRoleField(
                            label = "Primary",
                            currentColor = config.customPrimary,
                            onColorChanged = { color ->
                                updateConfig(config.copy(customPrimary = color, useSystemColor = false))
                            },
                            onClear = {
                                updateConfig(config.copy(customPrimary = null))
                            }
                        )
                        ColorRoleField(
                            label = "Secondary",
                            currentColor = config.customSecondary,
                            onColorChanged = { color ->
                                updateConfig(config.copy(customSecondary = color))
                            },
                            onClear = {
                                updateConfig(config.copy(customSecondary = null))
                            }
                        )
                        ColorRoleField(
                            label = "Tertiary",
                            currentColor = config.customTertiary,
                            onColorChanged = { color ->
                                updateConfig(config.copy(customTertiary = color))
                            },
                            onClear = {
                                updateConfig(config.copy(customTertiary = null))
                            }
                        )
                    }
                }
            }

            // Palette Style
            ThemeSettingsSection(title = "Palette Style", icon = Icons.Outlined.Layers) {
                Text(
                    text = "Choose how the color palette is generated from your seed",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxPalette.TextSecondary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "TonalSpot", "FruitSalad", "Content", "Rainbow",
                        "Fidelity", "Monochrome", "Neutral", "Vibrant", "Expressive"
                    ).forEach { style ->
                        FilterChip(
                            selected = config.paletteStyle == style,
                            onClick = { updateConfig(config.copy(paletteStyle = style)) },
                            label = { Text(style, maxLines = 1) },
                            colors = toolboxThemeChipColors(),
                            border = toolboxThemeChipBorder(config.paletteStyle == style)
                        )
                    }
                }
            }

            // Spec & Surface
            ThemeSettingsSection(title = "Surface & Spec", icon = Icons.Outlined.Tune) {
                Text(
                    text = "Material Spec Version",
                    style = MaterialTheme.typography.labelLarge,
                    color = ToolboxPalette.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("2021", "2024").forEach { version ->
                        FilterChip(
                            selected = config.specVersion == version,
                            onClick = { updateConfig(config.copy(specVersion = version)) },
                            label = { Text("Spec $version", maxLines = 1) },
                            colors = toolboxThemeChipColors(),
                            border = toolboxThemeChipBorder(config.specVersion == version)
                        )
                    }
                }

                HorizontalDivider(color = ToolboxPalette.Divider)

                Text(
                    text = "Elevation Level",
                    style = MaterialTheme.typography.labelLarge,
                    color = ToolboxPalette.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Flat", "Standard", "Elevated").forEach { level ->
                        FilterChip(
                            selected = config.elevationLevel == level,
                            onClick = { updateConfig(config.copy(elevationLevel = level)) },
                            label = { Text(level, maxLines = 1) },
                            colors = toolboxThemeChipColors(),
                            border = toolboxThemeChipBorder(config.elevationLevel == level)
                        )
                    }
                }
            }

            // Shape & Corners
            ThemeSettingsSection(title = "Shape & Corners", icon = Icons.Outlined.RoundedCorner) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Small", "Medium", "Large", "ExtraLarge", "Full").forEach { radius ->
                        FilterChip(
                            selected = config.cornerRadius == radius,
                            onClick = { updateConfig(config.copy(cornerRadius = radius)) },
                            label = { Text("$radius (${getCornerDp(radius)}dp)", maxLines = 1) },
                            colors = toolboxThemeChipColors(),
                            border = toolboxThemeChipBorder(config.cornerRadius == radius)
                        )
                    }
                }
            }

            // Typography
            ThemeSettingsSection(title = "Typography", icon = Icons.Outlined.TextFields) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Font Scale", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ToolboxPalette.TextPrimary)
                    Text(
                        text = "${(config.fontScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = ToolboxPalette.SwitchOrange
                    )
                }
                Slider(
                    value = config.fontScale,
                    onValueChange = { value ->
                        updateConfig(config.copy(fontScale = value))
                    },
                    valueRange = 0.8f..1.5f,
                    steps = 6,
                    colors = SliderDefaults.colors(
                        thumbColor = ToolboxPalette.ActivePillBg,
                        activeTrackColor = ToolboxPalette.SwitchOrange,
                        inactiveTrackColor = ToolboxPalette.SocketStripBg
                    )
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ToolboxPalette.SocketHoleDark,
                    border = BorderStroke(1.dp, ToolboxPalette.Divider)
                ) {
                    Text(
                        text = "The quick brown fox jumps over the lazy dog",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = (14f * config.fontScale).sp,
                            lineHeight = (20f * config.fontScale).sp
                        ),
                        color = ToolboxPalette.TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Night Mode
            ThemeSettingsSection(title = "Appearance", icon = Icons.Outlined.DarkMode) {
                val options = listOf(
                    AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to "Auto",
                    AppCompatDelegate.MODE_NIGHT_NO to "Light",
                    AppCompatDelegate.MODE_NIGHT_YES to "Dark"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    options.forEach { (mode, label) ->
                        FilterChip(
                            selected = nightMode == mode,
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                nightMode = mode
                                ShizukuSettings.setNightMode(mode)
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.weight(1f),
                            colors = toolboxThemeChipColors(),
                            border = toolboxThemeChipBorder(nightMode == mode)
                        )
                    }
                }
            }

            // Backup & Reset
            ThemeSettingsSection(title = "Backup & Reset") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OmniTonalButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
                            val jsonString = json.encodeToString(ThemeConfig.serializer(), config)
                            shareText(context, jsonString, "omnishizuku_theme.json")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OmniOutlinedButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            importThemeLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OmniOutlinedButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        updateConfig(ThemeConfig())
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset to Defaults", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (activeColorTarget == "seed") {
        ColorSwatchesPickerDialog(
            title = "Select Seed Color",
            initialColor = config.seedColor,
            onSelect = { selected ->
                updateConfig(config.copy(seedColor = selected, customPrimary = null, useSystemColor = false))
                activeColorTarget = null
            },
            onDismiss = { activeColorTarget = null }
        )
    }
}

@Composable
private fun ColorDot(color: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), CircleShape)
    )
}

@Composable
private fun ThemeToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = ToolboxPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxPalette.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = toolboxThemeSwitchColors()
        )
    }
}

@Composable
private fun ThemeSettingsSection(
    title: String,
    icon: ImageVector? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = ToolboxPalette.CardSurface
        ),
        border = BorderStroke(1.dp, ToolboxPalette.Divider)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                icon?.let {
                    HexSocketBadge(
                        icon = it,
                        size = 34.dp,
                        containerColor = ToolboxPalette.SocketHoleDark,
                        contentColor = ToolboxPalette.PlugActiveLight
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ToolboxPalette.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            content()
        }
    }
}

@Composable
private fun ColorRoleField(
    label: String,
    currentColor: Int?,
    onColorChanged: (Int) -> Unit,
    onClear: () -> Unit,
) {
    var showPickerDialog by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { showPickerDialog = true }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(currentColor?.let { Color(it) } ?: ToolboxPalette.SocketHoleDark)
                .border(1.dp, ToolboxPalette.Divider, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (currentColor == null) {
                Icon(
                    imageVector = Icons.Outlined.FormatColorFill,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = ToolboxPalette.TextSecondary
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = ToolboxPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = currentColor?.let { "#${"%06X".format(it and 0xFFFFFF)}" } ?: "Not set",
                style = MaterialTheme.typography.bodySmall,
                color = ToolboxPalette.TextSecondary,
                maxLines = 1
            )
        }
        if (currentColor != null) {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Clear $label",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        OmniTextButton(onClick = { showPickerDialog = true }) {
            Text(if (currentColor != null) "Change" else "Set")
        }
    }

    if (showPickerDialog) {
        ColorSwatchesPickerDialog(
            title = "Select $label Color",
            initialColor = currentColor ?: 0xFFEAB308.toInt(),
            onSelect = { selected ->
                onColorChanged(selected)
                showPickerDialog = false
            },
            onDismiss = { showPickerDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchesPickerDialog(
    title: String,
    initialColor: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val swatches = listOf(
        0xFFEAB308.toInt(),
        0xFFFACC15.toInt(),
        0xFFD97706.toInt(),
        0xFF10B981.toInt(),
        0xFF06B6D4.toInt(),
        0xFF3B82F6.toInt(),
        0xFF8B5CF6.toInt(),
        0xFFF97316.toInt(),
        0xFFEF4444.toInt(),
        0xFF71717A.toInt()
    )
    var hexInput by remember(initialColor) {
        mutableStateOf("%06X".format(initialColor and 0xFFFFFF))
    }
    val parsedColor = hexInput.toIntOrNull(16)?.takeIf { hexInput.length == 6 }
        ?.let { 0xFF000000.toInt() or it }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ToolboxPalette.CardSurfaceElevated,
        titleContentColor = ToolboxPalette.TextPrimary,
        textContentColor = ToolboxPalette.TextSecondary,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    swatches.forEach { argb ->
                        val color = Color(argb)
                        val isSelected = parsedColor == argb
                        val checkTint = if (color.luminance() > 0.5f) Color.Black else Color.White
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) ToolboxPalette.ActivePillBg
                                    else ToolboxPalette.Divider,
                                    shape = CircleShape
                                )
                                .clickable {
                                    hexInput = "%06X".format(argb and 0xFFFFFF)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Selected",
                                    tint = checkTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(parsedColor ?: initialColor))
                            .border(1.dp, ToolboxPalette.Divider, RoundedCornerShape(12.dp))
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { input ->
                            hexInput = input.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
                                .uppercase()
                                .take(6)
                        },
                        label = { Text("Hex RRGGBB") },
                        prefix = { Text("#", color = ToolboxPalette.TextSecondary) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ToolboxPalette.PlugActiveBlueGrey,
                            unfocusedBorderColor = ToolboxPalette.Divider,
                            focusedTextColor = ToolboxPalette.TextPrimary,
                            unfocusedTextColor = ToolboxPalette.TextPrimary,
                            focusedLabelColor = ToolboxPalette.TextSecondary,
                            unfocusedLabelColor = ToolboxPalette.TextMuted,
                            cursorColor = ToolboxPalette.SwitchOrange,
                            focusedContainerColor = ToolboxPalette.SocketHoleDark,
                            unfocusedContainerColor = ToolboxPalette.SocketHoleDark
                        )
                    )
                }
            }
        },
        confirmButton = {
            OmniPrimaryButton(
                onClick = { onSelect(parsedColor ?: initialColor) },
                enabled = parsedColor != null
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            OmniTextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun getCornerDp(radius: String): Int = when (radius) {
    "Small" -> 4
    "Medium" -> 8
    "Large" -> 16
    "ExtraLarge" -> 28
    "Full" -> 50
    else -> 8
}

private fun getElevationDp(level: String): Int = when (level) {
    "Flat" -> 0
    "Standard" -> 2
    "Elevated" -> 6
    else -> 2
}

private fun shareText(context: Context, text: String, filename: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_TITLE, filename)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share theme config"))
    }.onFailure {
        Toast.makeText(context, "No app available to share theme config", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun toolboxThemeSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = ToolboxPalette.ActivePillBg,
    checkedTrackColor = ToolboxPalette.SwitchOrange,
    checkedBorderColor = ToolboxPalette.SwitchOrange,
    uncheckedThumbColor = ToolboxPalette.TextMuted,
    uncheckedTrackColor = ToolboxPalette.SwitchOff,
    uncheckedBorderColor = ToolboxPalette.Divider,
    disabledCheckedTrackColor = ToolboxPalette.SwitchOrange.copy(alpha = 0.4f),
    disabledUncheckedTrackColor = ToolboxPalette.SwitchOff.copy(alpha = 0.4f)
)

@Composable
private fun toolboxThemeChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = ToolboxPalette.SocketHoleDark,
    labelColor = ToolboxPalette.TextSecondary,
    iconColor = ToolboxPalette.TextSecondary,
    selectedContainerColor = ToolboxPalette.ActivePillBg,
    selectedLabelColor = ToolboxPalette.ActivePillText,
    selectedLeadingIconColor = ToolboxPalette.ActivePillText
)

@Composable
private fun toolboxThemeChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = ToolboxPalette.Divider,
    selectedBorderColor = ToolboxPalette.ActivePillBg
)
