package moe.shizuku.manager.ui.screen

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatColorFill
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import moe.shizuku.manager.R
import moe.shizuku.manager.ShizukuSettings
import moe.shizuku.manager.ui.theme.ThemeConfig
import moe.shizuku.manager.ui.theme.ThemeStore
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ThemeSettingsScreen(
    onBackPress: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var config by remember { mutableStateOf(ThemeStore.load(context)) }
    val scope = rememberCoroutineScope()
    var activeColorTarget by remember { mutableStateOf<String?>(null) }
    val importThemeLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty theme file")
                val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
                val imported = json.decodeFromString(ThemeConfig.serializer(), raw)
                config = imported
                ThemeStore.save(context, imported)
                android.widget.Toast.makeText(context, "Theme imported", android.widget.Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                android.widget.Toast.makeText(context, "Import failed: ${err.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Theme Settings") },
                navigationIcon = {
                    IconButton(onClick = onBackPress) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        // Reset to defaults
                        config = ThemeConfig()
                        ThemeStore.save(context, config)
                    }) {
                        Icon(Icons.Outlined.Restore, contentDescription = "Reset to defaults")
                    }
                    IconButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        // Generate random seed
                        val randomArgb = (0xFF000000.toInt() or (Math.random() * 0xFFFFFF).toInt())
                        config = config.copy(seedColor = randomArgb)
                        ThemeStore.save(context, config)
                    }) {
                        Icon(Icons.Outlined.Casino, contentDescription = "Random seed color")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Preview Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Live Preview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text("Filled")
                        }
                        androidx.compose.material3.OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text("Outlined")
                        }
                        androidx.compose.material3.TextButton(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text("Text")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.FilledTonalButton(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text("Tonal")
                        }
                        androidx.compose.material3.ElevatedButton(onClick = {}, modifier = Modifier.weight(1f)) {
                            Text("Elevated")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Switch(
                            checked = true,
                            onCheckedChange = {}
                        )
                        androidx.compose.material3.Text("Switch", modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = {},
                            label = { Text("Chip") },
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text("Selected") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.Card(
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Card with current shape & elevation", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Color Settings
            SettingsSection(title = "Colors", icon = Icons.Outlined.Palette) {
                // Use System Color (Material You)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Use System Colors (Material You)", style = MaterialTheme.typography.bodyMedium)
                        Text("Follow system wallpaper colors (Android 12+)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(
                        checked = config.useSystemColor,
                        onCheckedChange = { checked ->
                            config = config.copy(useSystemColor = checked)
                            ThemeStore.save(context, config)
                        }
                    )
                }

                // AMOLED Dark Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("AMOLED Black Dark Mode", style = MaterialTheme.typography.bodyMedium)
                        Text("Pure black backgrounds for OLED screens", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(
                        checked = config.amoled,
                        onCheckedChange = { checked ->
                            config = config.copy(amoled = checked)
                            ThemeStore.save(context, config)
                        }
                    )
                }

                // Seed Color Picker
                if (!config.useSystemColor) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Seed Color:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterVertically))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(config.seedColor), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        )
                        OutlinedButton(onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            activeColorTarget = "seed"
                        }) {
                            Icon(Icons.Outlined.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pick Color")
                        }
                        Spacer(Modifier.width(16.dp))
                        OutlinedButton(onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            val randomArgb = (0xFF000000.toInt() or (Math.random() * 0xFFFFFF).toInt())
                            config = config.copy(seedColor = randomArgb)
                            ThemeStore.save(context, config)
                        }) {
                            Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Random")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Current seed: #${"%06X".format(config.seedColor and 0xFFFFFF)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Custom Primary/Secondary/Tertiary
                    Spacer(Modifier.height(12.dp))
                    Text("Custom Color Roles (Optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    
                    ColorRoleField(
                        label = "Primary",
                        currentColor = config.customPrimary,
                        onColorChanged = { color ->
                            config = config.copy(customPrimary = color)
                            ThemeStore.save(context, config)
                        },
                        onClear = {
                            config = config.copy(customPrimary = null)
                            ThemeStore.save(context, config)
                        }
                    )
                    ColorRoleField(
                        label = "Secondary",
                        currentColor = config.customSecondary,
                        onColorChanged = { color ->
                            config = config.copy(customSecondary = color)
                            ThemeStore.save(context, config)
                        },
                        onClear = {
                            config = config.copy(customSecondary = null)
                            ThemeStore.save(context, config)
                        }
                    )
                    ColorRoleField(
                        label = "Tertiary",
                        currentColor = config.customTertiary,
                        onColorChanged = { color ->
                            config = config.copy(customTertiary = color)
                            ThemeStore.save(context, config)
                        },
                        onClear = {
                            config = config.copy(customTertiary = null)
                            ThemeStore.save(context, config)
                        }
                    )
                }
            }

            // Palette Style
            SettingsSection(title = "Palette Style", icon = Icons.Outlined.Layers) {
                Text("Choose how the color palette is generated from the seed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("TonalSpot", "FruitSalad", "Content", "Rainbow", "Fidelity", "Monochrome", "Neutral", "Vibrant", "Expressive").forEach { style ->
                        androidx.compose.material3.FilterChip(
                            selected = config.paletteStyle == style,
                            onClick = {
                                config = config.copy(paletteStyle = style)
                                ThemeStore.save(context, config)
                            },
                            label = { Text(style) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Current: ${config.paletteStyle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Spec Version
            SettingsSection(title = "Material Spec Version", icon = Icons.Outlined.Layers) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("2021", "2024").forEach { version ->
                        androidx.compose.material3.FilterChip(
                            selected = config.specVersion == version,
                            onClick = {
                                config = config.copy(specVersion = version)
                                ThemeStore.save(context, config)
                            },
                            label = { Text("Spec $version") }
                        )
                    }
                }
            }

            // Typography
            SettingsSection(title = "Typography", icon = Icons.Outlined.TextFields) {
                Text("Font Scale", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = config.fontScale,
                    onValueChange = { value ->
                        config = config.copy(fontScale = value)
                        ThemeStore.save(context, config)
                    },
                    valueRange = 0.8f..1.5f,
                    steps = 7,
                )
                Text("Scale: ${String.format("%.0f%%", config.fontScale * 100)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text("Preview text at current scale", style = MaterialTheme.typography.bodyMedium)
                Text("The quick brown fox jumps over the lazy dog", style = MaterialTheme.typography.bodyMedium)
            }

            // Shape / Corner Radius
            SettingsSection(title = "Shape & Corners", icon = Icons.Outlined.RoundedCorner) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Small", "Medium", "Large", "ExtraLarge", "Full").forEach { radius ->
                        androidx.compose.material3.FilterChip(
                            selected = config.cornerRadius == radius,
                            onClick = {
                                config = config.copy(cornerRadius = radius)
                                ThemeStore.save(context, config)
                            },
                            label = { Text(radius) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Current: ${config.cornerRadius} (${getCornerDp(config.cornerRadius)}dp)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Elevation
            SettingsSection(title = "Elevation Level", icon = Icons.Outlined.Layers) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Flat", "Standard", "Elevated").forEach { level ->
                        androidx.compose.material3.FilterChip(
                            selected = config.elevationLevel == level,
                            onClick = {
                                config = config.copy(elevationLevel = level)
                                ThemeStore.save(context, config)
                            },
                            label = { Text(level) }
                        )
                    }
                }
            }

            // Night Mode
            SettingsSection(title = "Dark Mode", icon = Icons.Outlined.Colorize) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Force Dark Mode", style = MaterialTheme.typography.bodyMedium)
                        Text("Override system setting", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(
                        checked = ShizukuSettings.getNightMode() == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES,
                        onCheckedChange = { checked ->
                            ShizukuSettings.setNightMode(if (checked) androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES else androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                val systemNightModeLabel = when (ShizukuSettings.getNightMode()) {
                    androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES -> "On"
                    androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO -> "Off"
                    else -> "Auto"
                }
                Text(
                    "System: $systemNightModeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Actions
            SettingsSection(title = "Actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        config = ThemeConfig()
                        ThemeStore.save(context, config)
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset All")
                    }
                    FilledTonalButton(onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        // Export theme config
                        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
                        val jsonString = json.encodeToString(ThemeConfig.serializer(), config)
                        shareText(context, jsonString, "omnishizuku_theme.json")
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    importThemeLauncher.launch(arrayOf("application/json", "text/plain"))
                }) {
                    Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import Theme")
                }
            }
        }
    }

    if (activeColorTarget == "seed") {
        ColorSwatchesPickerDialog(
            title = "Select Accent Seed Color",
            initialColor = config.seedColor,
            onSelect = { selected ->
                config = config.copy(seedColor = selected)
                ThemeStore.save(context, config)
                activeColorTarget = null
            },
            onDismiss = { activeColorTarget = null }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon?.let {
                    Icon(it, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider()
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(80.dp))
        if (currentColor != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(Color(currentColor), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            )
            Text("#${"%06X".format(currentColor and 0xFFFFFF)}", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onClear) {
                Text("Clear")
            }
        } else {
            Text("Not set", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = {
            showPickerDialog = true
        }) {
            Icon(Icons.Outlined.FormatColorFill, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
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

@Composable
private fun ColorSwatchesPickerDialog(
    title: String,
    initialColor: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val swatches = listOf(
        0xFFEAB308.toInt() to "Omni Yellow",
        0xFFFACC15.toInt() to "Bright Amber",
        0xFFD97706.toInt() to "Warm Gold",
        0xFF10B981.toInt() to "Emerald",
        0xFF06B6D4.toInt() to "Cyan",
        0xFFF97316.toInt() to "Orange",
        0xFFEF4444.toInt() to "Crimson",
        0xFF71717A.toInt() to "Graphite"
    )
    var hexInput by remember(initialColor) {
        mutableStateOf("%06X".format(initialColor and 0xFFFFFF))
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    swatches.forEach { (argb, name) ->
                        Surface(
                            onClick = { onSelect(argb) },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                            color = Color(argb),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    name.take(2),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Black
                                )
                            }
                        }
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = hexInput,
                    onValueChange = { hexInput = it.uppercase().take(6) },
                    label = { Text("Hex RRGGBB") },
                    prefix = { Text("#") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = hexInput.toIntOrNull(16)?.let { 0xFF000000.toInt() or it } ?: initialColor
                onSelect(parsed)
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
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

private fun shareText(context: android.content.Context, text: String, filename: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        putExtra(android.content.Intent.EXTRA_TITLE, filename)
        flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
    }
    context.startActivity(android.content.Intent.createChooser(intent, "Share theme config"))
}